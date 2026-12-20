import { confirmStorageUpload } from "@/lib/storageUploadReceipt";
import { supabase } from "@/integrations/supabase/client";
import { trackProductEventSafely } from "@/services/productAnalyticsService";
import { normalizeVideoFile, validateChatMedia, prepareImageForUpload, verifyVideoDecoding } from "@/lib/fileValidation";
import { formatValue } from "@/lib/utils";
import { previewItemMediaUrls } from "@/services/itemMediaService";

export type MessageType = 'text' | 'image' | 'video' | 'audio' | 'system';
export type ChatMediaKind = "image" | "video" | "audio";
const PRIVATE_CHAT_MEDIA_PREFIX = "chat-media-private:";

export interface Message {
  id: string;
  conversation_id: string;
  sender_id: string;
  content: string;
  message_type: MessageType;
  media_url: string | null;
  read_at: string | null;
  created_at: string;
  deleted_at?: string | null;
  deleted_by?: string | null;
  request_id?: string | null;
}

export const isDeletedMessage = (message: Pick<Message, "deleted_at">) => !!message.deleted_at;

export interface ConversationWithDetails {
  id: string;
  match_id: string;
  created_at: string;
  updated_at?: string | null;
  other_user: {
    user_id: string;
    display_name: string | null;
    avatar_url: string | null;
  };
  other_item: {
    name: string;
    market_value: number;
    image_url: string | null;
  };
  my_item: {
    name: string;
  };
  last_message: Message | null;
  last_message_at?: string | null;
  unread_count: number;
  match_status: string;
  cash_only: boolean;
  cash_amount_cents: number;
  hype_opened_at?: string | null;
}

export const getConversationIdForMatch = async (matchId: string, callerSignal?: AbortSignal): Promise<string | null> => {
  const timeout = AbortSignal.timeout(8000);
  const signal = callerSignal ? AbortSignal.any([callerSignal, timeout]) : timeout;
  const { data, error } = await supabase
    .from("conversations")
    .select("id")
    .eq("match_id", matchId)
    .abortSignal(signal)
    .maybeSingle();

  if (error) throw error;
  return data?.id ?? null;
};

export type ConversationArchiveMode = "main" | "archived" | "all";
export const CHAT_MESSAGE_PAGE_SIZE = 50;

export const getArchivedConversationIds = async (userId: string): Promise<Set<string>> => {
  const { data, error } = await (supabase as any)
    .from("conversation_archives")
    .select("conversation_id")
    .eq("user_id", userId);

  if (error) throw error;
  return new Set(((data || []) as Array<{ conversation_id: string }>).map((row) => row.conversation_id));
};

async function verifyArchiveState(userId: string, conversationIds: string[], archived: boolean) {
  try {
    const { data, error } = await (supabase as any).from("conversation_archives")
      .select("conversation_id")
      .eq("user_id", userId)
      .in("conversation_id", conversationIds)
      .abortSignal(AbortSignal.timeout(5000));
    return !error && Array.isArray(data) && data.length === (archived ? conversationIds.length : 0);
  } catch {
    return false;
  }
}

export const archiveConversation = async (conversationId: string, userId: string): Promise<void> => {
  await archiveConversations([conversationId], userId);
};

export const archiveConversations = async (conversationIds: string[], userId: string): Promise<void> => {
  const uniqueConversationIds = [...new Set(conversationIds)].filter(Boolean);
  if (uniqueConversationIds.length === 0) return;

  const { error, status } = await (supabase as any)
    .from("conversation_archives")
    .upsert(
      uniqueConversationIds.map((conversationId) => ({ conversation_id: conversationId, user_id: userId })),
      { onConflict: "user_id,conversation_id" },
    )
    .abortSignal(AbortSignal.timeout(8000));

  if (error && !((status === 0 || status >= 500) && await verifyArchiveState(userId, uniqueConversationIds, true))) throw error;
};

export const unarchiveConversation = async (conversationId: string, userId: string): Promise<void> => {
  const { error, status } = await (supabase as any)
    .from("conversation_archives")
    .delete()
    .eq("conversation_id", conversationId)
    .eq("user_id", userId)
    .abortSignal(AbortSignal.timeout(8000));

  if (error && !((status === 0 || status >= 500) && await verifyArchiveState(userId, [conversationId], false))) throw error;
};

export const markConversationHypeOpened = async (conversationId: string, userId: string): Promise<void> => {
  const writeOpening = () => (supabase as any)
    .from("conversation_hype_states")
    .upsert(
      { conversation_id: conversationId, user_id: userId },
      { onConflict: "conversation_id,user_id", ignoreDuplicates: true },
    )
    .abortSignal(AbortSignal.timeout(6000));

  const { error, status } = await writeOpening();
  if (!error) return;
  if (status !== 0 && status < 500) throw error;
  const retry = await writeOpening();
  if (retry.error) throw retry.error;
};

