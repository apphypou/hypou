import { replaceEqualDeep, useInfiniteQuery, useMutation, useQueryClient, type InfiniteData } from "@tanstack/react-query";
import { useCallback, useEffect, useRef } from "react";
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
    !!user,
    { reconcileOnFirstJoin: true },
  );

  return useInfiniteQuery({
    queryKey: ["conversations", user?.id, archiveMode],
    queryFn: ({ pageParam, signal }) => getConversations(user!.id, archiveMode, pageParam || undefined, signal),
    initialPageParam: null as ConversationCursor | null,
    getNextPageParam: (page) => {
      const last = page.at(-1);
      return page.length === CONVERSATION_PAGE_SIZE && last?.last_message_at
        ? { id: last.id, last_message_at: last.last_message_at } : undefined;
    },
    select: data => [...new Map(data.pages.flat().map(row => [row.id, row])).values()],
    enabled: !!user,
    networkMode: "always",
    retry: false,
    staleTime: 30_000,
  });
};

type MessagePages = InfiniteData<Message[], MessageCursor | null>;

function preserveMessageState(previous: Message | undefined, incoming: Message): Message {
  if (previous?.deleted_at && !incoming.deleted_at) return previous;
  if (previous?.read_at && !incoming.read_at) return { ...incoming, read_at: previous.read_at };
  return incoming;
}

const upsertMessageInPages = (current: MessagePages | undefined, message: Message): MessagePages => {
  if (!current) return { pages: [[message]], pageParams: [null] };

  let found = false;
  const pages = current.pages.map((page) => page.map((existing) => {
    if (existing.id !== message.id) return existing;
    found = true;
    return preserveMessageState(existing, message);
  }));

  if (!found) pages[0] = [...(pages[0] || []), message];
  return { ...current, pages };
};

function preserveMessageHistory(previous: unknown, incoming: unknown, liveIds?: Set<string>) {
  const oldHistory = previous as MessagePages | undefined;
  const nextHistory = incoming as MessagePages | undefined;
  if (!oldHistory?.pages || !nextHistory?.pages) return replaceEqualDeep(previous, incoming);

  const known = new Map<string, Message>();
  for (const page of [...oldHistory.pages, ...nextHistory.pages]) {
    for (const message of page) {
      if (message.deleted_at || message.read_at) known.set(message.id, preserveMessageState(known.get(message.id), message));
    }
  }
  if (!known.size && !liveIds?.size) return replaceEqualDeep(previous, incoming);
  const pages = nextHistory.pages.map(page => page.map(message =>
    preserveMessageState(known.get(message.id), message)));
  if (liveIds?.size && pages[0]) {
    const fetchedIds = new Set(pages.flat().map(message => message.id));
    // Append live inserts without changing the first row that defines the cursor.
    for (const message of oldHistory.pages[0] ?? []) {
      if (liveIds.has(message.id) && !fetchedIds.has(message.id)) pages[0].push(message);
    }
  }
  return replaceEqualDeep(oldHistory, { ...nextHistory, pages });
}

