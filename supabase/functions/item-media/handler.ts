import { itemImageVariants, parseItemMediaUrl, type ItemMedia, type ItemImageTransform } from "../_shared/itemMedia.ts";

export function itemMediaHandler(origin: string, access: {
  isPublic: (media: ItemMedia) => Promise<boolean>;
  sign: (media: ItemMedia, seconds: number, transform?: ItemImageTransform) => Promise<string>;
}) {
  return async (req: Request): Promise<Response> => {
    const headers = { "Access-Control-Allow-Origin": "*", "Cache-Control": "no-store" };
    if (req.method === "OPTIONS") return new Response(null, { headers });
    if (req.method !== "GET" && req.method !== "HEAD") return new Response(null, { status: 405, headers });
    const requestUrl = new URL(req.url);
    // Edge runtime may expose a different internal host; the persisted origin is fixed.
    const publicPath = requestUrl.pathname.startsWith("/item-media/")
      ? `/functions/v1${requestUrl.pathname}` : requestUrl.pathname;
    const entries = [...requestUrl.searchParams];
    const variant = requestUrl.searchParams.get("variant");
    if (entries.length && (entries.length !== 1 || entries[0][0] !== "variant" || !variant || !Object.prototype.hasOwnProperty.call(itemImageVariants, variant))) {
      return new Response(null, { status: 404, headers });
    }
    const media = parseItemMediaUrl(origin + publicPath, origin);
    if (!media) return new Response(null, { status: 404, headers });
    if (variant && media.bucket !== "item-images") return new Response(null, { status: 404, headers });
    try {
      if (!await access.isPublic(media)) return new Response(null, { status: 404, headers });
      const url = variant
        ? await access.sign(media, 120, itemImageVariants[variant as keyof typeof itemImageVariants])
        : await access.sign(media, 120);
      return new Response(null, { status: 302, headers: { ...headers, Location: url } });
    } catch {
      return new Response(null, { status: 503, headers });
    }
  };
}
