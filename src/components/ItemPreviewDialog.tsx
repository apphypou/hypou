import { useQuery } from "@tanstack/react-query";
import { useLayoutEffect, useRef, useState } from "react";
import { CaretLeft as ChevronLeft, CaretRight as ChevronRight } from "@phosphor-icons/react";
import { Dialog, DialogContent, DialogTitle } from "@/components/ui/dialog";
import { GalleryPhoto } from "@/components/SwipeCard/GalleryPhoto";
import { supabase } from "@/integrations/supabase/client";
import { formatValue, translateCondition } from "@/lib/utils";
import { cdnFull } from "@/lib/imageUrl";
import { resolveItemMedia } from "@/services/itemMediaService";

interface ItemPreviewDialogProps {
  itemId: string | null;
  open: boolean;
  onOpenChange: (open: boolean) => void;
}

const useItemPreview = (itemId: string | null) =>
  useQuery({
    queryKey: ["item-preview", itemId],
    enabled: !!itemId,
    queryFn: async () => {
      if (!itemId) return null;
      const { data, error } = await supabase
        .from("items")
        .select("id, name, description, category, condition, market_value, location, status, item_images(id, image_url, position)")
        .eq("id", itemId)
        .single();
      if (error) throw error;
      return resolveItemMedia(data);
    },
  });

function PreviewLoadError({ message, onRetry, retrying = false }: {
  message: string;
  onRetry: () => void;
  retrying?: boolean;
}) {
  return (
    <div className="flex h-full w-full flex-col items-center justify-center gap-3 px-12 text-center text-sm text-muted-foreground">
      <p role="alert">{message}</p>
      <button type="button" className="app-button-secondary" disabled={retrying} onClick={onRetry}>
        Tentar novamente
      </button>
    </div>
  );
}

function PreviewPhoto({ source, alt, refreshSource }: { source: string; alt: string; refreshSource?: () => void }) {
  const [failed, setFailed] = useState(false);
  if (failed) {
    return <PreviewLoadError message="Não foi possível carregar a foto." onRetry={() => {
      refreshSource?.();
      setFailed(false);
    }} />;
  }
  return (
    <GalleryPhoto fallbackSrc={source}>
      <img src={cdnFull(source)} alt={alt} className="w-full h-full object-cover" onError={() => setFailed(true)} />
    </GalleryPhoto>
  );
}

