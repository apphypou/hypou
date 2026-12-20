import type { ItemQuantities } from "@/lib/inventory";
import { useState, useCallback, useMemo, useEffect, useRef } from "react";
import { useInfiniteQuery, useQueryClient } from "@tanstack/react-query";
import { fetchShortsFeed, type SortMode, type ShortVideo } from "@/services/videoService";
import ShortCard from "@/components/ShortCard";
import SelectItemDialog from "@/components/SelectItemDialog";
import { CircleNotch as Loader2, FilmSlate as Clapperboard, SlidersHorizontal, ArrowLeft } from "@phosphor-icons/react";
import { useAuth } from "@/hooks/useAuth";
import { useNavigate } from "react-router-dom";
import { motion, AnimatePresence } from "framer-motion";
import { createProposal } from "@/services/matchService";
import { toast } from "@/hooks/use-toast";
import {
  Sheet,
  SheetContent,
  SheetHeader,
  SheetTitle,
  SheetTrigger,
} from "@/components/ui/sheet";

import { categories as allCategories } from "@/constants/categories";
import { getErrorMessage } from "@/lib/utils";

const CATEGORIES = [
  { label: "Todos", value: "" },
  ...allCategories.map((c) => ({ label: `${c.emoji} ${c.label}`, value: c.label })),
];

