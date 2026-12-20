import { getProfileCompletedTrades } from "@/services/profileService";
import { firstGrapheme } from "@/lib/profileText";
import ProfileShareButton from "@/components/ProfileShareButton";
import { ArrowLeft, MapPin, Star, Prohibit as Ban, DotsThreeVertical as MoreVertical, Flag, CircleNotch as Loader2, ArrowsClockwise as Repeat, ArrowsLeftRight as ArrowLeftRight } from "@phosphor-icons/react";
import { useParams, useNavigate } from "react-router-dom";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { supabase } from "@/integrations/supabase/client";
import { formatValue, getErrorMessage } from "@/lib/utils";
import ScreenLayout from "@/components/ScreenLayout";
import GlassCard from "@/components/GlassCard";
import { SkeletonProfile, SkeletonItemCard } from "@/components/SkeletonCard";
import { useUserRating, useUserRatingsList } from "@/hooks/useRatings";
import { useAuth } from "@/hooks/useAuth";
import { blockUser } from "@/services/reportService";
import { createReport } from "@/services/reportService";
import { toast } from "@/hooks/use-toast";
import { useState } from "react";
import { flushSync } from "react-dom";
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuTrigger,
} from "@/components/ui/dropdown-menu";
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
import {
  Dialog,
  DialogContent,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { Textarea } from "@/components/ui/textarea";
import { getProfileWishlist } from "@/services/wishlistService";
import { hideBlockedListings } from "@/lib/blockedListingsCache";
const PerfilUsuario = () => {
  const { userId } = useParams<{ userId: string }>();
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const { user } = useAuth();
  const { data: rating, isError: ratingSummaryError, refetch: retryRatingSummary } = useUserRating(userId);
  const {
    data: ratingsList = [], isLoading: loadingRatings, isError: ratingsError,
    isFetchNextPageError: ratingsPageError, hasNextPage: hasMoreRatings,
    isFetching: fetchingRatings, fetchNextPage: loadRatingsPage, refetch: retryRatings,
  } = useUserRatingsList(userId);
  const ratingCount = rating === null ? 0 : rating?.count;
  const { data: completedTrades } = useQuery({
    queryKey: ["user-completed-trades", userId, user?.id],
    queryFn: () => getProfileCompletedTrades(userId!),
    enabled: !!userId && !!user,
  });
  const [blockConfirmOpen, setBlockConfirmOpen] = useState(false);
  const [blocking, setBlocking] = useState(false);
  const [blockConfirmed, setBlockConfirmed] = useState(false);
  const [reportOpen, setReportOpen] = useState(false);
  const [reportReason, setReportReason] = useState("");
  const [reportDesc, setReportDesc] = useState("");
  const [reporting, setReporting] = useState(false);

  const isOwnProfile = user?.id === userId;

  const handleBlock = async () => {
    if (!user || !userId) return;
    setBlocking(true);
    try {
      await blockUser(user.id, userId);
      await hideBlockedListings(queryClient, user.id, userId);
      toast({ title: "Usuário bloqueado 🚫", description: "Você não verá mais itens deste usuário." });
      // The exit animation retains this screen after back navigation starts.
      flushSync(() => {
        setBlockConfirmed(true);
        setBlockConfirmOpen(false);
      });
      navigate(-1);
    } catch {
      toast({ title: "Erro ao bloquear", variant: "destructive" });
    } finally {
      setBlocking(false);
    }
  };

  const handleReport = async () => {
    if (!user || !userId || !reportReason) return;
    setReporting(true);
    try {
      await createReport(user.id, userId, reportReason, reportDesc || undefined);
      toast({ title: "Denúncia enviada", description: "Vamos analisar o caso." });
      setReportOpen(false);
      setReportReason("");
      setReportDesc("");
    } catch (error) {
      toast({ title: "Erro ao enviar denúncia", description: getErrorMessage(error, "Não foi possível confirmar o envio. Tente novamente."), variant: "destructive" });
    } finally {
      setReporting(false);
    }
  };

  const {
    data: profile, isFetching: fetchingProfile, isFetchedAfterMount,
    isError: profileFailed, refetch: retryProfile,
  } = useQuery({
    queryKey: ["user-profile", userId, user?.id],
    queryFn: async () => {
      const { data, error } = await supabase
        .from("public_profiles" as any)
        .select("user_id, display_name, avatar_url, bio, location")
        .eq("user_id", userId!)
        .single();
      if (error?.code === "PGRST116") return null;
      if (error) throw error;
      return data as any;
    },
    enabled: !!userId && !!user,
    staleTime: 0,
    refetchOnMount: "always",
  });

  const { data: items = [], isLoading: loadingItems } = useQuery({
    queryKey: ["user-items", userId],
    queryFn: async () => {
      const { data, error } = await supabase
        .from("items")
        .select("id, name, market_value, stock_quantity, available_quantity, category, location, item_images (image_url, position)")
        .eq("user_id", userId!)
        .eq("status", "active").gt("available_quantity",0)
        .order("created_at", { ascending: false });
      if (error) throw error;
      return data || [];
    },
    enabled: !!userId,
  });

  // Profile visibility can change through blocking while the cached listings remain fresh.
  const canShowProfile = !blockConfirmed && !!profile && isFetchedAfterMount && !fetchingProfile && !profileFailed;
  const isLoading = !profileFailed && (fetchingProfile || !isFetchedAfterMount || (canShowProfile && loadingItems));
  const { data: wishes = [], isLoading: loadingWishes, isError: wishesFailed, refetch: refetchWishes } = useQuery({
    queryKey: ["profile-wishlist", userId, user?.id],
    queryFn: () => getProfileWishlist(userId!),
    enabled: !!userId && !!user,
  });

  return (
    <ScreenLayout>
      {/* Header */}
      <header className="app-header">
        <button
          aria-label="Voltar"
          onClick={() => navigate(-1)}
          className="h-11 w-11 flex items-center justify-center rounded-full text-foreground/60 hover:text-foreground hover:bg-foreground/10 transition-all"
        >
          <ArrowLeft className="h-5 w-5" />
        </button>
        <h1 className="text-foreground text-lg font-bold tracking-tight flex-1">Perfil</h1>
        {userId && canShowProfile && <ProfileShareButton userId={userId} name={profile.display_name} own={isOwnProfile} />}
        {canShowProfile && !isOwnProfile && user && (
          <DropdownMenu>
            <DropdownMenuTrigger asChild>
              <button aria-label="Opções do perfil" className="h-11 w-11 flex items-center justify-center rounded-full text-foreground/65 hover:text-foreground hover:bg-foreground/10 transition-all">
                <MoreVertical className="h-5 w-5" />
              </button>
            </DropdownMenuTrigger>
            <DropdownMenuContent align="end" className="bg-card border-foreground/10">
              <DropdownMenuItem onClick={() => setReportOpen(true)} className="text-foreground gap-2">
                <Flag className="h-4 w-4" />
                Denunciar
              </DropdownMenuItem>
              <DropdownMenuItem onClick={() => setBlockConfirmOpen(true)} className="text-destructive gap-2 focus:text-destructive">
                <Ban className="h-4 w-4" />
                Bloquear
              </DropdownMenuItem>
            </DropdownMenuContent>
          </DropdownMenu>
        )}
      </header>

      <main className="relative flex-1 w-full px-5 overflow-y-auto no-scrollbar z-10 pb-28">
        {isLoading ? (
          <div className="flex flex-col gap-6 py-4 items-center">
            <SkeletonProfile />
            <div className="w-full space-y-3 mt-6">
              <SkeletonItemCard />
              <SkeletonItemCard />
            </div>
          </div>
        ) : profileFailed ? (
          <div className="flex flex-col items-center justify-center gap-4 py-20 text-center">
            <h2 className="text-xl font-bold text-foreground">Não foi possível carregar o perfil</h2>
            <button type="button" onClick={() => void retryProfile()} className="app-button-secondary">
              Tentar novamente
            </button>
          </div>
        ) : !canShowProfile ? (
          <div className="flex flex-col items-center justify-center py-20 text-center">
            <span className="text-6xl mb-4">🤷</span>
            <h2 className="text-xl font-bold text-foreground mb-2">Usuário não encontrado</h2>
          </div>
        ) : (
          <>
            {/* Profile Card */}
            <div className="flex flex-col items-center text-center mb-8 mt-4">
              {profile.avatar_url ? (
                <img
                  src={profile.avatar_url}
                  alt={profile.display_name || ""}
                  className="h-24 w-24 rounded-full object-cover border border-foreground/15 mb-4"
                />
              ) : (
                <div className="h-24 w-24 rounded-full bg-card border border-foreground/15 flex items-center justify-center mb-4">
                  <span className="text-3xl font-bold text-foreground/30">
                    {firstGrapheme(profile.display_name || "?").toUpperCase()}
                  </span>
                </div>
              )}
              <h2 className="text-2xl font-bold text-foreground tracking-tight max-w-full break-words [overflow-wrap:anywhere] text-center">
                {profile.display_name || "Usuário"}
              </h2>
              {profile.location && (
                <div className="flex items-center gap-1 mt-1 text-foreground/65">
                  <MapPin className="h-3 w-3" />
                  <span className="text-xs">{profile.location}</span>
                </div>
              )}
              {profile.bio && (
                <p className="text-sm text-foreground/60 mt-3 max-w-xs break-words [overflow-wrap:anywhere] leading-relaxed">{profile.bio}</p>
              )}
              <div className="flex items-center gap-2 mt-3 flex-wrap justify-center">
                <div className="flex items-center gap-1.5 px-3 py-1.5 bg-primary/10 border border-primary/20 rounded-full">
                  <Star weight={rating ? "fill" : "regular"} className="h-4 w-4 text-primary" />
                  {rating ? (
                    <>
                      <span className="text-sm font-bold text-primary">{rating.average}</span>
                      <span className="text-xs text-muted-foreground">({rating.count})</span>
                    </>
                  ) : rating === null ? (
                    <span className="text-xs text-muted-foreground">Sem avaliações</span>
                  ) : ratingSummaryError ? (
                    <button type="button" onClick={() => void retryRatingSummary()} className="min-h-11 text-xs text-primary underline">
                      Tentar carregar resumo das avaliações
                    </button>
                  ) : (
                    <span className="text-xs text-muted-foreground">Carregando resumo…</span>
                  )}
                </div>
                <div className="flex items-center gap-1.5 px-3 py-1.5 bg-foreground/5 border border-foreground/10 rounded-full">
                  <Repeat className="h-4 w-4 text-primary" />
                  <span className="text-sm font-bold text-foreground">{completedTrades ?? "—"}</span>
                  <span className="text-xs text-muted-foreground">{completedTrades === 1 ? "troca" : "trocas"}</span>
                </div>
              </div>
            </div>

            {/* Items Section */}
            <div className="mb-4">
              <div className="flex items-center justify-between mb-4">
                <h3 className="app-section-title">
                  Anúncios Ativos
                </h3>
                <span className="text-primary text-xs font-semibold">
                  {items.length} item{items.length !== 1 ? "s" : ""}
                </span>
              </div>

              {items.length === 0 ? (
                <div className="flex flex-col items-center justify-center py-12 text-center">
                  <span className="text-4xl mb-3">📦</span>
                  <p className="text-muted-foreground text-sm">Nenhum item ativo no momento</p>
                </div>
              ) : (
                <div className="grid grid-cols-2 gap-3">
                  {items.map((item) => {
                    const image = item.item_images?.[0]?.image_url;
                    return (
                      <button
                        key={item.id}
                        type="button"
                        aria-label={`Ver anúncio: ${item.name}`}
                        onClick={() => navigate(`/explorar?item=${item.id}`)}
                        className="app-surface min-w-0 overflow-hidden text-left focus-visible:outline focus-visible:outline-2 focus-visible:outline-primary"
                      >
                        <div className="relative aspect-square w-full">
                          {image ? (
                            <img src={image} alt={item.name} className="w-full h-full object-cover" />
                          ) : (
                            <div className="w-full h-full bg-card flex items-center justify-center">
                              <span className="text-3xl">📦</span>
                            </div>
                          )}
                        </div>
                        <div className="p-3">
                          <p className="text-foreground font-bold text-sm truncate">{item.name}</p>
                          <p className="text-foreground text-sm font-semibold">{formatValue(item.market_value)}</p>
                          {item.category && (
                            <p className="text-foreground/65 text-xs mt-1">{item.category}</p>
                          )}
                        </div>
                      </button>
                    );
                  })}
                </div>
              )}
            </div>

            <section className="mt-8 mb-8" aria-label="Itens desejados">
              <h3 className="app-section-title mb-4">Itens desejados</h3>
              {!user ? (
                <p className="text-sm text-muted-foreground">Entre na sua conta para ver os itens desejados.</p>
              ) : loadingWishes ? (
                <SkeletonItemCard />
              ) : wishesFailed ? (
                <div role="alert" className="text-sm text-muted-foreground">
                  <p>Não foi possível carregar os itens desejados.</p>
                  <button type="button" onClick={() => void refetchWishes()} className="mt-2 font-semibold text-primary">Tentar novamente</button>
                </div>
              ) : wishes.length === 0 ? (
                <p className="text-sm text-muted-foreground">Nenhum desejo ativo no momento.</p>
              ) : (
                <GlassCard>
                  <ul className="divide-y divide-foreground/10 px-4">
                    {wishes.map((wish) => (
                      <li key={wish.id} className="py-4">
                        <h4 className="text-sm font-semibold text-foreground break-words">{wish.name}</h4>
                        {[wish.category, wish.brand_model].filter(Boolean).length > 0 && (
                          <p className="mt-1 text-xs text-foreground/65 break-words">{[wish.category, wish.brand_model].filter(Boolean).join(" · ")}</p>
                        )}
                        {wish.details && <p className="mt-1.5 text-sm leading-relaxed text-muted-foreground break-words">{wish.details}</p>}
                      </li>
                    ))}
                  </ul>
                </GlassCard>
              )}
            </section>

            {/* Comentários / Avaliações */}
            <div className="mb-4 mt-8">
              <div className="flex items-center justify-between mb-4">
                <h3 className="app-section-title">
                  Comentários
                </h3>
                {ratingCount !== undefined && (
                  <span className="text-primary text-xs font-semibold">
                    {ratingCount} avaliaç{ratingCount === 1 ? "ão" : "ões"}
                  </span>
                )}
              </div>

              {loadingRatings ? (
                <p className="text-muted-foreground text-sm">Carregando avaliações…</p>
              ) : ratingsError && ratingsList.length === 0 ? (
                <button type="button" onClick={() => void retryRatings()} className="app-button-secondary">
                  Tentar carregar avaliações novamente
                </button>
              ) : ratingsList.length === 0 ? (
                <div className="flex flex-col items-center justify-center py-10 text-center">
                  <Star className="h-8 w-8 text-foreground/20 mb-2" />
                  <p className="text-muted-foreground text-sm">Ainda sem comentários</p>
                </div>
              ) : (
                <div className="flex flex-col gap-3">
                  {ratingsList.map((r) => (
                    <GlassCard key={r.id} className="p-4">
                      <div className="flex items-start gap-3">
                        {r.rater?.avatar_url ? (
                          <img
                            src={r.rater.avatar_url}
                            alt={r.rater.display_name || ""}
                            className="h-10 w-10 rounded-full object-cover border border-foreground/10 shrink-0"
                          />
                        ) : (
                          <div className="h-10 w-10 rounded-full bg-foreground/5 border border-foreground/10 flex items-center justify-center shrink-0">
                            <span className="text-sm font-bold text-foreground/65">
                              {firstGrapheme(r.rater?.display_name || "?").toUpperCase()}
                            </span>
                          </div>
                        )}
                        <div className="flex-1 min-w-0">
                          <div className="flex items-center justify-between gap-2">
                            <p className="text-foreground font-semibold text-sm truncate">
                              {r.rater?.display_name || "Usuário"}
                            </p>
                            <div className="flex items-center gap-0.5 shrink-0">
                              {[1, 2, 3, 4, 5].map((n) => (
                                <Star
                                  key={n}
                                  weight={n <= r.score ? "fill" : "regular"}
                                  className={`h-3.5 w-3.5 ${
                                    n <= r.score ? "text-primary" : "text-foreground/20"
                                  }`}
                                />
                              ))}
                            </div>
                          </div>
                          <p className="text-foreground/65 text-xs mt-0.5">
                            {new Date(r.created_at).toLocaleDateString("pt-BR", {
                              day: "2-digit",
                              month: "short",
                              year: "numeric",
                            })}
                          </p>
                          {r.comment && (
                            <p className="text-foreground/80 text-sm mt-2 leading-relaxed">
                              {r.comment}
                            </p>
                          )}
                          {(r.rater_item || r.rated_item) && (
                            <div className="flex items-center gap-2 mt-3 p-2 rounded-xl bg-foreground/5 border border-foreground/10">
                              <div className="flex items-center gap-2 flex-1 min-w-0">
                                {r.rater_item?.image_url ? (
                                  <img src={r.rater_item.image_url} alt={r.rater_item.name} className="h-8 w-8 rounded-md object-cover shrink-0" />
                                ) : (
                                  <div className="h-8 w-8 rounded-md bg-foreground/10 shrink-0" />
                                )}
                                <span className="text-foreground/70 text-xs truncate">{r.rater_item?.name || "Item"}</span>
                              </div>
                              <ArrowLeftRight className="h-3.5 w-3.5 text-primary shrink-0" />
                              <div className="flex items-center gap-2 flex-1 min-w-0 justify-end">
                                <span className="text-foreground/70 text-xs truncate text-right">{r.rated_item?.name || "Item"}</span>
                                {r.rated_item?.image_url ? (
                                  <img src={r.rated_item.image_url} alt={r.rated_item.name} className="h-8 w-8 rounded-md object-cover shrink-0" />
                                ) : (
                                  <div className="h-8 w-8 rounded-md bg-foreground/10 shrink-0" />
                                )}
                              </div>
                            </div>
                          )}
                        </div>
                      </div>
                    </GlassCard>
                  ))}
                </div>
              )}
              {hasMoreRatings && (
                <button type="button" disabled={fetchingRatings} onClick={() => void loadRatingsPage({ cancelRefetch: false })} className="app-button-secondary mt-3 w-full">
                  {fetchingRatings ? "Carregando…" : ratingsPageError ? "Tentar carregar mais avaliações novamente" : "Carregar mais avaliações"}
                </button>
              )}
            </div>
          </>
        )}
      </main>

      {/* Block Confirm Dialog */}
      <AlertDialog open={blockConfirmOpen} onOpenChange={setBlockConfirmOpen}>
        <AlertDialogContent className="bg-card border-foreground/10">
          <AlertDialogHeader>
            <AlertDialogTitle className="flex items-center gap-2 text-foreground">
              <Ban className="h-5 w-5 text-destructive" />
              Bloquear Usuário
            </AlertDialogTitle>
            <AlertDialogDescription className="text-muted-foreground">
              Ao bloquear, você não verá mais itens deste usuário e ele não poderá interagir com os seus. Deseja continuar?
            </AlertDialogDescription>
          </AlertDialogHeader>
          <AlertDialogFooter>
            <AlertDialogCancel>Cancelar</AlertDialogCancel>
            <AlertDialogAction
              onClick={handleBlock}
              disabled={blocking}
              className="bg-destructive text-destructive-foreground hover:bg-destructive/90"
            >
              {blocking ? <Loader2 className="h-4 w-4 animate-spin" /> : "Bloquear"}
            </AlertDialogAction>
          </AlertDialogFooter>
        </AlertDialogContent>
      </AlertDialog>

      {/* Report Dialog */}
      <Dialog open={reportOpen} onOpenChange={setReportOpen}>
        <DialogContent className="bg-card border-foreground/10">
          <DialogHeader>
            <DialogTitle className="text-foreground flex items-center gap-2">
              <Flag className="h-5 w-5 text-destructive" />
              Denunciar Usuário
            </DialogTitle>
          </DialogHeader>
          <div className="flex flex-col gap-4 mt-2">
            <div>
              <p className="text-xs font-bold text-muted-foreground uppercase tracking-wider mb-2.5">Motivo</p>
              <div className="flex flex-wrap gap-2">
                {["Golpe", "Conteúdo impróprio", "Assédio", "Perfil falso", "Outro"].map((reason) => (
                  <button
                    key={reason}
                    onClick={() => setReportReason(reason)}
                      disabled={reporting}
                      className={`px-3.5 py-2 rounded-full text-xs font-semibold transition-all disabled:opacity-60 ${
                      reportReason === reason
                        ? "bg-primary text-primary-foreground shadow-[0_0_12px_hsl(var(--primary)/0.4)]"
                        : "bg-foreground/5 border border-foreground/10 text-foreground/70 hover:border-foreground/20 hover:text-foreground"
                    }`}
                  >
                    {reason}
                  </button>
                ))}
              </div>
            </div>
            <div>
              <p className="text-xs font-bold text-muted-foreground uppercase tracking-wider mb-2">Detalhes (opcional)</p>
              <Textarea
                value={reportDesc}
                onChange={(e) => setReportDesc(e.target.value)}
                disabled={reporting}
                placeholder="Descreva o que aconteceu..."
                rows={3}
                className="bg-foreground/5 border-foreground/10 resize-none focus:border-primary/50"
              />
            </div>
            <button
              onClick={handleReport}
              disabled={!reportReason || reporting}
              aria-busy={reporting}
              className="w-full py-3 rounded-full bg-destructive text-on-media font-bold text-sm uppercase tracking-wider disabled:opacity-30 flex items-center justify-center gap-2 hover:bg-destructive/90 transition-all"
            >
              {reporting && <Loader2 className="h-4 w-4 animate-spin" />}
              Enviar Denúncia
            </button>
          </div>
        </DialogContent>
      </Dialog>
    </ScreenLayout>
  );
};

export default PerfilUsuario;
