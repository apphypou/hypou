import type { ReactNode } from "react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { renderHook, waitFor } from "@testing-library/react";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { useMessages } from "@/hooks/useMessages";

const { markMessagesAsRead } = vi.hoisted(() => ({
  markMessagesAsRead: vi.fn().mockResolvedValue(undefined),
}));

vi.mock("@/hooks/useAuth", () => ({
  useAuth: () => ({ user: { id: "me" } }),
}));

vi.mock("@/services/messageService", () => ({
  CHAT_MESSAGE_PAGE_SIZE: 30,
  getMessages: vi.fn().mockResolvedValue([
    {
      id: "message-1",
      conversation_id: "conversation-1",
      sender_id: "other-user",
      content: "Oi",
      message_type: "text",
      created_at: "2026-09-21T12:00:00.000Z",
      read_at: null,
    },
  ]),
  markMessagesAsRead,
  subscribeToMessages: vi.fn(() => () => undefined),
}));

describe("useMessages unread badge", () => {
  beforeEach(() => markMessagesAsRead.mockClear());

  it("refreshes unread counts and conversations after marking an opened chat as read", async () => {
    const queryClient = new QueryClient({
      defaultOptions: { queries: { retry: false } },
    });
    const invalidateQueries = vi.spyOn(queryClient, "invalidateQueries");
    const wrapper = ({ children }: { children: ReactNode }) => (
      <QueryClientProvider client={queryClient}>{children}</QueryClientProvider>
    );

    renderHook(() => useMessages("conversation-1"), { wrapper });

    await waitFor(() => expect(markMessagesAsRead).toHaveBeenCalledWith("conversation-1", "me"));
    await waitFor(() => {
      expect(invalidateQueries).toHaveBeenCalledWith({ queryKey: ["unread-count"] });
      expect(invalidateQueries).toHaveBeenCalledWith({ queryKey: ["conversations"] });
    });
  });
});