const Shorts = () => {
  const [visibleIndex, setVisibleIndex] = useState(0);
  const [sort, setSort] = useState<SortMode>("trending");
  const [category, setCategory] = useState("");
  const [direction, setDirection] = useState(0);
  const [isAnimating, setIsAnimating] = useState(false);
  const [touchStartY, setTouchStartY] = useState(0);
  const [tradeDialogOpen, setTradeDialogOpen] = useState(false);
  const [pendingTradeVideo, setPendingTradeVideo] = useState<ShortVideo | null>(null);
  const [proposalLoading, setProposalLoading] = useState(false);
  const proposalSubmitting = useRef(false);
  const { user } = useAuth();
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const containerRef = useRef<HTMLDivElement>(null);

  const { data: videos = [], isLoading, hasNextPage, fetchNextPage, isFetchingNextPage } = useInfiniteQuery({
    queryKey: ["shorts-feed", sort, category, user?.id],
    initialPageParam: 0,
    queryFn: ({ pageParam }) => fetchShortsFeed(pageParam, 20, sort, category || undefined, user?.id),
    getNextPageParam: (page, _pages, pageNumber) => page.length === 20 ? pageNumber + 1 : undefined,
    select: data => [...new Map(data.pages.flat().map(video => [video.id, video])).values()],
    staleTime: 60_000,
  });
  useEffect(() => { setVisibleIndex(0); }, [sort, category, user?.id]);
  useEffect(() => {
    if (hasNextPage && !isFetchingNextPage && visibleIndex >= videos.length - 3) void fetchNextPage();
  }, [hasNextPage, isFetchingNextPage, visibleIndex, videos.length, fetchNextPage]);

  // Realtime and filters can remove the card currently on screen. Clamp during
  // render as well as updating state, so there is no invalid intermediate frame.
  const currentIndex = Math.min(visibleIndex, Math.max(0, videos.length - 1));
  useEffect(() => {
    if (visibleIndex !== currentIndex) setVisibleIndex(currentIndex);
  }, [visibleIndex, currentIndex]);

  const goTo = useCallback((idx: number) => {
    if (isAnimating || idx < 0 || idx >= videos.length || idx === visibleIndex) return;
    setDirection(idx > visibleIndex ? 1 : -1);
    setIsAnimating(true);
    setVisibleIndex(idx);
  }, [isAnimating, videos.length, visibleIndex]);

  const handleTouchStart = useCallback((e: TouchEvent) => {
    setTouchStartY(e.touches[0].clientY);
  }, []);

  const handleTouchEnd = useCallback((e: TouchEvent) => {
    const dy = touchStartY - e.changedTouches[0].clientY;
    if (Math.abs(dy) < 60) return;
    if (dy > 0) goTo(visibleIndex + 1);
    else goTo(visibleIndex - 1);
  }, [touchStartY, visibleIndex, goTo]);

  const handleWheel = useCallback((e: WheelEvent) => {
    e.preventDefault();
    if (isAnimating || Math.abs(e.deltaY) < 30) return;
    if (e.deltaY > 0) goTo(visibleIndex + 1);
    else goTo(visibleIndex - 1);
  }, [isAnimating, visibleIndex, goTo]);

  useEffect(() => {
    const el = containerRef.current;
    if (!el) return;
    el.addEventListener("wheel", handleWheel, { passive: false });
    el.addEventListener("touchstart", handleTouchStart, { passive: true });
    el.addEventListener("touchend", handleTouchEnd, { passive: true });
    return () => {
      el.removeEventListener("wheel", handleWheel);
      el.removeEventListener("touchstart", handleTouchStart);
      el.removeEventListener("touchend", handleTouchEnd);
    };
  }, [handleWheel, handleTouchStart, handleTouchEnd]);

  const handleLikeUpdate = useCallback((videoId: string, liked: boolean, newCount: number) => {
    // Could update cache here
  }, []);

  // Trade flow
  const handleTradePress = useCallback((video: ShortVideo) => {
    if (!user) {
      navigate("/login");
      return;
    }
    if (video.user_id === user.id) {
      toast({ title: "Ops!", description: "Você não pode trocar com seu próprio item." });
      return;
    }
    setPendingTradeVideo(video);
    setTradeDialogOpen(true);
  }, [user, navigate]);

  const handleProposalConfirm = useCallback(async (myItemIds: string[], cashAmountCents = 0, quantities?: ItemQuantities) => {
    if (!user || !pendingTradeVideo?.item || proposalSubmitting.current) return;
    proposalSubmitting.current = true;
    setProposalLoading(true);
    try {
      await createProposal(
        user.id,
        myItemIds,
        pendingTradeVideo.item.id,
        pendingTradeVideo.user_id,
        cashAmountCents,
        quantities
      );
      void queryClient.invalidateQueries({ queryKey: ["matches", user.id] });
      void queryClient.invalidateQueries({ queryKey: ["profile-stats", user.id] });
      toast({
        title: "Proposta enviada! 🎉",
        description: `Sua proposta de troca por "${pendingTradeVideo.item.name}" foi enviada.`,
      });
      setTradeDialogOpen(false);
      setPendingTradeVideo(null);
    } catch (err: any) {
      toast({
        title: "Erro",
        description: getErrorMessage(err, "Não foi possível enviar a proposta."),
        variant: "destructive",
      });
    } finally {
      proposalSubmitting.current = false;
      setProposalLoading(false);
    }
  }, [user, pendingTradeVideo, queryClient]);

  if (isLoading) {
    return (
      <div className="flex h-[100dvh] w-full flex-col items-center justify-center gap-3 bg-scrim px-8">
        <Loader2 className="h-7 w-7 animate-spin text-primary" />
        <p className="text-sm font-medium text-on-media/68">Carregando vitrine...</p>
      </div>
    );
  }

  if (videos.length === 0) {
    return (
      <div className="flex h-[100dvh] w-full flex-col items-center justify-center bg-scrim px-8 text-center">
        <div className="mb-5 flex h-14 w-14 items-center justify-center rounded-full border border-on-media/10 bg-on-media/[0.06]">
          <Clapperboard className="h-6 w-6 text-primary" />
        </div>
        <h2 className="text-xl font-bold text-on-media">Nada na vitrine agora</h2>
        <p className="mt-2 max-w-xs text-sm leading-relaxed text-on-media/58">
          Novos vídeos de itens vão aparecer aqui. Enquanto isso, continue explorando as ofertas.
        </p>
        <button
          type="button"
          onClick={() => navigate("/explorar")}
          className="mt-6 h-11 rounded-xl bg-primary px-6 text-sm font-bold text-primary-foreground transition-transform active:scale-[0.98]"
        >
          Voltar para Explorar
        </button>
      </div>
    );
  }

  const slideVariants = {
    enter: (dir: number) => ({
      y: dir > 0 ? "100%" : "-100%",
      opacity: 0.5,
    }),
    center: {
      y: 0,
      opacity: 1,
    },
    exit: (dir: number) => ({
      y: dir > 0 ? "-100%" : "100%",
      opacity: 0.5,
    }),
  };

  return (
    <div className="relative h-[100dvh] w-full bg-scrim overflow-hidden">
      {/* Header — simplified, no social tabs */}
      <div className="absolute top-0 left-0 right-0 z-40 pointer-events-none">
        <div className="bg-gradient-to-b from-scrim/60 via-scrim/30 to-transparent">
          <div className="flex items-center justify-between px-4 pt-[calc(env(safe-area-inset-top,12px)+16px)] pb-2 pointer-events-auto">
            <button
              aria-label="Voltar"
              onClick={() => navigate(-1)}
              className="h-11 w-11 flex items-center justify-center rounded-full"
            >
              <ArrowLeft className="h-5 w-5 text-on-media drop-shadow-lg" />
            </button>

            <h1 className="text-on-media font-extrabold text-base drop-shadow-lg">
              Vitrine
            </h1>

            <Sheet>
              <SheetTrigger asChild>
                <button aria-label="Filtros da vitrine" className="h-11 w-11 flex items-center justify-center rounded-full relative">
                  <SlidersHorizontal className="h-5 w-5 text-on-media drop-shadow-lg" />
                  {category && (
                    <span className="absolute top-1.5 right-1.5 h-2.5 w-2.5 rounded-full bg-primary border-2 border-scrim" />
                  )}
                </button>
              </SheetTrigger>
              <SheetContent side="bottom" className="bg-background/95 backdrop-blur-xl border-foreground/10 rounded-t-3xl">
                <SheetHeader>
                  <SheetTitle className="text-foreground">Filtros</SheetTitle>
                </SheetHeader>
                <div className="mt-4 space-y-4 pb-8">
                  <div>
                    <p className="text-xs font-bold text-muted-foreground uppercase tracking-wider mb-3">Ordenar por</p>
                    <div className="flex gap-2">
                      {(["trending", "recent", "popular"] as SortMode[]).map((s) => (
                        <button
                          key={s}
                          onClick={() => setSort(s)}
                          className={`px-4 py-2.5 rounded-full text-xs font-bold transition-all ${
                            sort === s
                              ? "bg-primary text-primary-foreground"
                              : "bg-muted text-muted-foreground"
                          }`}
                        >
                          {s === "trending" ? "🔥 Trending" : s === "recent" ? "🕐 Recentes" : "📈 Popular"}
                        </button>
                      ))}
                    </div>
                  </div>
                  <div>
                    <p className="text-xs font-bold text-muted-foreground uppercase tracking-wider mb-3">Categoria</p>
                    <div className="flex flex-wrap gap-2">
                      {CATEGORIES.map((cat) => (
                        <button
                          key={cat.value}
                          onClick={() => setCategory(cat.value)}
                          className={`px-3.5 py-2 rounded-full text-xs font-bold transition-all ${
                            category === cat.value
                              ? "bg-primary text-primary-foreground"
                              : "bg-muted text-muted-foreground"
                          }`}
                        >
                          {cat.label}
                        </button>
                      ))}
                    </div>
                  </div>
                </div>
              </SheetContent>
            </Sheet>
          </div>
        </div>
      </div>

      {/* Swipe hint */}
      <AnimatePresence>
        {visibleIndex === 0 && !isAnimating && (
          <motion.div
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            transition={{ delay: 1.5, duration: 0.5 }}
            className="absolute bottom-28 left-1/2 -translate-x-1/2 z-30 pointer-events-none"
          >
            <motion.div
              animate={{ y: [0, -8, 0] }}
              transition={{ repeat: Infinity, duration: 1.5, ease: "easeInOut" }}
              className="flex flex-col items-center gap-1"
            >
              <div className="h-8 w-[3px] rounded-full bg-on-media/40" />
              <span className="text-on-media/40 text-[10px] font-medium">Deslize para ver mais</span>
            </motion.div>
          </motion.div>
        )}
      </AnimatePresence>

      {/* Video feed */}
      <div ref={containerRef} className="h-full w-full relative">
        <AnimatePresence initial={false} custom={direction} mode="popLayout" onExitComplete={() => setIsAnimating(false)}>
          <motion.div
            key={videos[currentIndex].id}
            custom={direction}
            variants={slideVariants}
            initial="enter"
            animate="center"
            exit="exit"
            transition={{
              y: { type: "spring", stiffness: 300, damping: 30 },
              opacity: { duration: 0.2 },
            }}
            className="absolute inset-0"
          >
            <ShortCard
              video={videos[currentIndex]}
              isVisible={true}
              onLikeUpdate={handleLikeUpdate}
              onTradePress={handleTradePress}
            />
          </motion.div>
        </AnimatePresence>

        {visibleIndex + 1 < videos.length && (
          <link rel="preload" as="video" href={videos[visibleIndex + 1].video_url} />
        )}
      </div>

      {/* Position dots */}
      {videos.length > 1 && (
        <div className="absolute right-2 top-1/2 -translate-y-1/2 z-30 flex flex-col gap-1 pointer-events-none">
          {videos.map((_, idx) => {
            const dist = Math.abs(idx - visibleIndex);
            if (dist > 3) return null;
            return (
              <div
                key={idx}
                className={`rounded-full transition-all duration-300 ${
                  idx === visibleIndex
                    ? "h-4 w-1.5 bg-on-media"
                    : dist === 1
                    ? "h-2 w-1.5 bg-on-media/40"
                    : "h-1.5 w-1.5 bg-on-media/20"
                }`}
              />
            );
          })}
        </div>
      )}

      {/* Trade dialog */}
      <SelectItemDialog
        open={tradeDialogOpen}
        onClose={() => { setTradeDialogOpen(false); setPendingTradeVideo(null); }}
        onConfirm={handleProposalConfirm}
        targetItemName={pendingTradeVideo?.item?.name}
        loading={proposalLoading}
      />
    </div>
  );
};

export default Shorts;
