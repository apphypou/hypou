import { readFileSync } from "node:fs";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { matchRoutes } from "react-router-dom";
import { isOwnItemMediaUrl } from "../../supabase/functions/moderate-item/mediaUrl";
import { notificationPath } from "@/lib/notificationPath";

const state = vi.hoisted(() => ({
  messages: [] as any[],
  image: { id: "old-photo", item_id: "item", position: 2, image_url: "old-url" },
  imageWrite: null as any,
  imageReadError: null as Error | null,
  validationError: null as string | null,
  upload: vi.fn(),
  signedUrl: vi.fn(),
  rpc: vi.fn(),
}));

vi.mock("@/integrations/supabase/client", () => ({
  supabase: {
    from: () => {
      const query: any = {
        select: () => query,
        eq: () => query,
        order: () => query,
        limit: () => query,
        abortSignal: () => query,
        update: (value: any) => { state.imageWrite = value; return query; },
        insert: (value: any) => { state.imageWrite = value; return query; },
        maybeSingle: async () => ({ data: state.imageReadError ? null : state.image, error: state.imageReadError }),
        single: async () => ({ data: { id: "saved-photo" }, error: null }),
        then: (resolve: any) => Promise.resolve({ data: state.messages, error: null }).then(resolve),
      };
      return query;
    },
    rpc: (...args: unknown[]) => {
      const query = state.rpc(...args);
      return Object.assign(query, { abortSignal: () => query });
    },
    storage: { from: () => ({
      upload: state.upload,
      getPublicUrl: (path: string) => ({ data: { publicUrl: `https://example.test/${path}` } }),
      createSignedUrl: state.signedUrl,
    }) },
  },
}));
vi.mock("@/lib/fileValidation", () => ({
  validateImageFile: () => state.validationError,
  prepareImageForUpload: async (file: File) => file,
}));
vi.mock("@/lib/mediaDiagnostics", () => ({
  describeMediaFile: () => ({}), logMediaDiagnostic: vi.fn(), logMediaError: vi.fn(),
}));
vi.mock("@/services/productAnalyticsService", () => ({ trackProductEventSafely: vi.fn() }));

import { uploadItemImage } from "@/services/itemService";
import { getMessages, sendMessage } from "@/services/messageService";

