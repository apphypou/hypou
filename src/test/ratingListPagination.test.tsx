import type { ReactNode } from "react";
import { act, renderHook, waitFor } from "@testing-library/react";
import { QueryClient, QueryClientProvider, onlineManager } from "@tanstack/react-query";
import { expect, it, vi } from "vitest";
import { useUserRatingsList } from "@/hooks/useRatings";

const { read, filter, order, channel } = vi.hoisted(() => ({
  read: vi.fn(), filter: vi.fn(), order: vi.fn(),
  channel: { on: vi.fn().mockReturnThis(), subscribe: vi.fn().mockReturnThis() },
}));
vi.mock("@/integrations/supabase/client", () => ({
  supabase: { channel: () => channel, removeChannel: vi.fn(), rpc: () => {
    const query = { order: () => { order(); return query; }, limit: () => query, or: filter, abortSignal: read };
    filter.mockReturnValue(query);
    return query;
  } },
}));

it("loads the remaining evaluations using the date and id of the last displayed review", async () => {
  const created_at = "2026-11-08T08:00:00.000Z";
  const rows = Array.from({ length: 51 }, (_, index) => ({ id: String(100 - index), created_at, score: 5 }));
  read.mockResolvedValueOnce({ data: rows, error: null }).mockResolvedValueOnce({ data: [rows[50]], error: null });
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const wrapper = ({ children }: { children: ReactNode }) => (
    <QueryClientProvider client={client}>{children}</QueryClientProvider>
  );
  const { result } = renderHook(() => useUserRatingsList("viewer"), { wrapper });
  await waitFor(() => expect(result.current.data).toHaveLength(50));
  expect(result.current.hasNextPage).toBe(true);

  await act(async () => { await result.current.fetchNextPage(); });
  await waitFor(() => expect(result.current.data?.map(row => row.id)).toEqual(rows.map(row => row.id)));
  expect(filter).toHaveBeenCalledExactlyOnceWith(`created_at.lt."${created_at}",and(created_at.eq."${created_at}",id.lt.51)`);
  expect(result.current.hasNextPage).toBe(false);
});

it("keeps loaded reviews and offers an explicit retry after a failed page", async () => {
  const created_at = "2026-11-08T08:00:00.000Z";
  const rows = Array.from({ length: 51 }, (_, index) => ({ id: String(100 - index), created_at, score: 5 }));
  read.mockReset()
    .mockResolvedValueOnce({ data: rows, error: null })
    .mockResolvedValueOnce({ data: null, error: new Error("offline") })
    .mockResolvedValueOnce({ data: [rows[50]], error: null });
  const client = new QueryClient({ defaultOptions: { queries: { retry: 1, retryDelay: 0 } } });
  const wrapper = ({ children }: { children: ReactNode }) => (
    <QueryClientProvider client={client}>{children}</QueryClientProvider>
  );
  const { result } = renderHook(() => useUserRatingsList("viewer"), { wrapper });
  await waitFor(() => expect(result.current.data).toHaveLength(50));
  expect(result.current.isFetchNextPageError).toBe(false);

  await act(async () => { await result.current.fetchNextPage(); });
  await waitFor(() => expect(result.current.isFetchNextPageError).toBe(true));
  expect(result.current.data).toHaveLength(50);
  expect(read).toHaveBeenCalledTimes(2);

  await act(async () => { await result.current.fetchNextPage(); });
  await waitFor(() => expect(result.current.data).toHaveLength(51));
  expect(result.current.isFetchNextPageError).toBe(false);
});

it("reports a failed initial read while the device is offline instead of showing an empty list", async () => {
  read.mockReset().mockResolvedValueOnce({ data: null, error: new Error("offline") });
  const client = new QueryClient();
  const wrapper = ({ children }: { children: ReactNode }) => (
    <QueryClientProvider client={client}>{children}</QueryClientProvider>
  );
  const wasOnline = onlineManager.isOnline();
  onlineManager.setOnline(false);
  const view = renderHook(() => useUserRatingsList("viewer"), { wrapper });
  try {
    await waitFor(() => expect(view.result.current.isError).toBe(true));
    expect(view.result.current.data).toBeUndefined();
    expect(read).toHaveBeenCalledOnce();
  } finally {
    view.unmount();
    onlineManager.setOnline(wasOnline);
  }
});

it("refreshes the review list and invalidates its summary on a remote rating", async () => {
  read.mockReset().mockResolvedValueOnce({ data: [], error: null }).mockResolvedValueOnce({
    data: [{ id: "new-rating", score: 4, created_at: "2026-11-08T08:00:00Z" }],
    error: null,
  });
  const client = new QueryClient();
  client.setQueryData(["user-rating", "viewer"], { average: 0, count: 0 });
  client.setQueryData(["user-rating", "unrelated"], { average: 3, count: 1 });
  const wrapper = ({ children }: { children: ReactNode }) => (
    <QueryClientProvider client={client}>{children}</QueryClientProvider>
  );
  const { result } = renderHook(() => useUserRatingsList("viewer"), { wrapper });
  await waitFor(() => expect(result.current.data).toEqual([]));
  const [, options, onRating] = channel.on.mock.lastCall!;
  expect(options).toMatchObject({ table: "ratings", filter: "rated_id=eq.viewer" });
  await act(async () => onRating());
  await waitFor(() => expect(result.current.data?.[0].id).toBe("new-rating"));
  expect(client.getQueryState(["user-rating", "viewer"])?.isInvalidated).toBe(true);
  expect(client.getQueryState(["user-rating", "unrelated"])?.isInvalidated).toBe(false);
});
