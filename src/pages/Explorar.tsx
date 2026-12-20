import { createTraceId } from "@/lib/observability";
import type { ItemQuantities } from "@/lib/inventory";
import { ArrowClockwise, BookmarkSimple as Bookmark, PlusCircle, ShareNetwork as Share2, SlidersHorizontal } from "@phosphor-icons/react";
import emptyChestImg from "@/assets/empty-chest.png";
import { SkeletonSwipeCard } from "@/components/SkeletonCard";
import ScreenLayout from "@/components/ScreenLayout";
import OnboardingTour from "@/components/OnboardingTour";
import BottomNav from "@/components/BottomNav";
import { useAuth } from "@/hooks/useAuth";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { getItemById, getPublicExploreItems } from "@/services/itemService";
import { createSwipe } from "@/services/swipeService";
import { createProposal } from "@/services/matchService";
import { addFavorite, getFavoriteItemIds, removeFavorite, type getFavorites } from "@/services/favoriteService";
import { useState, useCallback, useRef, useEffect, useLayoutEffect, useMemo, type FormEvent } from "react";
import SelectItemDialog from "@/components/SelectItemDialog";
import GuestPromptDialog from "@/components/GuestPromptDialog";
import { useToast } from "@/hooks/use-toast";
import { useLocation, useNavigate } from "react-router-dom";
import {
  motion,
  useMotionValue,
  AnimatePresence,
} from "framer-motion";
import SwipeCard, { type SwipeCardHandle } from "@/components/SwipeCard";
import WishMatches from "@/components/WishMatches";
import SwipeToggle from "@/components/SwipeToggle";
import { supabase } from "@/integrations/supabase/client";
import { haptic } from "@/lib/haptics";
import { useRealtimeInvalidate } from "@/hooks/useRealtimeInvalidate";
import { Sheet, SheetContent, SheetDescription, SheetHeader, SheetTitle } from "@/components/ui/sheet";
import { Input } from "@/components/ui/input";
import { categories } from "@/constants/categories";
import { formatValue, getErrorMessage } from "@/lib/utils";
import { buildPublicItemUrl, shareContent } from "@/lib/share";
import { getOnboardingRouteState } from "@/lib/onboarding";
import { cdnFull, cdnBlur, cdnThumb } from "@/lib/imageUrl";
import { preloadImage } from "@/lib/mediaPreload";
import { pendingOfferKey as PENDING_LIKE_KEY, readProposalReminderDisabled } from "@/lib/proposalReminder";
import { filterExploreItems, getInitialExploreFilters, parseExplorePrice, saveExploreFilters, type ExploreFilters } from "@/lib/exploreFilters";

import { getAdaptiveExploreItems, getAvailableExploreIds, EXPLORE_PAGE_SIZE } from "@/services/exploreService";

const ignoreSwipeComplete = () => undefined;
type SavedItem = Awaited<ReturnType<typeof getFavorites>>[number];

