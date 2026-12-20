import { useParams, useNavigate } from "react-router-dom";
import { useArchiveConversation, useDeleteMessage, useMarkConversationHypeOpened, useMessages, useSendMessage, useUploadChatMedia } from "@/hooks/useMessages";
import { useAuth } from "@/hooks/useAuth";
import { useState, useRef, useEffect, useCallback } from "react";
import { clearPendingText, loadDurablePendingText, pendingTextKey, persistPendingText, readPendingText, usesDurablePendingChat, writePendingText } from "@/lib/chatPendingText";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { supabase } from "@/integrations/supabase/client";
import ChatSafetyDialog from "@/components/ChatSafetyDialog";
import TradeContextCard from "@/components/TradeContextCard";
import { discardPendingChatAudio, getConfirmedTextRequestIds, type MessageType } from "@/services/messageService";
import { toast } from "@/hooks/use-toast";
import { createReport, blockUser, isConversationBlocked } from "@/services/reportService";
import { hideBlockedListings } from "@/lib/blockedListingsCache";
import { startCall } from "@/services/callService";
import { cancelProposal, confirmTrade, getMatch } from "@/services/matchService";
import { describeCallError, getCallRuntimeDiagnostics, preflightCallMedia } from "@/lib/callDiagnostics";
import { getErrorMessage } from "@/lib/utils";
import { CheckCircle as CheckCircle2, CircleNotch as Loader2 } from "@phosphor-icons/react";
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
import { ChatHeader } from "./Conversa/ChatHeader";
import { MessageList } from "./Conversa/MessageList";
import { MessageInput } from "./Conversa/MessageInput";
import { ReportDialogs } from "./Conversa/ReportDialogs";
import { useMatchRating } from "@/hooks/useRatings";
import RatingDialog from "@/components/RatingDialog";

// Fetch conversation details including match status
const useConversationDetails = (conversationId: string | null) => {
  const { user } = useAuth();
  return useQuery({
    queryKey: ["conversation-detail", conversationId, user?.id],
    queryFn: async () => {
      if (!conversationId || !user) return null;
      const signal = AbortSignal.timeout(8000);

      const { data: conv, error: conversationError } = await supabase
        .from("conversations")
        .select("id, match_id")
        .eq("id", conversationId)
        .abortSignal(signal)
        .maybeSingle();

      if (conversationError) throw conversationError;
      if (!conv?.match_id) throw new Error("Conversa sem troca vinculada");

      const match = await getMatch(conv.match_id, user.id, signal);

      if (!match) throw new Error("Troca da conversa não encontrada");

      const isUserA = match.my_item_side === "a";
      const cashOnly = !match.item_a;
      const myItem = cashOnly ? null : isUserA ? match.item_a : match.item_b;
      const otherItem = cashOnly ? match.item_b : isUserA ? match.item_b : match.item_a;

      return {
        match_id: match.id,
        match_status: match.status,
        other_user_id: match.other_user.user_id,
        other_user: {
          display_name: match.other_user.display_name || "Usuário",
          avatar_url: match.other_user.avatar_url || null,
        },
        other_item: otherItem,
        my_item: myItem,
        is_user_b: match.my_item_side === "b",
        my_confirmed: isUserA ? !!match.confirmed_by_a : !!match.confirmed_by_b,
        other_confirmed: isUserA ? !!match.confirmed_by_b : !!match.confirmed_by_a,
        cash_amount_cents: match.cash_amount_cents || 0,
        cash_payer_user_id: match.cash_payer_user_id || null,
        cash_only: cashOnly,
      };
    },
    enabled: !!conversationId && !!user,
    retry: false,
    networkMode: "always",
    staleTime: 30_000,
    refetchInterval: (query) => query.state.data?.match_status === "accepted" ? 20_000 : false,
  });
};

const isLikelyPlayableAudio = async (blob: Blob, type: string) => {
  const header = new Uint8Array(await blob.slice(0, 12).arrayBuffer());
  const startsWith = (...bytes: number[]) => bytes.every((byte, index) => header[index] === byte);
  if (type.includes("webm")) return startsWith(0x1a, 0x45, 0xdf, 0xa3);
  if (type.includes("ogg")) return startsWith(0x4f, 0x67, 0x67, 0x53);
  if (type.includes("aac")) {
    return startsWith(0xff, 0xf1) || startsWith(0xff, 0xf9) || (header[4] === 0x66 && header[5] === 0x74 && header[6] === 0x79 && header[7] === 0x70);
  }
  if (type.includes("mp4") || type.includes("aac") || type.includes("m4a")) {
    return header[4] === 0x66 && header[5] === 0x74 && header[6] === 0x79 && header[7] === 0x70;
  }
  return true;
};

