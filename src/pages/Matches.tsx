import { tradeItemLabel } from "@/lib/inventory";
import { ChatTeardropText as MessageSquare, CircleNotch as Loader2, MapPin, Tag, Star, ArrowsLeftRight as ArrowRightLeft, Handshake, X as XIcon, ArrowsClockwise as Repeat2, ArrowLeft, Clock, PaperPlaneTilt as Send, CheckCircle as CheckCircle2, ClockCounterClockwise as History, Money as Banknote } from "@phosphor-icons/react";
import { useMemo, useEffect, useRef } from "react";
import { SkeletonItemCard } from "@/components/SkeletonCard";
import ScreenLayout from "@/components/ScreenLayout";
import BottomNav from "@/components/BottomNav";
import GlassCard from "@/components/GlassCard";
import { useMatch, useMatches } from "@/hooks/useMatches";
import { useAuth } from "@/hooks/useAuth";
import type { MatchWithDetails } from "@/services/matchService";
import { acceptProposal, rejectProposal, confirmTrade, cancelProposal, getMatch } from "@/services/matchService";
import { getConversationIdForMatch } from "@/services/messageService";
import { useNavigate, useSearchParams } from "react-router-dom";
import { useState, useCallback } from "react";
import { useToast } from "@/hooks/use-toast";
import { useQueryClient } from "@tanstack/react-query";
import { motion, AnimatePresence } from "framer-motion";
import { Button } from "@/components/ui/button";
import { formatValue, getErrorMessage } from "@/lib/utils";
import { cdnMedium, cdnThumb } from "@/lib/imageUrl";
import { useMatchRating } from "@/hooks/useRatings";
import RatingDialog from "@/components/RatingDialog";
import ItemPreviewDialog from "@/components/ItemPreviewDialog";
import { getTradeConfirmationState } from "@/lib/tradeConfirmation";
import { getTradeBadge, type TradeBadge } from "@/lib/tradeStatus";
import {
  AlertDialog,
  AlertDialogAction,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
} from "@/components/ui/alert-dialog";

