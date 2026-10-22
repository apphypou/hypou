import { useInfiniteQuery, useMutation, useQueryClient, type InfiniteData } from "@tanstack/react-query";
import { useCallback, useEffect } from "react";
import { useAuth } from "@/hooks/useAuth";
import { useRealtimeInvalidate } from "@/hooks/useRealtimeInvalidate";
import {
  getConversations,
  getMessages,
  sendMessage,
  deleteMessage,
  markMessagesAsRead,
  subscribeToMessages,
  uploadChatMedia,
  archiveConversation,
  archiveConversations,
  markConversationHypeOpened,
  unarchiveConversation,
  type ConversationArchiveMode,
  CHAT_MESSAGE_PAGE_SIZE,
  CONVERSATION_PAGE_SIZE,
  type MessageCursor,
  type ConversationCursor,
  type Message,
  type MessageType,
} from "@/services/messageService";

export const useConversations = (archiveMode: ConversationArchiveMode = "main") => {
  const { user } = useAuth();

  // Realtime: refresh list when new conversations are created or matches change status
  useRealtimeInvalidate(
    user
      ? [
          { table: "matches", filter: `user_a_id=eq.${user.id}`, invalidateKeys: [["conversations", user.id]] },
          { table: "matches", filter: `user_b_id=eq.${user.id}`, invalidateKeys: [["conversations", user.id]] },
          { table: "messages", filter: `recipient_id=eq.${user.id}`, invalidateKeys: [["conversations", user.id]] },
          { table: "messages", filter: `sender_id=eq.${user.id}`, invalidateKeys: [["conversations", user.id]] },
        ]
      : [],
    !!user
  );

  return useInfiniteQuery({
    queryKey: ["conversations", user?.id, archiveMode],
    queryFn: ({ pageParam }) => getConversations(user!.id, archiveMode, pageParam || undefined),
    initialPageParam: null as ConversationCursor | null,
    getNextPageParam: (page) => {
      const last = page.at(-1);
      return page.length === CONVERSATION_PAGE_SIZE && last?.last_message_at
        ? { id: last.id, last_message_at: last.last_message_at } : undefined;
    },
    select: data => [...new Map(data.pages.flat().map(row => [row.id, row])).values()],
    enabled: !!user,
    staleTime: 30_000,
  });
};

type MessagePages = InfiniteData<Message[], MessageCursor | null>;

const upsertMessageInPages = (current: MessagePages | undefined, message: Message): MessagePages => {
  if (!current) return { pages: [[message]], pageParams: [null] };

  let found = false;
  const pages = current.pages.map((page) => page.map((existing) => {
    if (existing.id !== message.id) return existing;
    found = true;
    return message;
  }));

  if (!found) pages[0] = [...(pages[0] || []), message];
  return { ...current, pages };
};

export const useMessages = (conversationId: string | null) => {
  const { user } = useAuth();
  const userId = user?.id;
  const queryClient = useQueryClient();

  const markConversationAsRead = useCallback(async () => {
    if (!conversationId || !userId || document.visibilityState !== "visible") return;
    await markMessagesAsRead(conversationId, userId);
    await Promise.all([
      queryClient.invalidateQueries({ queryKey: ["unread-count"] }),
      queryClient.invalidateQueries({ queryKey: ["conversations"] }),
    ]);
  }, [conversationId, queryClient, userId]);

  const query = useInfiniteQuery({
    queryKey: ["messages", userId, conversationId],
    queryFn: ({ pageParam }) => getMessages(conversationId!, pageParam || undefined),
    retry: false,
    networkMode: "always",
    initialPageParam: null as MessageCursor | null,
    getNextPageParam: (oldestPage) =>
      oldestPage.length >= CHAT_MESSAGE_PAGE_SIZE ? oldestPage[0] ? { id: oldestPage[0].id, created_at: oldestPage[0].created_at } : undefined : undefined,
    // Keep server page boundaries intact so late events cannot skip history.
    select: (data) => [...new Map([...data.pages].reverse().flat().map(message => [message.id, message])).values()]
      .sort((a, b) => a.created_at.localeCompare(b.created_at) || a.id.localeCompare(b.id)),
    enabled: !!conversationId && !!userId,
    // Private media URLs last one hour. Refresh a foreground conversation before expiry.
    refetchInterval: 45 * 60_000,
    refetchIntervalInBackground: false,
    staleTime: 30_000,
  });

  // Mark as read when viewing
  useEffect(() => {
    const markVisibleMessagesAsRead = () => {
      if (query.data?.length) void markConversationAsRead().catch(() => undefined);
    };
    markVisibleMessagesAsRead();
    document.addEventListener("visibilitychange", markVisibleMessagesAsRead);
    window.addEventListener("hypou:app-resumed", markVisibleMessagesAsRead);
    return () => {
      document.removeEventListener("visibilitychange", markVisibleMessagesAsRead);
      window.removeEventListener("hypou:app-resumed", markVisibleMessagesAsRead);
    };
  }, [conversationId, userId, query.data, markConversationAsRead]);

  // Subscribe to realtime messages
  useEffect(() => {
    if (!conversationId || !userId) return;
    let active = true;

    const unsubscribe = subscribeToMessages(conversationId, (raw: any) => {
      if (!active || !raw?.id) return;
      const newMsg: Message = { ...raw, message_type: raw.message_type as MessageType };
      queryClient.setQueryData<MessagePages>(["messages", userId, conversationId], (old) =>
        upsertMessageInPages(old, newMsg));

      // Also refresh conversations list for last_message update
      queryClient.invalidateQueries({ queryKey: ["conversations"] });

      // System messages can change match status (completion/cancellation)
      if (newMsg.message_type === 'system') {
        queryClient.invalidateQueries({ queryKey: ["conversation-detail", conversationId] });
        queryClient.invalidateQueries({ queryKey: ["matches"] });
      }

      // Mark as read if it's from the other user
      if (userId && newMsg.sender_id !== userId) {
        void markConversationAsRead().catch(() => undefined);
      }
    });

    return () => {
      active = false;
      unsubscribe();
    };
  }, [conversationId, markConversationAsRead, queryClient, userId]);

  return query;
};

