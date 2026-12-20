import { beforeEach, expect, it, vi } from "vitest";
import { addFavorite, removeFavorite } from "@/services/favoriteService";

const { from, track } = vi.hoisted(() => ({ from: vi.fn(), track: vi.fn() }));
vi.mock("@/integrations/supabase/client", () => ({ supabase: { from } }));
vi.mock("@/services/productAnalyticsService", () => ({ trackProductEventSafely: track }));

beforeEach(() => vi.resetAllMocks());

const networkError = { message: "connection closed" };

function arrange(status: number, row: { id: string } | null, readError: unknown = null) {
  const write = {
    insert: vi.fn().mockReturnThis(),
    delete: vi.fn().mockReturnThis(),
    eq: vi.fn().mockReturnThis(),
    abortSignal: vi.fn().mockReturnThis(),
    then: (resolve: (value: unknown) => unknown) => Promise.resolve({ error: networkError, status }).then(resolve),
  };
  const read = {
    select: vi.fn().mockReturnThis(),
    eq: vi.fn().mockReturnThis(),
    abortSignal: vi.fn().mockReturnThis(),
    maybeSingle: vi.fn().mockResolvedValue({ data: row, error: readError }),
  };
  from.mockReturnValueOnce(write).mockReturnValue(read);
  return { read, write };
}

it.each([
  { action: addFavorite, row: { id: "favorite" }, status: 0 },
  { action: removeFavorite, row: null, status: 503 },
])("accepts a confirmed desired state after an ambiguous write (HTTP $status)", async ({ action, row, status }) => {
  const { read } = arrange(status, row);
  await expect(action("buyer", "item")).resolves.toBeUndefined();
  expect(read.eq.mock.calls).toEqual([["user_id", "buyer"], ["item_id", "item"]]);
  expect(track).toHaveBeenCalledTimes(row ? 1 : 0);
});

it.each([
  { action: addFavorite, row: null, readError: null },
  { action: removeFavorite, row: { id: "favorite" }, readError: null },
  { action: removeFavorite, row: null, readError: networkError },
])("preserves the original error when the requested state is unconfirmed", async ({ action, row, readError }) => {
  arrange(0, row, readError);
  await expect(action("buyer", "item")).rejects.toBe(networkError);
  expect(track).not.toHaveBeenCalled();
});

it("does not read back an explicit permission denial", async () => {
  arrange(403, { id: "favorite" });
  await expect(addFavorite("buyer", "item")).rejects.toBe(networkError);
  expect(from).toHaveBeenCalledTimes(1);
});

it.each([addFavorite, removeFavorite])("bounds the favorite write before checking its persisted state", async (action) => {
  const { write } = arrange(403, null);
  await expect(action("buyer", "item")).rejects.toBe(networkError);
  expect(write.abortSignal).toHaveBeenCalledWith(expect.any(AbortSignal));
});

it.each([
  { action: addFavorite, before: null, after: { id: "favorite" } },
  { action: removeFavorite, before: { id: "favorite" }, after: null },
])("confirms a favorite write that commits after the first lookup", async ({ action, before, after }) => {
  const { read, write } = arrange(503, before);
  from.mockReturnValue(read);
  read.maybeSingle
    .mockResolvedValueOnce({ data: before, error: null, status: 200 })
    .mockResolvedValueOnce({ data: after, error: null, status: 200 });

  await expect(action("buyer", "item")).resolves.toBeUndefined();
  expect(read.maybeSingle).toHaveBeenCalledTimes(2);
  expect(write.insert.mock.calls.length + write.delete.mock.calls.length).toBe(1);
});
