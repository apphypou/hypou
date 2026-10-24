import QuantityField from "@/components/QuantityField";
import { validQuantity } from "@/lib/inventory";
import { ArrowLeft, Camera, Plus, CircleNotch as Loader2, Check, Trash as Trash2, Warning as AlertTriangle, X, ChartLineUp, VideoCamera as Video } from "@phosphor-icons/react";
import { useState, useRef, useEffect } from "react";
import { useNavigate, useParams } from "react-router-dom";
import { useAuth } from "@/hooks/useAuth";
import { ItemModerationRejectedError, moderateItem, updateItem, uploadItemImage, getItemById, deleteItemImage, nextItemImagePosition, validateItemPrice } from "@/services/itemService";
import { deleteVideo, uploadVideo } from "@/services/videoService";
import { choosePhotosFromGallery, isNativePlatform, takePhoto } from "@/lib/nativeCamera";
import { supabase } from "@/integrations/supabase/client";
import {
  AlertDialog,
  AlertDialogContent,
  AlertDialogHeader,
  AlertDialogTitle,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogCancel,
  AlertDialogAction,
} from "@/components/ui/alert-dialog";
import { Sheet, SheetContent, SheetHeader, SheetTitle } from "@/components/ui/sheet";
import { useToast } from "@/hooks/use-toast";
import { useQueryClient, useQuery } from "@tanstack/react-query";
import ScreenLayout from "@/components/ScreenLayout";
import IconButton from "@/components/IconButton";
import TradeRangeCard from "@/components/TradeRangeCard";
import LocationSearch from "@/components/LocationSearch";
import { categories, conditions } from "@/constants/categories";
import MediaViewerDialog, { type MediaViewerItem } from "@/components/MediaViewerDialog";
import { FocalPointEditor } from "@/components/media/FocalPointEditor";
import { getErrorMessage } from "@/lib/utils";

const formatCurrency = (value: string): string => {
  const digits = value.replace(/\D/g, "");
  const number = parseInt(digits || "0", 10);
  return (number / 100).toLocaleString("pt-BR", { style: "currency", currency: "BRL" });
};

const parseCurrencyToCents = (formatted: string): number => {
  const digits = formatted.replace(/\D/g, "");
  return parseInt(digits || "0", 10);
};

const centsToFormatted = (cents: number): string => {
  if (!cents) return "";
  return (cents / 100).toLocaleString("pt-BR", { style: "currency", currency: "BRL" });
};

const formatCentsDisplay = (cents: number): string => {
  return (cents / 100).toLocaleString("pt-BR", { style: "currency", currency: "BRL" });
};

