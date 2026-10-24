import { WarningCircle as AlertCircle, Check, Checks as CheckCheck, Clock as Clock3, CircleNotch as Loader2, Play } from "@phosphor-icons/react";
import { forwardRef, useEffect, useRef, useState } from "react";
import { AudioPlayer } from "./AudioPlayer";
import MediaViewerDialog, { type MediaViewerItem } from "@/components/MediaViewerDialog";
import { getMessageDeliveryLabel, getMessageDeliveryStatus } from "@/lib/messageDeliveryStatus";
import type { Message } from "@/services/messageService";

interface MessageListProps {
  messages: Message[];
  isLoading: boolean;
  currentUserId: string | undefined;
  onDeleteMessage?: (messageId: string) => void;
  hasOlderMessages?: boolean;
  isLoadingOlder?: boolean;
  onLoadOlder?: () => void;
}

const formatTime = (dateStr: string) => {
  const d = new Date(dateStr);
  return d.toLocaleTimeString("pt-BR", { hour: "2-digit", minute: "2-digit" });
};

const renderMessageContent = (msg: Message, isMine: boolean, openMedia: (media: MediaViewerItem) => void) => {
  if (msg.deleted_at) {
    return <span className="text-sm italic text-current/60">Mensagem apagada</span>;
  }

  const type = msg.message_type || "text";
  const mediaUrl = msg.media_url;

  if ((type === "image" || type === "video" || type === "audio") && !mediaUrl) {
    return <span className="text-sm italic text-current/60">Mídia indisponível</span>;
  }

  if (type === "image" && mediaUrl) {
    return (
      <button type="button" onClick={() => openMedia({ url: mediaUrl, type: "image", alt: "Imagem do chat" })}>
        <img
          src={mediaUrl}
          alt="Imagem"
          className="rounded-xl max-w-full max-h-60 object-cover cursor-pointer"
        />
      </button>
    );
  }
  if (type === "video" && mediaUrl) {
    return (
      <button
        type="button"
        onClick={() => openMedia({ url: mediaUrl, type: "video", alt: "Vídeo do chat" })}
        className="relative overflow-hidden rounded-xl"
      >
        <video src={mediaUrl} muted playsInline className="rounded-xl max-w-full max-h-60" preload="metadata" />
        <span className="absolute inset-0 grid place-items-center bg-black/25">
          <span className="grid h-12 w-12 place-items-center rounded-full bg-white/18 text-white backdrop-blur-md">
            <Play weight="fill" className="h-5 w-5" />
          </span>
        </span>
      </button>
    );
  }
  if (type === "audio" && mediaUrl) {
    return <AudioPlayer src={mediaUrl} mine={isMine} />;
  }
  return <p className="min-w-0 whitespace-pre-wrap break-words text-sm leading-relaxed">{msg.content}</p>;
};