export const CONVERSATION_PAGE_SIZE = 30;
export type MessageCursor = Pick<Message, "created_at" | "id">;
export type ConversationCursor = { last_message_at: string; id: string };

export const getConversations = async (
  _userId: string,
  archiveMode: ConversationArchiveMode = "main",
  before?: ConversationCursor,
  callerSignal?: AbortSignal,
): Promise<ConversationWithDetails[]> => {
  const timeout = AbortSignal.timeout(8000);
  const signal = callerSignal ? AbortSignal.any([callerSignal, timeout]) : timeout;
  const { data, error } = await supabase.rpc("conversation_page", {
    p_mode: archiveMode, p_limit: CONVERSATION_PAGE_SIZE,
    ...(before ? { p_before: before.last_message_at, p_before_id: before.id } : {}),
  }).abortSignal(signal);
  if (error) throw error;
  const rows = data as unknown as ConversationWithDetails[] || [];
  const images = await previewItemMediaUrls(rows.flatMap(row => row.other_item?.image_url ? [row.other_item.image_url] : []));
  return rows.map(row => ({
    ...row,
    other_item: { ...row.other_item, image_url: row.other_item?.image_url ? images.get(row.other_item.image_url) || null : null },
    my_item: row.cash_only ? { name: `Oferta em dinheiro ${formatValue(row.cash_amount_cents)}` } : row.my_item,
  }));
};

export const getMessages = async (conversationId: string, before?: MessageCursor): Promise<Message[]> => {
  let query = supabase.from("messages").select("*").eq("conversation_id", conversationId)
    .order("created_at", { ascending: false }).order("id", { ascending: false })
    .limit(CHAT_MESSAGE_PAGE_SIZE);
  if (before) {
    const timestamp = JSON.stringify(before.created_at);
    const id = JSON.stringify(before.id);
    query = query.or(`created_at.lt.${timestamp},and(created_at.eq.${timestamp},id.lt.${id})`);
  }
  const { data, error } = await query.abortSignal(AbortSignal.timeout(8000));
  if (error) throw error;
  const page = await Promise.all((data || []).map((message: any) => resolveMessageMedia({
    ...message, message_type: message.message_type as MessageType,
  })));
  return page.reverse();
};

export const resolveMessageMedia = async (message: Message): Promise<Message> => {
  if (!message.media_url?.startsWith(PRIVATE_CHAT_MEDIA_PREFIX)) return message;
  const path = message.media_url.slice(PRIVATE_CHAT_MEDIA_PREFIX.length);
  const { data, error } = await supabase.storage
    .from("chat-media-private")
    .createSignedUrl(path, 60 * 60);
  if (error || !data?.signedUrl) return { ...message, media_url: null };
  return { ...message, media_url: data.signedUrl };
};

export async function getConfirmedTextRequestIds(conversationId: string, senderId: string, requestIds: string[]) {
  const { data, error } = await supabase.from("messages").select("request_id")
    .eq("conversation_id", conversationId)
    .eq("sender_id", senderId)
    .eq("message_type", "text")
    .in("request_id", requestIds)
    .abortSignal(AbortSignal.timeout(5000));
  if (error) throw error;
  return (data ?? []).flatMap(({ request_id }) => request_id ? [request_id] : []);
}

async function readSentMessage(
  conversationId: string,
  senderId: string,
  field: "request_id" | "media_url",
  value: string,
  uncertain: boolean,
) {
  const signal = AbortSignal.timeout(uncertain ? 4000 : field === "request_id" ? 5000 : 8000);
  for (const delay of uncertain ? [0, 400, 800, 1200] : [0]) {
    if (delay) await new Promise<void>((resolve) => setTimeout(resolve, delay));
    signal.throwIfAborted();
    const { data, error, status } = await supabase.from("messages").select("*")
      .eq("conversation_id", conversationId).eq("sender_id", senderId).eq(field, value).limit(1)
      .abortSignal(signal).maybeSingle();
    if (error) {
      if (uncertain && (status === 0 || status >= 500)) continue;
      throw error;
    }
    if (data) return data;
  }
  return null;
}

