import type { ReactNode } from "react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { act, renderHook, waitFor } from "@testing-library/react";
import { expect, it, vi } from "vitest";
import { useUnreadCount } from "@/hooks/useUnreadCount";

type ChangeCallback = (payload: { new: { sender_id: string } }) => void;

const { rpc, callbacks, subscribe } = vi.hoisted(() => ({
  rpc: vi.fn(),
  subscribe: vi.fn().mockReturnThis(),
  callbacks: new Map<string, ChangeCallback>(),
}));

vi.mock("@/hooks/useAuth", () => {
  const user = { id: "me" };
  return { useAuth: () => ({ user }) };
});

vi.mock("@/lib/realtimeManager", () => ({ trackChannel: () => () => callbacks.clear() }));

vi.mock("@/integrations/supabase/client", () => ({
  supabase: {
    rpc: () => ({ abortSignal: rpc }),
    channel: () => ({
      on(_type: string, { event }: { event: string }, callback: ChangeCallback) {
        callbacks.set(event, callback);
        return this;
      },
      subscribe,
    }),
  },
}));

it.each(["INSERT", "UPDATE"])("refreshes an initial badge request after a realtime %s", async (event) => {
  let deliverOld!: (response: { data: number; error: null }) => void;
  const oldResponse = new Promise<{ data: number; error: null }>(resolve => { deliverOld = resolve; });
  rpc.mockReset().mockReturnValueOnce(oldResponse).mockResolvedValue({ data: 2, error: null });

  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const wrapper = ({ children }: { children: ReactNode }) => (
    <QueryClientProvider client={client}>{children}</QueryClientProvider>
  );
  const { result } = renderHook(() => useUnreadCount(), { wrapper });
  await waitFor(() => expect(rpc).toHaveBeenCalledOnce());
  const notify = callbacks.get(event);
  expect(notify).toBeDefined();
  await act(async () => notify?.({ new: { sender_id: "someone-else" } }));
  await act(async () => deliverOld({ data: 1, error: null }));

  await waitFor(() => expect(result.current).toBe(2));
  expect(rpc).toHaveBeenCalledTimes(2);
});

it("reconciles the cached badge on the first subscription and on rejoin", async () => {
  rpc.mockReset().mockResolvedValueOnce({ data: 3, error: null }).mockResolvedValueOnce({ data: 4, error: null }).mockResolvedValue({ data: 5, error: null });
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const wrapper = ({ children }: { children: ReactNode }) => (
    <QueryClientProvider client={client}>{children}</QueryClientProvider>
  );
  const { result } = renderHook(() => useUnreadCount(), { wrapper });
  await waitFor(() => expect(result.current).toBe(3));
  const onStatus = subscribe.mock.lastCall?.[0];
  await act(async () => onStatus?.("SUBSCRIBED"));
  await waitFor(() => expect(result.current).toBe(4));
  expect(rpc).toHaveBeenCalledTimes(2);
  await act(async () => onStatus?.("CHANNEL_ERROR"));
  expect(rpc).toHaveBeenCalledTimes(2);
  await act(async () => onStatus?.("SUBSCRIBED"));

  await waitFor(() => expect(result.current).toBe(5));
  expect(rpc).toHaveBeenCalledTimes(3);
});
