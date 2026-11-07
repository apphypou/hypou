import { firstGrapheme } from "@/lib/profileText";
import ProfileShareButton from "@/components/ProfileShareButton";
import LocationSearch from "@/components/LocationSearch";
import { GearSix as Settings, MapPin, PencilSimple as Pencil, PlusCircle, Camera, CircleNotch as Loader2, Trash as Trash2, Warning as AlertTriangle, NotePencil as Edit3, DotsThreeVertical, Star, CheckCircle as CheckCircle2, Pause, Play } from "@phosphor-icons/react";
import { useNavigate } from "react-router-dom";
import { useEffect, useState, useRef } from "react";
import ScreenLayout from "@/components/ScreenLayout";
import BottomNav from "@/components/BottomNav";
import GlassCard from "@/components/GlassCard";
import IconButton from "@/components/IconButton";
import { useProfile } from "@/hooks/useProfile";
import { useAuth } from "@/hooks/useAuth";
import { updateProfile, uploadAvatar } from "@/services/profileService";
import { getFavorites } from "@/services/favoriteService";
import { Sheet, SheetContent, SheetDescription, SheetHeader, SheetTitle } from "@/components/ui/sheet";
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
import { Input } from "@/components/ui/input";
import { Textarea } from "@/components/ui/textarea";
import { Skeleton } from "@/components/ui/skeleton";
import { Avatar, AvatarImage, AvatarFallback } from "@/components/ui/avatar";
import { DropdownMenu, DropdownMenuContent, DropdownMenuItem, DropdownMenuTrigger } from "@/components/ui/dropdown-menu";
import { useToast } from "@/hooks/use-toast";
import { supabase } from "@/integrations/supabase/client";
import { formatValue } from "@/lib/utils";
import { useQueryClient, useQuery } from "@tanstack/react-query";
import { softDeleteItem } from "@/services/itemService";
import { Capacitor } from "@capacitor/core";
import { pickAvatar } from "@/lib/nativeCamera";
import { useRealtimeInvalidate } from "@/hooks/useRealtimeInvalidate";
import MediaViewerDialog, { type MediaViewerItem } from "@/components/MediaViewerDialog";
import { useUserRatingsList } from "@/hooks/useRatings";
import { cdnThumb } from "@/lib/imageUrl";
import { createWishlistItem, deleteWishlistItem, getWishlistItems, updateWishlistItem, type WishlistInput } from "@/services/wishlistService";

const ProfileLoadError = ({ message, onRetry }: { message: string; onRetry: () => unknown }) => (
  <div role="alert" className="w-full rounded-2xl border border-destructive/30 p-4 text-base">
    <p>{message}</p>
    <button type="button" onClick={() => void onRetry()} className="app-button-secondary mt-3 min-h-11 px-4">
      Tentar novamente
    </button>
  </div>
);

