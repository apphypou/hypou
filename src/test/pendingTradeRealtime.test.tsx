import type { ReactNode } from "react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { act, renderHook, waitFor } from "@testing-library/react";
import { expect, it, vi } from "vitest";
import { usePendingTradeConfirmations } from "@/hooks/usePendingTradeConfirmations";

const { pending, subscribe, on } = vi.hoisted(() => ({ pending: vi.fn(), subscribe: vi.fn(), on: vi.fn() }));
vi.mock("@/hooks/useAuth", () => ({ useAuth: () => ({ user: { id: "viewer" } }) }));
vi.mock("@/services/matchService", () => ({ getPendingTradeConfirmations: pending }));
vi.mock("@/integrations/supabase/client", () => ({ supabase: { channel: () => ({ on, subscribe }) } }));
vi.mock("@/lib/realtimeManager", () => ({ trackChannel: () => () => {} }));

it.each(["user_a_id", "user_b_id"])("refreshes reminders after a match update for %s", async side => {
  pending.mockReset().mockResolvedValueOnce([]).mockResolvedValueOnce([{ id: "pending" }]);
  on.mockClear().mockReturnThis();
  const client = new QueryClient();
  const wrapper = ({ children }: { children: ReactNode }) => <QueryClientProvider client={client}>{children}</QueryClientProvider>;
  const view = renderHook(usePendingTradeConfirmations, { wrapper });
  await waitFor(() => expect(view.result.current.data).toEqual([]));

  const listener = on.mock.calls.find(([, options]) => options.filter === side + "=eq.viewer");
  expect(listener?.[1]).toMatchObject({ event: "UPDATE", schema: "public", table: "matches" });
  await act(async () => listener![2]());
  await waitFor(() => expect(view.result.current.data).toEqual([{ id: "pending" }]));
});
