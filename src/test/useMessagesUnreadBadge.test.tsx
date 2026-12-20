import type { ReactNode } from "react";
import { QueryClient, QueryClientProvider, useQuery } from "@tanstack/react-query";
import { act, renderHook, waitFor } from "@testing-library/react";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { getMessages, subscribeToMessages } from "@/services/messageService";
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

    await waitFor(() => expect(markMessagesAsRead).toHaveBeenCalledWith("conversation-1", "me", expect.any(AbortSignal)));
    await waitFor(() => {
      expect(invalidateQueries).toHaveBeenCalledWith({ queryKey: ["unread-count", "me"] });
      expect(invalidateQueries).toHaveBeenCalledWith({ queryKey: ["conversations", "me"] });
    });
  });

  it("does not reuse a badge request that started before the chat was marked read", async () => {
    let finishOldCount!: (value: number) => void;
    const count = vi.fn().mockReturnValueOnce(new Promise<number>(resolve => { finishOldCount = resolve; }))
      .mockResolvedValue(0);
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    const wrapper = ({ children }: { children: ReactNode }) => <QueryClientProvider client={client}>{children}</QueryClientProvider>;
    const badge = renderHook(() => useQuery({ queryKey: ["unread-count", "me"], queryFn: count }), { wrapper });
    await waitFor(() => expect(count).toHaveBeenCalledOnce());
    renderHook(() => useMessages("conversation-1"), { wrapper });
    await waitFor(() => expect(markMessagesAsRead).toHaveBeenCalled());
    await act(async () => finishOldCount(1));
    await waitFor(() => expect(badge.result.current.data).toBe(0));
    expect(count).toHaveBeenCalledTimes(2);
  });

  it("reloads a fresh history after its realtime channel rejoins", async () => {
    const readHistory = vi.mocked(getMessages);
    const old = await readHistory("conversation-1");
    readHistory.mockClear();
    readHistory.mockResolvedValueOnce(old).mockResolvedValueOnce([
      ...old,
      { ...old[0]!, id: "missed", content: "Enquanto estava desconectado" },
    ]);
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    const wrapper = ({ children }: { children: ReactNode }) => (
      <QueryClientProvider client={client}>{children}</QueryClientProvider>
    );
    const { result } = renderHook(() => useMessages("conversation-1"), { wrapper });
    await waitFor(() => expect(result.current.data).toEqual(old));
    const onRejoin = vi.mocked(subscribeToMessages).mock.lastCall?.[2];
    await act(async () => onRejoin?.());

    await waitFor(() => expect(result.current.data?.some(message => message.id === "missed")).toBe(true));
    expect(readHistory).toHaveBeenCalledTimes(2);
  });

});
