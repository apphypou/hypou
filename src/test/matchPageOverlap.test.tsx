import type { ReactNode } from "react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { act, renderHook, waitFor } from "@testing-library/react";
import { expect, it, vi } from "vitest";
import { useMatch, useMatches } from "@/hooks/useMatches";

const { page, detail, counts, channel, auth } = vi.hoisted(() => ({
  page: vi.fn(),
  detail: vi.fn(),
  counts: vi.fn().mockResolvedValue({}),
  channel: { on: vi.fn().mockReturnThis(), subscribe: vi.fn().mockReturnThis() },
  auth: { user: { id: "viewer" } },
}));
vi.mock("@/hooks/useAuth", () => ({ useAuth: () => ({ user: auth.user }) }));
vi.mock("@/integrations/supabase/client", () => ({ supabase: { channel: () => channel, removeChannel: vi.fn() } }));
vi.mock("@/services/matchService", () => ({ getMatchesPage: page, getMatch: detail, getMatchCounts: counts }));

it("keeps one row per proposal while preserving the server pagination cursor", async () => {
  const cursor = { id: "b", created_at: "2026-10-22T00:00:00Z" };
  const nextCursor = { id: "c", created_at: "2026-10-21T00:00:00Z" };
  page.mockResolvedValueOnce({ items: [{ id: "a" }, { id: "b", status: "accepted" }], next: cursor });
  page.mockResolvedValueOnce({ items: [{ id: "b", status: "proposal" }, { id: "c" }], next: nextCursor });
  page.mockResolvedValueOnce({ items: [{ id: "d" }], next: null });
  const client = new QueryClient();
  const wrapper = ({ children }: { children: ReactNode }) => <QueryClientProvider client={client}>{children}</QueryClientProvider>;
  const { result } = renderHook(() => useMatches(), { wrapper });
  await waitFor(() => expect(result.current.data).toHaveLength(2));

  await act(async () => { await result.current.fetchNextPage(); });
  await waitFor(() => expect(result.current.data).toEqual([{ id: "a" }, { id: "b", status: "accepted" }, { id: "c" }]));
  await act(async () => { await result.current.fetchNextPage(); });
  await waitFor(() => expect(result.current.data?.map(match => match.id)).toEqual(["a", "b", "c", "d"]));
  expect(page.mock.calls.map(args => args[2])).toEqual([undefined, cursor, nextCursor]);
  expect(result.current.hasNextPage).toBe(false);
});

it("does not reuse a proposal detail from another account", async () => {
  auth.user = { id: "viewer" };
  detail.mockResolvedValueOnce({ id: "trade", my_item_side: "a" }).mockResolvedValueOnce(null);
  const client = new QueryClient();
  const wrapper = ({ children }: { children: ReactNode }) => <QueryClientProvider client={client}>{children}</QueryClientProvider>;
  const view = renderHook(() => useMatch("trade"), { wrapper });
  await waitFor(() => expect(view.result.current.data).toEqual({ id: "trade", my_item_side: "a" }));

  auth.user = { id: "other" };
  view.rerender();
  expect(view.result.current.data).toBeUndefined();
  await waitFor(() => expect(view.result.current.data).toBeNull());
  expect(detail).toHaveBeenLastCalledWith("trade", "other");
});

it("recovers a proposal and its count on the first realtime join", async () => {
  auth.user = { id: "viewer" };
  page.mockClear().mockResolvedValueOnce({ items: [{ id: "existing" }], next: null })
    .mockResolvedValueOnce({ items: [{ id: "received" }, { id: "existing" }], next: null });
  counts.mockClear().mockResolvedValueOnce({ received: 1 }).mockResolvedValueOnce({ received: 2 });
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const wrapper = ({ children }: { children: ReactNode }) => <QueryClientProvider client={client}>{children}</QueryClientProvider>;
  const { result } = renderHook(() => useMatches("received"), { wrapper });
  await waitFor(() => expect(result.current.counts?.received).toBe(1));
  await waitFor(() => expect(result.current.data?.map(match => match.id)).toEqual(["existing"]));

  await act(async () => channel.subscribe.mock.lastCall?.[0]?.("SUBSCRIBED"));

  await waitFor(() => expect(result.current.data?.map(match => match.id)).toEqual(["received", "existing"]));
  await waitFor(() => expect(result.current.counts?.received).toBe(2));
  expect(page).toHaveBeenCalledTimes(2);
  expect(counts).toHaveBeenCalledTimes(2);
});