export const useMessages = (conversationId: string | null) => {
  const { user } = useAuth();
  const userId = user?.id;
  const queryClient = useQueryClient();

  const activeHistoryRead = useRef<{ signal: AbortSignal; liveIds: Set<string> }>();
  const receiptScope = useRef<AbortController>();

  useEffect(() => {
    const cancelReceipts = () => {
      receiptScope.current?.abort();
      receiptScope.current = undefined;
    };
    const cancelIfHidden = () => {
      if (document.visibilityState !== "visible") cancelReceipts();
    };
    document.addEventListener("visibilitychange", cancelIfHidden);
    return () => {
      document.removeEventListener("visibilitychange", cancelIfHidden);
      cancelReceipts();
    };
  }, [conversationId, userId]);

  const markConversationAsRead = useCallback(async () => {
    if (!conversationId || !userId || document.visibilityState !== "visible") return;
    const { signal } = (receiptScope.current ??= new AbortController());
    await markMessagesAsRead(conversationId, userId, signal);
    if (signal.aborted) return;
    const unread = { queryKey: ["unread-count", userId] };
    const conversations = { queryKey: ["conversations", userId] };
    // Invalidation alone reuses an initial request that has no cached data yet.
    await Promise.all([queryClient.cancelQueries(unread), queryClient.cancelQueries(conversations)]);
    await Promise.all([queryClient.invalidateQueries(unread), queryClient.invalidateQueries(conversations)]);
  }, [conversationId, queryClient, userId]);

  const query = useInfiniteQuery({
    queryKey: ["messages", userId, conversationId],
    structuralSharing: (previous, incoming) =>
      preserveMessageHistory(previous, incoming, activeHistoryRead.current?.liveIds),
    queryFn: ({ pageParam, signal }) => {
      // TanStack uses the same signal for every page in a single refresh.
      if (activeHistoryRead.current?.signal !== signal) {
        activeHistoryRead.current = { signal, liveIds: new Set() };
      }
      return getMessages(conversationId!, pageParam || undefined);
    },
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

    const historyKey = ["messages", userId, conversationId];
    const unsubscribe = subscribeToMessages(conversationId, (raw, inserted) => {
      if (!active || !raw?.id) return;
      const newMsg: Message = { ...raw, message_type: raw.message_type as MessageType };
      if (inserted && queryClient.getQueryState(historyKey)?.fetchStatus === "fetching") {
        activeHistoryRead.current?.liveIds.add(newMsg.id);
      }
      queryClient.setQueryData<MessagePages>(historyKey, (old) =>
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
    }, async () => {
      if (!active) return;
      void queryClient.invalidateQueries({
        queryKey: ["conversation-detail", conversationId, userId],
        exact: true,
      });
      const filter = { queryKey: historyKey, exact: true };
      const history = queryClient.getQueryCache().find(filter);
      if (history?.state.fetchStatus === "fetching") {
        await history.promise?.catch(() => undefined);
      }
      if (active) await queryClient.invalidateQueries(filter);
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
    mutationFn: async ({ messageId }: { messageId: string; conversationId: string }) => {
      if (!user) throw new Error("Not authenticated");
      await deleteMessage(messageId, user.id);
      return user.id;
    },
    onSuccess: async (senderId, { messageId, conversationId }) => {
      const queryKey = ["messages", senderId, conversationId];
      await queryClient.cancelQueries({ queryKey, exact: true });
      const deletedAt = new Date().toISOString();
      queryClient.setQueryData<MessagePages>(queryKey, (history) => {
        if (!history) return undefined;
        return {
          ...history,
          pages: history.pages.map((page) => page.map((message) =>
            message.id === messageId && !message.deleted_at
              ? { ...message, content: "", media_url: null, message_type: "text", deleted_at: deletedAt, deleted_by: senderId }
              : message,
          )),
        };
      });
      void queryClient.invalidateQueries({ queryKey, exact: true });
      queryClient.invalidateQueries({ queryKey: ["conversations"] });
    },
  });
};

export const useSendMessage = (conversationId: string | null) => {
  const { user } = useAuth();
  const queryClient = useQueryClient();

  return useMutation({
    mutationFn: ({ content, messageType = 'text', mediaUrl = null, requestId }: { content: string; messageType?: MessageType; mediaUrl?: string | null; requestId?: string }) => {
      if (!conversationId || !user) throw new Error("Not ready");
      return requestId
        ? sendMessage(conversationId, user.id, content, messageType, mediaUrl, requestId)
        : sendMessage(conversationId, user.id, content, messageType, mediaUrl);
    },
    onError: (error) => {
      if (conversationId && user && error?.message === "conversation_closed") {
        void queryClient.invalidateQueries({ queryKey: ["conversation-detail", conversationId, user.id] });
      }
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
    mutationFn: ({ file, type, requestId }: { file: File; type: MessageType; requestId?: string }) => {
      if (!user || !conversationId) throw new Error("Not ready");
      return requestId
        ? uploadChatMedia(conversationId, user.id, file, type, requestId)
        : uploadChatMedia(conversationId, user.id, file, type);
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
