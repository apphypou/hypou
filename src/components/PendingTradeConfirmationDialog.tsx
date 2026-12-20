import { useCallback, useEffect, useLayoutEffect, useRef, useState } from "react";
import { useLocation, useNavigate } from "react-router-dom";
import { CheckCircle as CheckCircle2, ChatCircle as MessageCircle } from "@phosphor-icons/react";
import * as Dialog from "@radix-ui/react-dialog";
import { useQueryClient } from "@tanstack/react-query";
import { usePendingTradeConfirmations } from "@/hooks/usePendingTradeConfirmations";
import { confirmTrade } from "@/services/matchService";
import { getConversationIdForMatch } from "@/services/messageService";
import { useAuth } from "@/hooks/useAuth";
import { useToast } from "@/hooks/use-toast";
import { getErrorMessage } from "@/lib/utils";

const hiddenOnRoutes = [
  "/",
  "/login",
  "/cadastro",
  "/confirmar-codigo",
  "/recuperar-senha",
  "/reset-password",
  "/onboarding",
  "/termos",
  "/privacidade",
];

export default function PendingTradeConfirmationDialog({ isOnline }: { isOnline: boolean }) {
  const navigate = useNavigate();
  const location = useLocation();
  const queryClient = useQueryClient();
  const { user } = useAuth();
  const { toast } = useToast();
  const { data = [] } = usePendingTradeConfirmations();
  const [dismissedIds, setDismissedIds] = useState<Set<string>>(() => new Set());
  const [shownMatchId, setShownMatchId] = useState<string | null>(null);
  const [confirmingId, setConfirmingId] = useState<string | null>(null);
  const [openingChat, setOpeningChat] = useState(false);
  const dialogRef = useRef<HTMLDivElement>(null);
  const chatLookup = useRef<AbortController | null>(null);
  const cancelChatLookup = useCallback(() => {
    chatLookup.current?.abort();
    chatLookup.current = null;
  }, []);

  const shouldHide = hiddenOnRoutes.some((path) => location.pathname === path);
  const shownMatch = data.find(item => item.id === shownMatchId && !dismissedIds.has(item.id));
  const match = shouldHide ? undefined
    : shownMatch ?? (isOnline ? data.find(item => !dismissedIds.has(item.id)) : undefined);
  useLayoutEffect(() => {
    setShownMatchId(match?.id ?? null);
  }, [match?.id]);

  useEffect(() => {
    setOpeningChat(false);
    return cancelChatLookup;
  }, [cancelChatLookup, location.key, location.pathname, user?.id, match?.id]);

  if (shouldHide || !user || !match) return null;
  const hasTradeContext = Boolean(match.itemName && match.otherUserName);

  const dismiss = (ids = [match.id]) => {
    setDismissedIds((current) => new Set([...current, ...ids]));
  };
  const defer = () => {
    cancelChatLookup();
    dismiss(data.map(item => item.id));
  };

  const finishTrade = async () => {
    if (!hasTradeContext || confirmingId || openingChat) return;
    setConfirmingId(match.id);
    try {
      await confirmTrade(match.id, user.id);
      toast({ title: "Troca finalizada", description: "A confirmação foi registrada." });
      dismiss();
      void Promise.allSettled([
        queryClient.invalidateQueries({ queryKey: ["matches"] }),
        queryClient.invalidateQueries({ queryKey: ["match", match.id, user.id] }),
        queryClient.invalidateQueries({ queryKey: ["pending-trade-confirmations"] }),
        queryClient.invalidateQueries({ queryKey: ["conversations"] }),
        queryClient.invalidateQueries({ queryKey: ["conversation-detail"] }),
      ]);
    } catch (err: any) {
      toast({
        title: "Erro ao confirmar troca",
        description: getErrorMessage(err),
        variant: "destructive",
      });
    } finally {
      setConfirmingId(null);
    }
  };

  const viewTrade = async () => {
    if (chatLookup.current || confirmingId) return;
    const request = new AbortController();
    chatLookup.current = request;
    setOpeningChat(true);
    try {
      const conversationId = await getConversationIdForMatch(match.id, request.signal);
      if (chatLookup.current !== request) return;
      if (!conversationId) {
        toast({
          title: "Erro ao abrir troca",
          description: "A conversa desta troca ainda não está disponível. Tente novamente.",
          variant: "destructive",
        });
        return;
      }
      void queryClient.invalidateQueries({
        queryKey: ["conversation-detail", conversationId, user.id],
        exact: true,
      });
      navigate(`/chat/${conversationId}`);
      dismiss();
    } catch (error: unknown) {
      if (chatLookup.current === request) {
        toast({ title: "Erro ao abrir troca", description: getErrorMessage(error), variant: "destructive" });
      }
    } finally {
      if (chatLookup.current === request) {
        chatLookup.current = null;
        setOpeningChat(false);
      }
    }
  };

  return (
    <Dialog.Root open onOpenChange={(open) => { if (!open) defer(); }}>
      <Dialog.Portal>
        <Dialog.Overlay className="fixed inset-0 z-[120] bg-black/55" />
        <Dialog.Content
          ref={dialogRef}
          tabIndex={-1}
          onOpenAutoFocus={(event) => {
            event.preventDefault();
            dialogRef.current?.focus({ preventScroll: true });
          }}
          onInteractOutside={(event) => event.preventDefault()}
          data-pull-refresh-disabled="true"
          className="fixed inset-x-4 bottom-[calc(24px+env(safe-area-inset-bottom))] z-[120] max-h-[calc(100dvh-var(--safe-area-top)-24px-env(safe-area-inset-bottom))] overflow-y-auto rounded-[28px] border border-white/10 bg-[#171717]/95 p-5 shadow-2xl outline-none backdrop-blur-xl"
        >
          <p className="text-sm font-semibold uppercase tracking-[0.18em] text-primary">
            Finalizar troca
          </p>
          <Dialog.Title className="mt-2 text-2xl font-bold text-foreground">A outra pessoa confirmou a entrega</Dialog.Title>
          <Dialog.Description className="mt-2 text-sm text-muted-foreground">
            {hasTradeContext ? "Confirme se a troca também foi concluída do seu lado."
              : "Abra a conversa para conferir os detalhes antes de confirmar."}
          </Dialog.Description>
          {(match.itemName || match.otherUserName) && (
            <div className="mt-4 min-w-0 break-words rounded-2xl border border-white/10 px-3 py-2">
              {match.itemName && <p className="text-sm font-bold text-foreground">{match.itemName}</p>}
              {match.otherUserName && <p className="text-sm text-muted-foreground">Troca com {match.otherUserName}</p>}
            </div>
          )}
          <div className={hasTradeContext ? "mt-5 grid grid-cols-2 gap-3" : "mt-5 grid"}>
            {hasTradeContext && (
              <button
                type="button"
                onClick={finishTrade}
                disabled={!!confirmingId || openingChat}
                className="rounded-full bg-primary py-3 font-bold text-primary-foreground disabled:opacity-60"
              >
                <CheckCircle2 className="mr-2 inline h-5 w-5" />
                Confirmar
              </button>
            )}
            <button
              type="button"
              onClick={() => void viewTrade()}
              disabled={!!confirmingId || openingChat}
              className="rounded-full border border-white/10 py-3 font-bold text-foreground disabled:opacity-60"
            >
              <MessageCircle className="mr-2 inline h-5 w-5" />
              Ver troca
            </button>
          </div>
          <Dialog.Close className="mt-4 w-full py-2 text-sm font-semibold text-muted-foreground">
            Agora não
          </Dialog.Close>
        </Dialog.Content>
      </Dialog.Portal>
    </Dialog.Root>
  );
}