const ItemPreviewDialog = ({ itemId, open, onOpenChange }: ItemPreviewDialogProps) => {
  const { data: item, isLoading, isError, isFetching, refetch } = useItemPreview(open ? itemId : null);
  const [selectedPhotoId, setSelectedPhotoId] = useState<string | null>(null);
  const previewTrigger = useRef<HTMLElement | null>(null);
  useLayoutEffect(() => {
    if (open) setSelectedPhotoId(null);
  }, [open, itemId]);

  const images = (item?.item_images || [])
    .filter((image) => image.image_url)
    .sort((a, b) => a.position - b.position);

  const idx = Math.max(0, images.findIndex((image) => image.id === selectedPhotoId));
  const current = images[idx];
  const hasMany = images.length > 1;
  const photoPosition = hasMany ? `Foto ${idx + 1} de ${images.length}` : "";
  const photoAlt = photoPosition && item ? `${item.name}. ${photoPosition}` : item?.name ?? "";
  const conditionLabel = translateCondition(item?.condition);
  const unavailableMessage = item?.status === "pending_moderation"
    ? "Fotos indisponíveis durante a moderação."
    : "Fotos indisponíveis.";
  const emptyMessage = item?.item_images.length ? unavailableMessage : "Sem foto";

  const movePhoto = (offset: -1 | 1) => {
    setSelectedPhotoId(images[(idx + offset + images.length) % images.length].id);
  };

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent
        aria-describedby={undefined}
        onOpenAutoFocus={() => {
          const focused = document.activeElement;
          previewTrigger.current = focused instanceof HTMLElement ? focused : null;
        }}
        onCloseAutoFocus={(event) => {
          event.preventDefault();
          const trigger = previewTrigger.current;
          if (trigger?.isConnected && document.activeElement === document.body) {
            trigger.focus({ preventScroll: true });
          }
        }}
        className="max-w-sm w-[92vw] p-0 overflow-hidden rounded-3xl border border-foreground/10 bg-card/70 backdrop-blur-2xl shadow-2xl [&>button:last-child]:bg-background/70"
      >
        {/* Image */}
        <div className="relative aspect-square w-full bg-muted overflow-hidden">
          {isError && !item ? (
            <PreviewLoadError message="Não foi possível carregar os detalhes do item." onRetry={() => void refetch()} retrying={isFetching} />
          ) : current?.image_url ? (
            <PreviewPhoto
              key={current.image_url}
              source={current.image_url}
              alt={photoAlt}
              refreshSource={item?.status === "active" ? undefined : () => void refetch()}
            />
          ) : (
            <div className="flex h-full w-full items-center justify-center px-6 text-center text-sm text-muted-foreground" aria-live="polite">
              {isLoading ? "Carregando..." : emptyMessage}
            </div>
          )}

          {hasMany && (
            <>
              <button
                onClick={() => movePhoto(-1)}
                className="absolute left-2 top-1/2 -translate-y-1/2 h-9 w-9 rounded-full bg-background/60 backdrop-blur-xl border border-foreground/10 flex items-center justify-center text-foreground hover:bg-background/80 transition-colors"
                aria-label="Anterior"
              >
                <ChevronLeft className="h-5 w-5" />
              </button>
              <button
                onClick={() => movePhoto(1)}
                className="absolute right-2 top-1/2 -translate-y-1/2 h-9 w-9 rounded-full bg-background/60 backdrop-blur-xl border border-foreground/10 flex items-center justify-center text-foreground hover:bg-background/80 transition-colors"
                aria-label="Próximo"
              >
                <ChevronRight className="h-5 w-5" />
              </button>
              <span role="status" className="sr-only">{photoPosition}</span>
              <div aria-hidden="true" className="absolute bottom-3 left-1/2 -translate-x-1/2 flex gap-1.5">
                {images.map((_, i) => (
                  <span
                    key={i}
                    className={`h-1.5 rounded-full transition-all ${
                      i === idx ? "w-5 bg-primary" : "w-1.5 bg-foreground/30"
                    }`}
                  />
                ))}
              </div>
            </>
          )}
        </div>

        {/* Info */}
        <div className="p-5 space-y-3">
          <div className="flex items-start justify-between gap-3">
            <DialogTitle className="text-lg font-bold text-foreground leading-tight tracking-normal">
              {item?.name || "Detalhes do item"}
            </DialogTitle>
            {item?.market_value ? (
              <span className="text-sm font-bold text-primary shrink-0">
                {formatValue(item.market_value)}
              </span>
            ) : null}
          </div>

          {(item?.category || conditionLabel || item?.location) && (
            <div className="flex flex-wrap gap-1.5">
              {item?.category && (
                <span className="text-[10px] font-semibold uppercase tracking-wider px-2 py-0.5 rounded-full bg-foreground/5 border border-foreground/10 text-foreground/70">
                  {item.category}
                </span>
              )}
              {conditionLabel && (
                <span className="text-[10px] font-semibold uppercase tracking-wider px-2 py-0.5 rounded-full bg-foreground/5 border border-foreground/10 text-foreground/70">
                  {conditionLabel}
                </span>
              )}
              {item?.location && (
                <span className="text-[10px] font-semibold uppercase tracking-wider px-2 py-0.5 rounded-full bg-foreground/5 border border-foreground/10 text-foreground/70">
                  {item.location}
                </span>
              )}
            </div>
          )}

          {item?.description && (
            <p className="text-sm text-foreground/70 leading-relaxed whitespace-pre-wrap max-h-40 overflow-y-auto">
              {item.description}
            </p>
          )}
        </div>
      </DialogContent>
    </Dialog>
  );
};

export default ItemPreviewDialog;
