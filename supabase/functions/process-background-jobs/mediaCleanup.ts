import type { SupabaseClient } from "https://esm.sh/@supabase/supabase-js@2.49.1";

export async function cleanupReplacedMedia(admin: SupabaseClient, bucket?: string, path?: string) {
  if (!bucket || !["avatars", "item-images", "item-videos"].includes(bucket) || !path || !/^[a-z0-9/_-]+[.][a-z0-9]+$/i.test(path)) throw new Error("invalid_media_path");
  if (bucket === "avatars") {
    const { data: reserved, error } = await admin.rpc("reserve_avatar_cleanup", { p_path: path });
    if (error) throw error;
    if (!reserved) return;
  } else {
    const { data: reserved, error } = await admin.rpc("reserve_item_media_cleanup", { p_bucket: bucket, p_path: path });
    if (error) throw error;
    if (!reserved) return;
  }
  const { error: removalError } = await admin.storage.from(bucket).remove([path]);
  if (removalError) throw removalError;
}