const EditarItem = () => {
  const { itemId } = useParams<{ itemId: string }>();
  const navigate = useNavigate();
  const { user } = useAuth();
  const { toast } = useToast();
  const queryClient = useQueryClient();
  const itemInputRef = useRef<HTMLInputElement>(null);
  const cameraInputRef = useRef<HTMLInputElement>(null);
  const videoInputRef = useRef<HTMLInputElement>(null);
  const videoCameraInputRef = useRef<HTMLInputElement>(null);
  const initializedItemId = useRef<string | null>(null);
  const [photoMenuOpen, setPhotoMenuOpen] = useState(false);
  const [videoMenuOpen, setVideoMenuOpen] = useState(false);

  const { data: item, isLoading } = useQuery({
    queryKey: ["item-detail", itemId],
    queryFn: () => getItemById(itemId!),
    enabled: !!itemId,
  });

  const aiConsent = true;
  const [itemName, setItemName] = useState("");
  const [itemValue, setItemValue] = useState("");
  const [stockQuantity, setStockQuantity] = useState(1);
  const [itemDesc, setItemDesc] = useState("");
  const [category, setCategory] = useState("");
  const [condition, setCondition] = useState("used");
  const [location, setLocation] = useState("");
  const [locationCoords, setLocationCoords] = useState<{ lat: number; lng: number } | null>(null);
  const [valorization, setValorization] = useState(15);
  const [devalorization, setDevalorization] = useState(10);
  const [existingImages, setExistingImages] = useState<any[]>([]);
  const [removedImageIds, setRemovedImageIds] = useState<string[]>([]);
  const [removedVideoId, setRemovedVideoId] = useState<string | null>(null);
  const [newPhotos, setNewPhotos] = useState<File[]>([]);
  const [newPreviews, setNewPreviews] = useState<string[]>([]);
  const [editingNewPhotoIndex, setEditingNewPhotoIndex] = useState<number | null>(null);
  const [saving, setSaving] = useState(false);
  const [validating, setValidating] = useState(false);
  const [suggestingPrice, setSuggestingPrice] = useState(false);
  const [videoFile, setVideoFile] = useState<File | null>(null);
  const [videoPreview, setVideoPreview] = useState<string | null>(null);
  const [existingVideo, setExistingVideo] = useState<any>(null);
  const [mediaViewer, setMediaViewer] = useState<MediaViewerItem | null>(null);
  const [priceAlert, setPriceAlert] = useState<{
    open: boolean;
    unavailable?: boolean;
    reason: string;
    suggestedMin: number;
    suggestedMax: number;
  }>({ open: false, reason: "", suggestedMin: 0, suggestedMax: 0 });

  useEffect(() => {
    if (item && initializedItemId.current !== item.id) {
      initializedItemId.current = item.id;
      setRemovedImageIds([]);
      setRemovedVideoId(null);
      setItemName(item.name);
      setItemValue(centsToFormatted(item.market_value));
      setStockQuantity(Math.max(1, item.stock_quantity ?? 1));
      setItemDesc(item.description || "");
      setCategory(item.category);
      setCondition(item.condition || "used");
      setLocation(item.location || "");
      setLocationCoords(item.latitude != null && item.longitude != null ? { lat: item.latitude, lng: item.longitude } : null);
      setValorization(item.margin_up);
      setDevalorization(item.margin_down);
      setExistingImages((item.item_images || []).sort((a: any, b: any) => a.position - b.position));
      // Fetch existing video
      Promise.resolve(supabase
        .from("item_videos")
        .select("id, video_url, thumbnail_url")
        .eq("item_id", item.id)
        .limit(1))
        .then(async ({ data, error }) => {
          if (error) throw error;
          const video = data?.[0];
          const preview = video ? { ...video, video_url: await previewItemMedia(video.video_url) } : null;
          if (initializedItemId.current === item.id) setExistingVideo(preview);
        }).catch(() => {
          toast({ title: "Não foi possível carregar o vídeo", variant: "destructive" });
        });
    }
  }, [item, toast]);

  const handleVideoSelect = (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    if (file.size > 50 * 1024 * 1024) {
      toast({ title: "Vídeo muito grande (máx. 50MB)", variant: "destructive" });
      return;
    }
    if (videoPreview) URL.revokeObjectURL(videoPreview);
    setVideoFile(file);
    setVideoPreview(URL.createObjectURL(file));
  };

  const removeVideo = () => {
    if (existingVideo) {
      setRemovedVideoId(existingVideo.id);
      setExistingVideo(null);
    }
    if (videoPreview) URL.revokeObjectURL(videoPreview);
    setVideoFile(null);
    setVideoPreview(null);
  };

  const totalImages = existingImages.length + newPhotos.length;
  const valueCents = parseCurrencyToCents(itemValue);
  const contentChanged = !!item && (itemName.trim() !== item.name || (itemDesc.trim() || null) !== (item.description || null)
    || category !== item.category || condition !== item.condition || (location.trim() || null) !== (item.location || null)
    || valueCents !== item.market_value || valorization !== item.margin_up || devalorization !== item.margin_down
    || newPhotos.length > 0 || removedImageIds.length > 0 || !!videoFile || !!removedVideoId);


  const addNewPhotoResults = (results: { file: File; previewUrl: string }[]) => {
    const photosToAdd = results.slice(0, Math.max(0, 10 - totalImages));
    if (photosToAdd.length === 0) return;
    const startIndex = newPhotos.length;
    setNewPhotos((prev) => [...prev, ...photosToAdd.map((r) => r.file)]);
    setNewPreviews((prev) => [...prev, ...photosToAdd.map((r) => r.previewUrl)]);
    setEditingNewPhotoIndex(startIndex);
  };

  const handleNewPhotos = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const files = Array.from(e.target.files || []);
    const maxNew = 10 - totalImages;
    const toAdd = files.slice(0, maxNew);
    addNewPhotoResults(toAdd.map((file) => ({ file, previewUrl: URL.createObjectURL(file) })));
    e.target.value = "";
  };

  const handleTakePhoto = async () => {
    setPhotoMenuOpen(false);
    if (isNativePlatform()) {
      const result = await takePhoto();
      if (result) addNewPhotoResults([result]);
      return;
    }
    cameraInputRef.current?.click();
  };

  const handleChoosePhotos = async () => {
    setPhotoMenuOpen(false);
    if (isNativePlatform()) {
      const results = await choosePhotosFromGallery({ multiple: true, maxFiles: 10 - totalImages });
      addNewPhotoResults(results);
      return;
    }
    itemInputRef.current?.click();
  };

  const handleRemoveExistingImage = (imageId: string) => {
    setRemovedImageIds((prev) => [...prev, imageId]);
    setExistingImages((prev) => prev.filter((img) => img.id !== imageId));
  };

  const handleCurrencyChange = (e: React.ChangeEvent<HTMLInputElement>) => {
    const raw = e.target.value.replace(/\D/g, "");
    if (raw.length > 10) return;
    setItemValue(raw ? formatCurrency(raw) : "");
  };

  const handleSuggestPrice = async () => {
    if (!itemName.trim() || !category || !condition) {
      toast({ title: "Preencha nome, categoria e condição primeiro", variant: "destructive" });
      return;
    }
    setSuggestingPrice(true);
    try {
      const result = await validateItemPrice(itemName.trim(), category, condition, 0, itemDesc.trim().slice(0, 2000) || undefined, aiConsent);
      if (result.suggestedMin > 0 && result.suggestedMax > 0) {
        const avg = Math.round((result.suggestedMin + result.suggestedMax) / 2);
        setItemValue(formatCurrency(String(avg)));
        toast({ title: "💡 Preço sugerido!", description: `Baseado em preços reais: ${formatCentsDisplay(result.suggestedMin)} — ${formatCentsDisplay(result.suggestedMax)}` });
      } else {
        toast({
          title: "Não foi possível sugerir um preço",
          description: result.reason || "Tente preencher manualmente.",
          variant: "destructive",
        });
      }
    } catch {
      toast({ title: "Erro ao buscar preço", variant: "destructive" });
    } finally {
      setSuggestingPrice(false);
    }
  };

  const saveItem = async () => {
    if (!user || !itemId) return;
    setSaving(true);
    try {
      if (!validQuantity(stockQuantity, Math.max(1, item?.reserved_quantity ?? 0))) throw new Error("Informe uma quantidade inteira de 1 a 9999, incluindo as unidades já reservadas.");
      await updateItem(itemId, {
        name: itemName.trim(),
        description: itemDesc.trim().slice(0, 5000) || null,
        category,
        condition,
        location: location.trim() || null,
          latitude: locationCoords?.lat ?? null,
          longitude: locationCoords?.lng ?? null,
        market_value: valueCents,
        stock_quantity: stockQuantity,
        ...(item?.status === "inactive" && item.stock_quantity === 0 ? { status: "pending_moderation" as const } : {}),
        margin_up: valorization,
        margin_down: devalorization,
      });

      for (let i = 0; i < newPhotos.length; i++) {
        const position = nextItemImagePosition(item?.item_images || existingImages) + i;
        await uploadItemImage(user.id, itemId, newPhotos[i], position);
      }

      if (videoFile) {
        const thumbnail = existingImages[0]?.image_url || null;
        await uploadVideo(user.id, itemId, videoFile, thumbnail);
      }

      // Persist removals only after Save, and after replacement uploads succeed.
      for (const imageId of removedImageIds) await deleteItemImage(imageId);
      setRemovedImageIds([]);
      if (removedVideoId && !videoFile) await deleteVideo(removedVideoId);
      setRemovedVideoId(null);

      if (((contentChanged || item?.status !== "active") && ["active", "rejected", "pending_moderation"].includes(item?.status || "") || (item?.stock_quantity === 0 && stockQuantity > 0 && item?.status === "inactive"))) {
        const moderation = await moderateItem(itemId, aiConsent);
        if (!moderation.approved && !moderation.queued) throw new ItemModerationRejectedError(moderation.reason);
      }

      await queryClient.refetchQueries({ queryKey: ["my-items", user.id], exact: true });
      queryClient.invalidateQueries({ queryKey: ["item-detail", itemId] });
      queryClient.invalidateQueries({ queryKey: ["shorts-feed"] });
      toast({ title: "Alterações salvas. Confira o status do anúncio." });
      navigate("/meu-perfil");
    } catch (err: any) {
      toast({
        title: err instanceof ItemModerationRejectedError ? "Anúncio não aprovado" : "Erro ao atualizar item",
        description: err instanceof ItemModerationRejectedError
          ? `${err.message} Corrija o anúncio e tente novamente.`
          : getErrorMessage(err, "O anúncio continuará fora do Explorar."),
        variant: "destructive",
      });
    } finally {
      setSaving(false);
    }
  };

  const handleSubmit = async () => {
    if (!validQuantity(stockQuantity, Math.max(1, item?.reserved_quantity ?? 0))) { toast({ title: "Informe uma quantidade inteira de 1 a 9999, incluindo as unidades já reservadas.", variant: "destructive" }); return; }
    if (!user || !itemId) return;
    const totalImgs = existingImages.length + newPhotos.length;
    if (totalImgs === 0) {
      toast({ title: "Adicione pelo menos uma foto", variant: "destructive" });
      return;
    }
    if (!itemName.trim()) {
      toast({ title: "Preencha o nome do item", variant: "destructive" });
      return;
    }
    if (!category) {
      toast({ title: "Selecione uma categoria", variant: "destructive" });
      return;
    }
    if (!condition) {
      toast({ title: "Selecione a condição do item", variant: "destructive" });
      return;
    }
    if (!Number.isSafeInteger(valueCents) || valueCents < 100 || valueCents > 2147483647) {
      toast({ title: "Informe um valor de R$ 1,00 a R$ 21.474.836,47", variant: "destructive" });
      return;
    }
    if (!location.trim()) {
      toast({ title: "Informe a localização", variant: "destructive" });
      return;
    }
    if (!itemDesc.trim()) {
      toast({ title: "Adicione uma descrição", variant: "destructive" });
      return;
    }

    if (!contentChanged && item?.status === "active") { await saveItem(); return; }
    setValidating(true);
    try {
      const validation = await validateItemPrice(itemName.trim(), category, condition, valueCents, undefined, aiConsent);
      if (validation.unavailable) {
        setPriceAlert({
          open: true,
          unavailable: true,
          reason: "Não conseguimos validar este preço agora. Confirme que ele reflete o mercado para prosseguir.",
          suggestedMin: 0,
          suggestedMax: 0,
        });
        setValidating(false);
        return;
      }
      if (!validation.valid) {
        setPriceAlert({
          open: true,
          unavailable: false,
          reason: validation.reason,
          suggestedMin: validation.suggestedMin,
          suggestedMax: validation.suggestedMax,
        });
        setValidating(false);
        return;
      }
    } catch {
      setPriceAlert({
        open: true,
        unavailable: true,
        reason: "Não conseguimos validar este preço agora. Confirme que ele reflete o mercado para prosseguir.",
        suggestedMin: 0,
        suggestedMax: 0,
      });
      setValidating(false);
      return;
    }
    setValidating(false);
    await saveItem();
  };

  const handleForceSubmit = async () => {
    setPriceAlert({ open: false, reason: "", suggestedMin: 0, suggestedMax: 0 });
    await saveItem();
  };

  const isSubmitting = saving || validating;

  if (isLoading) {
    return (
      <ScreenLayout refreshable={false}>
        <div className="flex-1 flex items-center justify-center">
          <Loader2 className="h-10 w-10 text-primary animate-spin" />
        </div>
      </ScreenLayout>
    );
  }

  return (
    <ScreenLayout refreshable={false}>
      <input ref={itemInputRef} type="file" accept="image/*" multiple className="hidden" onChange={handleNewPhotos} />
      <input ref={cameraInputRef} type="file" accept="image/*" capture="environment" className="hidden" onChange={handleNewPhotos} />
      <input ref={videoInputRef} type="file" accept="video/*" className="hidden" onChange={handleVideoSelect} />
      <input ref={videoCameraInputRef} type="file" accept="video/*" capture="environment" className="hidden" onChange={handleVideoSelect} />

      <Sheet open={photoMenuOpen} onOpenChange={setPhotoMenuOpen}>
        <SheetContent side="bottom" className="bg-card border-t border-foreground/10 rounded-t-3xl pb-8">
          <SheetHeader>
            <SheetTitle className="text-foreground text-center">Adicionar foto</SheetTitle>
          </SheetHeader>
          <div className="flex flex-col gap-3 mt-4">
            <button
              type="button"
              onClick={handleTakePhoto}
              className="app-button-primary w-full"
            >
              <Camera className="h-5 w-5" /> Tirar foto
            </button>
            <button
              type="button"
              onClick={handleChoosePhotos}
              className="app-button-secondary w-full"
            >
              <Plus className="h-5 w-5" /> Escolher da galeria
            </button>
          </div>
        </SheetContent>
      </Sheet>

      <Sheet open={videoMenuOpen} onOpenChange={setVideoMenuOpen}>
        <SheetContent side="bottom" className="bg-card border-t border-foreground/10 rounded-t-3xl pb-8">
          <SheetHeader>
            <SheetTitle className="text-foreground text-center">Adicionar vídeo</SheetTitle>
          </SheetHeader>
          <div className="flex flex-col gap-3 mt-4">
            <button
              type="button"
              onClick={() => { setVideoMenuOpen(false); videoCameraInputRef.current?.click(); }}
              className="app-button-primary w-full"
            >
              <Video className="h-5 w-5" /> Gravar vídeo
            </button>
            <button
              type="button"
              onClick={() => { setVideoMenuOpen(false); videoInputRef.current?.click(); }}
              className="app-button-secondary w-full"
            >
              <Plus className="h-5 w-5" /> Escolher da galeria
            </button>
          </div>
        </SheetContent>
      </Sheet>

      <AlertDialog open={priceAlert.open} onOpenChange={(open) => setPriceAlert((prev) => ({ ...prev, open }))}>
        <AlertDialogContent className="bg-card border-foreground/10">
          <AlertDialogHeader>
            <AlertDialogTitle className="flex items-center gap-2 text-foreground">
              <AlertTriangle className="h-5 w-5 text-yellow-500" />
              {priceAlert.unavailable ? "Consulta de preço indisponível" : "Valor fora da faixa sugerida"}
            </AlertDialogTitle>
            <AlertDialogDescription className="text-muted-foreground space-y-3">
              <span className="block">{priceAlert.reason}</span>
              {priceAlert.suggestedMin > 0 && priceAlert.suggestedMax > 0 && (
                <span className="block font-medium text-foreground/80">
                  Faixa sugerida: {formatCentsDisplay(priceAlert.suggestedMin)} — {formatCentsDisplay(priceAlert.suggestedMax)}
                </span>
              )}
            </AlertDialogDescription>
          </AlertDialogHeader>
          <AlertDialogFooter>
            <AlertDialogCancel className="bg-primary text-primary-foreground hover:bg-primary/90">
              {priceAlert.unavailable ? "Voltar ao anúncio" : "Corrigir valor"}
            </AlertDialogCancel>
            <AlertDialogAction
              onClick={handleForceSubmit}
              className="bg-card border border-foreground/10 text-foreground hover:bg-card/80"
            >
              Salvar mesmo assim
            </AlertDialogAction>
          </AlertDialogFooter>
        </AlertDialogContent>
      </AlertDialog>

      <header className="app-header">
        <IconButton icon={ArrowLeft} size="sm" aria-label="Voltar" onClick={() => navigate(-1)} />
        <span className="text-xl font-semibold tracking-tight text-foreground">Editar Item</span>
      </header>

      <main
        className="item-form-scroll flex-1 w-full px-5 overflow-y-auto no-scrollbar pb-[calc(7.5rem+var(--safe-area-bottom))]"
        style={{ WebkitOverflowScrolling: "touch", touchAction: "pan-y" }}
      >
        {/* Photos */}
        <div className="mb-6">
          <label className="app-label mb-3">
            Fotos do Item
          </label>
          <div className="flex gap-3 overflow-x-auto no-scrollbar px-1 pt-1">
            {existingImages.map((img) => (
              <div key={img.id} className="relative w-24 h-24 rounded-2xl shrink-0 border border-primary/30">
                <button
                  type="button"
                  onClick={() => setMediaViewer({ url: img.image_url, type: "image", alt: "Foto do item" })}
                  className="h-full w-full rounded-2xl"
                >
                  <img src={img.image_url} alt="Foto" className="w-full h-full object-cover rounded-2xl" />
                </button>
                <button
                  type="button"
                  onClick={() => handleRemoveExistingImage(img.id)}
                  aria-label="Remover foto"
                  className="absolute -top-1 -right-1 h-6 w-6 rounded-full bg-destructive flex items-center justify-center shadow-md z-10"
                >
                  <X className="h-3 w-3 text-destructive-foreground" />
                </button>
              </div>
            ))}
            {newPreviews.map((url, i) => (
              <div key={`new-${i}`} className="relative w-24 h-24 rounded-2xl shrink-0 border border-primary/30">
                <button
                  type="button"
                  onClick={() => setMediaViewer({ url, type: "image", alt: `Nova foto ${i + 1}` })}
                  className="h-full w-full rounded-2xl"
                >
                  <img src={url} alt={`Nova foto ${i + 1}`} className="w-full h-full object-cover rounded-2xl" />
                </button>
                <button
                  type="button"
                  onClick={() => {
                    URL.revokeObjectURL(newPreviews[i]);
                    setNewPhotos((prev) => prev.filter((_, idx) => idx !== i));
                    setNewPreviews((prev) => prev.filter((_, idx) => idx !== i));
                    setEditingNewPhotoIndex((current) => {
                      if (current === null) return null;
                      if (current === i) return null;
                      return current > i ? current - 1 : current;
                    });
                  }}
                  aria-label={`Remover nova foto ${i + 1}`}
                  className="absolute -top-1 -right-1 h-6 w-6 rounded-full bg-destructive flex items-center justify-center shadow-md z-10"
                >
                  <X className="h-3 w-3 text-destructive-foreground" />
                </button>
                <button
                  type="button"
                  onClick={() => setEditingNewPhotoIndex(i)}
                  className="absolute bottom-1 left-1 rounded-full bg-black/55 px-2 py-0.5 text-xs font-bold text-white backdrop-blur-md"
                >
                  Ajustar
                </button>
              </div>
            ))}
            {totalImages < 10 && (
              <button
                type="button"
                aria-label="Adicionar fotos"
                onClick={() => setPhotoMenuOpen(true)}
                className="w-24 h-24 rounded-2xl bg-card border border-foreground/10 border-dashed flex items-center justify-center shrink-0 cursor-pointer hover:bg-card/80 transition-all"
              >
                <Plus className="h-6 w-6 text-primary/50" />
              </button>
            )}
          </div>
        </div>

        {/* Video (optional) */}
        <div className="mb-6">
          <label className="app-label mb-3">
            Vídeo do item <span className="text-foreground/65 normal-case">(opcional)</span>
          </label>
          {videoPreview || existingVideo ? (
            <div className="relative w-full aspect-video rounded-2xl overflow-hidden border border-primary/30">
              <video
                src={videoPreview || existingVideo?.video_url}
                className="w-full h-full object-cover"
                controls
                preload="metadata"
              />
              <button
                type="button"
                onClick={() => setMediaViewer({ url: videoPreview || existingVideo?.video_url, type: "video", alt: "Vídeo do item" })}
                className="absolute bottom-2 left-2 rounded-full bg-black/45 px-3 py-1.5 text-xs font-bold text-white backdrop-blur-md"
              >
                Ver vídeo
              </button>
              <button
                type="button"
                onClick={removeVideo}
                aria-label="Remover vídeo"
                className="absolute top-2 right-2 h-8 w-8 rounded-full bg-destructive flex items-center justify-center shadow-md z-10"
              >
                <X className="h-4 w-4 text-destructive-foreground" />
              </button>
            </div>
          ) : (
            <button
              type="button"
              onClick={() => setVideoMenuOpen(true)}
              className="w-full py-4 rounded-2xl bg-card border border-foreground/10 border-dashed flex items-center justify-center gap-3 cursor-pointer hover:bg-card/80 transition-all"
            >
              <div className="h-10 w-10 rounded-full bg-secondary flex items-center justify-center">
                <Video className="h-5 w-5 text-primary/60" />
              </div>
              <div className="text-left">
                <span className="text-sm font-bold text-primary block">Adicionar vídeo</span>
                <span className="text-xs text-muted-foreground">Apenas 1 vídeo por item  ·  Até 50MB</span>
              </div>
            </button>
          )}
        </div>

        {/* Form */}
        <div className="flex flex-col gap-5 mb-6">
          <div>
            <label className="app-label">Nome do Item</label>
            <input
              type="text"
              value={itemName}
              onChange={(e) => setItemName(e.target.value)}
              placeholder="Ex: iPhone 14 Pro Max 256GB"
              maxLength={120}
              className="app-field"
            />
          </div>

          <div>
            <label className="app-label">Categoria</label>
            <div className="flex flex-wrap gap-2">
              {categories.map((cat) => (
                <button
                  key={cat.label}
                  onClick={() => setCategory(cat.label)}
                  className={`min-h-11 rounded-full px-3.5 py-2 text-sm font-medium transition-colors ${
                    category === cat.label
                      ? "bg-primary text-primary-foreground"
                      : "bg-card border border-foreground/10 text-foreground/60 hover:border-foreground/20"
                  }`}
                >
                  {cat.label}
                </button>
              ))}
            </div>
          </div>

          <div>
            <label className="app-label">Condição</label>
            <div className="flex flex-wrap gap-2">
              {conditions.map((c) => (
                <button
                  key={c.value}
                  onClick={() => setCondition(c.value)}
                  className={`min-h-11 rounded-full px-3.5 py-2 text-sm font-medium transition-colors ${
                    condition === c.value
                      ? "bg-primary text-primary-foreground"
                      : "bg-card border border-foreground/10 text-foreground/60 hover:border-foreground/20"
                  }`}
                >
                  {c.label}
                </button>
              ))}
            </div>
          </div>

          <div>
            <label className="app-label">Descrição</label>
            <textarea
              value={itemDesc}
              onChange={(e) => setItemDesc(e.target.value)}
              placeholder="Detalhes sobre tempo de uso, acessórios inclusos, etc..."
              rows={3}
              maxLength={5000}
              className="app-field resize-none"
            />
            <span className="text-xs text-muted-foreground mt-1 block text-right">{itemDesc.length}/5000</span>
          </div>

          <div className="relative z-30">
            <label className="app-label">Localização</label>
            <LocationSearch value={location} onChange={(value) => { setLocation(value); setLocationCoords(null); }} onSelect={(_, coords) => setLocationCoords(coords)} />
          </div>

          <QuantityField label="Quantidade em estoque" value={stockQuantity} onChange={setStockQuantity} min={Math.max(1, item?.reserved_quantity ?? 0)} description="Inclua as unidades reservadas no total. Unidades iguais deste item. O valor informado é por unidade. O saldo diminui quando a troca é concluída." />

          <div>
            <label className="app-label">Valor de mercado por unidade</label>
            <div className="flex gap-2">
              <input
                type="text"
                inputMode="numeric"
                value={itemValue}
                onChange={handleCurrencyChange}
                placeholder="R$ 0,00"
                className="app-field min-w-0 flex-1"
              />
              <button
                type="button"
                onClick={handleSuggestPrice}
                disabled={suggestingPrice || !itemName.trim() || !category}
                className="app-button-secondary shrink-0 px-3"
              >
                {suggestingPrice ? (
                  <Loader2 className="h-4 w-4 animate-spin" />
                ) : (
                  <ChartLineUp weight="bold" className="h-4 w-4" />
                )}
                Sugerir
              </button>
            </div>
          </div>
        </div>

        {/* Trade Range */}
        {valueCents > 0 && (
          <TradeRangeCard
            valueCents={valueCents}
            marginDown={devalorization}
            marginUp={valorization}
            onMarginDownChange={setDevalorization}
            onMarginUpChange={setValorization}
          />
        )}


      </main>

      <FocalPointEditor
        open={editingNewPhotoIndex !== null}
        imageFile={editingNewPhotoIndex !== null ? newPhotos[editingNewPhotoIndex] : null}
        imageUrl={editingNewPhotoIndex !== null ? newPreviews[editingNewPhotoIndex] : null}
        onClose={() => setEditingNewPhotoIndex(null)}
        onSave={(file) => {
          if (editingNewPhotoIndex !== null) {
            const index = editingNewPhotoIndex;
            const previewUrl = URL.createObjectURL(file);
            setNewPhotos((prev) => prev.map((photo, i) => (i === index ? file : photo)));
            setNewPreviews((prev) => prev.map((preview, i) => {
              if (i !== index) return preview;
              URL.revokeObjectURL(preview);
              return previewUrl;
            }));
          }
          setEditingNewPhotoIndex(null);
        }}
      />
      <MediaViewerDialog media={mediaViewer} onOpenChange={(open) => !open && setMediaViewer(null)} />

      {/* Submit */}
      <div className="item-form-submit keyboard-dismiss-on-input relative z-50 w-full px-5 pt-3 pb-[calc(0.5rem+var(--safe-area-bottom))] bg-background border-t border-foreground/10 shrink-0">
        <p className="mb-2 text-center text-xs text-muted-foreground">
          Não anuncie itens proibidos. Airsoft exige ponta laranja visível. <a href="/termos" className="underline">Ver regras</a>
        </p>
        <button
          onClick={handleSubmit}
          disabled={isSubmitting}
          className="app-button-primary w-full"
        >
          {validating ? (
            <><Loader2 className="h-5 w-5 animate-spin" /><span>Verificando valor...</span></>
          ) : saving ? (
            <Loader2 className="h-5 w-5 animate-spin" />
          ) : (
            <><Check className="h-5 w-5" /><span>Salvar Alterações</span></>
          )}
        </button>
      </div>
    </ScreenLayout>
  );
};

export default EditarItem;
import { previewItemMedia } from "@/services/itemMediaService";
