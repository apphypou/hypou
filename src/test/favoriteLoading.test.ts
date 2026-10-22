import { afterEach, beforeEach, expect, it, vi } from "vitest";
import { makeQueryBuilder, mockSupabaseClient } from "./helpers/mockSupabase";
import { getFavorites } from "@/services/favoriteService";
vi.mock("@/integrations/supabase/client", async () => ({ supabase: (await import("./helpers/mockSupabase")).mockSupabaseClient }));
vi.mock("@/services/productAnalyticsService", () => ({ trackProductEventSafely: vi.fn() }));
const item = { id: "item", user_id: "owner", name: "Câmera", status: "active", item_images: [] };
beforeEach(() => vi.clearAllMocks());
afterEach(() => vi.useRealTimers());

it("returns saved items and their owners in two network round trips instead of three", async () => {
  vi.useFakeTimers();
  mockSupabaseClient.from.mockImplementation(table => {
    const rows = table === "favorites" ? [{ item_id: item.id, items: item }]
      : table === "items" ? [item] : [{ user_id: "owner", display_name: "Pessoa" }];
    const builder = makeQueryBuilder(rows);
    builder.then = (resolve: (value: unknown) => void) => new Promise(done => setTimeout(() => done({ data: rows, error: null }), 200)).then(resolve);
    return builder;
  });
  let result: Awaited<ReturnType<typeof getFavorites>> | undefined;
  void getFavorites("viewer").then(rows => { result = rows; });
  await vi.advanceTimersByTimeAsync(400);
  expect(result).toEqual([{ ...item, profiles: { user_id: "owner", display_name: "Pessoa" } }]);
  expect(mockSupabaseClient.from.mock.calls.map(([table]) => table)).toEqual(["favorites", "public_profiles"]);
});

it("does not hide a failed owner query as a successfully loaded list", async () => {
  mockSupabaseClient.from.mockImplementation(table => makeQueryBuilder(
    table === "favorites" ? [{ item_id: item.id, items: item }] : table === "items" ? [item] : null,
    table === "public_profiles" ? new Error("Offline") : null,
  ));
  await expect(getFavorites("viewer")).rejects.toThrow("Offline");
});