export const useMarkConversationHypeOpened = () => {
  const { user } = useAuth();
  const queryClient = useQueryClient();

  return useMutation({
    mutationFn: (conversationId: string) => {
      if (!user) throw new Error("Not authenticated");
      return markConversationHypeOpened(conversationId, user.id);
    },
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["conversations"] });
    },
  });
};

export const useDeleteMessage = () => {
  const { user } = useAuth();
  const queryClient = useQueryClient();

  return useMutation({
    mutationFn: ({ messageId }: { messageId: string; conversationId: string }) => {
      if (!user) throw new Error("Not authenticated");
      return deleteMessage(messageId, user.id);
    },
    onSuccess: (_data, variables) => {
      queryClient.invalidateQueries({ queryKey: ["messages", user?.id, variables.conversationId] });
      queryClient.invalidateQueries({ queryKey: ["conversations"] });
    },
  });
};

export const useSendMessage = (conversationId: string | null) => {
  const { user } = useAuth();
  const queryClient = useQueryClient();

  return useMutation({
    mutationFn: ({ content, messageType = 'text', mediaUrl = null }: { content: string; messageType?: MessageType; mediaUrl?: string | null }) => {
      if (!conversationId || !user) throw new Error("Not ready");
      return sendMessage(conversationId, user.id, content, messageType, mediaUrl);
    },
    onSuccess: (newMsg) => {
      const key = ["messages", newMsg.sender_id, newMsg.conversation_id];
      if (!queryClient.getQueryState(key)) return;
      const msg: Message = { ...newMsg, message_type: newMsg.message_type as MessageType };
      queryClient.setQueryData<MessagePages>(key, (old) =>
        upsertMessageInPages(old, msg));
      queryClient.invalidateQueries({ queryKey: ["conversations"] });
    },
  });
};

export const useUploadChatMedia = (conversationId: string | null) => {
  const { user } = useAuth();

  return useMutation({
    mutationFn: ({ file, type }: { file: File; type: MessageType }) => {
      if (!user || !conversationId) throw new Error("Not ready");
      return uploadChatMedia(conversationId, user.id, file, type);
    },
  });
};

export const useArchiveConversation = () => {
  const { user } = useAuth();
  const queryClient = useQueryClient();

  return useMutation({
    mutationFn: (conversationId: string) => {
      if (!user) throw new Error("Not authenticated");
      return archiveConversation(conversationId, user.id);
    },
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["conversations"] });
    },
  });
};

export const useArchiveConversations = () => {
  const { user } = useAuth();
  const queryClient = useQueryClient();

  return useMutation({
    mutationFn: (conversationIds: string[]) => {
      if (!user) throw new Error("Not authenticated");
      return archiveConversations(conversationIds, user.id);
    },
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["conversations"] });
    },
  });
};

export const useUnarchiveConversation = () => {
  const { user } = useAuth();
  const queryClient = useQueryClient();

  return useMutation({
    mutationFn: (conversationId: string) => {
      if (!user) throw new Error("Not authenticated");
      return unarchiveConversation(conversationId, user.id);
    },
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["conversations"] });
    },
  });
};
