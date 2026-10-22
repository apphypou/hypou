import { describe, expect, it, vi } from "vitest";
import { itemMediaHandler } from "../../supabase/functions/item-media/handler";
import { itemMediaUrl, parseItemMediaUrl } from "../../supabase/functions/_shared/itemMedia";
import { moderationImageInputs } from "../../supabase/functions/moderate-item/imageInputs";
import { isOwnItemMediaUrl } from "../../supabase/functions/moderate-item/mediaUrl";

const origin = "https://storage.example.test";
const owner = "00000000-0000-4000-8000-000000000001";
const item = "00000000-0000-4000-8000-000000000002";
const path = `${owner}/${item}/photo.jpg`;
const url = itemMediaUrl(origin, "item-images", path);

describe("item media gateway", () => {
  it("keeps immutable legacy URLs and the new gateway constrained to the item's owner", () => {
    for (const value of [url, `${origin}/storage/v1/object/public/item-images/${path}`]) {
      expect(isOwnItemMediaUrl(value, "item-images", owner, item, origin)).toBe(true);
      expect(isOwnItemMediaUrl(value, "item-images", item, item, origin)).toBe(false);
    }
    for (const value of [url + "?token=secret", url + "#x", url.replace(origin, "https://attacker.test"), url.replace("photo.jpg", "nested/file.jpg"), url.replace("photo.jpg", "%2e%2e%2ffile.jpg")]) {
      expect(parseItemMediaUrl(value, origin)).toBeNull();
    }
  });
  it("never signs pending or unreferenced media, including a direct guessed URL", async () => {
    const sign = vi.fn();
    const handle = itemMediaHandler(origin, { isPublic: async () => false, sign });
    expect((await handle(new Request(url))).status).toBe(404);
    expect(sign).not.toHaveBeenCalled();
  });
  it("redirects approved referenced media with a bounded lifetime and no cached redirect", async () => {
    const sign = vi.fn(async () => `${origin}/storage/v1/object/sign/item-images/${path}?token=temporary`);
    const response = await itemMediaHandler(origin, { isPublic: async () => true, sign })(new Request(url));
    expect(response.status).toBe(302);
    expect(response.headers.get("location")).toContain("?token=temporary");
    expect(response.headers.get("cache-control")).toBe("no-store");
    expect(sign).toHaveBeenCalledWith(expect.objectContaining({ bucket: "item-images", path }), 120);
  });
  it("fails closed when the authorization query fails", async () => {
    const sign = vi.fn();
    const response = await itemMediaHandler(origin, { isPublic: async () => { throw Error("offline"); }, sign })(new Request(url));
    expect(response.status).toBe(503);
    expect(sign).not.toHaveBeenCalled();
  });
  it("accepts the function-relative path supplied by the Edge runtime", async () => {
    const response = await itemMediaHandler(origin, { isPublic: async () => true, sign: async () => "https://storage.example.test/signed" })(new Request(url.replace("/functions/v1", "")));
    expect(response.status).toBe(302);
  });
  it("sends photos and a unique thumbnail to AI, never the video", async () => {
    const sign = vi.fn(async (value: string) => `signed:${value}`);
    const result = await moderationImageInputs([{ image_url: "photo" }], [{ video_url: "video.mp4", thumbnail_url: "thumbnail" }], sign);
    expect(sign.mock.calls.flat()).toEqual(["photo", "thumbnail"]);
    expect(result).toEqual(["photo", "thumbnail"].map(value => ({ type: "image_url", image_url: { url: `signed:${value}` } })));
    sign.mockClear();
    await moderationImageInputs([{ image_url: "photo" }], [{ video_url: "video.mp4", thumbnail_url: "photo" }], sign);
    expect(sign).toHaveBeenCalledTimes(1);
  });
});
