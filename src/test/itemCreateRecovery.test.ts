import { expect, it, vi } from "vitest";
import { createItem, deleteItemImage, deleteItemImagesFromPosition, updateItem } from "@/services/itemService";

import { deleteItemVideo, deleteVideo } from "@/services/videoService";

const state = vi.hoisted(() => ({ write: vi.fn(), read: vi.fn(), insert: vi.fn(), deadline: vi.fn(), update: vi.fn(), updateDeadline: vi.fn(), remove: vi.fn() }));
vi.mock("@/services/productAnalyticsService", () => ({ trackProductEventSafely: vi.fn() }));
vi.mock("@/integrations/supabase/client", () => ({
  supabase: {
    from: () => {
      const write = {
        select: () => write,
        abortSignal: (signal: AbortSignal) => { state.deadline(signal); return write; },
        single: state.write,
      };
      const read = { eq: () => read, is: () => read, abortSignal: () => read, maybeSingle: state.read };
      return {
        insert: (row: unknown) => { state.insert(row); return write; },
        select: () => read,
        update: state.update,
        delete: state.remove,
      };
    },
  },
}));

it("recovers the exact listing after the insert response is lost", async () => {
  const data = { user_id: "owner", name: "Celular", category: "Celulares", market_value: 10000, margin_up: 15, margin_down: 10 };
  const id = "00000000-0000-4000-8000-000000000001";
  state.write.mockResolvedValue({ data: null, error: { message: "Timeout" }, status: 0 });
  state.read.mockResolvedValue({ data: { ...data, id }, error: null });
  await expect(createItem(data, id)).resolves.toMatchObject({ id, recovered: true });
  expect(state.insert).toHaveBeenCalledWith({ ...data, id });
  expect(state.deadline).toHaveBeenCalledWith(expect.any(AbortSignal));
});

it("recovers an existing listing when retrying the same identifier hits a duplicate key", async () => {
  const id = "00000000-0000-4000-8000-000000000002";
  const data = { user_id: "owner", name: "Celular", category: "Celulares", market_value: 10000, margin_up: 15, margin_down: 10 };
  state.write.mockResolvedValue({ data: null, error: { code: "23505" }, status: 409 });
  state.read.mockResolvedValue({ data: { ...data, id }, error: null });
  await expect(createItem(data, id)).resolves.toMatchObject({ id, recovered: true });
});

it("bounds an item update that receives no response and reports the abort", async () => {
  const controller = new AbortController();
  const timeout = vi.spyOn(AbortSignal, "timeout").mockReturnValueOnce(controller.signal);
  const error = { message: "The request timed out" };
  let receipt: Promise<{ error: typeof error }>;
  const builder = {
    error: null,
    eq: () => builder,
    is: () => builder,
    neq: () => builder,
    select: () => builder,
    abortSignal: (signal: AbortSignal) => {
      state.updateDeadline(signal);
      receipt = new Promise(resolve => signal.addEventListener("abort", () => resolve({ error }), { once: true }));
      return builder;
    },
    maybeSingle: () => receipt,
  };
  state.update.mockReturnValueOnce(builder);
  try {
    const pending = updateItem("item", { name: "Celular revisado" });
    const result = expect(pending).rejects.toBe(error);
    controller.abort();
    await result;
    expect(state.updateDeadline).toHaveBeenCalledExactlyOnceWith(controller.signal);
  } finally {
    timeout.mockRestore();
  }
});

it("rejects an update when the database reports no matching listing", async () => {
  const builder = {
    error: null,
    eq: () => builder,
    is: vi.fn(() => builder),
    neq: () => builder,
    select: () => builder,
    abortSignal: () => builder,
    maybeSingle: async () => ({ data: null, error: null }),
  };
  state.update.mockReturnValueOnce(builder);
  await expect(updateItem("removed", { name: "Celular revisado" })).rejects.toThrow("Este item não está mais disponível.");
  expect(builder.is).toHaveBeenCalledExactlyOnceWith("deleted_at", null);
});

it.each([
  ["a photo", () => deleteItemImage("image", "item", "owner")],
  ["trailing photos", () => deleteItemImagesFromPosition("item", 2)],
  ["a video", () => deleteVideo("video", "/previous.mp4")],
  ["the item's video", () => deleteItemVideo("item", "owner")],
] as const)("bounds a stalled removal of %s", async (media, remove) => {
  const controller = new AbortController();
  const timeout = vi.spyOn(AbortSignal, "timeout").mockReturnValueOnce(controller.signal);
  const error = { message: "The request timed out" };
  const builder = {
    error: null,
    eq: () => builder,
    gte: () => builder,
    select: () => builder,
    abortSignal: (signal: AbortSignal) => {
      const receipt = new Promise(resolve => {
        signal.addEventListener("abort", () => resolve({ data: null, error, status: 0 }), { once: true });
      });
      return Object.assign(receipt, { maybeSingle: () => receipt });
    },
  };
  state.remove.mockReturnValueOnce(builder);
  if (media === "a video") state.read.mockResolvedValueOnce({ data: { video_url: "/previous.mp4" }, error: null });
  try {
    const result = expect(remove()).rejects.toBe(error);
    controller.abort();
    await result;
  } finally {
    timeout.mockRestore();
  }
});

it.each([
  ["confirmed deletion", { item_images: [] }, true],
  ["image still present", { item_images: [{ id: "image" }] }, false],
  ["listing not visible", null, false],
] as const)("reconciles a lost photo delete response: %s", async (_case, data, confirmed) => {
  const error = { message: "Response lost" };
  const builder = {
    eq: vi.fn(() => builder),
    abortSignal: async () => ({ error, status: 503 }),
  };
  state.remove.mockReturnValueOnce(builder);
  state.read.mockResolvedValueOnce({ data, error: null });
  const result = deleteItemImage("image", "item", "owner");
  if (confirmed) await expect(result).resolves.toBeUndefined();
  else await expect(result).rejects.toBe(error);
  expect(builder.eq.mock.calls).toEqual([["id", "image"], ["item_id", "item"]]);
});