describe("audit regression scenarios", () => {
  beforeEach(() => {
    state.validationError = null;
    state.imageWrite = null;
    state.imageReadError = null;
    state.messages = [];
    state.upload.mockReset().mockResolvedValue({ error: null });
    state.signedUrl.mockReset().mockResolvedValue({ error: new Error("Object not found") });
    state.rpc.mockReset();
    vi.stubGlobal("crypto", { randomUUID: () => "new-unique-photo" });
  });

  it("preserves the photo after a gap when a new photo is added", async () => {
    state.rpc.mockReturnValue({ single: async () => ({ data: { id: "saved-photo", position: 3 }, error: null }) });
    await expect(uploadItemImage("user", "item", new File(["new"], "photo.jpg", { type: "image/jpeg" }), "append"))
      .resolves.toMatchObject({ id: "saved-photo", position: 3 });
    expect(state.upload).toHaveBeenCalledWith("user/item/new-unique-photo.jpg", expect.any(File),
      expect.objectContaining({ upsert: false }));
    expect(state.rpc).toHaveBeenCalledWith("append_item_image", expect.objectContaining({ p_item_id: "item" }));
    expect(state.imageWrite).toBeNull();
  });

  it("retries an unconfirmed photo append with the same storage path", async () => {
    const nextId = vi.fn().mockReturnValueOnce("first-upload").mockReturnValueOnce("new-selection");
    vi.stubGlobal("crypto", { randomUUID: nextId });
    const lostReply = new Error("Append response lost");
    state.imageReadError = new Error("Readback unavailable");
    state.rpc
      .mockReturnValueOnce({ single: async () => ({ data: null, error: lostReply, status: 503 }) })
      .mockReturnValue({ single: async () => ({ data: { id: "saved-photo", position: 3 }, error: null }) });
    const file = new File(["new"], "photo.jpg", { type: "image/jpeg" });

    await expect(uploadItemImage("user", "item", file, "append")).rejects.toBe(lostReply);
    await expect(uploadItemImage("user", "item", file, "append")).resolves.toMatchObject({ id: "saved-photo", position: 3 });
    await uploadItemImage("user", "item", new File(["new"], "photo.jpg", { type: "image/jpeg" }), "append");

    expect(state.upload.mock.calls.map(([path]) => path)).toEqual([
      "user/item/first-upload.jpg", "user/item/first-upload.jpg", "user/item/new-selection.jpg",
    ]);
    expect(state.rpc.mock.calls[0]).toEqual(state.rpc.mock.calls[1]);
    expect(state.rpc.mock.calls[2]).not.toEqual(state.rpc.mock.calls[1]);
  });

  it("rejects an invalid image before upload", async () => {
    state.validationError = "Arquivo inválido";
    await expect(uploadItemImage("user", "item", new File(["bad"], "bad.jpg"), 3))
      .rejects.toThrow("Arquivo inválido");
    expect(state.upload).not.toHaveBeenCalled();
  });

  it("keeps text messages visible when an old attachment cannot be signed", async () => {
    state.messages = [
      { id: "photo", message_type: "image", media_url: "chat-media-private:missing.jpg" },
      { id: "text", message_type: "text", content: "Olá", media_url: null },
    ];
    const page = await getMessages("chat");
    expect(page.map((message) => message.id)).toEqual(["text", "photo"]);
    expect(page[1].media_url).toBeNull();
  });

  it("does not report a saved message as failed when its signed URL is unavailable", async () => {
    state.rpc.mockResolvedValue({ data: {
      id: "saved", message_type: "image", media_url: "chat-media-private:missing.jpg",
    }, error: null });
    await expect(sendMessage("chat", "sender", "", "image", "chat-media-private:missing.jpg"))
      .resolves.toMatchObject({ id: "saved", media_url: null });
    expect(state.rpc).toHaveBeenCalledTimes(1);
  });

  it("routes message and wish alerts to screens that exist", () => {
    const routes = ["/explorar", "/chat/:conversationId", "/match/:matchId", "/partidas"].map((path) => ({ path }));
    for (const alert of [
      { type: "message", data: { conversation_id: "chat" } },
      { type: "wishlist_item", data: { item_id: "item" } },
      { type: "proposal", data: { match_id: "match" } },
    ]) {
      const target = notificationPath(alert);
      expect(matchRoutes(routes, target)).not.toBeNull();
    }
    expect(notificationPath({ type: "message", data: { conversation_id: "chat" } })).toBe("/chat/chat");
    expect(notificationPath({ type: "wishlist_item", data: { item_id: "item" } })).toBe("/explorar?item=item");
    expect(notificationPath({ type: "proposal", data: { match_id: "offer" } })).toBe("/partidas?proposta=offer");
    expect(notificationPath({ type: "match", data: { match_id: "offer" } })).toBe("/match/offer");
  });

  it("rejects mutable or foreign media URLs before moderation", () => {
    const base = "https://gfvqympaaglkplzbocbl.supabase.co";
    const user = "00000000-0000-4000-8000-000000000001", item = "00000000-0000-4000-8000-000000000002";
    const valid = `${base}/storage/v1/object/public/item-images/${user}/${item}/photo.jpg`;
    expect(isOwnItemMediaUrl(valid, "item-images", user, item, base)).toBe(true);
    expect(isOwnItemMediaUrl("https://evil.test/photo.jpg", "item-images", user, item, base)).toBe(false);
    expect(isOwnItemMediaUrl(`${base}/storage/v1/object/public/item-images/${user}/${user}/photo.jpg`, "item-images", user, item, base)).toBe(false);
    expect(isOwnItemMediaUrl(`${valid}?replace=1`, "item-images", user, item, base)).toBe(false);
  });

  it("keeps history, authorized completion, and wish activation in the database migration", () => {
    const migration = readFileSync("supabase/migrations/20260925130000_resolve_audit_findings.sql", "utf8");
    const proposal = migration.split("CREATE OR REPLACE FUNCTION public.create_proposal(")[1]
      .split("CREATE OR REPLACE FUNCTION public.enforce_matches_update_guard()")[0];
    expect(proposal).not.toContain("DELETE FROM public.matches");
    expect(migration).toContain("matches_one_open_item_pair");
    expect(migration).toContain("pg_trigger_depth() > 1");
    expect(migration).toContain("completed.status = 'completed'");
    expect(migration).toContain("AFTER UPDATE OF status ON public.items");
    expect(migration).toContain("DROP POLICY IF EXISTS \"Users can update item images\"");
    expect(migration).toContain("DROP POLICY IF EXISTS \"Users can delete item images\"");
    expect(migration).toContain("AFTER INSERT OR UPDATE OR DELETE ON public.item_images");
    expect(migration).toContain("AFTER INSERT OR UPDATE OR DELETE ON public.item_videos");
    expect(migration).toContain('CREATE POLICY "Users can update own videos"');
    const videoService = readFileSync("src/services/videoService.ts", "utf8");
    const uploadVideo = videoService.split("export const uploadVideo = async (")[1]
      .split("export const deleteVideo = async")[0];
    expect(uploadVideo).toContain('.upsert({');
    expect(uploadVideo).not.toContain('.delete()');
  });
});
