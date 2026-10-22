export type ItemMediaBucket = "item-images" | "item-videos";
export const itemImageVariants = {
  full: { width: 1080, quality: 75, resize: "contain" },
  medium: { width: 600, quality: 72, resize: "contain" },
  thumb: { width: 240, quality: 70, resize: "contain" },
  blur: { width: 64, quality: 35, resize: "contain" },
} as const;
export type ItemImageTransform = (typeof itemImageVariants)[keyof typeof itemImageVariants];
export type ItemMedia = { bucket: ItemMediaBucket; ownerId: string; itemId: string; path: string };
const uuid = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";
const pathPattern = new RegExp(`^(${uuid})/(${uuid})/([a-zA-Z0-9_-]+\\.[a-zA-Z0-9]+)$`);

export function parseItemMediaUrl(value: string, origin: string): ItemMedia | null {
  try {
    const url = new URL(value);
    if (url.origin !== new URL(origin).origin || url.search || url.hash || url.username || url.password) return null;
    const match = url.pathname.match(/^\/(?:functions\/v1\/item-media|storage\/v1\/object\/public)\/(item-images|item-videos)\/(.+)$/);
    const path = match?.[2].match(pathPattern);
    if (!match || !path) return null;
    return { bucket: match[1] as ItemMediaBucket, ownerId: path[1], itemId: path[2], path: match[2] };
  } catch { return null; }
}

export const itemMediaUrl = (origin: string, bucket: ItemMediaBucket, path: string) =>
  `${origin.replace(/\/$/, "")}/functions/v1/item-media/${bucket}/${path}`;