const Matches = () => {
  const { user } = useAuth();
  const navigate = useNavigate();
  const { toast } = useToast();
  const queryClient = useQueryClient();

  const [selectedMatch, setSelectedMatchState] = useState<MatchWithDetails | null>(null);
  const [previewItemId, setPreviewItemId] = useState<string | null>(null);
  const [cancelDialogOpen, setCancelDialogOpen] = useState(false);
  const [openingChatMatchId, setOpeningChatMatchId] = useState<string | null>(null);
  const chatLookup = useRef<{ matchId: string; controller: AbortController } | null>(null);
  const selectionVersion = useRef(0);
  const [showRating, setShowRating] = useState(false);
  const ratingPromptVersion = useRef<number | null>(null);
  const openRating = useCallback(() => {
    ratingPromptVersion.current = selectionVersion.current;
    setShowRating(true);
  }, []);
  const promptRatingOnce = useCallback((version: number) => {
    if (version === selectionVersion.current && ratingPromptVersion.current !== version) openRating();
  }, [openRating]);
  const setSelectedMatch = useCallback((match: MatchWithDetails | null) => {
    selectionVersion.current += 1;
    chatLookup.current?.controller.abort();
    chatLookup.current = null;
    setOpeningChatMatchId(null);
    setSelectedMatchState(match);
    setShowRating(false);
    setPreviewItemId(null);
    setCancelDialogOpen(false);
  }, []);

  useEffect(() => {
    setOpeningChatMatchId(null);
    return () => {
      selectionVersion.current += 1;
      chatLookup.current?.controller.abort();
      chatLookup.current = null;
    };
  }, [user?.id]);
  type TradeAction = "accept" | "reject" | "cancel" | "confirm";
  const tradeActions = useRef(new Map<string, TradeAction>());
  const [pendingTradeActions, setPendingTradeActions] = useState<Map<string, TradeAction>>(() => new Map());
  const pendingTradeAction = selectedMatch ? pendingTradeActions.get(selectedMatch.id) : undefined;
  const confirming = pendingTradeAction === "accept";
  const rejecting = pendingTradeAction === "reject";
  const cancelling = pendingTradeAction === "cancel";
  const confirmingTrade = pendingTradeAction === "confirm";
  const setPendingTradeAction = useCallback((id: string, action?: TradeAction) => {
    if (action) tradeActions.current.set(id, action);
    else tradeActions.current.delete(id);
    setPendingTradeActions(new Map(tradeActions.current));
  }, []);
  const [activeTab, setActiveTab] = useState<"all" | "received" | "sent" | "cancelled" | "completed">("received");
  const {
    data: matches = [], isLoading, isError, refetch, counts,
    hasNextPage, fetchNextPage, isFetching, isFetchingNextPage, isFetchNextPageError,
  } = useMatches(activeTab);
  const filterTabsRef = useRef<HTMLDivElement>(null);
  const [searchParams, setSearchParams] = useSearchParams();
  const proposalParam = searchParams.get("proposta");
  const focusedProposalId = proposalParam && /^[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}$/i.test(proposalParam) ? proposalParam.toLowerCase() : null;
  const invalidProposalLink = proposalParam !== null && !focusedProposalId;
  const focusedProposal = useMatch(focusedProposalId);

  const clearFocusedProposal = useCallback(() => {
    setSearchParams((params) => {
      const next = new URLSearchParams(params);
      next.delete("proposta");
      return next;
    }, { replace: true });
  }, [setSearchParams]);

  const openProposalFromList = (match: MatchWithDetails) => {
    if (proposalParam !== null) clearFocusedProposal();
    setSelectedMatch(match);
  };

  const openMatchId = selectedMatch?.id ?? null;
  useEffect(() => {
    if (!focusedProposalId) return;
    if (focusedProposalId === openMatchId) {
      clearFocusedProposal();
      return;
    }
    if (!focusedProposal.isSuccess) {
      if (openMatchId) setSelectedMatch(null);
      return;
    }
    if (focusedProposal.data) {
      setSelectedMatch(focusedProposal.data);
    } else {
      if (openMatchId) setSelectedMatch(null);
      toast({ title: "Não foi possível abrir a proposta", description: "Confira suas propostas na aba Trocas.", variant: "destructive" });
    }
    clearFocusedProposal();
  }, [focusedProposalId, focusedProposal.isSuccess, focusedProposal.data, openMatchId, clearFocusedProposal, setSelectedMatch, toast]);

  const { data: latestMatch } = useMatch(openMatchId, true);

  useEffect(() => {
    if (!latestMatch || latestMatch.id !== openMatchId) return;
    const actionable = latestMatch.status === "proposal" || latestMatch.status === "accepted";
    if (!actionable) setCancelDialogOpen(false);
    setSelectedMatchState((current) => {
      if (!current || current.id !== latestMatch.id) return current;
      if (actionable && current.status !== "proposal" && current.status !== "accepted") return current;
      if (current.status === "accepted" && latestMatch.status === "proposal") return current;
      return {
        ...latestMatch,
        confirmed_by_a: current.confirmed_by_a || latestMatch.confirmed_by_a,
        confirmed_by_b: current.confirmed_by_b || latestMatch.confirmed_by_b,
      };
    });
  }, [latestMatch, openMatchId]);

  const openItemDetails = (itemId?: string) => {
    if (itemId) setPreviewItemId(itemId);
  };

  // Rating check for completed matches
  const selectedMatchId = selectedMatch?.id;
  const otherUserId = selectedMatch
    ? selectedMatch.other_user.user_id
    : undefined;
  const { data: existingRating } = useMatchRating(
    selectedMatch?.status === "completed" ? selectedMatchId : undefined,
    user?.id
  );

  // Auto-open rating dialog for completed matches without rating
  useEffect(() => {
    if (selectedMatch?.status === "completed" && existingRating === null && user) {
      const version = selectionVersion.current;
      const timer = setTimeout(() => promptRatingOnce(version), 500);
      return () => clearTimeout(timer);
    }
  }, [selectedMatchId, selectedMatch?.status, existingRating, user, promptRatingOnce]);

  useEffect(() => {
    filterTabsRef.current?.querySelector<HTMLElement>('[aria-pressed="true"]')
      ?.scrollIntoView({ behavior: "smooth", block: "nearest", inline: "center" });
  }, [activeTab]);


  const refreshTradeAfterFailure = useCallback((matchId: string) => {
    void queryClient.invalidateQueries({ queryKey: ["match", matchId] });
    void queryClient.invalidateQueries({ queryKey: ["matches"] });
  }, [queryClient]);

  const handleRejectMatch = useCallback(async () => {
    if (!selectedMatch || tradeActions.current.has(selectedMatch.id)) return;
    const version = selectionVersion.current;
    setPendingTradeAction(selectedMatch.id, "reject");
    try {
      await rejectProposal(selectedMatch.id);
      void queryClient.invalidateQueries({ queryKey: ["matches"] });
      if (version === selectionVersion.current) setSelectedMatch(null);
      toast({ title: "Proposta recusada" });
    } catch (error: unknown) {
      refreshTradeAfterFailure(selectedMatch.id);
      toast({ title: "Erro ao recusar proposta", description: getErrorMessage(error), variant: "destructive" });
    } finally {
      setPendingTradeAction(selectedMatch.id);
    }
  }, [selectedMatch, queryClient, toast, setSelectedMatch, setPendingTradeAction, refreshTradeAfterFailure]);

  const handleCancelProposal = useCallback(async () => {
    if (!selectedMatch || tradeActions.current.has(selectedMatch.id) || !user) return;
    const version = selectionVersion.current;
    setPendingTradeAction(selectedMatch.id, "cancel");
    try {
      await cancelProposal(selectedMatch.id, user.id);
      void queryClient.invalidateQueries({ queryKey: ["matches"] });
      if (version === selectionVersion.current) setSelectedMatch(null);
      toast({ title: selectedMatch.status === "accepted" ? "Negociação cancelada" : "Proposta cancelada" });
    } catch (error: unknown) {
      refreshTradeAfterFailure(selectedMatch.id);
      toast({ title: "Erro ao cancelar negociação", description: getErrorMessage(error), variant: "destructive" });
    } finally {
      setPendingTradeAction(selectedMatch.id);
    }
  }, [selectedMatch, queryClient, toast, user, setSelectedMatch, setPendingTradeAction, refreshTradeAfterFailure]);
  const handleConfirmTrade = useCallback(async () => {
    if (!selectedMatch || tradeActions.current.has(selectedMatch.id) || !user) return;
    const version = selectionVersion.current;
    setPendingTradeAction(selectedMatch.id, "confirm");
    try {
      await confirmTrade(selectedMatch.id, user.id);
      void queryClient.invalidateQueries({ queryKey: ["matches"] });
      if (version !== selectionVersion.current) return;
      const latestStatus = queryClient.getQueryData<MatchWithDetails | null>(["match", selectedMatch.id, user.id])?.status;
      if (latestStatus === "cancelled" || latestStatus === "rejected") return;
      setSelectedMatchState((current) => {
        if (!current || current.id !== selectedMatch.id || current.status !== "accepted") return current;
        return {
          ...current,
          ...(current.my_item_side === "a" ? { confirmed_by_a: true } : { confirmed_by_b: true }),
        };
      });
      toast({ title: "Conclusão confirmada! ✅" });

      void getMatch(selectedMatch.id, user.id).catch(() => null).then((updatedMatch) => {
        if (!updatedMatch || updatedMatch.status === "accepted" || updatedMatch.status === "proposal"
          || version !== selectionVersion.current) return;
        setSelectedMatch(updatedMatch);
        if (updatedMatch.status !== "completed") return;
        toast({ title: selectedMatch.item_a ? "Troca concluída! 🎉" : "Negociação concluída! 🎉", description: "Avalie sua experiência." });
        const completedVersion = selectionVersion.current;
        setTimeout(() => promptRatingOnce(completedVersion), 600);
      });
    } catch (error: unknown) {
      refreshTradeAfterFailure(selectedMatch.id);
      toast({ title: "Erro ao confirmar negociação", description: getErrorMessage(error), variant: "destructive" });
    } finally {
      setPendingTradeAction(selectedMatch.id);
    }
  }, [selectedMatch, queryClient, toast, user, setSelectedMatch, setPendingTradeAction, refreshTradeAfterFailure, promptRatingOnce]);

  const handleOpenChat = useCallback(async (matchId: string) => {
    if (chatLookup.current?.matchId === matchId) return;
    chatLookup.current?.controller.abort();
    const request = { matchId, controller: new AbortController() };
    chatLookup.current = request;
    setOpeningChatMatchId(matchId);
    try {
      const conversationId = await getConversationIdForMatch(matchId, request.controller.signal);
      if (chatLookup.current !== request) return;
      if (!conversationId) throw new Error("A conversa desta troca ainda não está disponível. Tente novamente.");
      setSelectedMatch(null);
      navigate(`/chat/${conversationId}`);
    } catch (error: unknown) {
      if (chatLookup.current !== request) return;
      toast({
        title: "Erro ao abrir chat",
        description: getErrorMessage(error, "Não foi possível encontrar a conversa dessa proposta."),
        variant: "destructive",
      });
    } finally {
      if (chatLookup.current === request) {
        chatLookup.current = null;
        setOpeningChatMatchId(null);
      }
    }
  }, [navigate, toast, setSelectedMatch]);

  const isReceivedProposal = (match: MatchWithDetails) =>
    match.status === "proposal" && match.my_item_side === "b";

  const isSentProposal = (match: MatchWithDetails) =>
    match.status === "proposal" && match.my_item_side === "a";

  const badgeStyles: Record<TradeBadge["tone"], string> = {
    new: "text-primary",
    accepted: "text-primary",
    pending: "text-primary",
    sent: "text-amber-500",
    completed: "text-success",
    cancelled: "text-flop",
  };

  const handleConfirmMatch = useCallback(async () => {
    if (!selectedMatch || tradeActions.current.has(selectedMatch.id) || !user) return;
    const version = selectionVersion.current;
    setPendingTradeAction(selectedMatch.id, "accept");
    try {
      const status = await acceptProposal(selectedMatch.id, user.id);
      void queryClient.invalidateQueries({ queryKey: ["matches"] });
      const key = ["match", selectedMatch.id, user.id];
      const latest = queryClient.getQueryData<MatchWithDetails | null>(key);
      if (latest?.status === "cancelled" || latest?.status === "rejected") return;
      const completed = status === "completed" || latest?.status === "completed";
      queryClient.setQueryData<MatchWithDetails>(key, {
        ...(latest ?? selectedMatch),
        status: completed ? "completed" : status,
        ...(completed ? { confirmed_by_a: true, confirmed_by_b: true } : {}),
      });
      if (version === selectionVersion.current) {
        setSelectedMatch(null);
        navigate(`/match/${selectedMatch.id}`);
      }
    } catch (error: unknown) {
      refreshTradeAfterFailure(selectedMatch.id);
      toast({ title: "Erro ao confirmar negociação", description: getErrorMessage(error), variant: "destructive" });
    } finally {
      setPendingTradeAction(selectedMatch.id);
    }
  }, [selectedMatch, queryClient, navigate, toast, user, setSelectedMatch, setPendingTradeAction, refreshTradeAfterFailure]);

  const otherItem = selectedMatch
    ? !selectedMatch.item_a ? selectedMatch.item_b : selectedMatch.my_item_side === "a" ? selectedMatch.item_b : selectedMatch.item_a
    : null;

  const myItem = selectedMatch
    ? !selectedMatch.item_a ? null : selectedMatch.my_item_side === "a" ? selectedMatch.item_a : selectedMatch.item_b
    : null;

  const otherImages = otherItem?.item_images || [];
  const myImages = myItem?.item_images || [];

  // Multi-item proposal: full list of items on each side
  const myItems = selectedMatch
    ? (selectedMatch.my_item_side === "a" ? selectedMatch.items_a : selectedMatch.items_b) || (myItem ? [myItem] : [])
    : [];
  const otherItems = selectedMatch
    ? (selectedMatch.my_item_side === "a" ? selectedMatch.items_b : selectedMatch.items_a) || (otherItem ? [otherItem] : [])
    : [];
  const myItemsTotal = myItems.reduce((s, it) => s + (it?.market_value || 0) * (it?.quantity ?? 1), 0);
  const otherItemsTotal = otherItems.reduce((s, it) => s + (it?.market_value || 0) * (it?.quantity ?? 1), 0);
  const cashAmount = selectedMatch?.cash_amount_cents || 0;
  const cashPayerIsMe = !!selectedMatch && selectedMatch.cash_payer_user_id === user?.id;

  const activeMatches = useMemo(() => matches.filter((m) => m.status !== "rejected" && m.status !== "completed" && m.status !== "cancelled"), [matches]);
  const receivedMatches = useMemo(
    () => activeMatches.filter((m) => m.status === "proposal" ? m.my_item_side === "b" : m.my_item_side === "b"),
    [activeMatches]
  );
  const sentMatches = useMemo(
    () => activeMatches.filter((m) => m.status === "proposal" ? m.my_item_side === "a" : m.my_item_side === "a"),
    [activeMatches]
  );
  const cancelledMatches = useMemo(() => matches.filter((m) => m.status === "rejected" || m.status === "cancelled"), [matches]);
  const completedMatches = useMemo(() => matches.filter((m) => m.status === "completed"), [matches]);
  const pendingMyConfirmationMatches = useMemo(
    () => matches.filter((m) => getTradeConfirmationState(m).needsMyConfirmation),
    [matches],
  );
  const displayedMatches =
    activeTab === "all" ? matches
    : activeTab === "received" ? receivedMatches
    : activeTab === "sent" ? sentMatches
    : activeTab === "cancelled" ? cancelledMatches
    : completedMatches;

  // Check if I already confirmed
  const myConfirmed = selectedMatch
    ? selectedMatch.my_item_side === "a" ? selectedMatch.confirmed_by_a : selectedMatch.confirmed_by_b
    : false;
  const otherConfirmed = selectedMatch
    ? selectedMatch.my_item_side === "a" ? selectedMatch.confirmed_by_b : selectedMatch.confirmed_by_a
    : false;

  return (
    <ScreenLayout>
      {/* Header */}
      <header className="app-header justify-between">
        <h1 className="app-page-title">
          Propostas
        </h1>
      </header>

      {/* Tabs */}
      <div
        ref={filterTabsRef}
        role="group"
        aria-label="Filtros de propostas; deslize para ver mais"
        className="flex w-full shrink-0 gap-2 overflow-x-auto px-5 pb-4 no-scrollbar"
        style={{ maskImage: "linear-gradient(to right, black calc(100% - 2rem), transparent)" }}
      >
        <button
          onClick={() => setActiveTab("all")}
          aria-pressed={activeTab === "all"}
          className={`h-11 shrink-0 rounded-full px-3.5 text-[13px] font-semibold whitespace-nowrap transition-colors ${
            activeTab === "all"
              ? "bg-primary text-primary-foreground"
              : "bg-card border border-foreground/10 text-foreground/70"
          }`}
        >
          Todos ({counts?.all ?? matches.length})
        </button>
        <button
          onClick={() => setActiveTab("received")}
          aria-pressed={activeTab === "received"}
          className={`h-11 shrink-0 rounded-full px-3.5 text-[13px] font-semibold whitespace-nowrap transition-colors ${
            activeTab === "received"
              ? "bg-primary text-primary-foreground"
              : "bg-card border border-foreground/10 text-foreground/70"
          }`}
        >
          Recebidas ({counts?.received ?? receivedMatches.length})
        </button>
        <button
          onClick={() => setActiveTab("sent")}
          aria-pressed={activeTab === "sent"}
          className={`h-11 shrink-0 rounded-full px-3.5 text-[13px] font-semibold whitespace-nowrap transition-colors ${
            activeTab === "sent"
              ? "bg-primary text-primary-foreground"
              : "bg-card border border-foreground/10 text-foreground/70"
          }`}
        >
          Enviadas ({counts?.sent ?? sentMatches.length})
        </button>
        <button
          onClick={() => setActiveTab("cancelled")}
          aria-pressed={activeTab === "cancelled"}
          className={`h-11 shrink-0 rounded-full px-3.5 text-[13px] font-semibold whitespace-nowrap transition-colors ${
            activeTab === "cancelled"
              ? "bg-primary text-primary-foreground"
              : "bg-card border border-foreground/10 text-foreground/70"
          }`}
        >
          Canceladas ({counts?.cancelled ?? cancelledMatches.length})
        </button>
        <button
          onClick={() => setActiveTab("completed")}
          aria-pressed={activeTab === "completed"}
          className={`h-11 shrink-0 rounded-full px-3.5 text-[13px] font-semibold whitespace-nowrap transition-colors ${
            activeTab === "completed"
              ? "bg-primary text-primary-foreground"
              : "bg-card border border-foreground/10 text-foreground/70"
          }`}
        >
          Concluídas ({counts?.completed ?? completedMatches.length})
        </button>
      </div>

      {/* Main Content */}
      <main className="relative flex-1 w-full px-5 overflow-y-auto no-scrollbar z-10 pb-28">
        {(invalidProposalLink || (focusedProposalId && !focusedProposal.data && focusedProposal.isError)) && (
          <div role="alert" className="my-3 rounded-xl border border-destructive/30 p-4 text-sm">
            <p>{invalidProposalLink ? "Este link de proposta é inválido." : "Não foi possível abrir a proposta."}</p>
            <div className="mt-3 flex flex-wrap gap-2">
              {!invalidProposalLink && (
                <button type="button" disabled={focusedProposal.isFetching} className="app-button-secondary"
                  onClick={() => void focusedProposal.refetch()}>
                  {focusedProposal.isFetching ? "Carregando…" : "Tentar abrir a proposta novamente"}
                </button>
              )}
              <button type="button" className="app-button-secondary" onClick={clearFocusedProposal}>
                Dispensar
              </button>
            </div>
          </div>
        )}
        {pendingMyConfirmationMatches.length > 0 && (
          <button
            type="button"
            onClick={() => {
              setActiveTab(pendingMyConfirmationMatches[0].my_item_side === "a" ? "sent" : "received");
              openProposalFromList(pendingMyConfirmationMatches[0]);
            }}
            className="mb-4 w-full rounded-2xl border border-primary/25 bg-primary/10 px-4 py-3 text-left active:scale-[0.99]"
          >
            <span className="block text-sm font-bold text-primary">Aguardando sua confirmação</span>
            <span className="text-sm text-muted-foreground">
              {pendingMyConfirmationMatches.length === 1
                ? "A outra pessoa marcou uma negociação como concluída."
                : `${pendingMyConfirmationMatches.length} negociações foram marcadas como concluídas pela outra pessoa.`}
            </span>
          </button>
        )}

        {isLoading ? (
          <div className="flex flex-col gap-3 py-2">
            <SkeletonItemCard />
            <SkeletonItemCard />
          </div>
        ) : isError && matches.length === 0 ? (
          <div role="alert" className="py-12 text-center"><p>Não foi possível carregar as propostas.</p><button className="mt-4 min-h-11 text-primary" onClick={() => void refetch()}>Tentar novamente</button></div>
        ) : displayedMatches.length === 0 ? (
          <div className="flex flex-col items-center justify-center py-16 text-center px-4">
            <div className="h-16 w-16 rounded-2xl bg-primary/8 border border-primary/10 flex items-center justify-center mb-5">
              {activeTab === "completed" || activeTab === "cancelled" ? (
                <History className="h-7 w-7 text-primary/55" />
              ) : (
                <Repeat2 className="h-7 w-7 text-primary/70" />
              )}
            </div>
            <h2 className="text-xl font-bold text-foreground">
              {activeTab === "all" || activeTab === "received"
                ? "Nenhuma proposta por enquanto"
                : activeTab === "sent"
                ? "Nenhuma proposta enviada"
                : activeTab === "cancelled"
                ? "Nenhuma proposta cancelada"
                : "Nenhuma negociação concluída"}
            </h2>
            <p className="mt-2 text-muted-foreground text-sm leading-relaxed mb-6 max-w-[280px]">
              {activeTab === "all" || activeTab === "received"
                ? "Curta itens e monte uma oferta para iniciar sua primeira negociação."
                : activeTab === "sent"
                ? "Explore itens e monte uma oferta para enviar sua primeira proposta."
                : activeTab === "cancelled"
                ? "Propostas canceladas ou recusadas aparecem aqui."
                : "Suas negociações concluídas aparecem aqui."}
            </p>
            {activeTab === "all" || activeTab === "received" || activeTab === "sent" ? (
              <Button onClick={() => navigate("/explorar")} className="app-button-primary">
                Explorar itens
              </Button>
            ) : null}
          </div>
        ) : (
          <div className="flex flex-col gap-3 pb-6">
            {displayedMatches.map((match) => {
              const cashOnly = !match.item_a;
              const offeredItems = match.items_a || (match.item_a ? [match.item_a] : []);
              const mainImage = [...(match.item_b?.item_images || [])]
                .sort((a, b) => a.position - b.position)[0]?.image_url;
              const badge = getTradeBadge({
                status: match.status,
                cancellationReason: match.cancellation_reason,
                isSentProposal: isSentProposal(match),
                createdAt: match.created_at,
              });
              const needsMyConfirmation = getTradeConfirmationState(match).needsMyConfirmation;

              return (
                <div
                  key={match.id}
                  role="button"
                  tabIndex={0}
                  aria-label={`Abrir proposta: ${match.item_b.name}, ${cashOnly ? `oferta em dinheiro de ${formatValue(match.cash_amount_cents || 0)}` : `oferta de ${offeredItems.map(tradeItemLabel).join(", ")}`}, com ${match.other_user.display_name || "usuário"}`}
                  className="app-surface w-full cursor-pointer p-4 text-left transition-colors hover:bg-card/75 active:scale-[0.99]"
                  onClick={() => openProposalFromList(match)}
                  onKeyDown={(event) => {
                    if (event.target === event.currentTarget && (event.key === "Enter" || event.key === " ")) {
                      event.preventDefault();
                      openProposalFromList(match);
                    }
                  }}
                >
                  <div className="flex min-w-0 items-center gap-3">
                    <button
                      type="button"
                      onClick={(e) => {
                        e.stopPropagation();
                        navigate(`/usuario/${match.other_user.user_id}`);
                      }}
                      className="flex min-h-11 min-w-0 flex-1 items-center gap-2.5 text-left hover:opacity-80 transition-opacity"
                    >
                      {match.other_user.avatar_url ? (
                        <img
                          alt={match.other_user.display_name || "Usuário"}
                          className="h-9 w-9 shrink-0 rounded-full object-cover border border-primary/30"
                          src={cdnThumb(match.other_user.avatar_url)}
                        />
                      ) : (
                        <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full border border-primary/20 bg-primary/10 text-xs font-bold text-primary">
                          {(match.other_user.display_name || "?")[0]}
                        </div>
                      )}
                      <span className="min-w-0 flex-1 truncate text-sm font-semibold text-foreground">
                        {match.other_user.display_name || "Usuário"}
                      </span>
                    </button>
                    {badge && (
                      <span className={`flex shrink-0 items-center gap-1.5 text-xs font-medium leading-snug ${badgeStyles[badge.tone]}`}>
                        <span className="h-1.5 w-1.5 rounded-full bg-current shrink-0" aria-hidden="true" />
                        {needsMyConfirmation ? "Confirmar conclusão" : badge.label}
                      </span>
                    )}
                    {(match.status === "accepted" || match.status === "completed") && (
                      <button
                        onClick={(e) => {
                          e.stopPropagation();
                          handleOpenChat(match.id);
                        }}
                        disabled={openingChatMatchId === match.id}
                        aria-label={`Conversar com ${match.other_user.display_name || "usuário"}`}
                        className="flex min-h-11 shrink-0 items-center justify-center gap-1.5 rounded-xl bg-primary/10 px-3 text-sm font-semibold text-primary transition-colors hover:bg-primary/15"
                      >
                        {openingChatMatchId === match.id ? (
                          <Loader2 className="h-3.5 w-3.5 animate-spin" />
                        ) : (
                          <MessageSquare weight="bold" className="h-4 w-4" />
                        )}
                        Chat
                      </button>
                    )}
                  </div>
                  <div className="mt-3 flex items-center gap-3 border-t border-foreground/10 pt-3">
                    <div className="h-[4.5rem] w-[4.5rem] shrink-0 overflow-hidden rounded-xl border border-foreground/10 bg-muted">
                      {mainImage ? (
                        <img alt={match.item_b.name} className="h-full w-full object-cover" src={cdnThumb(mainImage)} />
                      ) : (
                        <div className="flex h-full w-full items-center justify-center">
                          <Repeat2 className="h-7 w-7 text-foreground/20" />
                        </div>
                      )}
                    </div>
                    <div className="min-w-0 flex-1">
                      <span className="text-xs font-medium text-foreground/65">{match.my_item_side === "a" ? "Você recebe" : "Seu produto"}</span>
                      <h3 className="mt-0.5 truncate text-[15px] font-semibold leading-snug text-foreground">
                        {match.item_b.name}
                      </h3>
                      <p className="mt-1 text-sm text-foreground/80">{formatValue(match.item_b.market_value)}</p>
                      <p className="mt-1 line-clamp-2 text-xs leading-relaxed text-foreground/65">
                        {cashOnly
                          ? `Oferta em dinheiro: ${formatValue(match.cash_amount_cents || 0)}`
                          : `Oferta: ${offeredItems[0] ? tradeItemLabel(offeredItems[0]) : "Item"}${offeredItems.length > 1 ? ` +${offeredItems.length - 1}` : ""}${match.cash_amount_cents ? ` + ${formatValue(match.cash_amount_cents)}` : ""}`}
                      </p>
                    </div>
                  </div>
                </div>
              );
            })}
          </div>
        )}
        {hasNextPage && (
          <div className="my-5">
            {isFetchNextPageError && !isFetchingNextPage && (
              <p role="alert" className="mb-2 text-sm text-destructive">Não foi possível carregar mais propostas.</p>
            )}
            <button
              type="button"
              disabled={isFetching}
              onClick={() => void fetchNextPage({ cancelRefetch: false })}
              className="min-h-12 w-full rounded-2xl border border-primary/30 text-sm font-semibold text-primary"
            >
              {isFetchingNextPage ? "Carregando…" : isFetching ? "Atualizando propostas…" : isFetchNextPageError ? "Tentar novamente" : "Carregar mais"}
            </button>
          </div>
        )}
      </main>

      {/* ===== FULLSCREEN ITEM DETAIL POPUP ===== */}
      <AnimatePresence>
        {selectedMatch && (otherItem || myItem) && (
          <motion.div
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            transition={{ duration: 0.2 }}
            className="fixed inset-0 z-[100] bg-background"
          >
            {/* Back button */}
            <button
              onClick={() => setSelectedMatch(null)}
              aria-label="Voltar às propostas"
              className="absolute top-4 left-4 z-50 h-11 w-11 flex items-center justify-center rounded-full bg-background/80 backdrop-blur-sm text-foreground shadow-lg border border-foreground/10 hover:bg-background transition-colors"
              style={{ marginTop: "env(safe-area-inset-top)" }}
            >
              <ArrowLeft className="h-5 w-5" />
            </button>

            <div className="h-full w-full overflow-y-auto overflow-x-hidden no-scrollbar pb-36">
              {/* Hero image */}
              <div className="relative w-full bg-background overflow-hidden" style={{ minHeight: '45vh' }}>
                {otherImages[0]?.image_url ? (
                  <button
                    type="button"
                    onClick={(event) => {
                      event.stopPropagation();
                      openItemDetails(otherItem?.id);
                    }}
                    className="absolute inset-0 h-full w-full"
                  >
                    <img
                      src={cdnMedium(otherImages[0].image_url)}
                      alt={otherItem ? tradeItemLabel(otherItem) : "Item"}
                      className="w-full h-full object-cover"
                    />
                  </button>
                ) : (
                  <div className="w-full h-full absolute inset-0 bg-background flex items-center justify-center">
                    <Repeat2 className="h-16 w-16 text-foreground/10" />
                  </div>
                )}
                <div aria-hidden="true" className="pointer-events-none absolute bottom-0 left-0 right-0 h-[65%]" style={{ background: 'linear-gradient(to top, hsl(var(--background)) 0%, hsl(var(--background)) 15%, hsl(var(--background) / 0.85) 35%, hsl(var(--background) / 0.4) 60%, hsl(var(--background) / 0.08) 85%, transparent 100%)' }} />
              </div>

              {/* Content - overlaps image */}
              <div className="px-6 -mt-12 relative z-10">
                {/* Other user badge */}
                <button
                  type="button"
                  onClick={() => navigate(`/usuario/${selectedMatch.other_user.user_id}`)}
                  className="flex items-center gap-2 mb-3 hover:opacity-80 transition-opacity active:scale-95"
                >
                  {selectedMatch.other_user.avatar_url ? (
                    <img
                      src={cdnThumb(selectedMatch.other_user.avatar_url)}
                      alt=""
                      className="h-8 w-8 rounded-full object-cover border-2 border-background"
                    />
                  ) : (
                    <div className="h-8 w-8 rounded-full bg-muted border-2 border-background flex items-center justify-center text-xs font-bold text-foreground/50">
                      {(selectedMatch.other_user.display_name || "?")[0]}
                    </div>
                  )}
                  <span className="text-sm font-semibold text-foreground/80 underline-offset-2 hover:underline">
                    {selectedMatch.other_user.display_name || "Usuário"}
                  </span>
                </button>

                {/* Item name + value */}
                <h2 className="text-2xl font-extrabold text-foreground tracking-tight mb-1 break-words">
                  {otherItem ? tradeItemLabel(otherItem) : "Item"}
                </h2>
                <p className="text-primary text-2xl font-bold text-glow mb-4">
                  {otherItem ? formatValue(otherItem.market_value * (otherItem.quantity ?? 1)) : "—"}
                </p>

                {/* Tags */}
                <div className="flex flex-wrap gap-2 mb-5">
                  {otherItem?.category && (
                    <span className="inline-flex items-center gap-1 px-3 py-1 rounded-full bg-primary/10 border border-primary/20 text-xs font-semibold text-primary">
                      <Tag className="h-3 w-3" />
                      {otherItem.category}
                    </span>
                  )}
                  {otherItem?.location && (
                    <span className="inline-flex items-center gap-1 px-3 py-1 rounded-full bg-foreground/5 border border-foreground/10 text-xs font-medium text-foreground/60">
                      <MapPin className="h-3 w-3" />
                      {otherItem.location}
                    </span>
                  )}
                </div>

                {/* Exchange visualization */}
                <div className="rounded-2xl bg-foreground/[0.07] border border-foreground/10 p-5 mb-6 overflow-hidden">
                  <p className="text-xs uppercase tracking-widest text-foreground/40 font-bold mb-4 text-center">
                    {selectedMatch.status === "completed" ? "Negociação concluída ✅" : selectedMatch.item_a ? "Proposta de troca" : "Oferta em dinheiro"}
                  </p>
                  {!selectedMatch.item_a ? (
                    <div className="text-center">
                      <Banknote className="mx-auto mb-2 h-8 w-8 text-primary" />
                      <p className="text-xl font-bold text-primary">{formatValue(cashAmount)}</p>
                      <p className="mt-1 text-xs text-muted-foreground">
                        {cashPayerIsMe ? "Você oferece este valor por" : "A outra pessoa oferece este valor por"} {selectedMatch.item_b.name}.
                      </p>
                    </div>
                  ) : (
                  <div className="flex items-center gap-3">
                    {/* My side */}
                    <div className="flex-1 min-w-0 flex flex-col items-center text-center">
                      {myItems.length > 1 ? (
                        <>
                          <div className="flex -space-x-3 mb-2.5">
                            {myItems.slice(0, 3).map((it, idx) => {
                              const img = (it.item_images || []).sort((a, b) => a.position - b.position)[0]?.image_url;
                              return (
                                <button
                                  type="button"
                                  key={it.id}
                                  onClick={() => openItemDetails(it.id)}
                                  className="w-14 h-14 rounded-2xl overflow-hidden border-2 border-background shadow-md"
                                  style={{ zIndex: 3 - idx }}
                                >
                                  {img ? (
                                    <img src={cdnMedium(img)} alt={it.name} className="w-full h-full object-cover" />
                                  ) : (
                                    <div className="w-full h-full bg-muted flex items-center justify-center text-base">📦</div>
                                  )}
                                </button>
                              );
                            })}
                          </div>
                          <p className="text-foreground/90 text-xs font-semibold w-full px-1">
                            {myItems.map(tradeItemLabel).join(" + ")}
                          </p>
                          <p className="text-primary text-xs font-bold mt-0.5">{formatValue(myItemsTotal)}</p>
                          <p className="text-foreground/30 text-xs mt-1">Sua oferta</p>
                        </>
                      ) : (
                        <>
                          <button
                            type="button"
                            onClick={() => openItemDetails(myItem?.id)}
                            className="w-20 h-20 flex-shrink-0 rounded-2xl overflow-hidden border border-foreground/10 mb-2.5 shadow-md"
                          >
                            {myImages[0]?.image_url ? (
                              <img src={cdnMedium(myImages[0].image_url)} alt={myItem ? tradeItemLabel(myItem) : "Item"} className="w-full h-full object-cover" />
                            ) : (
                              <div className="w-full h-full bg-muted flex items-center justify-center text-xl">📦</div>
                            )}
                          </button>
                          <p className="text-foreground/90 text-xs font-semibold truncate w-full px-1">{myItem ? tradeItemLabel(myItem) : "Item"}</p>
                          <p className="text-primary text-xs font-bold mt-0.5">{myItem ? formatValue(myItem.market_value * (myItem.quantity ?? 1)) : "—"}</p>
                          <p className="text-foreground/30 text-xs mt-1">Seu item</p>
                        </>
                      )}
                    </div>

                    {/* Arrow */}
                    <div className="flex-shrink-0 flex items-center justify-center w-8 h-8 rounded-full bg-primary/10">
                      <ArrowRightLeft className="h-4 w-4 text-primary/70" />
                    </div>

                    {/* Their side */}
                    <div className="flex-1 min-w-0 flex flex-col items-center text-center">
                      {otherItems.length > 1 ? (
                        <>
                          <div className="flex -space-x-3 mb-2.5">
                            {otherItems.slice(0, 3).map((it, idx) => {
                              const img = (it.item_images || []).sort((a, b) => a.position - b.position)[0]?.image_url;
                              return (
                                <button
                                  type="button"
                                  key={it.id}
                                  onClick={() => openItemDetails(it.id)}
                                  className="w-14 h-14 rounded-2xl overflow-hidden border-2 border-background ring-2 ring-primary/20 shadow-md"
                                  style={{ zIndex: 3 - idx }}
                                >
                                  {img ? (
                                    <img src={cdnMedium(img)} alt={it.name} className="w-full h-full object-cover" />
                                  ) : (
                                    <div className="w-full h-full bg-muted flex items-center justify-center text-base">📦</div>
                                  )}
                                </button>
                              );
                            })}
                          </div>
                          <p className="text-foreground/90 text-xs font-semibold w-full px-1">
                            {otherItems.map(tradeItemLabel).join(" + ")}
                          </p>
                          <p className="text-primary text-xs font-bold mt-0.5">{formatValue(otherItemsTotal)}</p>
                          <p className="text-foreground/30 text-xs mt-1">Oferta deles</p>
                        </>
                      ) : (
                        <>
                          <button
                            type="button"
                            onClick={() => openItemDetails(otherItem?.id)}
                            className="w-20 h-20 flex-shrink-0 rounded-2xl overflow-hidden border border-primary/20 mb-2.5 ring-2 ring-primary/20 shadow-md shadow-primary/10"
                          >
                            {otherImages[0]?.image_url ? (
                              <img src={cdnMedium(otherImages[0].image_url)} alt={otherItem ? tradeItemLabel(otherItem) : "Item"} className="w-full h-full object-cover" />
                            ) : (
                              <div className="w-full h-full bg-muted flex items-center justify-center text-xl">📦</div>
                            )}
                          </button>
                          <p className="text-foreground/90 text-xs font-semibold truncate w-full px-1">{otherItem ? tradeItemLabel(otherItem) : "Item"}</p>
                          <p className="text-primary text-xs font-bold mt-0.5">{otherItem ? formatValue(otherItem.market_value * (otherItem.quantity ?? 1)) : "—"}</p>
                          <p className="text-foreground/30 text-xs mt-1">Item deles</p>
                        </>
                      )}
                    </div>
                  </div>
                  )}
                  {cashAmount > 0 && selectedMatch.item_a && (
                    <div className="mt-4 rounded-xl border border-primary/20 bg-primary/[0.08] px-4 py-3">
                      <div className="flex items-center gap-2 text-sm font-bold text-foreground">
                        <Banknote className="h-4 w-4 text-primary" />
                        {cashPayerIsMe ? "Você completa" : "A outra pessoa completa"} com {formatValue(cashAmount)}
                      </div>
                      <p className="mt-1 text-xs leading-relaxed text-muted-foreground">
                        Valor apenas registrado como combinado. O Hypou não processa pagamentos.
                      </p>
                    </div>
                  )}

                  {/* Trade confirmation status */}
                  {selectedMatch.status === "accepted" && (
                    <div className="mt-4 pt-3 border-t border-foreground/10">
                      <p className="text-xs uppercase tracking-widest text-foreground/40 font-bold mb-2 text-center">
                        Confirmação de entrega
                      </p>
                      <div className="flex justify-center gap-4">
                        <div className="flex items-center gap-1.5">
                          <CheckCircle2 className={`h-4 w-4 ${myConfirmed ? "text-success" : "text-foreground/20"}`} />
                          <span className={`text-xs font-semibold ${myConfirmed ? "text-success" : "text-foreground/40"}`}>
                            Você
                          </span>
                        </div>
                        <div className="flex items-center gap-1.5">
                          <CheckCircle2 className={`h-4 w-4 ${otherConfirmed ? "text-success" : "text-foreground/20"}`} />
                          <span className={`text-xs font-semibold ${otherConfirmed ? "text-success" : "text-foreground/40"}`}>
                            {selectedMatch.other_user.display_name || "Outro"}
                          </span>
                        </div>
                      </div>
                    </div>
                  )}
                </div>

                {/* Additional images */}
                {otherImages.length > 1 && (
                  <div className="mb-6">
                    <p className="text-xs font-bold text-foreground/50 uppercase tracking-widest mb-3">Mais fotos</p>
                    <div className="flex gap-2 overflow-x-auto no-scrollbar">
                      {otherImages.slice(1).map((img, i) => (
                        <button key={i} onClick={() => openItemDetails(otherItem?.id)} className="flex-shrink-0 w-24 h-24 rounded-xl overflow-hidden border border-foreground/10">
                          <img src={cdnMedium(img.image_url)} alt="" className="w-full h-full object-cover" />
                        </button>
                      ))}
                    </div>
                  </div>
                )}
              </div>
            </div>

            {/* Fixed bottom actions */}
            <div
              className="absolute bottom-0 left-0 right-0 z-[110] px-6 pb-6 pt-4 bg-gradient-to-t from-background via-background to-transparent"
              style={{ paddingBottom: "max(1.5rem, env(safe-area-inset-bottom))" }}
            >
              {selectedMatch.status === "completed" ? (
                <div className="space-y-3">
                  <div className="w-full h-14 rounded-2xl bg-emerald-600/10 border border-emerald-500/20 text-emerald-500 font-bold text-base flex items-center justify-center gap-2">
                    <CheckCircle2 className="h-5 w-5" />
                    Negociação concluída
                  </div>
                  {existingRating === null && (
                    <button
                      onClick={openRating}
                      className="w-full h-12 rounded-2xl bg-primary text-primary-foreground font-bold text-sm flex items-center justify-center gap-2 shadow-[0_0_20px_hsl(var(--primary)/0.3)]"
                    >
                      <Star className="h-4 w-4" />
                      Avaliar negociação
                    </button>
                  )}
                </div>
              ) : selectedMatch.status === "accepted" ? (
                <div className="space-y-3">
                  <div className="flex gap-3">
                    <button
                      onClick={() => handleOpenChat(selectedMatch.id)}
                      disabled={openingChatMatchId === selectedMatch.id}
                      className="flex-1 h-14 rounded-2xl bg-card border border-foreground/10 text-foreground font-bold text-base flex items-center justify-center gap-2"
                    >
                      {openingChatMatchId === selectedMatch.id ? (
                        <Loader2 className="h-5 w-5 animate-spin" />
                      ) : (
                        <MessageSquare className="h-5 w-5" />
                      )}
                      Chat
                    </button>
                    {!myConfirmed ? (
                      <button
                        onClick={handleConfirmTrade}
                        disabled={!!pendingTradeAction}
                        className="flex-[2] h-14 rounded-2xl bg-primary text-primary-foreground font-bold text-base flex items-center justify-center gap-2 shadow-[0_0_20px_hsl(var(--primary)/0.35)] disabled:opacity-50"
                      >
                        {confirmingTrade ? (
                          <Loader2 className="h-5 w-5 animate-spin" />
                        ) : (
                          <>
                            <CheckCircle2 className="h-5 w-5" />
                            Confirmar conclusão
                          </>
                        )}
                      </button>
                    ) : (
                      <div className="flex-[2] h-14 rounded-2xl bg-success/10 border border-success/20 text-success font-bold text-sm flex items-center justify-center gap-2">
                        <CheckCircle2 className="h-5 w-5" />
                        Sua confirmação foi registrada
                      </div>
                    )}
                  </div>
                  <button
                    onClick={() => setCancelDialogOpen(true)}
                    disabled={!!pendingTradeAction}
                    className="w-full h-11 rounded-2xl border border-destructive/30 bg-destructive/10 text-destructive text-sm font-bold disabled:opacity-50"
                  >
                    {cancelling ? <Loader2 className="mx-auto h-4 w-4 animate-spin" /> : "Desistir da negociação"}
                  </button>
                </div>
              ) : selectedMatch.status === "rejected" ? (
                <div className="w-full h-14 rounded-2xl bg-muted text-muted-foreground font-bold text-lg flex items-center justify-center">
                  Proposta Recusada
                </div>
              ) : selectedMatch.status === "cancelled" ? (
                <div className="w-full h-14 rounded-2xl bg-muted text-muted-foreground font-bold text-base flex items-center justify-center text-center px-4">
                  {getTradeBadge({
                    status: selectedMatch.status,
                    cancellationReason: selectedMatch.cancellation_reason,
                  })?.detail}
                </div>
              ) : isSentProposal(selectedMatch) ? (
                <div className="space-y-3">
                  <div className="w-full h-14 rounded-2xl bg-amber-600 border border-amber-700 text-on-media font-bold text-base flex items-center justify-center gap-2">
                    <Clock className="h-5 w-5" />
                    Aguardando resposta
                  </div>
                  <button
                    onClick={() => setCancelDialogOpen(true)}
                    disabled={!!pendingTradeAction}
                    className="w-full h-14 rounded-2xl bg-card border border-foreground/10 text-foreground/70 font-bold text-base flex items-center justify-center gap-2 transition-all active:scale-[0.97] disabled:opacity-50"
                  >
                    {cancelling ? (
                      <Loader2 className="h-5 w-5 animate-spin" />
                    ) : (
                      <>
                        <XIcon className="h-5 w-5" />
                        Cancelar proposta
                      </>
                    )}
                  </button>
                </div>
              ) : (
                <div className="flex gap-3">
                  <button
                    onClick={handleRejectMatch}
                    disabled={!!pendingTradeAction}
                    className="flex-1 h-14 rounded-2xl bg-card border border-foreground/10 text-foreground/70 font-bold text-base flex items-center justify-center gap-2 transition-all active:scale-[0.97] disabled:opacity-50"
                  >
                    {rejecting ? (
                      <Loader2 className="h-5 w-5 animate-spin" />
                    ) : (
                      <>
                        <XIcon className="h-5 w-5" />
                        Recusar
                      </>
                    )}
                  </button>
                  <button
                    onClick={handleConfirmMatch}
                    disabled={!!pendingTradeAction}
                    className="flex-[2] h-14 rounded-2xl bg-primary text-primary-foreground font-bold text-base flex items-center justify-center gap-2 shadow-[0_0_20px_hsl(var(--primary)/0.4)] disabled:opacity-50 transition-all active:scale-[0.97]"
                  >
                    {confirming ? (
                      <Loader2 className="h-5 w-5 animate-spin" />
                    ) : (
                      <>
                        <Handshake className="h-5 w-5" />
                        Negociar Proposta
                      </>
                    )}
                  </button>
                </div>
              )}
            </div>
          </motion.div>
        )}
      </AnimatePresence>

      <ItemPreviewDialog itemId={previewItemId} open={!!previewItemId} onOpenChange={(open) => !open && setPreviewItemId(null)} />

      <AlertDialog open={cancelDialogOpen} onOpenChange={setCancelDialogOpen}>
        <AlertDialogContent>
          <AlertDialogHeader>
            <AlertDialogTitle>
              {selectedMatch?.status === "accepted" ? "Desistir desta negociação?" : "Cancelar esta proposta?"}
            </AlertDialogTitle>
            <AlertDialogDescription>
              {selectedMatch?.status === "accepted"
                ? "Use esta opção somente antes da entrega física. A conversa ficará preservada no histórico."
                : "A outra pessoa não poderá mais aceitar esta proposta."}
            </AlertDialogDescription>
          </AlertDialogHeader>
          <AlertDialogFooter>
            <AlertDialogCancel disabled={!!pendingTradeAction}>Voltar</AlertDialogCancel>
            <AlertDialogAction
              disabled={!!pendingTradeAction}
              onClick={handleCancelProposal}
              className="bg-destructive text-destructive-foreground hover:bg-destructive/90"
            >
              {cancelling ? "Cancelando..." : "Confirmar desistência"}
            </AlertDialogAction>
          </AlertDialogFooter>
        </AlertDialogContent>
      </AlertDialog>

      {/* Rating Dialog */}
      {user && selectedMatch && otherUserId && (
        <RatingDialog
          open={showRating}
          onClose={() => setShowRating(false)}
          matchId={selectedMatch.id}
          raterId={user.id}
          ratedId={otherUserId}
          ratedName={selectedMatch.other_user.display_name || "Usuário"}
        />
      )}

      {!selectedMatch && <BottomNav activeTab="trocas" />}
    </ScreenLayout>
  );
};

export default Matches;
