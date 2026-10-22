import { supabase } from "@/integrations/supabase/client";
import { itemMediaUrl, parseItemMediaUrl, type ItemMediaBucket } from "../../supabase/functions/_shared/itemMedia";

export const storedItemMediaUrl = (bucket: ItemMediaBucket, path: string) =>
  itemMediaUrl(import.meta.env.VITE_SUPABASE_URL, bucket, path);

export async function previewItemMediaUrls(urls: string[]): Promise<Map<string, string>> {
  const result = new Map(urls.map(url => [url, url]));
  const groups = new Map<ItemMediaBucket, Map<string, string[]>>();
  for (const url of urls) {
    const media = parseItemMediaUrl(url, import.meta.env.VITE_SUPABASE_URL);
    if (!media) continue;
    const paths = groups.get(media.bucket) || new Map<string, string[]>();
    paths.set(media.path, [...(paths.get(media.path) || []), url]);
    groups.set(media.bucket, paths);
  }
  await Promise.all([...groups].map(async ([bucket, paths]) => {
    const { data, error } = await supabase.storage.from(bucket).createSignedUrls([...paths.keys()], 600);
    if (error) throw error;
    for (const [path, originals] of paths) {
      const signed = data?.find(row => row.path === path)?.signedUrl || "";
      for (const original of originals) result.set(original, signed);
    }
  }));
  return result;
}

/** Signed URLs are display-only; persist the stable gateway URL instead. */
export async function previewItemMedia(url: string): Promise<string> {
  const media = parseItemMediaUrl(url, import.meta.env.VITE_SUPABASE_URL);
  if (!media) return url;
  const { data, error } = await supabase.storage.from(media.bucket).createSignedUrl(media.path, 600);
  if (error || !data?.signedUrl) throw error || new Error("Não foi possível carregar a mídia.");
  return data.signedUrl;
}

export async function resolveItemMedia<T extends { status?: string; item_images: Array<{ image_url: string }> }>(item: T): Promise<T> {
  return (await resolveItemsMedia([item]))[0];
}

export async function resolveItemsMedia<T extends { status?: string; item_images: Array<{ image_url: string }> }>(items: T[]): Promise<T[]> {
  const urls = await previewItemMediaUrls(items.filter(item => item.status !== "active").flatMap(item => item.item_images.map(image => image.image_url)));
  return items.map(item => item.status === "active" ? item : ({ ...item, item_images: item.item_images.map(image => ({
    ...image, image_url: urls.get(image.image_url) ?? image.image_url,
  })) }));
}

export function canonicalItemMediaUrl(url: string) {
  // An owner preview can be passed as a fallback thumbnail; never persist its token.
  try {
    const parsed = new URL(url);
    if (parsed.origin !== new URL(import.meta.env.VITE_SUPABASE_URL).origin) return url;
    const match = parsed.pathname.match(/^\/storage\/v1\/object\/sign\/(item-images|item-videos)\/(.+)$/);
    return match ? storedItemMediaUrl(match[1] as ItemMediaBucket, match[2]) : url;
  } catch { return url; }
}
