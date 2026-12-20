import type { ReactNode } from "react";
import { QueryClient, QueryClientProvider, useInfiniteQuery, useQuery } from "@tanstack/react-query";
import { act, renderHook, waitFor } from "@testing-library/react";
import { expect, it, vi } from "vitest";
import { useRealtimeInvalidate } from "@/hooks/useRealtimeInvalidate";

const { channel } = vi.hoisted(() => ({
  channel: { on: vi.fn().mockReturnThis(), subscribe: vi.fn().mockReturnThis() },
}));

vi.mock("@/integrations/supabase/client", () => ({ supabase: { channel: () => channel } }));
vi.mock("@/lib/realtimeManager", () => ({ trackChannel: () => () => undefined }));

it("refreshes an initial conversation list after a realtime message", async () => {
  let releaseOld!: (rows: string[]) => void;
  const stale = new Promise<string[]>(resolve => { releaseOld = resolve; });
  const fetchList = vi.fn().mockReturnValueOnce(stale).mockResolvedValue(["new preview"]);
  const fetchOther = vi.fn().mockResolvedValue(["other account"]);
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const wrapper = ({ children }: { children: ReactNode }) => (
    <QueryClientProvider client={client}>{children}</QueryClientProvider>
  );
  const { result } = renderHook(() => {
    useRealtimeInvalidate([{ table: "messages", invalidateKeys: [["conversations", "me"]] }]);
    useQuery({ queryKey: ["conversations", "other", "main"], queryFn: fetchOther });
    return useQuery({ queryKey: ["conversations", "me", "main"], queryFn: fetchList });
  }, { wrapper });

  await waitFor(() => expect(fetchList).toHaveBeenCalledOnce());
  const callback = channel.on.mock.calls[0][2];
  await act(async () => callback());
  await act(async () => releaseOld(["old preview"]));

  await waitFor(() => expect(result.current.data).toEqual(["new preview"]));
  expect(fetchList).toHaveBeenCalledTimes(2);
  expect(fetchOther).toHaveBeenCalledOnce();
});

it("preserves a requested older page while refreshing the conversation list", async () => {
  channel.on.mockClear();
  let releaseOlder!: (rows: string[]) => void;
  const pending = new Promise<string[]>(resolve => { releaseOlder = resolve; });
  const fetchPage = vi.fn()
    .mockResolvedValueOnce(["old preview"])
    .mockReturnValueOnce(pending)
    .mockResolvedValueOnce(["new preview"])
    .mockResolvedValue(["older conversation"]);
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const wrapper = ({ children }: { children: ReactNode }) => (
    <QueryClientProvider client={client}>{children}</QueryClientProvider>
  );
  const { result } = renderHook(() => {
    useRealtimeInvalidate([{ table: "messages", invalidateKeys: [["conversations", "me"]] }]);
    return useInfiniteQuery({
      queryKey: ["conversations", "me", "main"],
      initialPageParam: 0,
      queryFn: ({ pageParam }) => fetchPage(pageParam),
      getNextPageParam: (_page, _pages, index) => index === 0 ? 1 : undefined,
    });
  }, { wrapper });

  await waitFor(() => expect(result.current.data?.pages).toEqual([["old preview"]]));
  act(() => { void result.current.fetchNextPage(); });
  await waitFor(() => expect(fetchPage).toHaveBeenCalledWith(1));
  const callback = channel.on.mock.calls[0][2];
  await act(async () => {
    void callback();
    await Promise.resolve();
    await Promise.resolve();
  });
  await act(async () => releaseOlder(["older conversation"]));

  await waitFor(() => expect(result.current.data?.pages).toEqual([["new preview"], ["older conversation"]]));
  expect(fetchPage.mock.calls.map(([index]) => index)).toEqual([0, 1, 0, 1]);
});

it("reconciles duplicate conversation keys once after the realtime channel rejoins", async () => {
  channel.subscribe.mockClear();
  const fetchList = vi.fn().mockResolvedValueOnce(["old preview"]).mockResolvedValue(["missed preview"]);
  const client = new QueryClient({ defaultOptions: { queries: { retry: false, staleTime: 30_000 } } });
  const wrapper = ({ children }: { children: ReactNode }) => (
    <QueryClientProvider client={client}>{children}</QueryClientProvider>
  );
  const { result } = renderHook(() => {
    useRealtimeInvalidate([
      { table: "messages", invalidateKeys: [["conversations", "me"]] },
      { table: "matches", invalidateKeys: [["conversations", "me"]] },
    ]);
    return useQuery({ queryKey: ["conversations", "me", "main"], queryFn: fetchList });
  }, { wrapper });

  await waitFor(() => expect(result.current.data).toEqual(["old preview"]));
  const status = channel.subscribe.mock.lastCall?.[0];
  await act(async () => status?.("SUBSCRIBED"));
  await act(async () => status?.("CHANNEL_ERROR"));
  expect(fetchList).toHaveBeenCalledOnce();

  await act(async () => status?.("SUBSCRIBED"));
  await waitFor(() => expect(result.current.data).toEqual(["missed preview"]));
  expect(fetchList).toHaveBeenCalledTimes(2);
});

it("reconciles the conversation snapshot when its first subscription finishes", async () => {
  const fetchList = vi.fn().mockResolvedValueOnce(["old preview"]).mockResolvedValue(["missed preview"]);
  const client = new QueryClient({ defaultOptions: { queries: { retry: false, staleTime: 30_000 } } });
  const wrapper = ({ children }: { children: ReactNode }) => (
    <QueryClientProvider client={client}>{children}</QueryClientProvider>
  );
  const { result } = renderHook(() => {
    useRealtimeInvalidate(
      [{ table: "messages", invalidateKeys: [["conversations", "me"]] }],
      true,
      { reconcileOnFirstJoin: true },
    );
    return useQuery({ queryKey: ["conversations", "me", "main"], queryFn: fetchList });
  }, { wrapper });

  await waitFor(() => expect(result.current.data).toEqual(["old preview"]));
  await act(async () => channel.subscribe.mock.lastCall?.[0]?.("SUBSCRIBED"));
  await waitFor(() => expect(result.current.data).toEqual(["missed preview"]));
  expect(fetchList).toHaveBeenCalledTimes(2);
});
