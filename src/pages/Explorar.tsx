import type { ItemQuantities } from "@/lib/inventory";
import { MagnifyingGlass, Play, BookmarkSimple as Bookmark, PlusCircle, ShareNetwork as Share2, SlidersHorizontal } from "@phosphor-icons/react";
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
import { addFavorite, getFavoriteItemIds, removeFavorite } from "@/services/favoriteService";
import { useState, useCallback, useRef, useEffect, useLayoutEffect, useMemo } from "react";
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
import SwipeToggle from "@/components/SwipeToggle";
import { supabase } from "@/integrations/supabase/client";
import { haptic } from "@/lib/haptics";
import { useRealtimeInvalidate } from "@/hooks/useRealtimeInvalidate";
import { Sheet, SheetContent, SheetHeader, SheetTitle } from "@/components/ui/sheet";
import { Slider } from "@/components/ui/slider";
import { categories } from "@/constants/categories";
import { formatValue, getErrorMessage } from "@/lib/utils";
import { buildPublicItemUrl, shareContent } from "@/lib/share";
import { getOnboardingRouteState } from "@/lib/onboarding";
import { cdnFull, cdnBlur, cdnThumb } from "@/lib/imageUrl";
import { preloadImage } from "@/lib/mediaPreload";
import { EXPLORE_FILTERS_KEY, EXPLORE_FILTER_SLIDER_MAX_CENTS, filterExploreItems, getInitialExploreFilters, type ExploreFilters } from "@/lib/exploreFilters";

import { getAdaptiveExploreItems, EXPLORE_PAGE_SIZE } from "@/services/exploreService";

const PENDING_LIKE_KEY = "hypou:pending-like-item";
const ignoreSwipeComplete = () => undefined;

