import { beforeEach, expect, it, vi } from "vitest";
import { createWishlistItem, deleteWishlistItem, updateWishlistItem } from "@/services/wishlistService";
import { makeQueryBuilder, mockSupabaseClient } from "./helpers/mockSupabase";

vi.mock("@/integrations/supabase/client", async () => ({
  supabase: (await import("./helpers/mockSupabase")).mockSupabaseClient,
}));

beforeEach(() => vi.resetAllMocks());

it("confirms a wish that becomes visible after the first lookup without inserting twice", async () => {
  const write = makeQueryBuilder();
  write.single.mockResolvedValue({ data: null, error: new Error("gateway unavailable"), status: 503 });
  const read = makeQueryBuilder();
  read.maybeSingle
    .mockResolvedValueOnce({ data: null, error: null, status: 200 })
    .mockResolvedValueOnce({ data: { id: "wish-1", name: "Câmera" }, error: null, status: 200 });
  mockSupabaseClient.from.mockReturnValueOnce(write).mockReturnValue(read);

  await expect(createWishlistItem("user-1", { name: "Câmera" }, undefined, "wish-1")).resolves.toMatchObject({ id: "wish-1" });
  expect(write.insert).toHaveBeenCalledOnce();
  expect(read.maybeSingle).toHaveBeenCalledTimes(2);
  expect(read.eq).toHaveBeenCalledWith("user_id", "user-1");
  expect(read.eq).toHaveBeenCalledWith("id", "wish-1");
});

it.each([
  ["edit", () => updateWishlistItem("user-1", "wish-1", { name: "Câmera nova" }), { name: "Câmera nova" }],
  ["pause", () => updateWishlistItem("user-1", "wish-1", { is_active: false }), { is_active: false }],
  ["delete", () => deleteWishlistItem("user-1", "wish-1"), null],
] as const)("confirms a late wish %s without repeating the write", async (action, run, saved) => {
  const failure = { data: null, error: new Error("gateway unavailable"), status: 503 };
  const write = makeQueryBuilder();
  write.single.mockResolvedValue(failure);
  write.maybeSingle.mockResolvedValue(failure);
  write.then = (resolve: (value: unknown) => unknown) => Promise.resolve(failure).then(resolve);
  const read = makeQueryBuilder();
  read.maybeSingle
    .mockResolvedValueOnce({ data: { name: "Câmera", is_active: true }, error: null, status: 200 })
    .mockResolvedValueOnce({ data: saved, error: null, status: 200 });
  mockSupabaseClient.from.mockReturnValueOnce(write).mockReturnValue(read);

  await expect(run()).resolves.toEqual(saved ?? undefined);
  expect(action === "delete" ? write.delete : write.update).toHaveBeenCalledOnce();
  expect(read.maybeSingle).toHaveBeenCalledTimes(2);
});

it("rejects a conflicting wish with different contents instead of reporting it as saved", async () => {
  const write = makeQueryBuilder();
  write.single.mockResolvedValue({ data: null, error: { code: "23505", message: "duplicate key" }, status: 409 });
  const read = makeQueryBuilder({ id: "wish-1", name: "Câmera editada", details: null });
  mockSupabaseClient.from.mockReturnValueOnce(write).mockReturnValue(read);

  await expect(createWishlistItem("user-1", { name: "Câmera original", details: null }, undefined, "wish-1")).rejects.toThrow();
  expect(write.insert).toHaveBeenCalledOnce();
});

it("accepts a conflict when the saved wish matches the original submission", async () => {
  const write = makeQueryBuilder();
  write.single.mockResolvedValue({ data: null, error: { code: "23505", message: "duplicate key" }, status: 409 });
  const read = makeQueryBuilder({ id: "wish-1", name: "Câmera original", details: null });
  mockSupabaseClient.from.mockReturnValueOnce(write).mockReturnValue(read);

  await expect(createWishlistItem("user-1", { name: "Câmera original", details: null }, undefined, "wish-1")).resolves.toMatchObject({ id: "wish-1" });
  expect(write.insert).toHaveBeenCalledOnce();
});

it("distinguishes an unavailable wish from a failed update", async () => {
  const write = makeQueryBuilder();
  write.single.mockResolvedValue({ data: null, error: { code: "PGRST116", message: "No row" }, status: 406 });
  write.maybeSingle.mockResolvedValue({ data: null, error: null, status: 200 });
  mockSupabaseClient.from.mockReturnValueOnce(write);

  await expect(updateWishlistItem("user-1", "wish-1", { name: "Câmera nova" }))
    .rejects.toMatchObject({ name: "WishlistUnavailableError" });
  expect(write.update).toHaveBeenCalledOnce();
});

it("guards an edit with the version opened in the form and detects a concurrent change", async () => {
  const write = makeQueryBuilder();
  const read = makeQueryBuilder({ id: "wish-1", name: "Alterado em outro aparelho" });
  mockSupabaseClient.from.mockReturnValueOnce(write).mockReturnValue(read);

  await expect(updateWishlistItem("user-1", "wish-1", { name: "Meu texto" }, undefined, "2026-11-08T01:00:00Z"))
    .rejects.toMatchObject({ name: "WishlistEditConflictError", latest: { id: "wish-1", name: "Alterado em outro aparelho" } });
  expect(write.eq).toHaveBeenCalledWith("updated_at", "2026-11-08T01:00:00Z");
  expect(write.update).toHaveBeenCalledOnce();
});

it("rejects deleting a wish that changed since the list was opened", async () => {
  const write = makeQueryBuilder();
  const read = makeQueryBuilder({ id: "wish-1", name: "Alterado em outro aparelho" });
  mockSupabaseClient.from.mockReturnValueOnce(write).mockReturnValue(read);

  await expect(deleteWishlistItem("user-1", "wish-1", "2026-11-08T01:00:00Z"))
    .rejects.toMatchObject({ name: "WishlistEditConflictError", latest: { id: "wish-1", name: "Alterado em outro aparelho" } });
  expect(write.eq).toHaveBeenCalledWith("updated_at", "2026-11-08T01:00:00Z");
  expect(write.delete).toHaveBeenCalledOnce();
});

it("treats an already deleted wish as a successful delete", async () => {
  const write = makeQueryBuilder();
  const read = makeQueryBuilder();
  mockSupabaseClient.from.mockReturnValueOnce(write).mockReturnValue(read);

  await expect(deleteWishlistItem("user-1", "wish-1", "2026-11-08T01:00:00Z")).resolves.toBeUndefined();
  expect(write.delete).toHaveBeenCalledOnce();
  expect(read.maybeSingle).toHaveBeenCalledOnce();
});