const ConversationScreen = () => {
  const { conversationId } = useParams<{ conversationId: string }>();
  const {
    data: messages = [],
    isLoading,
    fetchNextPage,
    hasNextPage,
    isFetchingNextPage,
    isFetchNextPageError,
    isRefetchError: messagesRefreshFailed,
    isError: messagesError,
    refetch: refetchMessages,
  } = useMessages(conversationId || null);
  const [olderMessagesFailed, setOlderMessagesFailed] = useState(false);
  const { data: details, isLoading: detailsLoading, isError: detailsError, refetch: refetchDetails } = useConversationDetails(conversationId || null);
  const { mutateAsync: send, isPending: sending } = useSendMessage(conversationId || null);
  const { mutateAsync: uploadMedia } = useUploadChatMedia(conversationId || null);
  const archiveMutation = useArchiveConversation();
  const { mutate: markHypeOpened } = useMarkConversationHypeOpened();
  const deleteMessageMutation = useDeleteMessage();
  const { user } = useAuth();
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const blockQuery = useQuery({
    queryKey: ["conversation-blocked", conversationId, user?.id],
    queryFn: () => isConversationBlocked(conversationId!),
    enabled: !!conversationId && !!user,
    refetchInterval: 15_000,
    retry: false,
    networkMode: "always",
  });

  const conversationBlocked = blockQuery.data !== false || blockQuery.isError;

  const draftKey = user && conversationId ? pendingTextKey(user.id, conversationId) : "";
  const [restoredAttempt] = useState(() => draftKey ? readPendingText(draftKey) : undefined);
  const restoredRequestIds = restoredAttempt?.attempts?.map(({ requestId }) => requestId) ?? [];
  const { data: confirmedRestoredIds } = useQuery({
    queryKey: ["confirmed-chat-text", conversationId, user?.id, restoredRequestIds],
    queryFn: () => getConfirmedTextRequestIds(conversationId!, user!.id, restoredRequestIds),
    enabled: !!conversationId && !!user && restoredRequestIds.length > 0,
    staleTime: 0,
  });
  const [text, setText] = useState(restoredAttempt?.draft ?? "");
  const [showAttachMenu, setShowAttachMenu] = useState(false);
  const [uploading, setUploading] = useState(false);
  const [pendingAudio, setPendingAudio] = useState<{ file: File; requestId: string } | null>(null);
  const [discardingAudio, setDiscardingAudio] = useState(false);
  const sendInFlightRef = useRef(false);
  const pendingTextRef = useRef(restoredAttempt?.attempts ?? []);
  const failedTextToast = useRef<{ requestId: string; dismiss: () => void }>();
  const [isRecording, setIsRecording] = useState(false);
  const [isRecordingLocked, setIsRecordingLocked] = useState(false);
  const mediaRecorderRef = useRef<MediaRecorder | null>(null);
  const cancelRecordingRef = useRef(false);
  const recordingStartedAtRef = useRef(0);
  const recordingSessionRef = useRef(0);
  const recordingStreamRef = useRef<MediaStream | null>(null);
  const scrollRef = useRef<HTMLDivElement>(null);

  const discardRecording = useCallback(() => {
    recordingSessionRef.current += 1;
    cancelRecordingRef.current = true;
    recordingStreamRef.current?.getTracks().forEach((track) => track.stop());
    recordingStreamRef.current = null;
    const recorder = mediaRecorderRef.current;
    mediaRecorderRef.current = null;
    if (recorder && recorder.state !== "inactive") recorder.stop();
  }, []);

  useEffect(() => discardRecording, [conversationId, discardRecording]);

  const [reportOpen, setReportOpen] = useState(false);
  const [reportReason, setReportReason] = useState("");
  const [reportDesc, setReportDesc] = useState("");
  const [reporting, setReporting] = useState(false);

  const [blockConfirmOpen, setBlockConfirmOpen] = useState(false);
  const [blocking, setBlocking] = useState(false);
  const [callingKind, setCallingKind] = useState<"video" | "audio" | null>(null);
  const [ratingMatchId, setRatingMatchId] = useState<string | null>(null);
  const completedMatchId = details?.match_status === "completed" ? details.match_id : undefined;
  const { data: existingRating } = useMatchRating(completedMatchId, user?.id);
  const canRate = !!completedMatchId && existingRating === null;
  const [confirmedMatchId, setConfirmedMatchId] = useState<string | null>(null);
  const [confirmTradeOpen, setConfirmTradeOpen] = useState(false);
  const [confirmingTrade, setConfirmingTrade] = useState(false);
  const [cancelTradeOpen, setCancelTradeOpen] = useState(false);
  const [cancellingTrade, setCancellingTrade] = useState(false);

  useEffect(() => {
    if (!conversationId || !user || details?.match_status !== "accepted") return;
    markHypeOpened(conversationId);
  }, [conversationId, details?.match_status, markHypeOpened, user]);

  useEffect(() => {
    if (details?.match_status !== "completed" || confirmedMatchId !== details.match_id) return;
    setConfirmedMatchId(null);
    toast({ title: "Negociação concluída! ✅", description: "Os dois confirmaram. Avalie sua experiência!" });
    setRatingMatchId(details.match_id);
  }, [confirmedMatchId, details?.match_id, details?.match_status]);

  const handleConfirmTrade = useCallback(async () => {
    if (!user || !details?.match_id) return;
    setConfirmingTrade(true);
    try {
      await confirmTrade(details.match_id, user.id);
      setConfirmTradeOpen(false);
      const key = ["conversation-detail", conversationId, user.id];
      const current = queryClient.getQueryData<typeof details>(key) ?? details;
      if (current.match_status === "cancelled" || current.match_status === "rejected") return;
      setConfirmedMatchId(details.match_id);
      const bothDone = current.match_status === "completed" || current.other_confirmed;
      if (current.match_status === "accepted") {
        queryClient.setQueryData(key, {
          ...current,
          my_confirmed: true,
          match_status: bothDone ? "completed" : "accepted",
        });
      }
      void queryClient.invalidateQueries({ queryKey: ["conversation-detail", conversationId] });
      void queryClient.invalidateQueries({ queryKey: ["matches", user.id] });
      if (!bothDone) toast({ title: "Conclusão confirmada! ✅", description: "Sua confirmação foi registrada." });
    } catch (error: unknown) {
      void queryClient.invalidateQueries({ queryKey: ["conversation-detail", conversationId] });
      void queryClient.invalidateQueries({ queryKey: ["matches", user.id] });
      toast({ title: "Erro ao confirmar negociação", description: getErrorMessage(error), variant: "destructive" });
    } finally {
      setConfirmingTrade(false);
    }
  }, [user, details, conversationId, queryClient]);

  const handleCancelTrade = useCallback(async () => {
    if (!user || !details?.match_id) return;
    setCancellingTrade(true);
    try {
      await cancelProposal(details.match_id, user.id);
      queryClient.setQueryData(["conversation-detail", conversationId, user.id], {
        ...details,
        match_status: "cancelled",
      });
      void queryClient.invalidateQueries({ queryKey: ["conversation-detail", conversationId] });
      void queryClient.invalidateQueries({ queryKey: ["matches", user.id] });
      toast({ title: "Negociação cancelada", description: "A conversa continua no histórico." });
      setCancelTradeOpen(false);
    } catch (error: unknown) {
      void queryClient.invalidateQueries({ queryKey: ["conversation-detail", conversationId] });
      void queryClient.invalidateQueries({ queryKey: ["matches", user.id] });
      toast({ title: "Erro ao desistir da negociação", description: getErrorMessage(error), variant: "destructive" });
    } finally {
      setCancellingTrade(false);
    }
  }, [user, details, conversationId, queryClient]);

  const { data: chatTermsAccepted, isError: termsError, refetch: refetchTerms } = useQuery({
    queryKey: ["chat-terms", user?.id],
    queryFn: async () => {
      const { data, error } = await supabase
        .from("profiles")
        .select("chat_terms_accepted_at")
        .eq("user_id", user!.id)
        .abortSignal(AbortSignal.timeout(8000))
        .single();
      if (error) throw error;
      return !!data?.chat_terms_accepted_at;
    },
    enabled: !!user,
    retry: false,
    networkMode: "always",
  });

  const showSafetyDialog = chatTermsAccepted === false;

  const handleStartCall = useCallback(async (kind: "video" | "audio") => {
    if (!conversationId || callingKind || chatTermsAccepted !== true) return;
    setCallingKind(kind);
    try {
      console.info("[call] start-request", {
        conversationId,
        kind,
        runtime: getCallRuntimeDiagnostics(kind),
      });
      const media = await preflightCallMedia(kind);
      console.info("[call] media-preflight-ok", { conversationId, kind, media });
      const tk = await startCall(conversationId, kind);
      console.info("[call] token-created", {
        conversationId: tk.conversation_id,
        callSessionId: tk.call_session_id,
        kind: tk.kind,
        urlHost: (() => {
          try { return new URL(tk.url).host; } catch { return "invalid-url"; }
        })(),
      });
      navigate(`/chamada/${tk.room_name}`, {
        state: {
          token: tk.token,
          url: tk.url,
          callSessionId: tk.call_session_id,
          kind: tk.kind,
          conversationId: tk.conversation_id,
          isCaller: true,
        },
      });
    } catch (error: unknown) {
      console.error("[call] start-failed", {
        conversationId,
        kind,
        error: describeCallError(error),
        runtime: getCallRuntimeDiagnostics(kind),
      });
      toast({ title: "Não foi possível iniciar a chamada", description: getErrorMessage(error), variant: "destructive" });
    } finally {
      setCallingKind(null);
    }
  }, [conversationId, callingKind, navigate, chatTermsAccepted]);

  const handleLoadOlderMessages = useCallback(async () => {
    const container = scrollRef.current;
    const anchor = container?.querySelector("[data-chat-message]");
    const anchorOffset = container && anchor
      ? anchor.getBoundingClientRect().top + container.scrollTop
      : null;
    const result = await fetchNextPage();
    setOlderMessagesFailed(result.isFetchNextPageError);
    if (result.isError || !container || !anchor || anchorOffset === null) return;
    requestAnimationFrame(() => {
      if (scrollRef.current !== container || !container.contains(anchor)) return;
      container.scrollTop += anchor.getBoundingClientRect().top + container.scrollTop - anchorOffset;
    });
  }, [fetchNextPage]);

  useEffect(() => {
    if (!draftKey || sending) return;
    const pending = pendingTextRef.current;
    const failure = failedTextToast.current;
    if (!pending.length && !failure) return;

    const acknowledged = (requestId: string) => confirmedRestoredIds?.includes(requestId) || messages.some((message) =>
      message.request_id === requestId && message.message_type === "text"
      && message.sender_id === user?.id && message.conversation_id === conversationId,
    );
    const confirmed = pending.filter((attempt) => acknowledged(attempt.requestId));
    if (confirmed.length) {
      const ids = new Set(confirmed.map((attempt) => attempt.requestId));
      pendingTextRef.current = pending.filter((attempt) => !ids.has(attempt.requestId));
      for (const attempt of confirmed) clearPendingText(draftKey, attempt.requestId);
      setText((current) => confirmed.some((attempt) => current.trim() === attempt.draft) ? "" : current);
    }
    if (failure && acknowledged(failure.requestId)) {
      failure.dismiss();
      failedTextToast.current = undefined;
    }
  }, [confirmedRestoredIds, conversationId, draftKey, messages, sending, user?.id]);

  const handleSend = async () => {
    const draft = text;
    const trimmed = draft.trim();
    if (!trimmed || !draftKey || sendInFlightRef.current) return;
    const previous = pendingTextRef.current.find((attempt) => attempt.draft === trimmed);
    const attempt = previous ?? { draft: trimmed, requestId: crypto.randomUUID() };
    if (!previous) pendingTextRef.current = [...pendingTextRef.current, attempt];
    const pending = { draft: trimmed, attempts: pendingTextRef.current };
    writePendingText(draftKey, pending);
    sendInFlightRef.current = true;
    setShowAttachMenu(false);
    try {
      if (usesDurablePendingChat()) await persistPendingText(draftKey, pending);
      await send({ content: trimmed, requestId: attempt.requestId });
      if (failedTextToast.current?.requestId === attempt.requestId) {
        failedTextToast.current.dismiss();
        failedTextToast.current = undefined;
      }
      clearPendingText(draftKey, attempt.requestId);
      pendingTextRef.current = pendingTextRef.current.filter((entry) => entry.requestId !== attempt.requestId);
      setText((current) => current.trim() === attempt.draft ? "" : current);
    } catch {
      const notification = toast({ title: "Não foi possível enviar a mensagem", description: "Seu texto foi mantido. Tente novamente.", variant: "destructive" });
      if (notification?.dismiss) failedTextToast.current = { requestId: attempt.requestId, dismiss: notification.dismiss };
    } finally {
      sendInFlightRef.current = false;
    }
  };

  const handleDraftChange = (value: string) => {
    if (draftKey) {
      const attempts = pendingTextRef.current;
      const pending = { draft: value, attempts };
      writePendingText(draftKey, pending);
      if (attempts.some((attempt) => attempt.draft === text.trim() || attempt.draft === value.trim())) {
        void persistPendingText(draftKey, pending).catch(() => {});
      }
    }
    setText(value);
  };

  useEffect(() => {
    if (pendingAudio && messages.some(message =>
      message.sender_id === user?.id && message.request_id === pendingAudio.requestId
    )) {
      setPendingAudio(null);
    }
  }, [messages, pendingAudio, user?.id]);

  const handleFileSelect = useCallback(async (file: File, type: MessageType, retryId?: string) => {
    const requestId = type === "audio" ? retryId ?? crypto.randomUUID() : undefined;
    if (requestId) setPendingAudio({ file, requestId });
    if (sendInFlightRef.current) return;
    sendInFlightRef.current = true;
    setShowAttachMenu(false);
    setUploading(true);
    try {
      const mediaUrl = await uploadMedia({ file, type, ...(requestId ? { requestId } : {}) });
      const label = type === "image" ? "📷 Imagem" : type === "video" ? "🎬 Vídeo" : "🎤 Áudio";
      await send({ content: label, messageType: type, mediaUrl, ...(requestId ? { requestId } : {}) });
      if (requestId) setPendingAudio(current => current?.requestId === requestId ? null : current);
    } catch (error) {
      toast({
        title: requestId ? "Não foi possível enviar o áudio" : "Erro",
        description: requestId ? "A gravação foi mantida neste chat." : getErrorMessage(error, "Falha ao enviar mídia."),
        variant: "destructive",
      });
    } finally {
      sendInFlightRef.current = false;
      setUploading(false);
    }
  }, [uploadMedia, send]);

  const handleDiscardAudio = async () => {
    if (!conversationId || !pendingAudio || sendInFlightRef.current) return;
    const { file, requestId } = pendingAudio;
    sendInFlightRef.current = true;
    setDiscardingAudio(true);
    try {
      const result = await discardPendingChatAudio(conversationId, requestId, file);
      setPendingAudio(current => current?.requestId === requestId ? null : current);
      if (result === "sent") {
        void refetchMessages();
        toast({ title: "O áudio já foi enviado", description: "Ele está no histórico da conversa." });
      }
    } catch {
      toast({ title: "Não foi possível descartar o áudio", description: "Tente novamente quando a conexão voltar.", variant: "destructive" });
    } finally {
      sendInFlightRef.current = false;
      setDiscardingAudio(false);
    }
  };

  const startRecording = useCallback(async () => {
    const sessionId = ++recordingSessionRef.current;
    const resetFailedRecording = () => {
      discardRecording();
      setIsRecording(false);
      setIsRecordingLocked(false);
    };
    try {
      const stream = await navigator.mediaDevices.getUserMedia({ audio: true });
      if (sessionId !== recordingSessionRef.current) {
        stream.getTracks().forEach((track) => track.stop());
        return;
      }
      recordingStreamRef.current = stream;
      recordingStartedAtRef.current = Date.now();
      cancelRecordingRef.current = false;

      const isAppleBrowser = /iPad|iPhone|iPod|Macintosh/.test(navigator.userAgent) && "ontouchend" in document;
      const candidates = isAppleBrowser
        ? ["audio/mp4;codecs=mp4a.40.2", "audio/mp4", "audio/aac", "audio/webm;codecs=opus", "audio/webm"]
        : ["audio/webm;codecs=opus", "audio/webm", "audio/ogg;codecs=opus", "audio/mp4"];
      const mimeType = candidates.find((candidate) => MediaRecorder.isTypeSupported(candidate)) || "";
      const recorder = mimeType ? new MediaRecorder(stream, { mimeType }) : new MediaRecorder(stream);
      const chunks: Blob[] = [];
      console.log("[audio] recorder created", { mimeType: recorder.mimeType, sessionId });

      recorder.ondataavailable = (e) => {
        if (sessionId !== recordingSessionRef.current) {
          console.warn("[audio] stale chunk ignored", { sessionId, size: e.data?.size || 0 });
          return;
        }
        if (e.data && e.data.size > 0) {
          chunks.push(e.data);
          console.log("[audio] chunk", e.data.size, "total chunks:", chunks.length);
        }
      };

      recorder.onerror = (event: Event & { error?: unknown }) => {
        if (sessionId !== recordingSessionRef.current) return;
        resetFailedRecording();
        console.error("[audio] recorder error", event.error || event);
        toast({ title: "Erro", description: "Falha durante a gravação. Grave novamente.", variant: "destructive" });
      };

      recorder.onstop = async () => {
        if (recordingStreamRef.current === stream) {
          stream.getTracks().forEach((track) => track.stop());
          recordingStreamRef.current = null;
        }
        if (mediaRecorderRef.current === recorder) mediaRecorderRef.current = null;

        // ignora se for de uma sessão antiga
        if (sessionId !== recordingSessionRef.current) {
          console.warn("[audio] stale onstop ignored", sessionId);
          return;
        }

        if (cancelRecordingRef.current) {
          cancelRecordingRef.current = false;
          console.log("[audio] cancelled by user");
          return;
        }

        const actualType = (recorder.mimeType || mimeType || "audio/webm").split(";")[0];
        const ext = actualType.includes("mp4") || actualType.includes("aac") || actualType.includes("m4a")
          ? "m4a"
          : actualType.includes("ogg") ? "ogg" : "webm";
        const blob = new Blob(chunks, { type: actualType });
        const durationMs = Date.now() - recordingStartedAtRef.current;
        const firstBytes = Array.from(new Uint8Array(await blob.slice(0, 4).arrayBuffer())).map((b) => b.toString(16).padStart(2, "0")).join(" ");
        if (sessionId !== recordingSessionRef.current) return;
        console.log("[audio] onstop", { size: blob.size, chunks: chunks.length, durationMs, actualType, ext, firstBytes });

        if (durationMs < 400) {
          toast({ title: "Segure para gravar", description: "Mantenha o botão pressionado para gravar áudio." });
          return;
        }
        if (!blob.size) {
          toast({ title: "Erro", description: "Áudio vazio. Tente novamente.", variant: "destructive" });
          return;
        }
        const playable = await isLikelyPlayableAudio(blob, actualType);
        if (sessionId !== recordingSessionRef.current) return;
        if (!playable) {
          console.error("[audio] invalid audio container", { actualType, firstBytes, size: blob.size });
          toast({ title: "Erro", description: "Falha ao finalizar o áudio. Grave novamente.", variant: "destructive" });
          return;
        }
        const file = new File([blob], `audio_${Date.now()}.${ext}`, { type: actualType });
        await handleFileSelect(file, "audio");
      };

      // H12: usar start() sem timeslice — o último chunk é entregue automaticamente no onstop,
      // evitando chunks tardios em alguns Android/iOS.
      mediaRecorderRef.current = recorder;
      recorder.start();
      setIsRecording(true);
      setShowAttachMenu(false);
    } catch (error: unknown) {
      if (sessionId !== recordingSessionRef.current) return;
      const microphoneOpened = !!recordingStreamRef.current;
      resetFailedRecording();
      console.error("[audio] startRecording error", error);
      let description = microphoneOpened ? "Não foi possível iniciar a gravação. Tente novamente." : "Não foi possível acessar o microfone.";
      const errorName = error instanceof DOMException ? error.name : "";
      if (errorName === "NotAllowedError") description = "Permissão negada. Libere o microfone nas configurações.";
      else if (errorName === "NotFoundError") description = "Nenhum microfone encontrado.";
      else if (errorName === "NotReadableError") description = "Microfone em uso por outro app.";
      toast({ title: "Erro", description, variant: "destructive" });
    }
  }, [discardRecording, handleFileSelect]);

  const stopRecording = useCallback((cancel = false) => {
    setIsRecordingLocked(false);
    cancelRecordingRef.current = cancel;
    const recorder = mediaRecorderRef.current;
    if (!recorder || recorder.state === "inactive") recordingSessionRef.current += 1;
    if (recorder && recorder.state !== "inactive") {
      try {
        // H12: não chama requestData() — deixa o navegador entregar o último chunk no onstop
        recorder.stop();
      } catch (e) {
        console.error("[audio] stop error", e);
      }
    }
    setIsRecording(false);
  }, []);

  const handleReport = async () => {
    if (!user || !details?.other_user_id || !reportReason) return;
    setReporting(true);
    try {
      await createReport(user.id, details.other_user_id, reportReason, reportDesc || undefined);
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

  const handleBlock = async () => {
    if (!user || !details?.other_user_id) return;
    setBlocking(true);
    try {
      await blockUser(user.id, details.other_user_id);
      await hideBlockedListings(queryClient, user.id, details.other_user_id);
      await Promise.all([
        queryClient.invalidateQueries({ queryKey: ["blocked-users", user.id] }),
        queryClient.invalidateQueries({ queryKey: ["recommended-items"] }),
      ]);
      toast({ title: "Usuário bloqueado 🚫", description: "Você não verá mais itens deste usuário." });
      setBlockConfirmOpen(false);
      navigate("/chat");
    } catch {
      toast({ title: "Erro ao bloquear", variant: "destructive" });
    } finally {
      setBlocking(false);
    }
  };

  const handleArchiveConversation = useCallback(async () => {
    if (!conversationId) return;
    try {
      await archiveMutation.mutateAsync(conversationId);
      toast({ title: "Conversa arquivada" });
      navigate("/chat");
    } catch (error: unknown) {
      toast({
        title: "Erro ao arquivar",
        description: getErrorMessage(error),
        variant: "destructive",
      });
    }
  }, [archiveMutation, conversationId, navigate]);

  const handleDeleteMessage = useCallback(async (messageId: string) => {
    if (!conversationId) return;
    try {
      await deleteMessageMutation.mutateAsync({ messageId, conversationId });
      toast({ title: "Mensagem apagada" });
    } catch (error: unknown) {
      toast({
        title: "Erro ao apagar mensagem",
        description: getErrorMessage(error),
        variant: "destructive",
      });
    }
  }, [conversationId, deleteMessageMutation]);

  // Keep the completed negotiation conversation available as a record and for follow-up.
  const chatUnavailable =
    details?.match_status === "cancelled" ||
    details?.match_status === "rejected";
  const loadingError = blockQuery.isError || (detailsError && !details) || (messagesError && !isFetchNextPageError && !messagesRefreshFailed);
  const chatLocked = !details || chatUnavailable || conversationBlocked || loadingError;

  useEffect(() => {
    if (!chatLocked && chatTermsAccepted === true) return;
    discardRecording();
    setIsRecording(false);
    setIsRecordingLocked(false);
  }, [chatLocked, chatTermsAccepted, discardRecording]);

  return (
    <div className="hypou-screen flex flex-col h-[100dvh] bg-background text-foreground font-display overflow-hidden">
      {user && (
        <ChatSafetyDialog
          open={showSafetyDialog}
          userId={user.id}
          onAccepted={() => queryClient.setQueryData(["chat-terms", user.id], true)}
        />
      )}

      <ChatHeader
        details={details}
        loading={detailsLoading}
        callingKind={callingKind}
        onStartCall={handleStartCall}
        onOpenReport={() => setReportOpen(true)}
        onOpenBlock={() => setBlockConfirmOpen(true)}
        onOpenRate={canRate ? () => setRatingMatchId(completedMatchId) : undefined}
        onArchiveConversation={handleArchiveConversation}
        archiving={archiveMutation.isPending}
        locked={chatLocked || chatTermsAccepted !== true}
      />

      {details && user && (
        <RatingDialog
          open={canRate && ratingMatchId === completedMatchId}
          onClose={() => setRatingMatchId(null)}
          matchId={details.match_id}
          raterId={user.id}
          ratedId={details.other_user_id}
          ratedName={details.other_user.display_name || "Usuário"}
        />
      )}

      {details && (
        <TradeContextCard
          myItem={details.my_item}
          otherItem={details.other_item}
          matchStatus={details.match_status}
          cashAmountCents={details.cash_amount_cents}
          cashPayerLabel={details.cash_only
            ? details.cash_payer_user_id === user?.id ? "Você oferece" : "A outra pessoa oferece"
            : details.cash_payer_user_id === user?.id ? "Você completa" : "A outra pessoa completa"}
          cashOnly={details.cash_only}
        />
      )}

      {details?.match_status === "accepted" && (
        <div className="shrink-0 px-4 py-2 border-b border-foreground/5 bg-card/30">
          {details.my_confirmed ? (
            <div className="flex items-center justify-center gap-2 text-xs font-semibold text-success py-1.5">
              <CheckCircle2 className="h-4 w-4" />
              <span>Sua confirmação foi registrada</span>
            </div>
          ) : (
            <button
              onClick={() => setConfirmTradeOpen(true)}
              className="w-full flex items-center justify-center gap-2 py-2.5 rounded-full bg-primary text-primary-foreground text-sm font-bold active:scale-[0.98] transition neon-glow"
            >
              <CheckCircle2 className="h-4 w-4" />
              {details.cash_only ? (details.other_confirmed ? "Concluir negociação" : "Confirmar negociação concluída") : (details.other_confirmed ? "Concluir troca" : "Já troquei, confirmar entrega")}
            </button>
          )}
          <button
            type="button"
            onClick={() => setCancelTradeOpen(true)}
            className="mx-auto mt-2 block px-3 py-1 text-xs font-semibold text-destructive/90 underline underline-offset-2"
          >
            Desistir da negociação
          </button>
        </div>
      )}

      <AlertDialog open={confirmTradeOpen} onOpenChange={setConfirmTradeOpen}>
        <AlertDialogContent>
          <AlertDialogHeader>
            <AlertDialogTitle>{details?.cash_only ? "Confirmar conclusão da negociação?" : "Confirmar entrega da troca?"}</AlertDialogTitle>
            <AlertDialogDescription>
              {details?.cash_only
                ? "Confirme apenas quando a entrega e o pagamento tiverem sido combinados e realizados fora do Hypou. O app não processa pagamentos. A conversa continuará disponível."
                : "Confirme apenas se vocês já trocaram os itens pessoalmente. Quando os dois confirmarem, a troca será concluída, mas a conversa continuará disponível."}
            </AlertDialogDescription>
          </AlertDialogHeader>
          <AlertDialogFooter>
            <AlertDialogCancel disabled={confirmingTrade}>Ainda não</AlertDialogCancel>
            <AlertDialogAction onClick={handleConfirmTrade} disabled={confirmingTrade}>
              {confirmingTrade ? <Loader2 className="h-4 w-4 animate-spin" /> : details?.cash_only ? "Sim, concluímos" : "Sim, já troquei"}
            </AlertDialogAction>
          </AlertDialogFooter>
        </AlertDialogContent>
      </AlertDialog>

      <AlertDialog open={cancelTradeOpen} onOpenChange={setCancelTradeOpen}>
        <AlertDialogContent>
          <AlertDialogHeader>
            <AlertDialogTitle>Desistir desta negociação?</AlertDialogTitle>
            <AlertDialogDescription>
              Use esta opção apenas antes da entrega física. A conversa será preservada como histórico, mas a troca não poderá ser retomada.
            </AlertDialogDescription>
          </AlertDialogHeader>
          <AlertDialogFooter>
            <AlertDialogCancel disabled={cancellingTrade}>Voltar</AlertDialogCancel>
            <AlertDialogAction onClick={handleCancelTrade} disabled={cancellingTrade} className="bg-destructive text-destructive-foreground hover:bg-destructive/90">
              {cancellingTrade ? <Loader2 className="h-4 w-4 animate-spin" /> : "Desistir"}
            </AlertDialogAction>
          </AlertDialogFooter>
        </AlertDialogContent>
      </AlertDialog>

      <MessageList
        key={conversationId}
        ref={scrollRef}
        messages={messages}
        isLoading={isLoading}
        hideEmptyState={loadingError}
        currentUserId={user?.id}
        onDeleteMessage={handleDeleteMessage}
        hasOlderMessages={!!hasNextPage}
        isLoadingOlder={isFetchingNextPage}
        olderMessagesFailed={olderMessagesFailed || isFetchNextPageError}
        onLoadOlder={handleLoadOlderMessages}
        onRetryMedia={refetchMessages}
      />

      {loadingError && <div role="alert" className="px-4 py-3 text-center text-sm text-destructive">Não foi possível carregar a conversa. Confira sua conexão e tente novamente.<button type="button" onClick={() => { void blockQuery.refetch(); void refetchDetails(); void refetchMessages(); }} className="block mx-auto min-h-11 px-4 font-semibold">Tentar novamente</button></div>}

      {messagesRefreshFailed && !loadingError && (
        <div role="alert" className="px-4 py-3 text-center text-sm text-destructive">
          Não foi possível atualizar o histórico de mensagens.
          <button type="button" onClick={() => void refetchMessages()} className="block mx-auto min-h-11 px-4 font-semibold">
            Tentar novamente
          </button>
        </div>
      )}

      {chatLocked && !loadingError && !detailsLoading && !blockQuery.isPending && (
        <div className="shrink-0 px-4 py-5 border-t border-foreground/5 bg-card/50 backdrop-blur-xl text-center">
          <p className="text-sm font-semibold text-foreground/80">
            {conversationBlocked ? "Conversa indisponível 🔒" : "Conversa encerrada 🔒"}
          </p>
          <p className="text-xs text-foreground/50 mt-1">
            {conversationBlocked
              ? "A comunicação foi desativada nesta conversa. O histórico permanece disponível."
              : "Esta negociação foi encerrada. O histórico permanece disponível."}
          </p>
        </div>
      )}

      {!chatLocked && chatTermsAccepted === undefined && (
        <div className="shrink-0 border-t border-foreground/5 px-4 py-4 text-center text-sm text-muted-foreground">
          {termsError ? (
            <div role="alert">
              <p>Não foi possível verificar os termos do chat.</p>
              <button onClick={() => void refetchTerms()} className="mt-2 min-h-11 px-4 font-semibold text-primary">
                Tentar novamente
              </button>
            </div>
          ) : <p role="status">Verificando acesso ao chat...</p>}
        </div>
      )}

      {!chatLocked && chatTermsAccepted === true && (
        <MessageInput
          text={text}
          setText={handleDraftChange}
          onSend={handleSend}
          sending={sending}
          uploading={uploading}
          isRecording={isRecording}
          isRecordingLocked={isRecordingLocked}
          showAttachMenu={showAttachMenu}
          setShowAttachMenu={setShowAttachMenu}
          onStartRecording={startRecording}
          onStopRecording={stopRecording}
          onLockRecording={() => setIsRecordingLocked(true)}
          onFileSelect={handleFileSelect}
          audioRetry={pendingAudio ? {
            discarding: discardingAudio,
            onRetry: () => void handleFileSelect(pendingAudio.file, "audio", pendingAudio.requestId),
            onDiscard: () => void handleDiscardAudio(),
          } : undefined}
        />
      )}

      <ReportDialogs
        reportOpen={reportOpen}
        setReportOpen={setReportOpen}
        reportReason={reportReason}
        setReportReason={setReportReason}
        reportDesc={reportDesc}
        setReportDesc={setReportDesc}
        reporting={reporting}
        onReport={handleReport}
        blockConfirmOpen={blockConfirmOpen}
        setBlockConfirmOpen={setBlockConfirmOpen}
        blocking={blocking}
        onBlock={handleBlock}
      />
    </div>
  );
};

function AndroidConversationEntry({ draftKey }: { draftKey: string }) {
  const [ready, setReady] = useState(false);
  useEffect(() => {
    let active = true;
    void loadDurablePendingText(draftKey).then((pending) => {
      if (active && pending) writePendingText(draftKey, pending);
    }).catch(() => {}).finally(() => {
      if (active) setReady(true);
    });
    return () => { active = false; };
  }, [draftKey]);

  return ready ? <ConversationScreen /> : (
    <div role="status" className="flex min-h-dvh items-center justify-center text-sm text-muted-foreground">
      Carregando conversa…
    </div>
  );
}

export default function Conversa() {
  const { user } = useAuth();
  const { conversationId } = useParams<{ conversationId: string }>();
  if (user && conversationId && usesDurablePendingChat()) {
    const draftKey = pendingTextKey(user.id, conversationId);
    return <AndroidConversationEntry key={draftKey} draftKey={draftKey} />;
  }
  return <ConversationScreen key={`${user?.id ?? ""}:${conversationId ?? ""}`} />;
}