const Explorar = () => {
  const { user } = useAuth();
  const { toast } = useToast();
  const navigate = useNavigate();
  const location = useLocation();
  const queryClient = useQueryClient();
  const isGuest = !user;
  const focusedItemFromNavigation = (location.state as { focusedItem?: any } | null)?.focusedItem ?? null;
  const focusedItemId = new URLSearchParams(location.search).get("item") || focusedItemFromNavigation?.id;
  const [focusedItem, setFocusedItem] = useState<any>(null);

  const { data: focusedItemFromLink } = useQuery({
    queryKey: ["explore-focused-item", focusedItemId],
    queryFn: () => getItemById(focusedItemId!, true),
    enabled: !!focusedItemId,
    staleTime: 0,
  });

  useEffect(() => {
    setFocusedItem(focusedItemFromLink ?? null);
  }, [focusedItemFromLink, focusedItemId]);

  // Onboarding guard
  const {
    data: onboardingProfile,
    isLoading: onboardingLoading,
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
    isLoading: onboardingLoading,
    isFetching: onboardingFetching,
    isError: onboardingError,
  });

  useEffect(() => {
    if (user && onboardingState === "onboarding") {
      navigate("/onboarding", { replace: true });
    }
  }, [user, onboardingState, navigate]);

  // Restore pending proposal context if user came back from /novo-item
  // Pode ser desativado em Configurações (hypou:disable-pending-resume)
  useEffect(() => {
    if (!user) return;
    try {
      if (localStorage.getItem("hypou:disable-pending-resume") === "1") {
        sessionStorage.removeItem(PENDING_LIKE_KEY);
        return;
      }
      const raw = sessionStorage.getItem(PENDING_LIKE_KEY);
      if (!raw) return;
      const parsed = JSON.parse(raw);
      if (parsed?.id) {
        setPendingLikeItem(parsed);
        setShowSelectItem(true);
      }
    } catch { /* ignore */ }
  }, [user]);

  const [dismissedItemIds, setDismissedItemIds] = useState<Set<string>>(() => new Set());
  const swipingRef = useRef(false);
  const swipingItemIdRef = useRef<string | null>(null);
  const cardRef = useRef<SwipeCardHandle>(null);

  const [likeStreak, setLikeStreak] = useState(0);
  const [showStreak, setShowStreak] = useState(false);

  // Guest prompt
  const [showGuestPrompt, setShowGuestPrompt] = useState(false);

  // SelectItemDialog state
  const [showSelectItem, setShowSelectItem] = useState(false);
  const [pendingLikeItem, setPendingLikeItem] = useState<any>(null);
  const [proposalLoading, setProposalLoading] = useState(false);
  const favoriteRequests = useRef(new Set<string>());
  const [savingFavoriteKeys, setSavingFavoriteKeys] = useState<string[]>([]);
  const [filtersOpen, setFiltersOpen] = useState(false);
  const [exploreFilters, setExploreFilters] = useState<ExploreFilters>(getInitialExploreFilters);

  const dragDirectionValue = useMotionValue(0);

  // Live: novos itens publicados aparecem sem reload
  useRealtimeInvalidate(
    [
      { table: "items", event: "DELETE", invalidateKeys: [["explore-items"], ["recommended-items"], ["explore-focused-item"]] },
      { table: "items", event: "INSERT", invalidateKeys: [["explore-items"], ["recommended-items"]] },
      { table: "items", event: "UPDATE", invalidateKeys: [["explore-items"], ["recommended-items"], ["explore-focused-item"]] },
      ...(user
        ? [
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
  const [feedBuffer, setFeedBuffer] = useState<{ identity: string; items: any[] }>({ identity: feedIdentity, items: [] });
  useEffect(() => {
    setExcludedFeedIds([]);
    setRevisit(false);
    setFeedBuffer({ identity: feedIdentity, items: [] });
    setDismissedItemIds(new Set());
  }, [feedIdentity]);

  const { data: feedPage, isLoading: loadingFeed, isFetching: fetchingFeed, isError: feedFailed, refetch: refetchFeed } = useQuery({
    queryKey: ["explore-items", user?.id, exploreFilters, excludedFeedIds, revisit],
    queryFn: async () => {
      if (user) return getAdaptiveExploreItems(user.id, exploreFilters, excludedFeedIds, revisit);
      const rows = await getPublicExploreItems(Math.floor(excludedFeedIds.length / EXPLORE_PAGE_SIZE), EXPLORE_PAGE_SIZE, exploreFilters);
      return { items: rows, expanded: false, location_known: false, has_more: rows.length === EXPLORE_PAGE_SIZE };
    },
    staleTime: 60 * 1000,
    refetchOnMount: "always",
    refetchOnReconnect: true,
  });
  const pageItems = Array.isArray(feedPage) ? feedPage : feedPage?.items;
  const items = useMemo(() => {
    const previous = feedBuffer.identity === feedIdentity && excludedFeedIds.length > 0 ? feedBuffer.items : [];
    const combined = new Map(previous.map(item => [item.id, item]));
    for (const item of pageItems || []) combined.set(item.id, item);
    return [...combined.values()];
  }, [feedBuffer, feedIdentity, pageItems, excludedFeedIds.length]);
  useEffect(() => {
    if (!pageItems) return;
    setFeedBuffer(previous => {
      const combined = new Map((previous.identity === feedIdentity && excludedFeedIds.length > 0 ? previous.items : []).map(item => [item.id, item]));
      for (const item of pageItems) combined.set(item.id, item);
      const updated = [...combined.values()];
      if (previous.identity === feedIdentity && updated.length === previous.items.length && updated.every((item, index) => item === previous.items[index])) return previous;
      return { identity: feedIdentity, items: updated };
    });
  }, [pageItems, feedIdentity, excludedFeedIds.length]);
  const hasMoreFeed = !Array.isArray(feedPage) && !!feedPage?.has_more && items.length < 2000;
  const isLoading = loadingFeed && items.length === 0;

  const { data: favoriteItemIds = [], isLoading: favoritesLoading } = useQuery({
    queryKey: ["favorite-item-ids", user?.id],
    queryFn: () => getFavoriteItemIds(user!.id),
    enabled: !!user,
  });
  const favoriteItemIdSet = useMemo(() => new Set(favoriteItemIds), [favoriteItemIds]);

  useEffect(() => {
    localStorage.setItem(EXPLORE_FILTERS_KEY, JSON.stringify(exploreFilters));
  }, [exploreFilters]);

  const filteredItems = useMemo(() => {
    const feedItems = filterExploreItems(items, exploreFilters);
    return focusedItem
      ? [focusedItem, ...feedItems.filter((item: any) => item.id !== focusedItem.id)]
      : feedItems;
  }, [focusedItem, items, exploreFilters]);

  const undismissedItems = useMemo(
    () => filteredItems.filter((item: any) => !dismissedItemIds.has(item.id)),
    [dismissedItemIds, filteredItems],
  );
  const visibleItems = useMemo(
    () => filteredItems.filter((item: any) => !dismissedItemIds.has(item.id)),
    [dismissedItemIds, filteredItems],
  );
  const currentItem = visibleItems[0] ?? null;
  const nextItem = visibleItems[1] ?? null;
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
  const sliderMax = Math.max(EXPLORE_FILTER_SLIDER_MAX_CENTS, exploreFilters.valueRange[0] + 5_000, exploreFilters.valueRange[1] ?? 0);
  const allCategoriesSelected = categories.every((category) => exploreFilters.categories.includes(category.label));

  const handleRefresh = useCallback(async () => {
    setExcludedFeedIds([]);
    setFeedBuffer({ identity: feedIdentity, items: [] });
    setDismissedItemIds((current) => current.size === filteredItems.length ? new Set() : current);
    await queryClient.invalidateQueries({ queryKey: ["explore-items", user?.id] });
  }, [feedIdentity, filteredItems.length, queryClient, user?.id]);

  useEffect(() => {
    if (undismissedItems.length >= 5 || !hasMoreFeed || fetchingFeed || feedFailed) return;
    const ids = items.map(item => item.id);
    if (ids.length && ids.length !== excludedFeedIds.length) setExcludedFeedIds(ids);
  }, [undismissedItems.length, hasMoreFeed, fetchingFeed, feedFailed, items, excludedFeedIds.length]);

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
    if (focusedItem?.id === itemId) setFocusedItem(null);
    setDismissedItemIds((current) => {
      if (current.has(itemId)) return current;
      const next = new Set(current);
      next.add(itemId);
      return next;
    });
  }, [focusedItem]);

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
      if (isGuest && direction === "like") {
        setShowGuestPrompt(true);
        swipingRef.current = false;
        swipingItemIdRef.current = null;
        return;
      }

      if (isGuest) {
        advanceCard(item.id);
        swipingRef.current = false;
        swipingItemIdRef.current = null;
        return;
      }

      triggerStreak(direction);

      if (direction === "like") {
        recordSwipeInBackground("like", item.id);
        // Persist so the user can finish the proposal even after navigating to /novo-item
        try {
          sessionStorage.setItem(PENDING_LIKE_KEY, JSON.stringify({
            id: item.id,
            user_id: item.user_id,
            name: item.name,
            market_value: item.market_value,
            margin_up: item.margin_up,
            margin_down: item.margin_down,
          }));
        } catch { /* storage may be blocked */ }
        setPendingLikeItem(item);
      } else {
        recordSwipeInBackground("dislike", item.id);
      }

      advanceCard(item.id);
      if (direction === "like") requestAnimationFrame(() => setShowSelectItem(true));
      swipingRef.current = false;
      swipingItemIdRef.current = null;
    },
    [user, isGuest, currentItem, advanceCard, triggerStreak, recordSwipeInBackground, toast]
  );

  const handleToggleFavorite = useCallback(async (itemId: string) => {
    if (!user) {
      setShowGuestPrompt(true);
      return;
    }
    const requestKey = `${user.id}:${itemId}`;
    if (favoritesLoading || favoriteRequests.current.has(requestKey)) return;
    const queryKey = ["favorite-item-ids", user.id];
    const favoriteQuery = queryClient.getQueryCache().find({ queryKey, exact: true });
    if (!favoriteQuery) return;
    const wasSaved = (queryClient.getQueryData<string[]>(queryKey) ?? [...favoriteItemIdSet]).includes(itemId);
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
      queryClient.invalidateQueries({ queryKey: ["my-favorites", user.id] });
    } catch {
      if (queryClient.getQueryCache().find({ queryKey, exact: true }) !== favoriteQuery) return;
      queryClient.setQueryData<string[]>(queryKey, (current = []) => (
        wasSaved ? [...new Set([...current, itemId])] : current.filter((id) => id !== itemId)
      ));
      void queryClient.invalidateQueries({ queryKey, exact: true });
      toast({ title: "Não foi possível atualizar os itens salvos", variant: "destructive" });
    } finally {
      favoriteRequests.current.delete(requestKey);
      setSavingFavoriteKeys((keys) => keys.filter((key) => key !== requestKey));
    }
  }, [favoriteItemIdSet, favoritesLoading, queryClient, toast, user]);

  const handleProposalConfirm = useCallback(
    async (myItemIds: string[], cashAmountCents = 0, quantities?: ItemQuantities) => {
      if (!user || !pendingLikeItem) return;
      setProposalLoading(true);
      try {
        await createProposal(user.id, myItemIds, pendingLikeItem.id, pendingLikeItem.user_id, cashAmountCents, quantities);
        await Promise.all([
          queryClient.invalidateQueries({ queryKey: ["matches", user.id] }),
          queryClient.invalidateQueries({ queryKey: ["profile-stats", user.id] }),
        ]);
        toast({ title: "🤝 Proposta enviada!", description: myItemIds.length === 0 ? "Oferta em dinheiro enviada com sucesso." : "Proposta de troca enviada com sucesso." });
        haptic("success");
        setShowSelectItem(false);
        setPendingLikeItem(null);
        try { sessionStorage.removeItem(PENDING_LIKE_KEY); } catch { /* */ }
      } catch (err: any) {
        if (err.message?.includes("duplicate")) {
          toast({ title: "Proposta já existe", description: "Você já enviou uma proposta para este item." });
        } else {
          toast({ title: "Erro ao enviar proposta", description: getErrorMessage(err, "Não foi possível enviar a proposta."), variant: "destructive" });
          haptic("error");
        }
      } finally {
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
        {isLoading || restartingFeed || (hasMoreFeed && !feedFailed && visibleItems.length === 0) || (fetchingFeed && visibleItems.length === 0) ? (
          <div className="flex-1 flex items-center justify-center w-full">
            <SkeletonSwipeCard />
          </div>
        ) : feedEnded || visibleItems.length === 0 ? (
          /* ===== EMPTY STATE ===== */
          <div className="flex-1 flex flex-col items-center justify-center text-center px-6">
            <motion.div
              className="mb-5"
              initial={{ scale: 0 }}
              animate={{ scale: 1 }}
              transition={{ type: "spring", stiffness: 300, damping: 20 }}
            >
              {filteredItems.length === 0 ? (
                <img src={emptyChestImg} alt="Baú vazio" className="w-56 h-56 object-contain" />
              ) : (
                <span className="text-7xl">✅</span>
              )}
            </motion.div>
            {feedFailed && <div role="alert" className="mb-4 text-sm text-muted-foreground">
              Não foi possível carregar os produtos. <button type="button" onClick={() => void refetchFeed()} className="text-primary">Tentar novamente</button>
            </div>}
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
                <button
                  onClick={() => setExploreFilters({ categories: [], valueRange: [0, null] })}
                  className="w-full py-3 rounded-full bg-primary text-primary-foreground text-sm font-bold uppercase tracking-wider neon-glow transition-all flex items-center justify-center gap-2"
                >
                  Limpar filtros
                </button>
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
                    onClick={() => void handleToggleFavorite(currentItem.id)}
                    disabled={favoritesLoading || savingFavoriteKeys.includes(`${user?.id}:${currentItem.id}`)}
                    aria-busy={favoritesLoading || savingFavoriteKeys.includes(`${user?.id}:${currentItem.id}`)}
                    aria-label={favoriteItemIdSet.has(currentItem.id) ? "Remover dos itens salvos" : "Salvar item"}
                    className="swipe-toolbar-button relative h-9 w-9 rounded-full bg-scrim/45 backdrop-blur-sm border border-on-media/20 flex items-center justify-center active:scale-95 transition-transform disabled:opacity-60 disabled:cursor-wait"
                  >
                    <Bookmark weight={favoriteItemIdSet.has(currentItem.id) ? "fill" : "regular"} className={`h-4 w-4 ${favoriteItemIdSet.has(currentItem.id) ? "text-primary" : "text-on-media"}`} />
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
                    className="swipe-toolbar-button relative h-9 w-9 rounded-full bg-scrim/45 backdrop-blur-sm border border-on-media/20 flex items-center justify-center active:scale-95 transition-transform"
                  >
                    <Share2 className="h-4 w-4 text-on-media" />
                  </button>
                  <button type="button" onClick={() => navigate("/busca")} aria-label="Buscar itens" className="swipe-toolbar-button h-11 w-11 rounded-full bg-scrim/45 border border-on-media/20 flex items-center justify-center text-on-media"><MagnifyingGlass size={18} /></button>
                  <button type="button" onClick={() => navigate("/shorts")} aria-label="Ver vitrine em vídeo" className="swipe-toolbar-button h-11 w-11 rounded-full bg-scrim/45 border border-on-media/20 flex items-center justify-center text-on-media"><Play size={18} /></button>
                  <button
                    type="button"
                    onClick={() => setFiltersOpen(true)}
                    className="swipe-toolbar-button relative h-9 w-9 rounded-full bg-scrim/45 backdrop-blur-sm border border-on-media/20 flex items-center justify-center active:scale-95 transition-transform"
                    aria-label="Configurar interesses"
                  >
                    <SlidersHorizontal className="h-4 w-4 text-on-media" />
                    {hasActiveFilters && (
                      <span className="absolute right-1 top-1 h-2 w-2 rounded-full bg-primary ring-1 ring-scrim/70" />
                    )}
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
          </SheetHeader>

          <div className="mt-5 space-y-6">
            <section>
              <div className="mb-3 flex items-center justify-between">
                <h3 className="text-sm font-bold text-foreground">Interesses</h3>
                <button
                  type="button"
                  aria-pressed={allCategoriesSelected}
                  onClick={() =>
                    setExploreFilters((current) => ({
                      ...current,
                      categories: allCategoriesSelected ? [] : categories.map((category) => category.label),
                    }))
                  }
                  className={`rounded-full px-2.5 py-1 text-xs font-bold transition ${
                    allCategoriesSelected ? "bg-primary text-primary-foreground" : "text-muted-foreground"
                  }`}
                >
                  Todos
                </button>
              </div>
              <div className="flex flex-wrap gap-2">
                {categories.map((cat) => {
                  const selected = exploreFilters.categories.includes(cat.label);
                  return (
                    <button
                      key={cat.label}
                      type="button"
                      aria-pressed={selected}
                      onClick={() =>
                        setExploreFilters((current) => ({
                          ...current,
                          categories: selected
                            ? current.categories.filter((value) => value !== cat.label)
                            : [...current.categories, cat.label],
                        }))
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

            <section>
              <div className="mb-4 flex items-center justify-between">
                <h3 className="text-sm font-bold text-foreground">Média de valores</h3>
                <span className="text-xs font-semibold text-primary">
                  {formatValue(exploreFilters.valueRange[0])} - {exploreFilters.valueRange[1] === null ? "Sem limite" : formatValue(exploreFilters.valueRange[1])}
                </span>
              </div>
              <Slider
                value={[exploreFilters.valueRange[0], exploreFilters.valueRange[1] ?? sliderMax]}
                min={0}
                max={sliderMax}
                step={5_000}
                onValueChange={(value) =>
                  setExploreFilters((current) => ({
                    ...current,
                    valueRange: [value[0] ?? 0, value[1] === sliderMax ? null : value[1] ?? null],
                  }))
                }
              />
              <div className="mt-2 flex justify-between text-[11px] text-muted-foreground">
                <span>R$ 0</span>
                <span>Sem limite</span>
              </div>
            </section>

            <div className="grid grid-cols-2 gap-3">
              <button
                type="button"
                onClick={() => setExploreFilters({ categories: [], valueRange: [0, null] })}
                className="h-12 rounded-2xl border border-foreground/10 bg-card text-sm font-bold text-foreground"
              >
                Limpar
              </button>
              <button
                type="button"
                onClick={() => setFiltersOpen(false)}
                className="h-12 rounded-2xl bg-primary text-sm font-bold text-primary-foreground"
              >
                Aplicar
              </button>
            </div>
          </div>
        </SheetContent>
      </Sheet>

      {!isGuest && user && <OnboardingTour userId={user.id} />}

      {/* Guest prompt dialog */}
      <GuestPromptDialog
        open={showGuestPrompt}
        onClose={() => setShowGuestPrompt(false)}
      />

      {/* Select item dialog (authenticated only) */}
      {!isGuest && (
        <SelectItemDialog
          open={showSelectItem}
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
