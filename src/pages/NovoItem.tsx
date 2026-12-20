import { clearDurableWriteAttempt, getDurableWriteAttempt, moveDurableWriteAttempt, readDurableWriteCheckpoint, writeDurableWriteCheckpoint } from "@/lib/writeAttempt";
import QuantityField from "@/components/QuantityField";
import { validQuantity } from "@/lib/inventory";
import { Camera, Plus, CircleNotch as Loader2, Check, Warning as AlertTriangle, X, ChartLineUp, VideoCamera as Video } from "@phosphor-icons/react";
import { useEffect, useState, useRef } from "react";
import { useNavigate } from "react-router-dom";
import { useAuth } from "@/hooks/useAuth";
import { createItem, deleteItemImagesFromPosition, ItemModerationRejectedError, moderateItem, updateItem, uploadItemImage, validateItemPrice } from "@/services/itemService";
import { deleteItemVideo, uploadVideo } from "@/services/videoService";
import {
  choosePhotosFromGallery,
  chooseVideoFromGallery,
  isNativePlatform,
  recordVideo,
  takePhoto,
  usesCameraGallery,
  type NativeMediaResult,
} from "@/lib/nativeCamera";
import { ensureWebCompatibleImage, hasVideoFrame, isHeicFile, UNREADABLE_VIDEO_MESSAGE, validateImageFile, validateVideoFile } from "@/lib/fileValidation";
import {
  createMediaTraceId,
  describeMediaFile,
  logMediaDiagnostic,
  logMediaError,
} from "@/lib/mediaDiagnostics";
import { getErrorMessage } from "@/lib/utils";
import { useToast } from "@/hooks/use-toast";
import { useQueryClient } from "@tanstack/react-query";
import ScreenLayout from "@/components/ScreenLayout";
import ItemFormBack from "@/components/ItemFormBack";
import TradeRangeCard from "@/components/TradeRangeCard";
import LocationSearch from "@/components/LocationSearch";
import PhotoSuccessHint from "@/components/PhotoSuccessHint";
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
import { FocalPointEditor } from "@/components/media/FocalPointEditor";
import MediaViewerDialog, { type MediaViewerItem } from "@/components/MediaViewerDialog";

import { categories, conditions } from "@/constants/categories";

const formatCurrency = (value: string): string => {
  const digits = value.replace(/\D/g, "");
  const number = parseInt(digits || "0", 10);
  return (number / 100).toLocaleString("pt-BR", { style: "currency", currency: "BRL" });
};

const parseCurrencyToCents = (formatted: string): number => {
  const digits = formatted.replace(/\D/g, "");
  return parseInt(digits || "0", 10);
};

const formatCentsDisplay = (cents: number): string => {
  return (cents / 100).toLocaleString("pt-BR", { style: "currency", currency: "BRL" });
};

const fingerprint = async (data: Uint8Array<ArrayBuffer> | ArrayBuffer) => {
  const digest = await crypto.subtle.digest("SHA-256", data);
  return Array.from(new Uint8Array(digest), byte => byte.toString(16).padStart(2, "0")).join("");
};

const fileFingerprint = async (file: File) => {
  const bytes = await new Promise<ArrayBuffer>((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => resolve(reader.result as ArrayBuffer);
    reader.onerror = () => reject(reader.error);
    reader.readAsArrayBuffer(file);
  });
  return fingerprint(bytes);
};

