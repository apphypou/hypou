import type { ReactNode } from "react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { act, cleanup, renderHook, waitFor } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { useMessages } from "@/hooks/useMessages";

const state = vi.hoisted(() => ({
  user: { id: "me" }, mark: vi.fn(), incoming: null as null | ((message: any) => void),
}));
const message = { id: "first", conversation_id: "chat", sender_id: "other", content: "Oi", message_type: "text", created_at: "2026-10-21T10:00:00Z", read_at: null };
vi.mock("@/hooks/useAuth", () => ({ useAuth: () => ({ user: state.user }) }));
vi.mock("@/services/messageService", () => ({
  CHAT_MESSAGE_PAGE_SIZE: 50,
  getMessages: vi.fn(async () => [message]),
  markMessagesAsRead: (...args: unknown[]) => state.mark(...args),
  subscribeToMessages: (_id: string, callback: (message: any) => void) => {
    state.incoming = callback;
    return () => { state.incoming = null; };
  },
}));
function mount() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: 0 } } });
  const wrapper = ({ children }: { children: ReactNode }) => <QueryClientProvider client={client}>{children}</QueryClientProvider>;
  return renderHook(() => useMessages("chat"), { wrapper });
}
describe("read receipts while the app is hidden", () => {
  beforeEach(() => { state.mark.mockReset().mockResolvedValue(undefined); state.incoming = null; });
  afterEach(() => { cleanup(); vi.restoreAllMocks(); });

  it("does not mark a loaded conversation as read while hidden", async () => {
    vi.spyOn(document, "visibilityState", "get").mockReturnValue("hidden");
    const hook = mount();
    await waitFor(() => expect(hook.result.current.data).toHaveLength(1));
    expect(state.mark).not.toHaveBeenCalled();
  });

  it("keeps realtime messages unread when the app moves to background", async () => {
    const visibility = vi.spyOn(document, "visibilityState", "get").mockReturnValue("visible");
    const hook = mount();
    await waitFor(() => expect(state.mark).toHaveBeenCalledWith("chat", "me", expect.any(AbortSignal)));
    const foregroundSignal = state.mark.mock.lastCall?.[2] as AbortSignal;
    state.mark.mockClear(); visibility.mockReturnValue("hidden");
    act(() => document.dispatchEvent(new Event("visibilitychange")));
    expect(foregroundSignal.aborted).toBe(true);
    act(() => state.incoming?.({ ...message, id: "second", content: "Cheguei em segundo plano" }));
    await waitFor(() => expect(hook.result.current.data).toHaveLength(2));
    expect(state.mark).not.toHaveBeenCalled();
    visibility.mockReturnValue("visible");
    act(() => document.dispatchEvent(new Event("visibilitychange")));
    await waitFor(() => expect(state.mark).toHaveBeenCalledWith("chat", "me", expect.any(AbortSignal)));
    expect(state.mark.mock.lastCall?.[2]).not.toBe(foregroundSignal);
  });

  it("marks cached unread messages on native resume without waiting for a refetch", async () => {
    const visibility = vi.spyOn(document, "visibilityState", "get").mockReturnValue("hidden");
    const hook = mount();
    await waitFor(() => expect(hook.result.current.data).toHaveLength(1));
    state.mark.mockClear(); visibility.mockReturnValue("visible");
    act(() => window.dispatchEvent(new Event("hypou:app-resumed")));
    await waitFor(() => expect(state.mark).toHaveBeenCalledWith("chat", "me", expect.any(AbortSignal)));
  });
});