export const MessageList = forwardRef<HTMLDivElement, MessageListProps>(
  ({ messages, isLoading, currentUserId, onDeleteMessage, hasOlderMessages, isLoadingOlder, onLoadOlder }, ref) => {
    const [mediaViewer, setMediaViewer] = useState<MediaViewerItem | null>(null);
    const deleteTimerRef = useRef<ReturnType<typeof setTimeout> | null>(null);
    const followBottomRef = useRef(true);
    const containerRef = useRef<HTMLDivElement | null>(null);

    useEffect(() => {
      const container = containerRef.current;
      if (!container || typeof ResizeObserver === "undefined") return;
      const observer = new ResizeObserver(() => {
        if (followBottomRef.current) container.scrollTop = container.scrollHeight;
      });
      observer.observe(container);
      return () => observer.disconnect();
    }, []);

    const clearDeleteTimer = () => {
      if (deleteTimerRef.current) {
        clearTimeout(deleteTimerRef.current);
        deleteTimerRef.current = null;
      }
    };

    useEffect(() => clearDeleteTimer, []);

    return (
      <>
        <div
          ref={(container) => {
            containerRef.current = container;
            if (typeof ref === "function") ref(container);
            else if (ref) ref.current = container;
          }}
          className="flex-1 overflow-y-auto no-scrollbar px-4 py-4 space-y-3"
          onScroll={(event) => {
            const container = event.currentTarget;
            followBottomRef.current = container.scrollHeight - container.scrollTop - container.clientHeight <= 32;
          }}
          onLoadCapture={(event) => {
            if (followBottomRef.current) {
              const container = event.currentTarget;
              container.scrollTop = container.scrollHeight;
            }
          }}
        >
          {isLoading ? (
            <div className="flex items-center justify-center py-20">
              <Loader2 className="h-8 w-8 text-primary animate-spin" />
            </div>
          ) : messages.length === 0 ? (
            <div className="flex flex-col items-center justify-center py-16 text-center">
              <span className="text-4xl mb-3">🤝</span>
              <p className="text-muted-foreground text-sm">
                Vocês deram match! Comece a negociar.
              </p>
            </div>
          ) : (
            <>
              {hasOlderMessages && (
                <div className="flex justify-center pb-2">
                  <button
                    type="button"
                    onClick={onLoadOlder}
                    disabled={isLoadingOlder}
                    className="inline-flex min-h-9 items-center gap-2 rounded-full border border-foreground/10 bg-card/70 px-4 text-xs font-medium text-foreground/65 disabled:opacity-50"
                  >
                    {isLoadingOlder && <Loader2 className="h-3.5 w-3.5 animate-spin" />}
                    Mensagens anteriores
                  </button>
                </div>
              )}
              {messages.map((msg) => {
              const isMine = msg.sender_id === currentUserId;
              const isSystem = msg.message_type === "system";
              const canDelete = isMine && !isSystem && !msg.deleted_at && !!onDeleteMessage;
              const deliveryStatus = getMessageDeliveryStatus(msg, currentUserId);
              const deliveryLabel = getMessageDeliveryLabel(deliveryStatus);

              if (isSystem) {
                return (
                  <div key={msg.id} className="flex justify-center my-2">
                    <div className="max-w-[85%] rounded-full bg-foreground/5 border border-foreground/10 px-4 py-2 text-center">
                      <p className="text-xs text-foreground/70 leading-relaxed">{msg.content}</p>
                    </div>
                  </div>
                );
              }

              return (
                <div key={msg.id} className={`flex ${isMine ? "justify-end" : "justify-start"}`}>
                  <div
                    className={`relative w-fit max-w-[82%] rounded-2xl px-4 py-3 ${
                      isMine
                        ? "bg-primary text-primary-foreground rounded-br-md"
                        : "bg-card border border-foreground/5 text-foreground rounded-bl-md"
                    }`}
                    onContextMenu={(event) => {
                      if (!canDelete) return;
                      event.preventDefault();
                      if (window.confirm("Apagar esta mensagem?")) onDeleteMessage?.(msg.id);
                    }}
                    onPointerDown={(event) => {
                      if (!canDelete || event.pointerType !== "touch") return;
                      clearDeleteTimer();
                      deleteTimerRef.current = setTimeout(() => {
                        deleteTimerRef.current = null;
                        if (window.confirm("Apagar esta mensagem?")) onDeleteMessage?.(msg.id);
                      }, 550);
                    }}
                    onPointerUp={clearDeleteTimer}
                    onPointerCancel={clearDeleteTimer}
                    onPointerMove={clearDeleteTimer}
                  >
                    {renderMessageContent(msg, isMine, setMediaViewer)}
                    <div className={`flex items-center gap-1 mt-1 ${isMine ? "justify-end" : "justify-start"}`}>
                      <span className={`text-xs ${isMine ? "text-primary-foreground/60" : "text-muted-foreground"}`}>
                        {formatTime(msg.created_at)}
                      </span>
                      {deliveryStatus === "read" && (
                        <CheckCheck className="h-3.5 w-3.5 text-cyan-200" aria-label={deliveryLabel} />
                      )}
                      {deliveryStatus === "delivered" && (
                        <CheckCheck className="h-3.5 w-3.5 text-primary-foreground/55" aria-label={deliveryLabel} />
                      )}
                      {deliveryStatus === "sent" && (
                        <Check className="h-3.5 w-3.5 text-primary-foreground/55" aria-label={deliveryLabel} />
                      )}
                      {deliveryStatus === "sending" && (
                        <Clock3 className="h-3.5 w-3.5 text-primary-foreground/45" aria-label={deliveryLabel} />
                      )}
                      {deliveryStatus === "failed" && (
                        <AlertCircle className="h-3.5 w-3.5 text-destructive-foreground" aria-label={deliveryLabel} />
                      )}
                    </div>
                  </div>
                </div>
              );
              })}
            </>
          )}
        </div>
        <MediaViewerDialog media={mediaViewer} onOpenChange={(open) => !open && setMediaViewer(null)} />
      </>
    );
  }
);
MessageList.displayName = "MessageList";