const NovoItem = () => {
  const navigate = useNavigate();
  const { user } = useAuth();
  const { toast } = useToast();
  const queryClient = useQueryClient();
  const itemInputRef = useRef<HTMLInputElement>(null);
  const cameraInputRef = useRef<HTMLInputElement>(null);
  const videoInputRef = useRef<HTMLInputElement>(null);
  const videoCameraInputRef = useRef<HTMLInputElement>(null);
  const [photoMenuOpen, setPhotoMenuOpen] = useState(false);
  const [videoMenuOpen, setVideoMenuOpen] = useState(false);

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
  const [itemPhotos, setItemPhotos] = useState<File[]>([]);
  const [itemPreviews, setItemPreviews] = useState<string[]>([]);
  const [editingPhotoIndex, setEditingPhotoIndex] = useState<number | null>(null);
  const [mediaViewer, setMediaViewer] = useState<MediaViewerItem | null>(null);
  const [videoFile, setVideoFile] = useState<File | null>(null);
  const [videoPreview, setVideoPreview] = useState<string | null>(null);
  const [readyVideoPreview, setReadyVideoPreview] = useState<string | null>(null);
  const [videoThumb, setVideoThumb] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);
  const [uploadStatus, setUploadStatus] = useState("");
  const [validating, setValidating] = useState(false);
  const [suggestingPrice, setSuggestingPrice] = useState(false);
  const createdItemIdRef = useRef<string | null>(null);
  const creationAttempt = useRef<{ id: string; key: string } | null>(null);
  const mediaTraceIdRef = useRef(createMediaTraceId());
  const mediaTraceId = mediaTraceIdRef.current;

  useEffect(() => {
    if (!videoPreview) return;

    let cancelled = false;
    let posterUrl: string | null = null;
    const v = document.createElement("video");
    v.preload = "metadata";
    v.muted = true;
    v.playsInline = true;
    v.onloadeddata = () => {
      if (!hasVideoFrame(v)) return;
      logMediaDiagnostic("item.video.thumbnail_metadata_ready", {
        durationSeconds: Math.round((v.duration || 0) * 100) / 100,
        width: v.videoWidth,
        height: v.videoHeight,
      }, mediaTraceId);
      const seekTo = Math.min(0.1, (v.duration || 1) / 2);
      v.currentTime = seekTo;
    };
    v.onseeked = () => {
      v.onseeked = null;
      try {
        const canvas = document.createElement("canvas");
        canvas.width = v.videoWidth;
        canvas.height = v.videoHeight;
        const ctx = canvas.getContext("2d");
        if (!ctx) {
          logMediaDiagnostic("item.video.thumbnail_context_unavailable", undefined, mediaTraceId);
          return;
        }
        ctx.drawImage(v, 0, 0, canvas.width, canvas.height);
        canvas.toBlob((blob) => {
          if (cancelled) return;
          if (blob) {
            logMediaDiagnostic("item.video.thumbnail_ready", { sizeBytes: blob.size }, mediaTraceId);
            posterUrl = URL.createObjectURL(blob);
            setVideoThumb(posterUrl);
            return;
          }
          logMediaDiagnostic("item.video.thumbnail_empty", undefined, mediaTraceId);
        }, "image/jpeg", 0.8);
      } catch (error) {
        logMediaError("item.video.thumbnail_failed", error, undefined, mediaTraceId);
        setVideoThumb(null);
      }
    };
    v.onerror = () => logMediaDiagnostic("item.video.thumbnail_video_failed", undefined, mediaTraceId);
    v.src = videoPreview;

    return () => {
      cancelled = true;
      v.onloadeddata = null;
      v.onseeked = null;
      v.onerror = null;
      v.removeAttribute("src");
      v.load();
      URL.revokeObjectURL(videoPreview);
      if (posterUrl) URL.revokeObjectURL(posterUrl);
    };
  }, [mediaTraceId, videoPreview]);

  const [priceAlert, setPriceAlert] = useState<{
    open: boolean;
    unavailable?: boolean;
    reason: string;
    suggestedMin: number;
    suggestedMax: number;
  }>({ open: false, reason: "", suggestedMin: 0, suggestedMax: 0 });

  const valueCents = parseCurrencyToCents(itemValue);

  const addPhotoResults = async (results: { file: File; previewUrl: string }[]) => {
    logMediaDiagnostic("item.photo.results_received", { resultCount: results.length }, mediaTraceId);
    if (results.length === 0) return;
    const availableSlots = 10 - itemPhotos.length;
    const accepted = results.slice(0, availableSlots).filter((result) => {
      const validationError = validateImageFile(result.file);
      if (!validationError) {
        logMediaDiagnostic("item.photo.validation_passed", describeMediaFile(result.file), mediaTraceId);
        return true;
      }
      logMediaDiagnostic("item.photo.validation_rejected", {
        ...describeMediaFile(result.file),
        validationError,
      }, mediaTraceId);
      URL.revokeObjectURL(result.previewUrl);
      toast({ title: "Foto não adicionada", description: validationError, variant: "destructive" });
      return false;
    });
    if (accepted.length === 0) return;
    const prepared = await Promise.all(accepted.map(async (result) => {
      if (!isHeicFile(result.file)) return result;

      logMediaDiagnostic("item.photo.heic_conversion_started", describeMediaFile(result.file), mediaTraceId);
      try {
        const file = await ensureWebCompatibleImage(result.file);
        if (isHeicFile(file)) {
          throw new Error("O iPhone não conseguiu converter a foto HEIC para JPEG.");
        }
        URL.revokeObjectURL(result.previewUrl);
        const previewUrl = URL.createObjectURL(file);
        logMediaDiagnostic("item.photo.heic_conversion_completed", describeMediaFile(file), mediaTraceId);
        return { file, previewUrl };
      } catch (error) {
        URL.revokeObjectURL(result.previewUrl);
        logMediaError("item.photo.heic_conversion_failed", error, describeMediaFile(result.file), mediaTraceId);
        toast({
          title: "Foto não adicionada",
          description: "Não foi possível preparar esta foto do iPhone. Tente selecionar outra imagem.",
          variant: "destructive",
        });
        return null;
      }
    }));
    const usable = prepared.filter((result): result is { file: File; previewUrl: string } => result !== null);
    if (usable.length === 0) return;

    const startIndex = itemPhotos.length;
    setItemPhotos((prev) => [...prev, ...usable.map((r) => r.file)]);
    setItemPreviews((prev) => [...prev, ...usable.map((r) => r.previewUrl)]);
    setEditingPhotoIndex(startIndex);
    logMediaDiagnostic("item.photo.queued_for_editor", {
      acceptedCount: usable.length,
      startIndex,
      totalPhotos: itemPhotos.length + usable.length,
    }, mediaTraceId);
  };

  const handleItemPhotos = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const files = Array.from(e.target.files || []);
    const maxNew = 10 - itemPhotos.length;
    const toAdd = files.slice(0, maxNew);
    logMediaDiagnostic("item.photo.browser_selected", {
      selectedCount: files.length,
      queuedCount: toAdd.length,
      availableSlots: maxNew,
    }, mediaTraceId);
    await addPhotoResults(toAdd.map((file) => ({ file, previewUrl: URL.createObjectURL(file) })));
    e.target.value = "";
  };

  const handleTakePhoto = async () => {
    setPhotoMenuOpen(false);
    if (isNativePlatform()) {
      try {
        logMediaDiagnostic("item.photo.camera_requested", undefined, mediaTraceId);
        const result = await takePhoto({ traceId: mediaTraceId });
        if (result) await addPhotoResults([result]);
      } catch (error) {
        logMediaError("item.photo.camera_failed", error, undefined, mediaTraceId);
        toast({
          title: "Não foi possível tirar a foto",
          description: getErrorMessage(error, "Verifique a permissão da câmera."),
          variant: "destructive",
        });
      }
      return;
    }
    cameraInputRef.current?.click();
  };

  const handleChoosePhotos = async () => {
    setPhotoMenuOpen(false);
    // Android's Photo Picker returns content URIs. Let the file input read them directly.
    if (usesCameraGallery()) {
      try {
        logMediaDiagnostic("item.photo.gallery_requested", undefined, mediaTraceId);
        const results = await choosePhotosFromGallery({
          multiple: true,
          maxFiles: 10 - itemPhotos.length,
          traceId: mediaTraceId,
        });
        await addPhotoResults(results);
      } catch (error) {
        logMediaError("item.photo.gallery_failed", error, undefined, mediaTraceId);
        toast({
          title: "Não foi possível abrir a galeria",
          description: getErrorMessage(error, "Verifique a permissão das fotos."),
          variant: "destructive",
        });
      }
      return;
    }
    itemInputRef.current?.click();
  };

  const removePhoto = (index: number) => {
    logMediaDiagnostic("item.photo.removed", { index }, mediaTraceId);
    URL.revokeObjectURL(itemPreviews[index]);
    setItemPhotos((prev) => prev.filter((_, i) => i !== index));
    setItemPreviews((prev) => prev.filter((_, i) => i !== index));
    setEditingPhotoIndex((current) => {
      if (current === null) return null;
      if (current === index) return null;
      return current > index ? current - 1 : current;
    });
  };

  const addVideoResult = ({ file, previewUrl }: NativeMediaResult) => {
    const validationError = validateVideoFile(file);
    if (validationError) {
      logMediaDiagnostic("item.video.validation_rejected", {
        ...describeMediaFile(file),
        validationError,
      }, mediaTraceId);
      URL.revokeObjectURL(previewUrl);
      toast({ title: "Vídeo não adicionado", description: validationError, variant: "destructive" });
      return;
    }
    logMediaDiagnostic("item.video.validation_passed", describeMediaFile(file), mediaTraceId);
    setVideoFile(file);
    setVideoPreview(previewUrl);
    setVideoThumb(null);
  };

  const handleVideoSelect = (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    e.target.value = "";
    if (!file) {
      logMediaDiagnostic("item.video.browser_selection_empty", undefined, mediaTraceId);
      return;
    }
    logMediaDiagnostic("item.video.browser_selected", describeMediaFile(file), mediaTraceId);
    addVideoResult({ file, previewUrl: URL.createObjectURL(file) });
  };

  const handleRecordVideo = async () => {
    setVideoMenuOpen(false);
    if (!isNativePlatform()) {
      videoCameraInputRef.current?.click();
      return;
    }
    try {
      logMediaDiagnostic("item.video.camera_requested", undefined, mediaTraceId);
      const result = await recordVideo({ traceId: mediaTraceId });
      if (result) addVideoResult(result);
    } catch (error) {
      logMediaError("item.video.camera_failed", error, undefined, mediaTraceId);
      toast({
        title: "Não foi possível gravar o vídeo",
        description: getErrorMessage(error, "Verifique a permissão da câmera."),
        variant: "destructive",
      });
    }
  };

  const handleChooseVideo = async () => {
    setVideoMenuOpen(false);
    if (!usesCameraGallery()) {
      videoInputRef.current?.click();
      return;
    }
    try {
      logMediaDiagnostic("item.video.gallery_requested", undefined, mediaTraceId);
      const result = await chooseVideoFromGallery({ traceId: mediaTraceId });
      if (result) addVideoResult(result);
    } catch (error) {
      logMediaError("item.video.gallery_failed", error, undefined, mediaTraceId);
      toast({
        title: "Não foi possível escolher o vídeo",
        description: getErrorMessage(error, "Verifique a permissão da galeria."),
        variant: "destructive",
      });
    }
  };

  const removeVideo = () => {
    logMediaDiagnostic("item.video.removed", undefined, mediaTraceId);
    setVideoFile(null);
    setVideoPreview(null);
    setVideoThumb(null);
  };

  const rejectVideoPreview = () => {
    removeVideo();
    toast({ title: "Vídeo não adicionado", description: UNREADABLE_VIDEO_MESSAGE, variant: "destructive" });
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
        toast({ title: "💡 Preço sugerido!", description: `Baseado em preços reais do mercado: ${formatCentsDisplay(result.suggestedMin)} — ${formatCentsDisplay(result.suggestedMax)}` });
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
    if (!user) return;
    if (saving) return; // hard guard against double submit
    setSaving(true);
    logMediaDiagnostic("item.save_started", {
      photoCount: itemPhotos.length,
      hasVideo: !!videoFile,
      hasExistingItem: !!createdItemIdRef.current,
    }, mediaTraceId);
    try {
      if (!validQuantity(stockQuantity)) throw new Error("Informe uma quantidade inteira entre 1 e 9999.");
      const details = {
        name: itemName.trim(),
        description: itemDesc.trim().slice(0, 5000) || null,
        category,
        condition,
        market_value: valueCents,
        stock_quantity: stockQuantity,
        margin_up: valorization,
        margin_down: devalorization,
        location: location.trim() || null,
        latitude: locationCoords?.lat ?? null,
        longitude: locationCoords?.lng ?? null,
      };
      const submission = JSON.stringify([user.id, details]);
      const textFingerprint = await fingerprint(new TextEncoder().encode(submission));
      const photoFingerprints: string[] = [];
      for (const photo of itemPhotos) photoFingerprints.push(await fileFingerprint(photo));
      const mediaFingerprint = JSON.stringify([textFingerprint, photoFingerprints, videoFile ? await fileFingerprint(videoFile) : null]);
      const creationKey = `hypou:item-create:${textFingerprint}`;
      const existingAttempt = creationAttempt.current;
      if (existingAttempt && existingAttempt.key !== creationKey) {
        await moveDurableWriteAttempt(existingAttempt.key, creationKey, existingAttempt.id);
        creationAttempt.current = { key: creationKey, id: existingAttempt.id };
      }
      let itemId = createdItemIdRef.current;
      let createdNow = false;

      if (!itemId) {
        logMediaDiagnostic("item.create_started", undefined, mediaTraceId);
        if (!creationAttempt.current) {
          creationAttempt.current = { key: creationKey, id: await getDurableWriteAttempt(creationKey) };
        }
        const attempt = creationAttempt.current;
        const item = await createItem({
          ...details,
          user_id: user.id,
          description: details.description ?? undefined,
          location: details.location ?? undefined,
        }, attempt.id);
        itemId = item.id;
        createdItemIdRef.current = itemId;
        createdNow = !item.recovered;
        logMediaDiagnostic("item.create_completed", undefined, mediaTraceId);
      }

      const checkpoint = `hypou:item-moderation:${user.id}:${itemId}`;
      const retryingModeration = await readDurableWriteCheckpoint(checkpoint) === mediaFingerprint;
      if (!retryingModeration) {
        await writeDurableWriteCheckpoint(checkpoint);
        if (!createdNow) await updateItem(itemId, details);

        const uploadedImageUrls: string[] = [];
        for (let i = 0; i < itemPhotos.length; i++) {
          setUploadStatus(`Enviando foto ${i + 1} de ${itemPhotos.length}...`);
          logMediaDiagnostic("item.image_upload_started", {
            position: i,
            ...describeMediaFile(itemPhotos[i]),
          }, mediaTraceId);
          uploadedImageUrls.push(
            (await uploadItemImage(user.id, itemId, itemPhotos[i], i, undefined, mediaTraceId)).imageUrl
          );
          logMediaDiagnostic("item.image_upload_completed", { position: i }, mediaTraceId);
        }

        await deleteItemImagesFromPosition(itemId, itemPhotos.length);

        if (videoFile) {
          setUploadStatus("Enviando vídeo...");
          logMediaDiagnostic("item.video_upload_started", describeMediaFile(videoFile), mediaTraceId);
          await uploadVideo(user.id, itemId, videoFile, uploadedImageUrls[0] ?? null, mediaTraceId);
          logMediaDiagnostic("item.video_upload_completed", undefined, mediaTraceId);
        } else {
          await deleteItemVideo(itemId, user.id);
        }
        await writeDurableWriteCheckpoint(checkpoint, mediaFingerprint);
      }

      setUploadStatus("Analisando o anúncio...");
      const moderation = await moderateItem(itemId, aiConsent, { ownerId: user.id, resume: retryingModeration });
      if (!moderation.approved && !moderation.queued) throw new ItemModerationRejectedError(moderation.reason);

      const attempt = creationAttempt.current;
      if (attempt) {
        await clearDurableWriteAttempt(attempt.key, attempt.id).catch(error => {
          logMediaError("item.creation_attempt_cleanup_failed", error, undefined, mediaTraceId);
        });
      }
      creationAttempt.current = null;
      await writeDurableWriteCheckpoint(checkpoint).catch(error => {
        logMediaError("item.moderation_checkpoint_cleanup_failed", error, undefined, mediaTraceId);
      });

      void queryClient.invalidateQueries({ queryKey: ["my-items", user.id], exact: true });
      queryClient.invalidateQueries({ queryKey: ["profile-stats", user.id] });
      logMediaDiagnostic("item.save_completed", undefined, mediaTraceId);
      toast({ title: moderation.approved ? "Anúncio publicado!" : "Item enviado para análise!" });
      navigate("/meu-perfil");
    } catch (err: any) {
      logMediaError("item.save_failed", err, { uploadStatus: uploadStatus || "not_started" }, mediaTraceId);
      toast({
        title: err instanceof ItemModerationRejectedError ? "Anúncio não aprovado" : "Não foi possível publicar o anúncio",
        description: err instanceof ItemModerationRejectedError
          ? `${err.message} Corrija o anúncio e tente novamente.`
          : getErrorMessage(err, "Tente novamente. O anúncio continuará fora do Explorar."),
        variant: "destructive",
      });
    } finally {
      setUploadStatus("");
      setSaving(false);
    }
  };

  const handleSubmit = async () => {
    if (!validQuantity(stockQuantity)) { toast({ title: "Informe uma quantidade inteira entre 1 e 9999.", variant: "destructive" }); return; }
    if (!user) return;
    if (videoPreview && readyVideoPreview !== videoPreview) {
      toast({ title: "Aguarde a prévia do vídeo ou remova o arquivo." });
      return;
    }
    if (itemPhotos.length === 0) {
      toast({ title: "Adicione pelo menos uma foto", variant: "destructive" });
      return;
    }
    if (!itemName.trim()) {
      toast({ title: "Preencha o nome do item", variant: "destructive" });
      return;
    }
    if (itemName.trim().length > 120) {
      toast({ title: "Nome muito longo (máx. 120 caracteres)", variant: "destructive" });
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

    setValidating(true);
    try {
      const validation = await validateItemPrice(itemName.trim(), category, condition, valueCents, undefined, aiConsent);
      if (validation.unavailable) {
        // C4: validador indisponível → exigir confirmação explícita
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
      // Erro inesperado: tratar como indisponível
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
  const hasChanges = Boolean(
    itemName || itemDesc || category || location || itemValue || videoFile || itemPhotos.length ||
    stockQuantity !== 1 || condition !== "used" || valorization !== 15 || devalorization !== 10
  );

  return (
    <ScreenLayout refreshable={false}>
      <input ref={itemInputRef} type="file" accept="image/*" multiple className="hidden" onChange={handleItemPhotos} />
      <input ref={cameraInputRef} type="file" accept="image/*" capture="environment" className="hidden" onChange={handleItemPhotos} />
      <input ref={videoInputRef} type="file" accept="video/*" className="hidden" onChange={handleVideoSelect} />
      <input ref={videoCameraInputRef} type="file" accept="video/*" capture="environment" className="hidden" onChange={handleVideoSelect} />

      {/* Sheet de seleção de fonte da foto (resolve Chrome Android escondendo câmera quando multiple) */}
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
              onClick={handleRecordVideo}
              className="app-button-primary w-full"
            >
              <Video className="h-5 w-5" /> Gravar vídeo
            </button>
            <button
              type="button"
              onClick={handleChooseVideo}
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
              Cadastrar mesmo assim
            </AlertDialogAction>
          </AlertDialogFooter>
        </AlertDialogContent>
      </AlertDialog>

      <header className="app-header">
        <ItemFormBack hasChanges={hasChanges} busy={isSubmitting} />
        <span className="text-xl font-semibold tracking-tight text-foreground">Cadastrar Item</span>
      </header>

      <main
        className="item-form-scroll h-0 min-h-0 flex-1 w-full px-5 overflow-y-auto no-scrollbar pb-[calc(7.5rem+var(--safe-area-bottom))]"
        style={{ WebkitOverflowScrolling: "touch", touchAction: "pan-y" }}
      >
        {/* Photos */}
        <div className="mb-6">
          <label className="app-label mb-3">
            Fotos do Item
          </label>
          <div className="mb-3">
            <PhotoSuccessHint compact />
          </div>
          {itemPreviews.length > 0 ? (
            <div className="flex gap-3 overflow-x-auto no-scrollbar px-1 pt-1">
              {itemPreviews.map((url, i) => (
                <div key={i} className="relative w-24 h-24 rounded-2xl shrink-0 border border-primary/30">
                  <button
                    type="button"
                    onClick={() => setMediaViewer({ url, type: "image", alt: `Foto ${i + 1}` })}
                    className="h-full w-full rounded-2xl"
                    aria-label={`Ampliar foto ${i + 1}`}
                  >
                    <img
                      src={url}
                      alt={`Foto ${i + 1}`}
                      className="w-full h-full object-cover rounded-2xl"
                      onLoad={() => logMediaDiagnostic("item.photo.preview_loaded", { index: i }, mediaTraceId)}
                      onError={() => logMediaDiagnostic("item.photo.preview_failed", { index: i }, mediaTraceId)}
                    />
                  </button>
                  <button
                    type="button"
                    onClick={() => removePhoto(i)}
                    aria-label={`Remover foto ${i + 1}`}
                    className="absolute -top-1 -right-1 h-6 w-6 rounded-full bg-destructive flex items-center justify-center shadow-md z-10"
                  >
                    <X className="h-3 w-3 text-destructive-foreground" />
                  </button>
                  <button
                    type="button"
                    onClick={() => setEditingPhotoIndex(i)}
                    className="absolute bottom-1 left-1 rounded-full bg-black/55 px-2 py-0.5 text-xs font-bold text-white backdrop-blur-md"
                  >
                    Ajustar
                  </button>
                </div>
              ))}
              {itemPreviews.length < 10 && (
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
          ) : (
            <button
              type="button"
              aria-label="Adicionar fotos"
              onClick={() => setPhotoMenuOpen(true)}
              className="relative w-full h-44 rounded-2xl border border-dashed border-foreground/25 bg-card/70 flex flex-col items-center justify-center gap-3 cursor-pointer transition-all hover:bg-card/85"
            >
              <div className="h-14 w-14 rounded-full bg-secondary flex items-center justify-center">
                <Camera className="h-7 w-7 text-primary/60" />
              </div>
              <span className="text-sm font-bold text-foreground">Adicionar fotos</span>
              <span className="text-xs text-muted-foreground">Recomendado mínimo 3 fotos · Até 10 fotos</span>
            </button>
          )}
        </div>

        {/* Video (optional) */}
        <div className="mb-6">
          <label className="app-label mb-3">
            Vídeo do item <span className="text-foreground/65 normal-case">(opcional)</span>
          </label>
          {videoPreview ? (
            <div className="relative w-full aspect-video rounded-2xl overflow-hidden border border-primary/30">
              <video key={videoPreview} src={videoPreview} poster={videoThumb || undefined} className="w-full h-full object-cover bg-black" controls preload="auto" playsInline
                onLoadedData={(event) => {
                  if (hasVideoFrame(event.currentTarget)) setReadyVideoPreview(videoPreview);
                  else rejectVideoPreview();
                }}
                onError={rejectVideoPreview}
              />
              {readyVideoPreview === videoPreview && (
                <div className="absolute top-2 left-2 px-2 py-1 rounded-full bg-primary/90 text-primary-foreground text-xs font-bold uppercase tracking-wider flex items-center gap-1">
                  <Check className="h-3 w-3" /> Vídeo pronto
                </div>
              )}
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
              className="w-full h-[78px] rounded-2xl bg-card/70 border border-foreground/10 border-dashed flex items-center justify-center gap-3 cursor-pointer hover:bg-card/85 transition-all"
            >
              <div className="h-10 w-10 rounded-full bg-secondary flex items-center justify-center">
                <Video className="h-5 w-5 text-primary/60" />
              </div>
              <div className="text-left">
                <span className="text-sm font-bold text-foreground block">Adicionar vídeo</span>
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
                      ? "bg-primary text-primary-foreground shadow-[0_0_18px_hsl(var(--primary)/0.22)]"
                      : "bg-card/80 text-foreground/70 border border-foreground/10"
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
                      ? "bg-primary text-primary-foreground shadow-[0_0_18px_hsl(var(--primary)/0.22)]"
                      : "bg-card/80 text-foreground/70 border border-foreground/10"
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

          <QuantityField label="Quantidade em estoque" value={stockQuantity} onChange={setStockQuantity} min={1} description="Unidades iguais deste item. O valor informado é por unidade. O saldo diminui quando a troca é concluída." />

          <div>
            <label className="app-label">Valor de mercado por unidade</label>
            <div className="flex gap-2 items-stretch">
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
                  <>
                    <ChartLineUp weight="bold" className="h-4 w-4" />
                    <span>Sugerir</span>
                  </>
                )}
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
        open={editingPhotoIndex !== null}
        imageFile={editingPhotoIndex !== null ? itemPhotos[editingPhotoIndex] : null}
        imageUrl={editingPhotoIndex !== null ? itemPreviews[editingPhotoIndex] : null}
        onClose={() => setEditingPhotoIndex(null)}
        onSave={(file) => {
          logMediaDiagnostic("item.photo.crop_saved", {
            index: editingPhotoIndex ?? -1,
            ...describeMediaFile(file),
          }, mediaTraceId);
          if (editingPhotoIndex !== null) {
            const index = editingPhotoIndex;
            const previewUrl = URL.createObjectURL(file);
            setItemPhotos((prev) => prev.map((photo, i) => (i === index ? file : photo)));
            setItemPreviews((prev) => prev.map((preview, i) => {
              if (i !== index) return preview;
              URL.revokeObjectURL(preview);
              return previewUrl;
            }));
          }
          setEditingPhotoIndex(null);
        }}
      />
      <MediaViewerDialog media={mediaViewer} onOpenChange={(open) => !open && setMediaViewer(null)} />

      {/* Submit */}
      <div
        className="item-form-submit keyboard-dismiss-on-input fixed inset-x-0 bottom-0 z-50 bg-background px-5 pt-3 border-t border-foreground/8 pb-[calc(0.5rem+var(--safe-area-bottom))]"
      >
        <button
          onClick={handleSubmit}
          disabled={isSubmitting}
          className="app-button-primary mx-auto w-full max-w-md"
        >
          {validating ? (
            <><Loader2 className="h-5 w-5 animate-spin" /><span>Verificando valor...</span></>
          ) : saving ? (
            <><Loader2 className="h-5 w-5 animate-spin" /><span>{uploadStatus || "Preparando item..."}</span></>
          ) : (
            <><Check className="h-5 w-5" /><span>Cadastrar Item</span></>
          )}
        </button>
      </div>
    </ScreenLayout>
  );
};

export default NovoItem;
