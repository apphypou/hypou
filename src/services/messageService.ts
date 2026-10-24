import { supabase } from "@/integrations/supabase/client";
import { trackProductEventSafely } from "@/services/productAnalyticsService";
import { validateChatMedia, prepareImageForUpload } from "@/lib/fileValidation";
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

export const getConversationIdForMatch = async (matchId: string): Promise<string | null> => {
  const { data, error } = await supabase
    .from("conversations")
    .select("id")
    .eq("match_id", matchId)
    .abortSignal(AbortSignal.timeout(8000))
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

export const archiveConversation = async (conversationId: string, userId: string): Promise<void> => {
  await archiveConversations([conversationId], userId);
};

export const archiveConversations = async (conversationIds: string[], userId: string): Promise<void> => {
  const uniqueConversationIds = [...new Set(conversationIds)].filter(Boolean);
  if (uniqueConversationIds.length === 0) return;

  const { error } = await (supabase as any)
    .from("conversation_archives")
    .upsert(
      uniqueConversationIds.map((conversationId) => ({ conversation_id: conversationId, user_id: userId })),
      { onConflict: "user_id,conversation_id" },
    );

  if (error) throw error;
};

export const unarchiveConversation = async (conversationId: string, userId: string): Promise<void> => {
  const { error } = await (supabase as any)
    .from("conversation_archives")
    .delete()
    .eq("conversation_id", conversationId)
    .eq("user_id", userId);

  if (error) throw error;
};

export const markConversationHypeOpened = async (conversationId: string, userId: string): Promise<void> => {
  const { error } = await (supabase as any)
    .from("conversation_hype_states")
    .upsert(
      { conversation_id: conversationId, user_id: userId, opened_at: new Date().toISOString() },
      { onConflict: "conversation_id,user_id" },
    );

  if (error) throw error;
};

export const CONVERSATION_PAGE_SIZE = 30;
export type MessageCursor = Pick<Message, "created_at" | "id">;
export type ConversationCursor = { last_message_at: string; id: string };

export const getConversations = async (
  _userId: string,
  archiveMode: ConversationArchiveMode = "main",
  before?: ConversationCursor,
): Promise<ConversationWithDetails[]> => {
  const { data, error } = await supabase.rpc("conversation_page", {
    p_mode: archiveMode, p_limit: CONVERSATION_PAGE_SIZE,
    ...(before ? { p_before: before.last_message_at, p_before_id: before.id } : {}),
  });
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

export const sendMessage = async (
  conversationId: string,
  senderId: string,
  content: string,
  messageType: MessageType = 'text',
  mediaUrl: string | null = null
) => {
  const { data, error } = await supabase.rpc("send_message", {
    p_conversation_id: conversationId,
    p_content: content,
    p_message_type: messageType,
    p_media_url: mediaUrl,
  }).abortSignal(AbortSignal.timeout(8000));

  if (error) {
    if (mediaUrl?.startsWith(`chat-media-private:${conversationId}/${senderId}/`)) {
      try {
        const { data: saved, error: readError } = await supabase.from("messages").select("*")
          .eq("conversation_id", conversationId).eq("sender_id", senderId).eq("media_url", mediaUrl).limit(1)
          .abortSignal(AbortSignal.timeout(8000)).maybeSingle();
        if (readError) throw readError;
        if (saved) return resolveMessageMedia({ ...saved, message_type: saved.message_type as MessageType });
        const { error: cleanupError } = await supabase.storage.from("chat-media-private").remove([mediaUrl.slice("chat-media-private:".length)]);
        if (cleanupError) throw cleanupError;
      } catch (cleanupError) { console.error("Chat upload recovery failed", cleanupError); }
    }
    throw error;
  }
  trackProductEventSafely("message_sent", senderId, { type: messageType });
  return resolveMessageMedia(data as Message);
};

export const deleteMessage = async (messageId: string, _userId: string) => {
  const { error } = await supabase.rpc("soft_delete_message" as any, { p_message_id: messageId });
  if (error) throw error;
};

export const uploadChatMedia = async (
  conversationId: string,
  userId: string,
  file: File,
  type: MessageType
): Promise<string> => {
  const mediaType: ChatMediaKind = type === 'video' || type === 'audio' ? type : 'image';
  const validationError = validateChatMedia(file, mediaType);
  if (validationError) throw new Error(validationError);
  const finalFile = mediaType === 'image' ? await prepareImageForUpload(file) : file;
  const ext = finalFile.name.split('.').pop() || (type === 'audio' ? 'webm' : 'jpg');
  const path = `${conversationId}/${userId}/${crypto.randomUUID()}.${ext}`;

  const { error } = await supabase.storage
    .from("chat-media-private")
    .upload(path, finalFile, { cacheControl: "3600", upsert: false, contentType: finalFile.type });

  if (error) throw error;

  return `${PRIVATE_CHAT_MEDIA_PREFIX}${path}`;
};

export const markMessagesAsRead = async (conversationId: string, userId: string) => {
  const { error } = await supabase
    .from("messages")
    .update({ read_at: new Date().toISOString() })
    .eq("conversation_id", conversationId)
    .neq("sender_id", userId)
    .is("read_at", null);

  if (error) throw error;
};

export const subscribeToMessages = (
  conversationId: string,
  onMessage: (msg: Message) => void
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
        onMessage(await resolveMessageMedia(payload.new as Message));
      }
    )
    .subscribe();

  return () => {
    supabase.removeChannel(channel);
  };
};
