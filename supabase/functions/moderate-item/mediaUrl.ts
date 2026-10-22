export const isOwnItemMediaUrl = (
  value: string,
  bucket: "item-images" | "item-videos",
  ownerId: string,
  itemId: string,
  supabaseUrl: string,
): boolean => {
  const media = parseItemMediaUrl(value, supabaseUrl);
  return !!media && media.bucket === bucket && media.ownerId === ownerId && media.itemId === itemId;
};
import { parseItemMediaUrl } from "../_shared/itemMedia.ts";
