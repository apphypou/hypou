import { Image as ImageIcon, VideoCamera as Video, Microphone as Mic, CircleNotch as Loader2, PaperPlaneTilt as Send, Trash as Trash2, Plus, X } from "@phosphor-icons/react";
import { useRef, useState, useEffect } from "react";
import type { MessageType } from "@/services/messageService";
import { getRecordingGestureIntent } from "@/lib/recordingGesture";

interface MessageInputProps {
  text: string;
  setText: (v: string) => void;
  onSend: () => void;
  sending: boolean;
  uploading: boolean;
  isRecording: boolean;
  isRecordingLocked: boolean;
  showAttachMenu: boolean;
  setShowAttachMenu: (v: boolean) => void;
  onStartRecording: () => void;
  onStopRecording: (cancel?: boolean) => void;
  onLockRecording: () => void;
  onFileSelect: (file: File, type: MessageType) => void;
  audioRetry?: { discarding: boolean; onRetry: () => void; onDiscard: () => void };
}

const formatDuration = (s: number) => {
  const m = Math.floor(s / 60).toString().padStart(2, "0");
  const sec = (s % 60).toString().padStart(2, "0");
  return `${m}:${sec}`;
};

export const MessageInput = ({
  text,
  setText,
  onSend,
  sending,
  uploading,
  isRecording,
  isRecordingLocked,
  showAttachMenu,
  setShowAttachMenu,
  onStartRecording,
  onStopRecording,
  onLockRecording,
  onFileSelect,
  audioRetry,
}: MessageInputProps) => {
  const fileInputRef = useRef<HTMLInputElement>(null);
  const videoInputRef = useRef<HTMLInputElement>(null);
  const [duration, setDuration] = useState(0);
  const cancelRef = useRef(false);
  const holdingRef = useRef(false);
  const startXRef = useRef(0);
  const startYRef = useRef(0);
  const [slideOffset, setSlideOffset] = useState(0);
  const CANCEL_THRESHOLD = 80;
  const willCancel = slideOffset < -CANCEL_THRESHOLD;

  const handleImagePick = () => fileInputRef.current?.click();
  const handleVideoPick = () => videoInputRef.current?.click();

  const hasText = text.trim().length > 0;

  // Recording timer
  useEffect(() => {
    if (!isRecording) {
      setDuration(0);
      setSlideOffset(0);
      return;
    }
    const id = setInterval(() => setDuration((d) => d + 1), 1000);
    return () => clearInterval(id);
  }, [isRecording]);

  const handleKeyDown = (e: React.KeyboardEvent) => {
    if (e.key === "Enter" && !e.shiftKey) {
      e.preventDefault();
      onSend();
    }
  };

  // Hold-to-record handlers (WhatsApp-style: slide LEFT to cancel)
  const handleHoldStart = (e: React.PointerEvent) => {
    if (hasText || uploading || sending || audioRetry) return;
    e.preventDefault();
    cancelRef.current = false;
    holdingRef.current = true;
    startXRef.current = e.clientX;
    startYRef.current = e.clientY;
    setSlideOffset(0);
    (e.currentTarget as HTMLElement).setPointerCapture?.(e.pointerId);
    onStartRecording();
  };

  const handleHoldMove = (e: React.PointerEvent) => {
    if (!holdingRef.current || isRecordingLocked) return;
    const intent = getRecordingGestureIntent({
      startX: startXRef.current,
      startY: startYRef.current,
      x: e.clientX,
      y: e.clientY,
    });

    if (intent === "lock") {
      holdingRef.current = false;
      cancelRef.current = false;
      setSlideOffset(0);
      (e.currentTarget as HTMLElement).releasePointerCapture?.(e.pointerId);
      onLockRecording();
      return;
    }

    if (intent === "cancel") {
      cancelRef.current = true;
    }

    const delta = e.clientX - startXRef.current;
    const clamped = Math.min(0, delta);
    setSlideOffset(clamped);
    cancelRef.current = clamped < -CANCEL_THRESHOLD;
  };

  const handleHoldEnd = (e: React.PointerEvent) => {
    if (!holdingRef.current) return;
    holdingRef.current = false;
    (e.currentTarget as HTMLElement).releasePointerCapture?.(e.pointerId);
    if (isRecordingLocked) return;
    onStopRecording(cancelRef.current);
    cancelRef.current = false;
    setSlideOffset(0);
  };

  return (
    <>
      <input
        ref={fileInputRef}
        type="file"
        accept="image/*"
        className="hidden"
        onChange={(e) => {
          const file = e.target.files?.[0];
          if (file) onFileSelect(file, "image");
          e.target.value = "";
        }}
      />
      <input
        ref={videoInputRef}
        type="file"
        accept="video/*"
        className="hidden"
        onChange={(e) => {
          const file = e.target.files?.[0];
          if (file) onFileSelect(file, "video");
          e.target.value = "";
        }}
      />

      <div
        className="shrink-0 px-4 pt-3 border-t border-foreground/5 bg-background"
        style={{
          paddingBottom: "max(1rem, var(--safe-area-bottom))",
        }}
      >
        {audioRetry && !uploading && (
          <div className="mb-2 flex flex-wrap items-center justify-between gap-x-3 rounded-2xl border border-foreground/10 bg-card px-3">
            <p role="status" className="py-2 text-sm text-foreground/80">Áudio pendente</p>
            <div className="flex flex-wrap items-center gap-x-3">
              <button type="button" disabled={sending || audioRetry.discarding} onClick={audioRetry.onRetry} className="min-h-11 text-sm font-semibold text-primary disabled:opacity-50">
                Reenviar áudio
              </button>
              <button type="button" disabled={sending || audioRetry.discarding} onClick={audioRetry.onDiscard} className="min-h-11 text-sm text-foreground/70 disabled:opacity-50">
                {audioRetry.discarding ? "Descartando…" : "Descartar áudio"}
              </button>
            </div>
          </div>
        )}
        {showAttachMenu && !isRecording && (
          <div className="flex items-center gap-2 mb-3 animate-in slide-in-from-bottom-2 duration-200">
            <button
              onClick={() => {
                setShowAttachMenu(false);
                handleImagePick();
              }}
              className="flex items-center gap-2 px-4 py-3 rounded-2xl bg-card border border-foreground/10 hover:border-primary/50 transition-all"
            >
              <ImageIcon className="h-5 w-5 text-primary" />
              <span className="text-xs text-foreground/70 font-semibold">Foto</span>
            </button>
            <button
              onClick={() => {
                setShowAttachMenu(false);
                handleVideoPick();
              }}
              className="flex items-center gap-2 px-4 py-3 rounded-2xl bg-card border border-foreground/10 hover:border-primary/50 transition-all"
            >
              <Video className="h-5 w-5 text-primary" />
              <span className="text-xs text-foreground/70 font-semibold">Vídeo</span>
            </button>
          </div>
        )}

        {uploading && (
          <div className="flex items-center gap-2 mb-3 px-4 py-2 rounded-2xl bg-primary/10 border border-primary/20">
            <Loader2 className="h-4 w-4 text-primary animate-spin" />
            <span className="text-xs text-primary font-medium">Enviando mídia...</span>
          </div>
        )}

        {isRecording ? (
          <div className="flex items-center gap-3">
            <div className="flex-1 flex items-center gap-3 bg-card border border-destructive/30 rounded-full pl-5 pr-3 h-11 overflow-hidden">
              <div className="h-2.5 w-2.5 rounded-full bg-destructive animate-pulse" />
              <span className="text-sm font-mono text-foreground/80 tabular-nums">{formatDuration(duration)}</span>
              {isRecordingLocked ? (
                <span className="flex-1 text-xs text-center font-semibold text-primary">
                  Gravando travado
                </span>
              ) : (
                <span
                  style={{ transform: `translateX(${slideOffset}px)` }}
                  className={`flex-1 text-xs text-center transition-colors ${willCancel ? "text-destructive font-semibold" : "text-foreground/50"}`}
                >
                  {willCancel ? "Solte para cancelar" : "↑ trava · ‹ cancela"}
                </span>
              )}
            </div>
            {isRecordingLocked ? (
              <div className="flex shrink-0 items-center gap-2">
                <button
                  type="button"
                  onClick={() => onStopRecording(true)}
                  className="flex h-11 w-11 items-center justify-center rounded-full bg-destructive/90 text-destructive-foreground  active:scale-95"
                  aria-label="Cancelar gravação"
                >
                  <Trash2 className="h-5 w-5" />
                </button>
                <button
                  type="button"
                  onClick={() => onStopRecording(false)}
                  className="flex h-11 w-11 items-center justify-center rounded-full bg-primary text-primary-foreground  active:scale-95"
                  aria-label="Enviar áudio"
                >
                  <Send className="h-5 w-5" />
                </button>
              </div>
            ) : (
              <button
                onPointerDown={handleHoldStart}
                onPointerMove={handleHoldMove}
                onPointerUp={handleHoldEnd}
                onPointerCancel={handleHoldEnd}
                style={{ transform: `translateX(${slideOffset}px) scale(${willCancel ? 0.9 : 1.15})` }}
                className={`h-11 w-11 shrink-0 rounded-full text-primary-foreground flex items-center justify-center  transition-transform select-none touch-none ${willCancel ? "bg-destructive" : "bg-primary"}`}
                aria-label="Solte para enviar, arraste para cima para travar ou para esquerda para cancelar"
              >
                {willCancel ? <Trash2 className="h-5 w-5" /> : <Mic className="h-5 w-5" />}
              </button>
            )}
          </div>
        ) : (
          <div className="flex items-center gap-2">
            <div className="flex-1 relative flex items-center bg-card border border-foreground/10 rounded-full pl-5 pr-2 py-1.5 ">
              <textarea
                value={text}
                maxLength={4000}
                onChange={(e) => setText(e.target.value)}
                onKeyDown={handleKeyDown}
                placeholder="Digite sua mensagem..."
                rows={1}
                disabled={uploading}
                className="flex-1 bg-transparent border-0 text-foreground focus:outline-none placeholder:text-foreground/60 resize-none max-h-32 disabled:opacity-50 py-2"
                style={{ minHeight: "28px", fontSize: "16px" }}
              />
              <div className="flex items-center gap-1 shrink-0">
                <button
                  type="button"
                  onClick={() => setShowAttachMenu(!showAttachMenu)}
                  disabled={uploading || sending}
                  className="h-11 w-11 rounded-full bg-background/60 border border-foreground/10 text-foreground/70 hover:text-primary flex items-center justify-center transition-all active:scale-90 disabled:opacity-30"
                  aria-label={showAttachMenu ? "Fechar anexos" : "Anexar mídia"}
                >
                  {showAttachMenu ? <X className="h-4 w-4" /> : <Plus className="h-4 w-4" />}
                </button>
              </div>
            </div>
            {hasText ? (
              <button
                onClick={onSend}
                disabled={sending || uploading}
                className="h-11 w-11 shrink-0 rounded-full text-primary-foreground flex items-center justify-center transition-all active:scale-90 disabled:opacity-30 disabled:active:scale-100  bg-primary"
                aria-label="Enviar"
              >
                {sending ? <Loader2 className="h-5 w-5 animate-spin" /> : <Send className="h-5 w-5" />}
              </button>
            ) : (
              <button
                onPointerDown={handleHoldStart}
                onPointerMove={handleHoldMove}
                onPointerUp={handleHoldEnd}
                onPointerCancel={handleHoldEnd}
                disabled={uploading || sending || !!audioRetry}
                className="h-11 w-11 shrink-0 rounded-full text-primary-foreground flex items-center justify-center transition-all active:scale-110 disabled:opacity-30  bg-primary select-none touch-none"
                aria-label="Segure para gravar áudio"
              >
                <Mic className="h-5 w-5" />
              </button>
            )}
          </div>
        )}
      </div>
    </>
  );
};