const Explorar = () => {
  const { user } = useAuth();
  const { toast } = useToast();
  const navigate = useNavigate();
  const location = useLocation();
  const queryClient = useQueryClient();
  const isGuest = !user;
  const navigationState = location.state as { focusedItem?: any; fromSavedItems?: boolean } | null;
  const focusedItemFromNavigation = navigationState?.focusedItem ?? null;
  const fromSavedItems = navigationState?.fromSavedItems === true;
  const focusedItemId = new URLSearchParams(location.search).get("item") || focusedItemFromNavigation?.id;
  // Back navigation restores the same history key, but still needs a fresh lookup.
  const focusedVisit = useMemo(() => createTraceId(`focused-${location.key}`), [location.key]);

  const focusedQueryKey = ["explore-focused-item", focusedItemId, user?.id, focusedVisit] as const;
  const {
    data: focusedItem, isLoading: focusedItemLoading, isError: focusedItemFailed, refetch: retryFocusedItem,
  } = useQuery({
    queryKey: focusedQueryKey,
    queryFn: ({ signal }) => getItemById(focusedItemId!, true, AbortSignal.any([signal, AbortSignal.timeout(8000)])),
    enabled: !!focusedItemId,
    networkMode: "always",
    retry: false,
    staleTime: 0,
  });

  const refreshSavedItems = useCallback(async (userId: string, change: { removeId: string } | { item: SavedItem }) => {
    const queryKey = ["my-favorites", userId];
    const previous = queryClient.getQueryCache().find({ queryKey, exact: true });
    if (previous) {
      await queryClient.cancelQueries({ queryKey, exact: true });
      if (queryClient.getQueryCache().find({ queryKey, exact: true }) !== previous) return;
    }
    queryClient.setQueryData<SavedItem[]>(queryKey, current => {
      if ("removeId" in change) return current?.filter(item => item.id !== change.removeId);
      if (current?.some(item => item.id === change.item.id)) return current;
      return [change.item, ...(current ?? [])];
    });
    void queryClient.invalidateQueries({ queryKey, exact: true });
  }, [queryClient]);

  useEffect(() => {
    if (fromSavedItems && focusedItemId && focusedItem === null && !focusedItemFailed && user?.id) {
      void refreshSavedItems(user.id, { removeId: focusedItemId });
    }
  }, [focusedItem, focusedItemFailed, focusedItemId, fromSavedItems, refreshSavedItems, user?.id]);

  const continueExploring = useCallback(() => {
    const params = new URLSearchParams(location.search);
    params.delete("item");
    navigate({ pathname: location.pathname, search: params.toString(), hash: location.hash }, { replace: true, state: null });
  }, [location.hash, location.pathname, location.search, navigate]);

  // Onboarding guard
  const {
    data: onboardingProfile,
    isFetching: onboardingFetching,
    isError: onboardingError,
  } = useQuery({
    queryKey: ["onboarding-check", user?.id],
    queryFn: async () => {
      const { data, error } = await supabase
        .from("profiles")
        .select("onboarding_completed")
        .eq("user_id", user!.id)
        .maybeSingle();
      if (error) throw error;
      return data;
    },
    enabled: !!user,
    staleTime: 5 * 60_000,
    refetchOnMount: true,
    refetchOnWindowFocus: false,
    refetchOnReconnect: false,
  });

  const onboardingState = getOnboardingRouteState({
    profile: onboardingProfile,
    isFetching: onboardingFetching,
    isError: onboardingError,
  });

  useEffect(() => {
    if (user && onboardingState === "onboarding") {
      navigate("/onboarding", { replace: true });
    }
  }, [user, onboardingState, navigate]);

  const [dismissedItemIds, setDismissedItemIds] = useState<Set<string>>(() => new Set());
  const swipingRef = useRef(false);
  const swipingItemIdRef = useRef<string | null>(null);
  const cardRef = useRef<SwipeCardHandle>(null);

  const [likeStreak, setLikeStreak] = useState(0);
  const [showStreak, setShowStreak] = useState(false);

  // Guest prompt
  const [guestPromptItemId, setGuestPromptItemId] = useState<string | null>(null);
  const showGuestPrompt = guestPromptItemId !== null;

  // SelectItemDialog state
  const [showSelectItem, setShowSelectItem] = useState(false);
  const [pendingOffer, setPendingLikeItem] = useState<any>(null);
  const userId = user?.id;
  const pendingLikeItem = pendingOffer?.proposer_id === userId ? pendingOffer : null;

  // Restore the offer after returning from /novo-item, only for its proposer.
  useEffect(() => {
    setPendingLikeItem(null);
    setShowSelectItem(false);
    if (!userId) return;
    try {
      const raw = sessionStorage.getItem(PENDING_LIKE_KEY);
      if (!raw) return;
      const draft = JSON.parse(raw);
      if (!draft?.id || draft.proposer_id !== userId) {
        sessionStorage.removeItem(PENDING_LIKE_KEY);
        return;
      }
      let cancelled = false;
      void readProposalReminderDisabled().then((disabled) => {
        if (cancelled || sessionStorage.getItem(PENDING_LIKE_KEY) !== raw) return;
        if (disabled) {
          sessionStorage.removeItem(PENDING_LIKE_KEY);
          return;
        }
        setPendingLikeItem(draft);
        setShowSelectItem(true);
      }).catch(() => { /* Leave the draft available if the preference could not be read. */ });
      return () => { cancelled = true; };
    } catch { /* Storage can be blocked. */ }
  }, [userId]);
  const [proposalLoading, setProposalLoading] = useState(false);
  const proposalSubmitting = useRef(false);
  const favoriteRequests = useRef(new Set<string>());
  const [savingFavoriteKeys, setSavingFavoriteKeys] = useState<string[]>([]);
  const [filtersOpen, setFiltersOpen] = useState(false);
  const [exploreFilters, setExploreFilters] = useState<ExploreFilters>(getInitialExploreFilters);
  const [draftCategories, setDraftCategories] = useState(exploreFilters.categories);
  const [draftPrices, setDraftPrices] = useState({ min: "", max: "" });
  const [priceError, setPriceError] = useState<{ field: "min" | "max"; message: string } | null>(null);

  const openExploreFilters = () => {
    const [min, max] = exploreFilters.valueRange;
    setDraftCategories(exploreFilters.categories);
    setDraftPrices({
      min: min === 0 ? "" : (min / 100).toFixed(2).replace(".", ","),
      max: max === null ? "" : (max / 100).toFixed(2).replace(".", ","),
    });
    setPriceError(null);
    setFiltersOpen(true);
  };

  const updateDraftPrice = (field: "min" | "max", value: string) => {
    setDraftPrices((current) => ({ ...current, [field]: value }));
    setPriceError(null);
  };

  const applyExploreFilters = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const min = draftPrices.min.trim() === "" ? 0 : parseExplorePrice(draftPrices.min);
    const max = draftPrices.max.trim() === "" ? null : parseExplorePrice(draftPrices.max);
    let error: typeof priceError = null;
    if (Number.isNaN(min)) {
      error = { field: "min", message: "Digite um valor mínimo válido." };
    } else if (Number.isNaN(max)) {
      error = { field: "max", message: "Digite um valor máximo válido." };
    } else if (max !== null && max < min) {
      error = { field: "max", message: "O máximo deve ser igual ou maior que o mínimo." };
    }

    setPriceError(error);
    if (error) {
      (event.currentTarget.elements.namedItem(error.field) as HTMLInputElement | null)?.focus();
      return;
    }
    setExploreFilters({ categories: draftCategories, valueRange: [min, max] });
    setFiltersOpen(false);
  };

  const dragDirectionValue = useMotionValue(0);

  // Live: novos itens publicados aparecem sem reload
  useRealtimeInvalidate(
    [
      { table: "items", event: "DELETE", invalidateKeys: [["explore-items"], ["recommended-items"], ["explore-focused-item"], ["wish-matches", user?.id]] },
      { table: "items", event: "INSERT", invalidateKeys: [["explore-items"], ["recommended-items"]] },
      { table: "items", event: "UPDATE", invalidateKeys: [["explore-items"], ["recommended-items"], ["explore-focused-item"], ["wish-matches", user?.id]] },
      ...(user
        ? [
            { table: "notifications", event: "INSERT" as const, filter: `user_id=eq.${user.id}`, invalidateKeys: [["wish-matches", user.id]] },
            { table: "wishlist_items", filter: `user_id=eq.${user.id}`, invalidateKeys: [["wish-matches", user.id]] },
            { table: "blocked_users", filter: `blocker_id=eq.${user.id}`, invalidateKeys: [["wish-matches", user.id]] },
            { table: "matches", invalidateKeys: [["explore-items", user.id], ["matches", user.id]] },
            { table: "favorites", filter: `user_id=eq.${user.id}`, invalidateKeys: [["favorite-item-ids", user.id]] },
          ]
        : []),
    ],
    true
  );

  const feedIdentity = JSON.stringify([user?.id, exploreFilters]);
  const [excludedFeedIds, setExcludedFeedIds] = useState<string[]>([]);
  const [revisit, setRevisit] = useState(false);
  const [unavailableCardIds, setUnavailableCardIds] = useState<Set<string>>(() => new Set());
  const [feedBuffer, setFeedBuffer] = useState<{ identity: string; items: any[] }>({ identity: feedIdentity, items: [] });
  useEffect(() => {
    setExcludedFeedIds([]);
    setRevisit(false);
    setUnavailableCardIds(new Set());
    setFeedBuffer({ identity: feedIdentity, items: [] });
    setDismissedItemIds(new Set());
  }, [feedIdentity]);

  const { data: feedPage, isLoading: loadingFeed, isFetching: fetchingFeed, isError: feedFailed, refetch: refetchFeed } = useQuery({
    queryKey: ["explore-items", user?.id, exploreFilters, excludedFeedIds, revisit],
    queryFn: async ({ signal }) => {
      const deadline = AbortSignal.any([signal, AbortSignal.timeout(8000)]);
      const earlierIds = new Set(excludedFeedIds);
      const previousVisibleIds = feedBuffer.identity === feedIdentity
        ? feedBuffer.items.filter(item => earlierIds.has(item.id) && !dismissedItemIds.has(item.id)).map(item => item.id)
        : [];
      const pageRequest = user
        ? getAdaptiveExploreItems(user.id, exploreFilters, excludedFeedIds, revisit, deadline)
        : getPublicExploreItems(Math.floor(excludedFeedIds.length / EXPLORE_PAGE_SIZE), EXPLORE_PAGE_SIZE, exploreFilters, deadline)
            .then(rows => ({ items: rows, expanded: false, location_known: false, has_more: rows.length === EXPLORE_PAGE_SIZE }));
      const [page, availableIds] = await Promise.all([
        pageRequest,
        previousVisibleIds.length ? getAvailableExploreIds(previousVisibleIds, deadline) : [],
      ]);
      signal.throwIfAborted();
      setUnavailableCardIds((current) => {
        if (!current.size) return current;
        const next = new Set(current);
        for (const item of page.items) next.delete(item.id);
        for (const id of availableIds) next.delete(id);
        return next.size === current.size ? current : next;
      });
      const available = new Set(availableIds);
      return { ...page, unavailableIds: previousVisibleIds.filter(id => !available.has(id)) };
    },
    networkMode: "always",
    retry: false,
    staleTime: 60 * 1000,
    refetchOnMount: "always",
    refetchOnReconnect: true,
  });
  const pageItems = Array.isArray(feedPage) ? feedPage : feedPage?.items;
  const unavailableIds = !Array.isArray(feedPage) ? feedPage?.unavailableIds : undefined;
  const items = useMemo(() => {
    const previous = feedBuffer.identity === feedIdentity && excludedFeedIds.length > 0 ? feedBuffer.items : [];
    if (!pageItems) return previous;
    // The cursor contains the earlier pages. Replace the current page on refetch.
    const earlierIds = new Set(excludedFeedIds);
    const unavailable = new Set(unavailableIds);
    const combined = new Map(previous.filter(item => earlierIds.has(item.id) && !unavailable.has(item.id)).map(item => [item.id, item]));
    for (const item of pageItems) combined.set(item.id, item);
    return [...combined.values()];
  }, [feedBuffer, feedIdentity, pageItems, excludedFeedIds, unavailableIds]);
  useEffect(() => {
    if (!pageItems) return;
    setFeedBuffer(previous => {
      if (previous.identity === feedIdentity && items.length === previous.items.length && items.every((item, index) => item === previous.items[index])) return previous;
      return { identity: feedIdentity, items };
    });
  }, [pageItems, feedIdentity, items]);
  const hasMoreFeed = !Array.isArray(feedPage) && !!feedPage?.has_more && excludedFeedIds.length < 2000;
  const isLoading = loadingFeed && items.length === 0;

  const { data: favoriteItemIds, isLoading: favoritesLoading, refetch: refetchFavorites } = useQuery({
    queryKey: ["favorite-item-ids", user?.id],
    queryFn: ({ signal }) => getFavoriteItemIds(user!.id, signal),
    enabled: !!user,
    networkMode: "always",
    retry: false,
    refetchOnReconnect: true,
  });
  const favoritesUnavailable = !!user && favoriteItemIds === undefined && !favoritesLoading;
  const favoriteItemIdSet = useMemo(() => new Set(favoriteItemIds), [favoriteItemIds]);

  useEffect(() => {
    saveExploreFilters(exploreFilters);
  }, [exploreFilters]);

  const filteredItems = useMemo(() => {
    const feedItems = filterExploreItems(items, exploreFilters);
    return focusedItem
      ? [focusedItem, ...feedItems.filter((item: any) => item.id !== focusedItem.id)]
      : feedItems;
  }, [focusedItem, items, exploreFilters]);

  const visibleItems = useMemo(
    () => filteredItems.filter((item: any) => !dismissedItemIds.has(item.id) && !unavailableCardIds.has(item.id)),
    [dismissedItemIds, filteredItems, unavailableCardIds],
  );
  const undismissedItems = visibleItems;
  const currentItem = visibleItems[0] ?? null;
  const nextItem = visibleItems[1] ?? null;
  const currentItemId = currentItem?.id;
  useQuery({
    queryKey: ["explore-card-availability", user?.id, currentItemId],
    queryFn: async ({ signal }) => {
      const deadline = AbortSignal.any([signal, AbortSignal.timeout(8000)]);
      const available = await getAvailableExploreIds([currentItemId!], deadline);
      if (!available.length) {
        const feedKey = { queryKey: ["explore-items", user?.id] };
        await queryClient.cancelQueries(feedKey);
        signal.throwIfAborted();
        if (currentItemId === focusedItemId) {
          await queryClient.cancelQueries({ queryKey: focusedQueryKey, exact: true });
          signal.throwIfAborted();
          queryClient.setQueryData(focusedQueryKey, null);
        }
        setUnavailableCardIds((current) => new Set(current).add(currentItemId!));
        void queryClient.invalidateQueries(feedKey);
      }
      return available.length > 0;
    },
    enabled: !!currentItemId,
    // A pause can make the row invisible to the viewer's Realtime subscription.
    refetchInterval: 30_000,
    retry: false,
  });
  const currentMatchedOwnItem = useMemo(
    () => currentItem?.matched_own_item
      ? { ...currentItem.matched_own_item, count: currentItem.matched_items_count }
      : null,
    [currentItem],
  );
  const nextMatchedOwnItem = useMemo(
    () => nextItem?.matched_own_item
      ? { ...nextItem.matched_own_item, count: nextItem.matched_items_count }
      : null,
    [nextItem],
  );
  const hasActiveFilters =
    exploreFilters.categories.length > 0 ||
    exploreFilters.valueRange[0] > 0 ||
    exploreFilters.valueRange[1] !== null;
  const allCategoriesSelected = categories.every((category) => draftCategories.includes(category.label));

  const handleRefresh = useCallback(async () => {
    setExcludedFeedIds([]);
    setFeedBuffer({ identity: feedIdentity, items: [] });
    setDismissedItemIds((current) => current.size === filteredItems.length ? new Set() : current);
    if (user?.id) void queryClient.invalidateQueries({ queryKey: ["wish-matches", user.id] });
    await queryClient.invalidateQueries({ queryKey: ["explore-items", user?.id] });
  }, [feedIdentity, filteredItems.length, queryClient, user?.id]);

  useEffect(() => {
    if (undismissedItems.length >= 5 || !hasMoreFeed || fetchingFeed || feedFailed) return;
    const ids = [...new Set([...excludedFeedIds, ...items.map(item => item.id)])].slice(0, 2000);
    if (ids.length > excludedFeedIds.length) setExcludedFeedIds(ids);
  }, [undismissedItems.length, hasMoreFeed, fetchingFeed, feedFailed, items, excludedFeedIds]);

  // Finish the current pass before restarting; revisit also recovers listings
  // hidden by swipe history when the user returns to a small marketplace.
  const restartingFeed = !feedFailed && !fetchingFeed && !!pageItems
    && undismissedItems.length === 0 && !hasMoreFeed
    && (filteredItems.length > 0 || (!isGuest && !revisit));
  useEffect(() => {
    if (!restartingFeed) return;
    setRevisit(true);
    setExcludedFeedIds([]);
    setFeedBuffer({ identity: feedIdentity, items: [] });
    setDismissedItemIds(new Set());
    if (revisit && excludedFeedIds.length === 0) void refetchFeed();
  }, [restartingFeed, feedIdentity, revisit, excludedFeedIds.length, refetchFeed]);

  const advanceCard = useCallback((itemId: string) => {
    if (focusedItemId === itemId) continueExploring();
    setDismissedItemIds((current) => {
      if (current.has(itemId)) return current;
      const next = new Set(current);
      next.add(itemId);
      return next;
    });
  }, [continueExploring, focusedItemId]);

  // Reset after React promotes the mounted standby card, never while it is
  // still underneath the departing one (which would expose an empty frame).
  useLayoutEffect(() => {
    dragDirectionValue.set(0);
  }, [currentItem?.id, dragDirectionValue]);

  const triggerStreak = useCallback((direction: string) => {
    if (direction === "like") {
      setLikeStreak((s) => {
        const next = s + 1;
        if (next >= 3) {
          setShowStreak(true);
          setTimeout(() => setShowStreak(false), 1500);
        }
        return next;
      });
    } else {
      setLikeStreak(0);
      setShowStreak(false);
    }
  }, []);

  const recordSwipeInBackground = useCallback(
    (direction: "like" | "dislike", itemId: string) => {
      if (!user) return;
      const queryKey = ["explore-items", user.id];

      (async () => {
        try {
          await createSwipe(user.id, itemId, direction);
        } catch (err: any) {
          if (!err.message?.includes("duplicate")) {
            void queryClient.invalidateQueries({ queryKey });
            toast({ title: "Erro ao registrar swipe", description: getErrorMessage(err), variant: "destructive" });
          }
        }
      })();
    },
    [user, toast, queryClient]
  );

  const handleSwipeComplete = useCallback(
    (direction: "like" | "dislike") => {
      const item = currentItem;
      if (swipingRef.current || !item || swipingItemIdRef.current === item.id) return;
      swipingRef.current = true;
      swipingItemIdRef.current = item.id;

      // Guest mode: show prompt on like
      if (!user && direction === "like") {
        setGuestPromptItemId(item.id);
        swipingRef.current = false;
        swipingItemIdRef.current = null;
        return;
      }

      if (!user) {
        advanceCard(item.id);
        swipingRef.current = false;
        swipingItemIdRef.current = null;
        return;
      }

      triggerStreak(direction);

      if (direction === "like") {
        recordSwipeInBackground("like", item.id);
        const draft = {
          id: item.id,
          user_id: item.user_id,
          proposer_id: user.id,
          name: item.name,
          market_value: item.market_value,
          margin_up: item.margin_up,
          margin_down: item.margin_down,
        };
        try {
          sessionStorage.setItem(PENDING_LIKE_KEY, JSON.stringify(draft));
        } catch { /* storage may be blocked */ }
        setPendingLikeItem(draft);
      } else {
        recordSwipeInBackground("dislike", item.id);
      }

      advanceCard(item.id);
      if (direction === "like") requestAnimationFrame(() => setShowSelectItem(true));
      swipingRef.current = false;
      swipingItemIdRef.current = null;
    },
    [user, currentItem, advanceCard, triggerStreak, recordSwipeInBackground]
  );

  const handleToggleFavorite = useCallback(async (item: SavedItem) => {
    const itemId = item.id;
    if (!user) {
      setGuestPromptItemId(itemId);
      return;
    }
    const requestKey = `${user.id}:${itemId}`;
    if (favoritesLoading || favoriteRequests.current.has(requestKey)) return;
    const queryKey = ["favorite-item-ids", user.id];
    const favoriteQuery = queryClient.getQueryCache().find({ queryKey, exact: true });
    if (!favoriteQuery) return;
    const savedIds = queryClient.getQueryData<string[]>(queryKey);
    if (savedIds === undefined) {
      void refetchFavorites();
      return;
    }
    const wasSaved = savedIds.includes(itemId);
    favoriteRequests.current.add(requestKey);
    setSavingFavoriteKeys((keys) => [...keys, requestKey]);

    try {
      await queryClient.cancelQueries({ queryKey, exact: true });
      // A cleared/replaced query belongs to another account session.
      if (queryClient.getQueryCache().find({ queryKey, exact: true }) !== favoriteQuery) return;
      queryClient.setQueryData<string[]>(queryKey, (current = []) => (
        wasSaved ? current.filter((id) => id !== itemId) : [...current, itemId]
      ));
      if (wasSaved) await removeFavorite(user.id, itemId);
      else await addFavorite(user.id, itemId);
      if (queryClient.getQueryCache().find({ queryKey, exact: true }) === favoriteQuery) {
        await refreshSavedItems(user.id, wasSaved ? { removeId: itemId } : { item });
      }
    } catch {
      if (queryClient.getQueryCache().find({ queryKey, exact: true }) !== favoriteQuery) return;
      queryClient.setQueryData<string[]>(queryKey, (current = []) => (
        wasSaved ? [...new Set([...current, itemId])] : current.filter((id) => id !== itemId)
      ));
      toast({ title: "Não foi possível atualizar os itens salvos", variant: "destructive" });
    } finally {
      favoriteRequests.current.delete(requestKey);
      setSavingFavoriteKeys((keys) => keys.filter((key) => key !== requestKey));
      if (queryClient.getQueryCache().find({ queryKey, exact: true }) === favoriteQuery
          && ![...favoriteRequests.current].some(key => key.startsWith(`${user.id}:`))) {
        void queryClient.invalidateQueries({ queryKey, exact: true });
      }
    }
  }, [favoritesLoading, queryClient, refetchFavorites, refreshSavedItems, toast, user]);

  const handleProposalConfirm = useCallback(
    async (myItemIds: string[], cashAmountCents = 0, quantities?: ItemQuantities) => {
      if (!user || !pendingLikeItem || proposalSubmitting.current) return;
      proposalSubmitting.current = true;
      setProposalLoading(true);
      try {
        await createProposal(user.id, myItemIds, pendingLikeItem.id, pendingLikeItem.user_id, cashAmountCents, quantities);
        void queryClient.invalidateQueries({ queryKey: ["matches", user.id] });
        void queryClient.invalidateQueries({ queryKey: ["profile-stats", user.id] });
        toast({ title: "🤝 Proposta enviada!", description: myItemIds.length === 0 ? "Oferta em dinheiro enviada com sucesso." : "Proposta de troca enviada com sucesso." });
        haptic("success");
        setShowSelectItem(false);
        setPendingLikeItem(null);
        try { sessionStorage.removeItem(PENDING_LIKE_KEY); } catch { /* */ }
      } catch (err: any) {
        if (err?.message === "Item alvo indisponível") {
          setShowSelectItem(false);
          setPendingLikeItem(null);
          try { sessionStorage.removeItem(PENDING_LIKE_KEY); } catch { /* storage may be blocked */ }
          void queryClient.invalidateQueries({ queryKey: ["explore-items", user.id] });
          void queryClient.invalidateQueries({ queryKey: ["explore-focused-item", pendingLikeItem.id, user.id] });
          toast({ title: "Anúncio indisponível", description: "Este item não está mais disponível para propostas.", variant: "destructive" });
          haptic("error");
        } else if (err.message?.includes("duplicate")) {
          toast({ title: "Proposta já existe", description: "Você já enviou uma proposta para este item." });
        } else {
          toast({ title: "Erro ao enviar proposta", description: getErrorMessage(err, "Não foi possível enviar a proposta."), variant: "destructive" });
          haptic("error");
        }
      } finally {
        proposalSubmitting.current = false;
        setProposalLoading(false);
      }
    },
    [user, pendingLikeItem, toast, queryClient]
  );

  const handleDragDirectionChange = useCallback(
    (rawX: number) => {
      dragDirectionValue.set(rawX);
    },
    [dragDirectionValue]
  );

  // The active card gets high priority; prepare the next card's lightweight gallery in the background.
  const nextCardImages = visibleItems[1]?.item_images?.slice(0, 10).map((image) => image.image_url).filter(Boolean).join("\n") ?? "";
  const followingCardImage = visibleItems[2]?.item_images?.[0]?.image_url ?? "";
  useEffect(() => {
    let cancelled = false;
    const timer = window.setTimeout(async () => {
      const [firstImage, ...galleryImages] = nextCardImages.split("\n").filter(Boolean);
      const sources = [
        firstImage && cdnThumb(firstImage),
        ...galleryImages.map(cdnThumb),
        firstImage && cdnFull(firstImage),
        firstImage && cdnBlur(firstImage),
        followingCardImage && cdnFull(followingCardImage),
        followingCardImage && cdnBlur(followingCardImage),
      ];
      for (let index = 0; index < sources.length; index += 3) {
        if (cancelled) return;
        await Promise.all(sources.slice(index, index + 3).map((source) =>
          preloadImage(source, "anonymous", "low").catch(() => undefined)));
      }
    }, 0);
    return () => { cancelled = true; window.clearTimeout(timer); };
  }, [nextCardImages, followingCardImage]);

  const feedEnded = visibleItems.length === 0 && !isLoading;

  return (
    <ScreenLayout edgeToEdgeTop onRefresh={handleRefresh}>
      {user && !Array.isArray(feedPage) && feedPage?.expanded && items.length > 0 && <p className="sr-only" role="status">
        {feedPage.location_known ? "Ampliamos a região para encontrar mais produtos." : "Defina sua cidade no perfil para priorizar produtos próximos."}
      </p>}
      {/* Main Card Area */}
      <main className="relative flex-1 flex flex-col items-center justify-start w-full pt-0 z-10 min-h-0" style={{ perspective: "1200px" }}>
        {user && !filtersOpen && !showSelectItem && !showGuestPrompt && !feedFailed && (
          <WishMatches key={user.id} userId={user.id} onSelect={(id) => {
            setDismissedItemIds(previous => new Set([...previous].filter(value => value !== id)));
            setUnavailableCardIds(previous => new Set([...previous].filter(value => value !== id)));
            navigate("/explorar?item=" + encodeURIComponent(id));
          }} />
        )}
        {focusedItemId && focusedItemLoading ? (
          <div className="flex-1 flex items-center justify-center w-full"><SkeletonSwipeCard /></div>
        ) : focusedItemId && !focusedItem && (focusedItemFailed || focusedItem === null) ? (
          <div role="alert" className="flex-1 flex flex-col items-center justify-center text-center px-6 gap-4">
            <h2 className="text-xl font-bold text-foreground">
              {focusedItemFailed ? "Não foi possível abrir este anúncio." : "Este anúncio não está mais disponível."}
            </h2>
            {focusedItemFailed && <button type="button" onClick={() => void retryFocusedItem()} className="app-button-primary">Tentar novamente</button>}
            {fromSavedItems && (
              <button type="button" onClick={() => navigate(-1)} className="app-button-secondary">Voltar aos itens salvos</button>
            )}
            <button type="button" onClick={continueExploring} className="app-button-secondary">Continuar explorando</button>
          </div>
        ) : visibleItems.length === 0 && (isLoading || restartingFeed || (hasMoreFeed && !feedFailed) || fetchingFeed) ? (
          <div className="flex-1 flex items-center justify-center w-full">
            <SkeletonSwipeCard />
          </div>
        ) : feedFailed && visibleItems.length === 0 ? (
          <div role="alert" className="flex-1 flex flex-col items-center justify-center text-center px-6 gap-4">
            <h2 className="text-xl font-bold text-foreground">Não foi possível carregar os produtos.</h2>
            <button type="button" onClick={() => void refetchFeed()} className="app-button-primary">
              Tentar novamente
            </button>
            <button type="button" onClick={openExploreFilters} className="app-button-secondary">
              Ajustar filtros
            </button>
          </div>
        ) : feedEnded || visibleItems.length === 0 ? (
          /* ===== EMPTY STATE ===== */
          <div className="min-h-0 w-full flex-1 overflow-y-auto overscroll-contain">
            <div className="flex min-h-full flex-col items-center justify-center px-6 pt-[var(--safe-area-top)] pb-[calc(6rem+var(--safe-area-bottom))] text-center">
              <motion.div
                className="mb-5"
                initial={{ scale: 0 }}
                animate={{ scale: 1 }}
                transition={{ type: "spring", stiffness: 300, damping: 20 }}
              >
                {filteredItems.length === 0 ? (
                  <img src={emptyChestImg} alt="Baú vazio" className="h-56 max-h-[25dvh] w-56 max-w-full object-contain" />
                ) : (
                  <span className="text-7xl">✅</span>
                )}
              </motion.div>
              <h2 className="text-xl font-bold text-foreground mb-2">
                {filteredItems.length === 0
                  ? "Ainda não há itens por aqui"
                  : "Você já viu tudo!"}
              </h2>
              <p className="text-muted-foreground text-sm mb-6 max-w-xs">
                {filteredItems.length === 0
                  ? hasActiveFilters
                    ? "Não encontramos itens com esses filtros. Ajuste interesses ou faixa de valor."
                    : isGuest
                    ? "Crie sua conta e seja o primeiro a cadastrar um item!"
                    : "Seja o primeiro a cadastrar um item ou convide amigos!"
                  : "Cadastre mais itens para ampliar suas possibilidades de troca."}
              </p>

              <div className="flex flex-col gap-3 w-full max-w-xs">
                {hasActiveFilters ? (
                  <>
                    <button type="button" onClick={openExploreFilters} className="app-button-primary">
                      Ajustar filtros
                    </button>
                    <button
                      type="button"
                      onClick={() => setExploreFilters({ categories: [], valueRange: [0, null] })}
                      className="app-button-secondary"
                    >
                      Limpar filtros
                    </button>
                  </>
                ) : isGuest ? (
                  <>
                    <button
                      onClick={() => navigate("/cadastro")}
                      className="w-full py-3 rounded-full bg-primary text-primary-foreground text-sm font-bold uppercase tracking-wider neon-glow transition-all flex items-center justify-center gap-2"
                    >
                      <PlusCircle className="h-4 w-4" />
                      Criar conta grátis
                    </button>
                    <button
                      onClick={() => navigate("/login")}
                      className="w-full py-3 rounded-full bg-card border border-foreground/10 text-foreground text-sm font-bold uppercase tracking-wider hover:bg-card/80 transition-all flex items-center justify-center gap-2"
                    >
                      Já tenho conta
                    </button>
                  </>
                ) : (
                  <>
                    <button
                      onClick={() => navigate("/novo-item")}
                      className="w-full py-3 rounded-full bg-primary text-primary-foreground text-sm font-bold uppercase tracking-wider neon-glow transition-all flex items-center justify-center gap-2"
                    >
                      <PlusCircle className="h-4 w-4" />
                      Cadastrar meu item
                    </button>


                    <button
                      onClick={() => {
                        void shareContent({
                          title: "Hypou — Troque seus itens",
                          text: "Conheça o Hypou, o app de trocas inteligentes!",
                          url: "https://app.hypou.app",
                        }).catch((error) => {
                          if (error?.name !== "AbortError") console.error("Falha ao compartilhar Hypou", error);
                        });
                      }}
                      className="w-full py-3 rounded-full bg-card border border-foreground/10 text-foreground text-sm font-bold uppercase tracking-wider hover:bg-card/80 transition-all flex items-center justify-center gap-2"
                    >
                      <Share2 className="h-4 w-4" />
                      Convidar amigos
                    </button>
                  </>
                )}
              </div>
            </div>
          </div>
        ) : currentItem ? (
          <>
            <div className="relative w-full h-full shrink-0">
              {!filtersOpen && !showSelectItem && !showGuestPrompt && (
                <div
                  className="absolute right-4 z-[70] flex flex-col items-center gap-2"
                  style={{ top: "calc(var(--safe-area-top) + 0.75rem)" }}
                >
                  <button
                    type="button"
                    onClick={() => void handleToggleFavorite(currentItem)}
                    disabled={favoritesLoading || savingFavoriteKeys.includes(`${user?.id}:${currentItem.id}`)}
                    aria-busy={favoritesLoading || savingFavoriteKeys.includes(`${user?.id}:${currentItem.id}`)}
                    aria-label={favoritesUnavailable
                      ? "Tentar carregar itens salvos novamente"
                      : favoriteItemIdSet.has(currentItem.id) ? "Remover dos itens salvos" : "Salvar item"}
                    className="swipe-toolbar-button relative h-9 w-9 rounded-full flex items-center justify-center active:scale-95 transition-transform disabled:opacity-60 disabled:cursor-wait"
                  >
                    {favoritesUnavailable
                      ? <ArrowClockwise className="h-4 w-4 text-on-media" />
                      : <Bookmark weight={favoriteItemIdSet.has(currentItem.id) ? "fill" : "regular"} className={`h-4 w-4 ${favoriteItemIdSet.has(currentItem.id) ? "text-primary" : "text-on-media"}`} />}
                  </button>
                  <button
                    type="button"
                    onClick={() => {
                      void shareContent({
                        title: `${currentItem.name} — Hypou`,
                        text: `Olha esse item no Hypou: ${currentItem.name} por ${formatValue(currentItem.market_value)}! Quer trocar?`,
                        url: buildPublicItemUrl(currentItem.id),
                      }).catch((error) => {
                        if (error?.name !== "AbortError") console.error("Falha ao compartilhar item", error);
                      });
                    }}
                    aria-label="Compartilhar item"
                    className="swipe-toolbar-button relative h-9 w-9 rounded-full flex items-center justify-center active:scale-95 transition-transform"
                  >
                    <Share2 className="h-4 w-4 text-on-media" />
                  </button>
                  <button
                    type="button"
                    onClick={openExploreFilters}
                    className="swipe-toolbar-button relative h-9 w-9 rounded-full flex items-center justify-center active:scale-95 transition-transform"
                    aria-label="Configurar interesses"
                  >
                    <SlidersHorizontal className="h-4 w-4 text-on-media" />
                    {hasActiveFilters && (
                      <span className="absolute right-1 top-1 h-2 w-2 rounded-full bg-primary ring-1 ring-scrim/70" />
                    )}
                  </button>
                </div>
              )}

              {feedFailed && !fetchingFeed && excludedFeedIds.length > 0 && !filtersOpen && !showSelectItem && !showGuestPrompt && (
                <div role="status" className="absolute left-4 right-16 z-[70] flex justify-center pointer-events-none"
                  style={{ top: "calc(var(--safe-area-top) + 3.5rem)" }}>
                  <button type="button" onClick={() => void refetchFeed()}
                    className="pointer-events-auto min-h-11 rounded-full border border-border bg-card px-4 py-2 text-xs font-semibold text-primary shadow-lg">
                    Tentar carregar mais itens
                  </button>
                </div>
              )}

              {/* Streak indicator */}
              <AnimatePresence>
                {showStreak && likeStreak >= 3 && (
                  <motion.div
                    initial={{ opacity: 0, scale: 0.5, y: 20 }}
                    animate={{ opacity: 1, scale: 1, y: 0 }}
                    exit={{ opacity: 0, scale: 0.8, y: -20 }}
                    transition={{ duration: 0.4, ease: "easeOut" }}
                    className="absolute -top-2 left-1/2 -translate-x-1/2 z-50 flex items-center gap-2 px-4 py-2 rounded-full bg-primary/20 border border-primary/40 backdrop-blur-xl"
                  >
                    <span className="text-lg">🔥</span>
                    <span className="text-primary text-sm font-bold">{likeStreak} curtidas seguidas!</span>
                  </motion.div>
                )}
              </AnimatePresence>

              {/* Next card — pre-rendered behind */}
              {nextItem && nextItem.id !== currentItem.id && (
                <SwipeCard
                  key={nextItem.id}
                  item={nextItem}
                  onSwipeComplete={ignoreSwipeComplete}
                  standby
                  revealMotionX={dragDirectionValue}
                  matchedOwnItem={nextMatchedOwnItem}
                />
              )}

              {/* Active draggable card */}
              <SwipeCard
                key={currentItem.id}
                ref={cardRef}
                item={currentItem}
                onSwipeComplete={handleSwipeComplete}
                onDragDirectionChange={handleDragDirectionChange}
                disabled={swipingRef.current}
                matchedOwnItem={currentMatchedOwnItem}
              />
            </div>
          </>
        ) : null}
      </main>

      {!filtersOpen && !showSelectItem && !isGuest && user && pendingLikeItem && (
        <button
          type="button"
          onClick={() => setShowSelectItem(true)}
          className="fixed bottom-28 left-1/2 z-40 -translate-x-1/2 rounded-full border border-primary/30 bg-card px-4 py-2 text-xs font-bold text-primary shadow-lg"
        >
          Retomar oferta por {pendingLikeItem.name}
        </button>
      )}
      {!filtersOpen && !showSelectItem && <BottomNav activeTab="explorar" />}

      <Sheet open={filtersOpen} onOpenChange={setFiltersOpen}>
        <SheetContent side="bottom" className="rounded-t-3xl border-foreground/10 bg-background pb-[calc(var(--safe-area-bottom)+1.5rem)]">
          <SheetHeader>
            <SheetTitle>Configurar busca</SheetTitle>
            <SheetDescription className="sr-only">Selecione os interesses e a faixa de valor dos anúncios.</SheetDescription>
          </SheetHeader>

          <form className="mt-5 space-y-5" onSubmit={applyExploreFilters}>
            <section>
              <div className="mb-3 flex items-center justify-between">
                <h3 className="text-sm font-bold text-foreground">Interesses</h3>
                <button
                  type="button"
                  aria-pressed={allCategoriesSelected}
                  onClick={() => setDraftCategories(allCategoriesSelected ? [] : categories.map((category) => category.label))}
                  className={`rounded-full px-2.5 py-1 text-xs font-bold transition ${
                    allCategoriesSelected ? "bg-primary text-primary-foreground" : "text-muted-foreground"
                  }`}
                >
                  Todos
                </button>
              </div>
              <div className="flex flex-wrap gap-2">
                {categories.map((cat) => {
                  const selected = draftCategories.includes(cat.label);
                  return (
                    <button
                      key={cat.label}
                      type="button"
                      aria-pressed={selected}
                      onClick={() =>
                        setDraftCategories((current) => selected
                          ? current.filter((value) => value !== cat.label)
                          : [...current, cat.label])
                      }
                      className={`rounded-full border px-3 py-2 text-xs font-bold transition ${
                        selected
                          ? "border-primary bg-primary text-primary-foreground"
                          : "border-foreground/10 bg-card text-foreground/65"
                      }`}
                    >
                      {cat.emoji} {cat.label}
                    </button>
                  );
                })}
              </div>
            </section>

            <fieldset className="min-w-0">
              <legend className="text-sm font-bold text-foreground">Faixa de preço</legend>
              <div className="mt-2 grid grid-cols-2 gap-3">
                {(["min", "max"] as const).map((field) => {
                  const invalid = priceError?.field === field;
                  return (
                    <div key={field} className="min-w-0">
                      <label htmlFor={`explore-price-${field}`} className="mb-1.5 block text-xs font-semibold text-muted-foreground">
                        {field === "min" ? "Mínimo" : "Máximo"}
                      </label>
                      <div className="relative">
                        <span aria-hidden="true" className="pointer-events-none absolute inset-y-0 left-3 flex items-center text-sm text-muted-foreground">R$</span>
                        <Input
                          id={`explore-price-${field}`}
                          name={field}
                          type="text"
                          inputMode="decimal"
                          autoComplete="off"
                          value={draftPrices[field]}
                          placeholder={field === "min" ? "0,00" : "Sem limite"}
                          onChange={(event) => updateDraftPrice(field, event.target.value)}
                          aria-invalid={invalid}
                          aria-describedby={invalid ? "explore-price-error" : undefined}
                          className="h-12 rounded-xl border-foreground/10 bg-card pl-9 text-base tabular-nums aria-invalid:border-destructive"
                        />
                      </div>
                    </div>
                  );
                })}
              </div>
              {priceError && <p id="explore-price-error" role="alert" className="mt-2 text-xs text-destructive">{priceError.message}</p>}
            </fieldset>

            <div className="grid grid-cols-2 gap-3">
              <button
                type="button"
                onClick={() => {
                  setDraftCategories([]);
                  setDraftPrices({ min: "", max: "" });
                  setPriceError(null);
                }}
                className="h-12 rounded-2xl border border-foreground/10 bg-card text-sm font-bold text-foreground"
              >
                Limpar
              </button>
              <button
                type="submit"
                className="h-12 rounded-2xl bg-primary text-sm font-bold text-primary-foreground"
              >
                Aplicar
              </button>
            </div>
          </form>
        </SheetContent>
      </Sheet>

      {!isGuest && user && onboardingProfile?.onboarding_completed && <OnboardingTour userId={user.id} />}

      {/* Guest prompt dialog */}
      <GuestPromptDialog
        open={showGuestPrompt}
        itemId={guestPromptItemId ?? undefined}
        onClose={() => setGuestPromptItemId(null)}
      />

      {/* Select item dialog (authenticated only) */}
      {!isGuest && (
        <SelectItemDialog
          open={showSelectItem && !!pendingLikeItem}
          onClose={(reason) => {
            setShowSelectItem(false);
            if (reason !== "create-item") {
              setPendingLikeItem(null);
              try { sessionStorage.removeItem(PENDING_LIKE_KEY); } catch { /* storage may be blocked */ }
            }
          }}
          onConfirm={handleProposalConfirm}
          targetItemName={pendingLikeItem?.name}
          targetItemValue={pendingLikeItem?.market_value}
          targetMarginUp={(pendingLikeItem as any)?.margin_up}
          targetMarginDown={(pendingLikeItem as any)?.margin_down}
          loading={proposalLoading}
        />
      )}
    </ScreenLayout>
  );
};

export default Explorar;