export const sendMessage = async (
  conversationId: string,
  senderId: string,
  content: string,
  messageType: MessageType = 'text',
  mediaUrl: string | null = null,
  requestId?: string
) => {
  const { data, error, status } = await supabase.rpc("send_message", {
    p_conversation_id: conversationId,
    p_content: content,
    p_message_type: messageType,
    p_media_url: mediaUrl,
    ...(requestId ? { p_request_id: requestId } : {}),
  }).abortSignal(AbortSignal.timeout(8000));

  if (error) {
    const uncertain = status === 0 || status >= 500;
    if (requestId && messageType === "text" && !mediaUrl
      && (uncertain || error.message === "conversation_closed")) {
      const saved = await readSentMessage(conversationId, senderId, "request_id", requestId, uncertain)
        .catch(() => null);
      const normalized = content.replace(/^[\t-\r \u00A0\u1680\u2000-\u200B\u2028\u2029\u202F\u205F\u3000\uFEFF]+|[\t-\r \u00A0\u1680\u2000-\u200B\u2028\u2029\u202F\u205F\u3000\uFEFF]+$/gu, "");
      if (saved?.message_type === "text" && saved.content === normalized) {
        return resolveMessageMedia({ ...saved, message_type: "text" });
      }
    }
    if (mediaUrl?.startsWith(`chat-media-private:${conversationId}/${senderId}/`)) {
      try {
        const saved = await readSentMessage(conversationId, senderId, "media_url", mediaUrl, uncertain);
        if (saved) return resolveMessageMedia({ ...saved, message_type: saved.message_type as MessageType });
        // A missing message is inconclusive while a timed-out RPC may still commit.
        if (status === 400 && error.code === "P0001") {
          const { error: cleanupError } = await supabase.storage.from("chat-media-private").remove([mediaUrl.slice(PRIVATE_CHAT_MEDIA_PREFIX.length)]);
          if (cleanupError) throw cleanupError;
        }
      } catch (cleanupError) { console.error("Chat upload recovery failed", cleanupError); }
    }
    throw error;
  }
  trackProductEventSafely("message_sent", senderId, { type: messageType });
  return resolveMessageMedia(data as Message);
};

export const deleteMessage = async (messageId: string, userId: string) => {
  const { error, status } = await supabase.rpc("soft_delete_message", { p_message_id: messageId })
    .abortSignal(AbortSignal.timeout(8000));
  if (!error) return;

  if (status === 0 || status >= 500) {
    const receipt = await supabase.from("messages").select("id")
      .eq("id", messageId).eq("sender_id", userId).eq("deleted_by", userId)
      .abortSignal(AbortSignal.timeout(4000)).maybeSingle();
    if (!receipt.error && receipt.data?.id === messageId) return;
  }
  throw error;
};

const chatMediaExtension = (file: File, type: MessageType) => file.name.split('.').pop() || (type === 'audio' ? 'webm' : 'jpg');

export const discardPendingChatAudio = async (conversationId: string, requestId: string, file: File) => {
  const { data, error } = await supabase.rpc("discard_pending_chat_audio", {
    p_conversation_id: conversationId,
    p_request_id: requestId,
    p_extension: chatMediaExtension(file, "audio"),
  }).abortSignal(AbortSignal.timeout(8000));
  if (error) throw error;
  if (data !== "discarded" && data !== "sent") throw new Error("Descarte não confirmado.");
  return data;
};

export const uploadChatMedia = async (
  conversationId: string,
  userId: string,
  file: File,
  type: MessageType,
  requestId?: string
): Promise<string> => {
  const mediaType: ChatMediaKind = type === 'video' || type === 'audio' ? type : 'image';
  let finalFile = file;
  if (mediaType === 'video') {
    finalFile = normalizeVideoFile(file);
    await verifyVideoDecoding(finalFile);
  } else {
    const validationError = validateChatMedia(file, mediaType);
    if (validationError) throw new Error(validationError);
    if (mediaType === 'image') finalFile = await prepareImageForUpload(file);
  }
  const ext = chatMediaExtension(finalFile, type);
  const path = `${conversationId}/${userId}/${requestId ?? crypto.randomUUID()}.${ext}`;

  const { error } = await supabase.storage
    .from("chat-media-private")
    .upload(path, finalFile, { cacheControl: "3600", upsert: false, contentType: finalFile.type });

  if (error) await confirmStorageUpload("chat-media-private", path, error);

  return `${PRIVATE_CHAT_MEDIA_PREFIX}${path}`;
};

export const markMessagesAsRead = async (conversationId: string, userId: string, signal?: AbortSignal) => {
  const writeReceipt = () => {
    signal?.throwIfAborted();
    const deadline = AbortSignal.timeout(6000);
    return supabase
      .from("messages")
      .update({ read_at: new Date().toISOString() })
      .eq("conversation_id", conversationId)
      .neq("sender_id", userId)
      .is("read_at", null)
      .abortSignal(signal ? AbortSignal.any([signal, deadline]) : deadline);
  };

  const { error, status } = await writeReceipt();
  if (!error) return;
  if (status !== 0 && status < 500) throw error;
  const retry = await writeReceipt();
  if (retry.error) throw retry.error;
};

export const subscribeToMessages = (
  conversationId: string,
  onMessage: (msg: Message, inserted: boolean) => void,
  onSubscribed?: () => void,
) => {
  const channel = supabase
    .channel(`messages:${conversationId}`)
    .on(
      "postgres_changes",
      {
        event: "*",
        schema: "public",
        table: "messages",
        filter: `conversation_id=eq.${conversationId}`,
      },
      async (payload) => {
        if (!payload.new) return;
        onMessage(await resolveMessageMedia(payload.new as Message), payload.eventType === "INSERT");
      }
    )
    .subscribe((status) => {
      if (status === "SUBSCRIBED") onSubscribed?.();
    });

  return () => {
    supabase.removeChannel(channel);
  };
};
