import { act, renderHook, waitFor } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import type { ReactNode } from "react";
import { expect, it, vi } from "vitest";
import { useTradeBadgeCount } from "@/hooks/useTradeBadgeCount";

const { read, select, filter, channel } = vi.hoisted(() => ({
  read: vi.fn(),
  select: vi.fn(),
  filter: vi.fn(),
  channel: { on: vi.fn().mockReturnThis(), subscribe: vi.fn().mockReturnThis() },
}));

vi.mock("@/hooks/useAuth", () => ({ useAuth: () => ({ user: { id: "viewer" } }) }));
vi.mock("@/integrations/supabase/client", () => ({
  supabase: {
    from: () => ({ select }),
    channel: () => channel,
    removeChannel: vi.fn(),
  },
}));

it("counts proposals received between the initial read and the first realtime join", async () => {
  select.mockReturnValue({ or: filter });
  filter.mockReturnValue({ abortSignal: read });
  read.mockResolvedValueOnce({ count: 1042, data: null, error: null })
    .mockResolvedValueOnce({ count: 1043, data: null, error: null });
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const wrapper = ({ children }: { children: ReactNode }) => (
    <QueryClientProvider client={client}>{children}</QueryClientProvider>
  );
  const { result } = renderHook(useTradeBadgeCount, { wrapper });
  await waitFor(() => expect(client.getQueryData(["trade-badge", "viewer"])).toBe(1042));
  expect(read).toHaveBeenCalledOnce();

  await act(async () => channel.subscribe.mock.lastCall?.[0]?.("SUBSCRIBED"));

  await waitFor(() => expect(result.current).toBe(1043));
  expect(read).toHaveBeenCalledTimes(2);
  expect(select).toHaveBeenCalledWith("id", { count: "exact", head: true });
  expect(filter).toHaveBeenCalledWith([
    "and(status.eq.proposal,user_b_id.eq.viewer,user_a_id.neq.viewer)",
    "and(status.eq.accepted,user_a_id.eq.viewer,confirmed_by_a.not.is.true,confirmed_by_b.is.true)",
    "and(status.eq.accepted,user_b_id.eq.viewer,user_a_id.neq.viewer,confirmed_by_b.not.is.true,confirmed_by_a.is.true)",
  ].join(","));
});
