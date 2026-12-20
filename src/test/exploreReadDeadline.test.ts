import { expect, it, vi } from "vitest";
import { getAdaptiveExploreItems } from "@/services/exploreService";
import { makeQueryBuilder, mockSupabaseClient } from "./helpers/mockSupabase";

vi.mock("@/integrations/supabase/client", async () => ({
  supabase: (await import("./helpers/mockSupabase")).mockSupabaseClient,
}));
vi.mock("@/services/productAnalyticsService", () => ({ trackProductEventSafely: vi.fn() }));

it("shares one deadline across the recommendations request and its related data", async () => {
  const feed = makeQueryBuilder({ items: [{ id: "item", user_id: "owner" }] });
  const related = makeQueryBuilder([]);
  mockSupabaseClient.rpc.mockReturnValue(feed);
  mockSupabaseClient.from.mockReturnValue(related);

  await getAdaptiveExploreItems("viewer", { categories: [], valueRange: [0, null] });

  const signal = feed.abortSignal.mock.calls[0]?.[0];
  expect(signal).toBeInstanceOf(AbortSignal);
  expect(related.abortSignal.mock.calls).toEqual([[signal], [signal], [signal]]);
});