const MeuPerfil = () => {
  const navigate = useNavigate();
  const { user } = useAuth();
  const { profile, items, stats, isLoading, isProfileError, isItemsLoading, isItemsError, isStatsLoading, isStatsError, refetchStats, refetchProfile, refetchItems } = useProfile();
  const { toast } = useToast();
  const queryClient = useQueryClient();

  // Edit profile state
  const [editOpen, setEditOpen] = useState(false);
  const [editName, setEditName] = useState("");
  const [editLocation, setEditLocation] = useState("");
  const [editCoordinates, setEditCoordinates] = useState<{ lat: number; lng: number } | null>(null);
  const [editBio, setEditBio] = useState("");
  const [saving, setSaving] = useState(false);
  const avatarInputRef = useRef<HTMLInputElement>(null);
  const [deleteItemId, setDeleteItemId] = useState<string | null>(null);
  const [mediaViewer, setMediaViewer] = useState<MediaViewerItem | null>(null);
  const [showRatings, setShowRatings] = useState(false);
  const { data: receivedRatings = [], isLoading: loadingRatings } = useUserRatingsList(showRatings ? user?.id : undefined);

  // Favorites
  const [profileTab, setProfileTab] = useState<"items" | "favorites" | "wishes">("items");
  const [showFavorites, setShowFavorites] = useState(false);
  const [showWishes, setShowWishes] = useState(false);
  const [wishSheetOpen, setWishSheetOpen] = useState(false);
  const [editingWish, setEditingWish] = useState<any>(null);
  const [wishName, setWishName] = useState("");
  const [wishDetails, setWishDetails] = useState("");
  const [savingWish, setSavingWish] = useState(false);
  const savingWishRef = useRef(false);
  const [wishError, setWishError] = useState<string | null>(null);
  useEffect(() => {
    if (!showFavorites) return;
    setProfileTab("favorites");
    setShowWishes(false);
  }, [showFavorites]);
  useRealtimeInvalidate(
    user
      ? [{ table: "favorites", filter: `user_id=eq.${user.id}`, invalidateKeys: [["my-favorites", user.id]] }]
      : [],
    !!user
  );
  const { data: favorites = [], isLoading: loadingFavorites, isError: favoritesFailed, refetch: refetchFavorites } = useQuery({
    queryKey: ["my-favorites", user?.id],
    queryFn: () => getFavorites(user!.id),
    enabled: !!user,
  });
  useRealtimeInvalidate(
    user
      ? [{ table: "wishlist_items", filter: `user_id=eq.${user.id}`, invalidateKeys: [["wishlist-items", user.id]] }]
      : [],
    !!user,
  );
  const { data: wishes = [], isLoading: loadingWishes, isError: wishesFailed, refetch: refetchWishes } = useQuery({
    queryKey: ["wishlist-items", user?.id],
    queryFn: () => getWishlistItems(user!.id),
    enabled: !!user,
  });

  const resetWishForm = () => {
    setEditingWish(null);
    setWishName("");
    setWishDetails("");
    setWishError(null);
  };

  const openWishForm = (wish?: any) => {
    setEditingWish(wish ?? null);
    setWishName(wish?.name ?? "");
    setWishDetails(wish?.details ?? "");
    setWishError(null);
    setWishSheetOpen(true);
  };

  const saveWish = async () => {
    if (savingWishRef.current) return;
    if (!user || wishName.trim().length < 2) {
      setWishError("Informe o produto com pelo menos 2 caracteres.");
      return;
    }
    const input: WishlistInput = {
      name: wishName.trim(),
      details: wishDetails.trim() || null,
    };
    savingWishRef.current = true;
    setSavingWish(true);
    setWishError(null);
    const controller = new AbortController();
    const timeout = window.setTimeout(() => controller.abort(), 15_000);
    try {
      if (editingWish) await updateWishlistItem(editingWish.id, input, controller.signal);
      else await createWishlistItem(user.id, input, controller.signal);
      queryClient.invalidateQueries({ queryKey: ["wishlist-items", user.id] });
      setWishSheetOpen(false);
      resetWishForm();
      toast({ title: editingWish ? "Desejo atualizado" : "Desejo adicionado" });
    } catch {
      setWishError("Não foi possível salvar. Tente novamente em instantes. Seus dados foram mantidos.");
    } finally {
      window.clearTimeout(timeout);
      savingWishRef.current = false;
      setSavingWish(false);
    }
  };

  const toggleWish = async (wish: any) => {
    try {
      await updateWishlistItem(wish.id, { is_active: !wish.is_active });
      queryClient.invalidateQueries({ queryKey: ["wishlist-items", user?.id] });
    } catch {
      toast({ title: "Não foi possível atualizar o aviso", variant: "destructive" });
    }
  };

  const removeWish = async (wishId: string) => {
    try {
      await deleteWishlistItem(wishId);
      queryClient.invalidateQueries({ queryKey: ["wishlist-items", user?.id] });
      toast({ title: "Desejo excluído" });
    } catch {
      toast({ title: "Não foi possível excluir o desejo", variant: "destructive" });
    }
  };

  const openEdit = () => {
    setEditName(profile?.display_name ?? "");
    setEditLocation(profile?.location ?? "");
    setEditCoordinates(profile?.latitude != null && profile?.longitude != null ? { lat: profile.latitude, lng: profile.longitude } : null);
    setEditBio(profile?.bio ?? "");
    setEditOpen(true);
  };

  const handleSaveProfile = async () => {
    if (!user) return;
    setSaving(true);
    try {
      await updateProfile(user.id, {
        display_name: editName,
        location: editLocation,
        latitude: editCoordinates?.lat ?? null,
        longitude: editCoordinates?.lng ?? null,
        bio: editBio,
      });
      await refetchProfile();
      setEditOpen(false);
      toast({ title: "Perfil atualizado!" });
    } catch {
      toast({ title: "Erro ao salvar", variant: "destructive" });
    } finally {
      setSaving(false);
    }
  };

  const handleAvatarChange = async (e?: React.ChangeEvent<HTMLInputElement>) => {
    if (!user || saving) return;
    const input = e?.currentTarget;
    const selectedFile = input?.files?.[0];
    if (input) input.value = "";
    setSaving(true);
    try {
      const picked = input ? null : await pickAvatar();
      if (picked) URL.revokeObjectURL(picked.previewUrl);
      const file = selectedFile ?? picked?.file;
      if (!file) return;
      const url = await uploadAvatar(user.id, file);
      await updateProfile(user.id, { avatar_url: url });
      await refetchProfile();
      toast({ title: "Foto atualizada!" });
    } catch {
      toast({ title: "Erro ao enviar foto", variant: "destructive" });
    } finally {
      setSaving(false);
    }
  };

  const handleDeleteItem = async (itemId: string) => {
    try {
      await softDeleteItem(itemId);
      await refetchItems();
      queryClient.invalidateQueries({ queryKey: ["my-items"] });
      queryClient.invalidateQueries({ queryKey: ["explore-focused-item", itemId] });
      queryClient.invalidateQueries({ queryKey: ["explore-items"] });
      queryClient.invalidateQueries({ queryKey: ["matches"] });
      toast({ title: "Item removido!" });
    } catch {
      toast({ title: "Erro ao remover item", variant: "destructive" });
    }
  };

  const ratingDisplay = stats?.rating
    ? `${stats.rating}★`
    : "--";

  const statsList = [
    { value: stats ? String(stats.totalTrades) : "--", label: "Trocas", highlight: false },
    { value: ratingDisplay, label: "avaliações", highlight: !!stats?.rating },
    { value: stats ? String(stats.totalProposals) : "--", label: "Propostas", highlight: false },
  ];

  if (isLoading || (isProfileError && !profile)) {
    return (
      <ScreenLayout>
        <header className="flex h-14 w-full shrink-0 items-center justify-between px-5">
          <h1 className="app-page-title">Perfil</h1>
          {!isLoading && <IconButton icon={Settings} size="sm" variant="ghost" aria-label="Configurações" onClick={() => navigate("/configuracoes")} />}
        </header>
        <main className="flex-1 w-full px-5 flex flex-col items-center gap-4 pt-8">
          {isLoading ? (
            <>
              <Skeleton className="h-32 w-32 rounded-full" />
              <Skeleton className="h-6 w-48" />
              <Skeleton className="h-4 w-32" />
              <div className="w-full grid grid-cols-3 gap-3 mt-4">
                <Skeleton className="h-20 rounded-2xl" />
                <Skeleton className="h-20 rounded-2xl" />
                <Skeleton className="h-20 rounded-2xl" />
              </div>
            </>
          ) : (
            <ProfileLoadError message="Não foi possível carregar seu perfil." onRetry={refetchProfile} />
          )}
        </main>
        <BottomNav activeTab="perfil" />
      </ScreenLayout>
    );
  }

  return (
    <ScreenLayout>
      <header className="flex h-14 w-full shrink-0 items-center justify-between px-5">
        <h1 className="app-page-title">Perfil</h1>
        <div className="flex items-center gap-1">{user && <ProfileShareButton userId={user.id} name={profile?.display_name} own />}<IconButton icon={Settings} size="sm" variant="ghost" aria-label="Configurações" onClick={() => navigate("/configuracoes")} /></div>
      </header>
      <main
        className="min-h-0 flex-1 w-full overflow-y-auto no-scrollbar pb-[calc(1.5rem+var(--safe-area-bottom))]"
        style={{ maskImage: "linear-gradient(to bottom, transparent, black 8px)", WebkitMaskImage: "linear-gradient(to bottom, transparent, black 8px)" }}
      >
        <div className="px-5 flex flex-col items-center">
          {/* Profile Section */}
          <div className="relative mt-2 mb-6 flex flex-col items-center text-center">
            <div className="relative mb-4">
              <div className="h-24 w-24 rounded-full p-0.5 border border-foreground/15 bg-background">
                <Avatar className="h-full w-full">
                  <AvatarImage alt="Foto de perfil" src={cdnThumb(profile?.avatar_url) || undefined} />
                  <AvatarFallback className="bg-secondary text-2xl font-semibold">
                    {(profile?.display_name || "Usuário").split(/\s+/).filter(Boolean).slice(0, 2).map((name) => firstGrapheme(name)).join("").toUpperCase()}
                  </AvatarFallback>
                </Avatar>
              </div>
              <button
                disabled={saving}
                onClick={() => Capacitor.getPlatform() === "ios" ? handleAvatarChange() : avatarInputRef.current?.click()}
                aria-label="Alterar foto de perfil"
                className="absolute -bottom-1 -right-2 h-11 w-11 rounded-full bg-card flex items-center justify-center border border-foreground/15"
              >
                <Camera className="h-4 w-4 text-foreground/80" />
              </button>
              <input ref={avatarInputRef} type="file" accept="image/*" className="hidden" onChange={handleAvatarChange} />
            </div>

            <h1 className="text-2xl font-bold text-foreground tracking-tight max-w-full break-words [overflow-wrap:anywhere] text-center mb-1">
              {profile?.display_name || "Sem nome"}
            </h1>
            {profile?.location && (
              <div className="flex items-center gap-1.5 text-foreground/65 text-sm mb-2">
                <MapPin className="h-4 w-4" />
                <span>{profile.location}</span>
              </div>
            )}
            {profile?.bio && (
              <p className="text-foreground/65 text-sm mb-4 max-w-xs break-words [overflow-wrap:anywhere]">{profile.bio}</p>
            )}

            <button
              onClick={openEdit}
              className="app-button-secondary mt-2"
            >
              <span className="text-sm font-semibold">
                Editar Perfil
              </span>
              <Pencil className="h-4 w-4 text-primary" />
            </button>
          </div>

          {/* Stats */}
          {isStatsError && <p role="alert" className="mb-2 text-sm text-muted-foreground">Não foi possível atualizar as estatísticas. <button type="button" onClick={() => void refetchStats()} className="inline-flex min-h-11 items-center text-primary underline">Tentar novamente</button></p>}
          <div className="mb-6 grid w-full grid-cols-3 divide-x divide-foreground/10 border-y border-foreground/10 py-4">
            {statsList.map((stat) => (
              <button
                key={stat.label}
                type="button"
                onClick={() => stat.label === "avaliações" && setShowRatings(true)}
                disabled={stat.label !== "avaliações"}
                className="flex min-h-12 flex-col items-center justify-center px-2 text-center"
              >
                <span className="mb-1 text-xl font-semibold tabular-nums text-foreground">
                  {isStatsLoading ? <Skeleton className="h-6 w-8" /> : stat.value}
                </span>
                <span
                  className="text-xs text-foreground/65"
                >
                  {stat.label}
                </span>
              </button>
            ))}
          </div>

          {/* ===== CADASTRAR NOVO ITEM (CTA central) ===== */}
          <button
            onClick={() => navigate("/novo-item")}
            className="app-button-primary w-full mb-6"
          >
            <PlusCircle className="h-5 w-5" />
            Cadastrar novo item
          </button>

          <div className="w-full flex flex-col gap-4">
            <div className="flex items-center gap-4 border-b border-foreground/10 px-1 overflow-x-auto no-scrollbar">
              <button
                type="button"
                onClick={() => {
                  setProfileTab("items");
                  setShowFavorites(false);
                  setShowWishes(false);
                }}
                className={`min-h-11 shrink-0 whitespace-nowrap border-b-2 pb-2 text-sm font-semibold transition-colors ${
                  profileTab === "items" ? "border-primary text-foreground" : "border-transparent text-foreground/65"
                }`}
              >
                Meus Itens
              </button>
              <button
                type="button"
                onClick={() => setShowFavorites(true)}
                className={`min-h-11 shrink-0 whitespace-nowrap border-b-2 pb-2 text-sm font-semibold transition-colors ${
                  profileTab === "favorites" ? "border-primary text-foreground" : "border-transparent text-foreground/65"
                }`}
              >
                Itens Salvos
              </button>
              <button
                type="button"
                onClick={() => {
                  setProfileTab("wishes");
                  setShowFavorites(false);
                  setShowWishes(true);
                }}
                className={`whitespace-nowrap min-h-11 shrink-0 whitespace-nowrap border-b-2 pb-2 text-sm font-semibold transition-colors ${
                  profileTab === "wishes" ? "border-primary text-foreground" : "border-transparent text-foreground/65"
                }`}
              >
                Meus desejos
              </button>
            </div>

            {showWishes ? (
              loadingWishes ? (
                <div className="space-y-3 pb-24">
                  <Skeleton className="h-28 rounded-2xl" />
                  <Skeleton className="h-28 rounded-2xl" />
                </div>
              ) : (
                <div className="space-y-3 pb-24">
                  <button
                    type="button"
                    onClick={() => openWishForm()}
                    className="app-button-secondary w-full"
                  >
                    <PlusCircle className="h-4 w-4" />
                    Adicionar desejo
                  </button>
                  {wishesFailed ? (
                    <ProfileLoadError message="Não foi possível carregar seus desejos." onRetry={refetchWishes} />
                  ) : wishes.length === 0 ? (
                    <GlassCard className="p-5 flex flex-col items-center gap-2.5 text-center">
                      <h3 className="text-base font-bold text-foreground">O que você procura?</h3>
                      <p className="text-muted-foreground text-sm max-w-[280px] leading-relaxed">
                        Adicione um desejo e avisaremos quando ele aparecer no Hypou.
                      </p>
                    </GlassCard>
                  ) : wishes.map((wish: any) => (
                    <GlassCard key={wish.id} className="p-4">
                      <div className="flex items-start justify-between gap-3">
                        <div className="min-w-0">
                          <h3 className="text-base font-bold text-foreground truncate">{wish.name}</h3>
                          {[wish.category, wish.brand_model].filter(Boolean).length > 0 && (
                            <p className="mt-1 text-xs text-foreground/65 truncate">{[wish.category, wish.brand_model].filter(Boolean).join(" · ")}</p>
                          )}
                          {wish.details && <p className="mt-1 text-xs text-foreground/65 line-clamp-2 break-words [overflow-wrap:anywhere]">{wish.details}</p>}
                        </div>
                        <span className={`shrink-0 rounded-full px-2 py-1 text-xs font-bold ${wish.is_active ? "bg-primary/10 text-primary" : "bg-muted text-muted-foreground"}`}>
                          {wish.is_active ? "Aviso ativo" : "Pausado"}
                        </span>
                      </div>
                      <div className="mt-4 flex gap-2">
                        <button type="button" onClick={() => openWishForm(wish)} className="app-button-secondary min-h-11 flex-1 px-2 py-2 text-xs">Editar</button>
                        <button type="button" onClick={() => toggleWish(wish)} className="app-button-secondary min-h-11 flex-1 px-2 py-2 text-xs">
                          {wish.is_active ? <><Pause className="mr-1 inline h-3.5 w-3.5" />Pausar aviso</> : <><Play className="mr-1 inline h-3.5 w-3.5" />Ativar aviso</>}
                        </button>
                        <button type="button" aria-label="Excluir desejo" onClick={() => removeWish(wish.id)} className="app-icon-button text-destructive"><Trash2 className="h-4 w-4" /></button>
                      </div>
                    </GlassCard>
                  ))}
                </div>
              )
            ) : showFavorites ? (
              loadingFavorites ? (
                <div className="space-y-3 pb-24">
                  <Skeleton className="h-28 rounded-2xl" />
                  <Skeleton className="h-28 rounded-2xl" />
                </div>
              ) : favoritesFailed && favorites.length === 0 ? (
                <div className="pb-24"><ProfileLoadError message="Não foi possível carregar seus itens salvos." onRetry={refetchFavorites} /></div>
              ) : favorites.length === 0 ? (
                <GlassCard className="mb-24 p-5 flex flex-col items-center gap-2.5 text-center">
                  <h3 className="text-base font-bold text-foreground">Nenhum item salvo</h3>
                  <p className="text-muted-foreground text-sm max-w-[280px] leading-relaxed">
                    Salve itens no Explorar para voltar a eles depois.
                  </p>
                </GlassCard>
              ) : (
                <div className="space-y-3 pb-24">
                  {favorites.map((item: any) => {
                    const mainImage = [...(item.item_images || [])].sort((a: any, b: any) => a.position - b.position)[0];
                    return (
                      <GlassCard
                        key={item.id}
                        hoverable
                        onClick={() => navigate("/explorar", { state: { focusedItem: item } })}
                        className="p-3 flex gap-4 active:scale-[0.99] cursor-pointer"
                      >
                        <div className="h-20 w-20 flex-shrink-0 rounded-xl overflow-hidden bg-muted border border-foreground/10">
                          {mainImage ? (
                            <img alt={item.name} className="w-full h-full object-cover" src={cdnThumb(mainImage.image_url)} draggable={false} />
                          ) : (
                            <div className="w-full h-full flex items-center justify-center text-foreground/20 text-xs">Sem foto</div>
                          )}
                        </div>
                        <div className="min-w-0 flex-1 flex flex-col justify-center gap-1">
                          <span className="text-xs font-medium text-foreground/65">{item.category}</span>
                          <h3 className="text-base font-bold text-foreground leading-tight truncate">{item.name}</h3>
                          <span className="text-xs text-foreground/65 truncate">{item.profiles?.display_name || "Usuário"}</span>
                          <span className="text-foreground text-sm font-semibold">{formatValue(item.market_value)}</span>
                            {item.stock_quantity > 1 && <span className="text-xs text-muted-foreground">{item.available_quantity} disponíveis · {item.reserved_quantity} reservadas</span>}
                        </div>
                      </GlassCard>
                    );
                  })}
                </div>
              )
            ) : isItemsLoading ? (
                <div className="space-y-3 pb-24">
                  <Skeleton className="h-28 rounded-2xl" />
                  <Skeleton className="h-28 rounded-2xl" />
                </div>
            ) : isItemsError && items.length === 0 ? (
                <div className="pb-24"><ProfileLoadError message="Não foi possível carregar seus itens." onRetry={refetchItems} /></div>
            ) : items.length === 0 ? (
                <GlassCard className="mb-24 p-5 flex flex-col items-center gap-2.5 text-center">
                  <h3 className="text-base font-bold text-foreground">Seu primeiro item muda tudo</h3>
                  <p className="text-muted-foreground text-sm max-w-[280px] leading-relaxed">
                    Cadastre algo parado em casa para aparecer no Explorar e receber propostas.
                  </p>
                </GlassCard>
            ) : (
                <div className="space-y-3 pb-24">
                  {items.map((item: any) => {
                    const mainImage = item.item_images?.sort((a: any, b: any) => a.position - b.position)[0];
                    return (
                      <GlassCard
                        key={item.id}
                        hoverable
                        onClick={() => navigate(`/editar-item/${item.id}`)}
                        className="p-3 flex gap-4 active:scale-[0.99] cursor-pointer relative"
                      >
                        {item.is_traded && (
                          <div className="absolute left-3 top-3 z-20 flex items-center gap-1 rounded-full bg-emerald-400 px-2.5 py-1 text-xs font-bold uppercase tracking-wider text-black shadow-lg">
                            <CheckCircle2 className="h-3.5 w-3.5" />
                            Trocado
                          </div>
                        )}
                        <button
                          type="button"
                          onClick={(e) => {
                            e.stopPropagation();
                            navigate(`/editar-item/${item.id}`);
                          }}
                          className="h-20 w-20 flex-shrink-0 rounded-xl overflow-hidden bg-muted border border-foreground/10"
                        >
                          {mainImage ? (
                            <img
                              alt={item.name}
                              className="w-full h-full object-cover"
                              src={cdnThumb(mainImage.image_url)}
                              draggable={false}
                            />
                          ) : (
                            <div className="w-full h-full flex items-center justify-center text-foreground/20 text-xs">
                              Sem foto
                            </div>
                          )}
                        </button>
                        <div className="min-w-0 flex-1 flex flex-col justify-center gap-1">
                          <div className="flex flex-wrap items-center gap-2 pr-10">
                            <span className="text-xs font-medium text-foreground/65">{item.category}</span>
                            {item.status === "pending_moderation" && <span className="text-xs font-bold text-amber-400">EM ANÁLISE</span>}
                            {item.status === "rejected" && <span className="text-xs font-bold text-destructive">NÃO APROVADO</span>}
                          </div>
                          <h3 className="text-base font-semibold text-foreground leading-snug line-clamp-2 break-words [overflow-wrap:anywhere]">{item.name}</h3>
                          <div className="mt-1 flex flex-wrap items-baseline gap-x-2 gap-y-1">
                            <span className="text-foreground/65 text-xs">Valor de mercado</span>
                            <span className="text-foreground text-sm font-semibold">{formatValue(item.market_value)}</span>
                            {item.stock_quantity > 1 && <span className="text-xs text-muted-foreground">{item.available_quantity} disponíveis · {item.reserved_quantity} reservadas</span>}
                          </div>
                        </div>
                        <DropdownMenu>
                          <DropdownMenuTrigger asChild>
                            <button
                              type="button"
                              aria-label={`Opções para ${item.name}`}
                              onClick={(event) => event.stopPropagation()}
                              className="absolute right-2 top-2 z-10 flex h-11 w-11 items-center justify-center rounded-full text-foreground/70 hover:bg-foreground/10 hover:text-foreground"
                            >
                              <DotsThreeVertical className="h-5 w-5" weight="bold" />
                            </button>
                          </DropdownMenuTrigger>
                          <DropdownMenuContent
                            align="end"
                            onClick={(event) => event.stopPropagation()}
                            className="border-foreground/10 bg-card"
                          >
                            <DropdownMenuItem onSelect={() => navigate(`/editar-item/${item.id}`)} className="min-h-11 gap-2 text-foreground">
                              <Edit3 className="h-4 w-4" /> Editar item
                            </DropdownMenuItem>
                            <DropdownMenuItem
                              onSelect={() => setDeleteItemId(item.id)}
                              onPointerUp={(event) => {
                                if (event.pointerType === "touch") {
                                  event.preventDefault();
                                  event.currentTarget.click();
                                }
                              }}
                              className="min-h-11 gap-2 text-destructive focus:text-destructive"
                            >
                              <Trash2 className="h-4 w-4" /> Excluir item
                            </DropdownMenuItem>
                          </DropdownMenuContent>
                        </DropdownMenu>
                      </GlassCard>
                    );
                  })}
                </div>
            )}
          </div>
        </div>
      </main>

      <BottomNav activeTab="perfil" />
      <MediaViewerDialog media={mediaViewer} onOpenChange={(open) => !open && setMediaViewer(null)} />

      <Sheet open={showRatings} onOpenChange={setShowRatings}>
        <SheetContent side="bottom" className="max-h-[78dvh] rounded-t-[2rem] border-foreground/10 bg-background px-5 pb-[calc(env(safe-area-inset-bottom)+1.25rem)]">
          <SheetHeader className="mb-4 text-left">
            <SheetTitle>Avaliações recebidas</SheetTitle>
          </SheetHeader>
          <div className="space-y-3 overflow-y-auto pb-4">
            {loadingRatings ? (
              <p className="py-8 text-center text-sm text-muted-foreground">Carregando avaliações...</p>
            ) : receivedRatings.length === 0 ? (
              <p className="py-8 text-center text-sm text-muted-foreground">Você ainda não recebeu avaliações.</p>
            ) : (
              receivedRatings.map((rating) => (
                <div key={rating.id} className="rounded-2xl border border-foreground/10 bg-card p-4">
                  <div className="flex items-center justify-between gap-3">
                    <span className="font-semibold text-foreground">{rating.rater?.display_name || "Usuário"}</span>
                    <span className="flex items-center gap-1 text-sm font-bold text-primary">
                      {rating.score.toFixed(1)} <Star weight="fill" className="h-4 w-4" />
                    </span>
                  </div>
                  {rating.comment && <p className="mt-2 text-sm text-muted-foreground">{rating.comment}</p>}
                  {rating.rater_item?.name && (
                    <p className="mt-3 text-xs text-muted-foreground">Troca envolvendo {rating.rater_item.name}</p>
                  )}
                </div>
              ))
            )}
          </div>
        </SheetContent>
      </Sheet>

      <Sheet open={wishSheetOpen} onOpenChange={(open) => {
        if (savingWishRef.current) return;
        setWishSheetOpen(open);
        if (!open) resetWishForm();
      }}>
        <SheetContent side="bottom" className="max-h-[82dvh] overflow-y-auto rounded-t-3xl border-t border-foreground/10 bg-background px-6 pb-[calc(env(safe-area-inset-bottom)+1.5rem)]">
          <SheetHeader className="mb-6">
            <SheetTitle className="text-foreground text-lg font-bold">{editingWish ? "Editar desejo" : "Novo desejo"}</SheetTitle>
            <SheetDescription>Avisaremos quando um produto parecido aparecer.</SheetDescription>
          </SheetHeader>
          <form onSubmit={(event) => { event.preventDefault(); void saveWish(); }} className="flex flex-col gap-4">
            <div>
              <label htmlFor="wish-name" className="mb-1.5 block text-sm font-medium text-foreground/80">O que você procura?</label>
              <Input id="wish-name" value={wishName} onChange={(event) => setWishName(event.target.value)} disabled={savingWish} minLength={2} maxLength={120} required placeholder="Ex.: iPhone 15" className="app-field" />
            </div>
            <div>
              <label htmlFor="wish-details" className="mb-1.5 block text-sm font-medium text-foreground/80">Detalhes (opcional)</label>
              <Textarea id="wish-details" value={wishDetails} onChange={(event) => setWishDetails(event.target.value)} disabled={savingWish} maxLength={500} rows={2} placeholder="Ex.: 256 GB, preto, em bom estado" className="resize-none app-field" />
            </div>
            {wishError && <p role="alert" className="text-sm text-destructive">{wishError}</p>}
            <button
              type="submit"
              disabled={savingWish || wishName.trim().length < 2}
              className="app-button-primary mt-2 w-full"
            >
              {savingWish && <Loader2 className="h-4 w-4 animate-spin" />}
              {savingWish ? "Salvando..." : editingWish ? "Salvar desejo" : "Adicionar desejo"}
            </button>
          </form>
        </SheetContent>
      </Sheet>

      {/* Edit Profile Sheet */}
      <Sheet open={editOpen} onOpenChange={setEditOpen}>
        <SheetContent side="bottom" className="bg-background border-t border-foreground/10 rounded-t-3xl px-6 pb-8">
          <SheetHeader className="mb-6">
            <SheetTitle className="text-foreground text-lg font-bold">Editar Perfil</SheetTitle>
          </SheetHeader>
          <div className="flex flex-col gap-4">
            <div>
              <label className="app-label">Nome</label>
              <Input maxLength={80} value={editName} onChange={(e) => setEditName(e.target.value)} placeholder="Seu nome" className="app-field" />
            </div>
            <div>
              <label className="app-label">Localização</label>
              <LocationSearch value={editLocation} onChange={(value) => { setEditLocation(value); setEditCoordinates(null); }} onSelect={(_, coords) => setEditCoordinates(coords)} />
            </div>
            <div>
              <label className="app-label">Bio</label>
              <Textarea maxLength={500} value={editBio} onChange={(e) => setEditBio(e.target.value)} placeholder="Conte um pouco sobre você..." rows={3} className="app-field resize-none" />
            </div>
            <button
              onClick={handleSaveProfile}
              disabled={saving}
              className="app-button-primary mt-2 w-full"
            >
              {saving && <Loader2 className="h-4 w-4 animate-spin" />}
              Salvar
            </button>
          </div>
        </SheetContent>
      </Sheet>

      {/* Delete Confirmation Dialog */}
      <AlertDialog open={!!deleteItemId} onOpenChange={(open) => !open && setDeleteItemId(null)}>
        <AlertDialogContent className="bg-background border-foreground/10">
          <AlertDialogHeader>
            <AlertDialogTitle className="flex items-center gap-2">
              <AlertTriangle className="h-5 w-5 text-destructive" />
              Remover Item
            </AlertDialogTitle>
            <AlertDialogDescription>
              Tem certeza que deseja remover este item? Ele sairá do Explorar e as propostas em aberto serão encerradas. As fotos continuarão no histórico das negociações.
            </AlertDialogDescription>
          </AlertDialogHeader>
          <AlertDialogFooter>
            <AlertDialogCancel>Cancelar</AlertDialogCancel>
            <AlertDialogAction
              onClick={() => {
                if (deleteItemId) {
                  handleDeleteItem(deleteItemId);
                  setDeleteItemId(null);
                }
              }}
              className="bg-destructive text-destructive-foreground hover:bg-destructive/90"
            >
              Remover
            </AlertDialogAction>
          </AlertDialogFooter>
        </AlertDialogContent>
      </AlertDialog>
    </ScreenLayout>
  );
};

export default MeuPerfil;
