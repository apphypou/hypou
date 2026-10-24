import { supabase } from "@/integrations/supabase/client";
import { getBlockedUserIds } from "@/services/reportService";
import { validateVideoFile } from "@/lib/fileValidation";
import { describeMediaFile, logMediaDiagnostic, logMediaError } from "@/lib/mediaDiagnostics";
import { canonicalItemMediaUrl, previewItemMedia, storedItemMediaUrl } from "@/services/itemMediaService";

export interface ShortVideo {
  id: string;
  video_url: string;
  item_id: string;
  user_id: string;
  view_count: number;
  like_count: number;
  thumbnail_url: string | null;
  created_at: string;
  item: {
    id: string;
    name: string;
    market_value: number;
    category: string;
  } | null;
  profile: {
    user_id: string;
    display_name: string | null;
    avatar_url: string | null;
  } | null;
  liked_by_me?: boolean;
}

export type SortMode = "recent" | "trending" | "popular";

export const fetchShortsFeed = async (
  page = 0,
  pageSize = 20,
  sort: SortMode = "recent",
  category?: string,
  userId?: string
): Promise<ShortVideo[]> => {
  const from = page * pageSize;
  const to = from + pageSize - 1;

  // Get blocked user IDs to filter them out
  let blockedIds: string[] = [];
  if (userId) {
    blockedIds = await getBlockedUserIds(userId);
  }

  let query = supabase
    .from("item_videos")
    .select("*, item:items!inner(id,name,market_value,category,status,available_quantity)")
    .eq("item.status", "active")
    .gt("item.available_quantity", 0)
    .range(from, to);
  if (category) query = query.eq("item.category", category);
  if (blockedIds.length) query = query.not("user_id", "in", `(${blockedIds.join(",")})`);

  if (sort === "trending") {
    query = query.order("like_count", { ascending: false });
  } else if (sort === "popular") {
    query = query.order("view_count", { ascending: false });
  } else {
    query = query.order("created_at", { ascending: false });
  }

  const { data, error } = await query.order("id", { ascending: false });
  if (error) throw error;

  if (!data || data.length === 0) {
    return [];
  }

  const filtered = data;

  // Fetch profiles
  const userIds = [...new Set(filtered.map((v: any) => v.user_id))];
  const { data: profiles } = await supabase
    .from("public_profiles" as any)
    .select("user_id, display_name, avatar_url")
    .in("user_id", userIds);

  const profileMap: Record<string, any> = {};
  (profiles || []).forEach((p: any) => { profileMap[p.user_id] = p; });

  // Check which ones user liked
  let likedSet = new Set<string>();
  if (userId) {
    const videoIds = filtered.map((v: any) => v.id);
    const { data: likes } = await supabase
      .from("video_likes")
      .select("video_id")
      .eq("user_id", userId)
      .in("video_id", videoIds);
    (likes || []).forEach((l: any) => likedSet.add(l.video_id));
  }

  return filtered.map((video: any) => ({
    ...video,
    item: video.item || null,
    profile: profileMap[video.user_id] || null,
    liked_by_me: likedSet.has(video.id),
  }));
};

export const toggleLike = async (videoId: string): Promise<boolean> => {
  const { data, error } = await supabase.rpc("toggle_video_like", { p_video_id: videoId }).abortSignal(AbortSignal.timeout(8000));
  if (error) throw error;
  return data as boolean;
};

export const incrementView = async (videoId: string): Promise<void> => {
  await supabase.rpc("increment_video_view", { p_video_id: videoId });
};

export const uploadVideo = async (
  userId: string,
  itemId: string,
  file: File,
  fallbackThumbnailUrl?: string | null,
  traceId?: string,
): Promise<{ videoUrl: string; videoId: string }> => {
  logMediaDiagnostic("storage.video.validation_started", describeMediaFile(file), traceId);
  const validationError = validateVideoFile(file);
  if (validationError) {
    logMediaDiagnostic("storage.video.validation_rejected", { validationError }, traceId);
    throw new Error(validationError);
  }

  const ext = file.name.toLowerCase().split(".").pop() || "mp4";
  const path = `${userId}/${itemId}/${crypto.randomUUID()}.${ext}`;

  logMediaDiagnostic("storage.video.upload_started", { extension: ext }, traceId);
  const { error: uploadError } = await supabase.storage
    .from("item-videos")
    .upload(path, file, {
      upsert: false,
      contentType: file.type || (ext === "mov" ? "video/quicktime" : "video/mp4"),
    });
  if (uploadError) {
    logMediaError("storage.video.upload_failed", uploadError, undefined, traceId);
    throw uploadError;
  }
  logMediaDiagnostic("storage.video.upload_completed", undefined, traceId);

  const videoUrl = storedItemMediaUrl("item-videos", path);

  // Generate thumbnail from video
  let generatedThumbnail: { url: string; path: string } | null = null;
  let thumbnailUrl: string | null = fallbackThumbnailUrl ? canonicalItemMediaUrl(fallbackThumbnailUrl) : null;
  try {
    logMediaDiagnostic("storage.video.thumbnail_started", undefined, traceId);
    generatedThumbnail = await generateThumbnail(file, userId, itemId);
    thumbnailUrl = generatedThumbnail?.url ?? thumbnailUrl;
  } catch (e) {
    logMediaError("storage.video.thumbnail_failed", e, undefined, traceId);
  }

  const { data: record, error: dbError } = await supabase
    .from("item_videos")
    .upsert({
      item_id: itemId,
      user_id: userId,
      video_url: videoUrl,
      thumbnail_url: thumbnailUrl,
    }, { onConflict: "item_id" })
    .select()
    .single();
  if (dbError) {
    logMediaError("storage.video.record_write_failed", dbError, undefined, traceId);
    // A failed response can hide a committed upsert; read back before removing bytes.
    try {
      const { data: saved, error: readbackError } = await supabase.from("item_videos")
        .select("id").eq("item_id", itemId).eq("video_url", videoUrl).maybeSingle();
      if (readbackError) throw readbackError;
      if (saved) return { videoUrl: await previewItemMedia(videoUrl), videoId: saved.id };
      const uploads = [["item-videos", path], ...(generatedThumbnail ? [["item-images", generatedThumbnail.path]] : [])];
      for (const [bucket, uploadPath] of uploads) {
        try {
          const { error } = await supabase.storage.from(bucket).remove([uploadPath]);
          if (error) throw error;
        } catch (error) {
          logMediaError("storage.video.rollback_failed", error, { bucket }, traceId);
        }
      }
    } catch (readbackError) {
      logMediaError("storage.video.record_readback_failed", readbackError, undefined, traceId);
    }
    throw dbError;
  }
  logMediaDiagnostic("storage.video.record_write_completed", undefined, traceId);

  return { videoUrl: await previewItemMedia(videoUrl), videoId: record.id };
};

export const deleteVideo = async (videoId: string) => {
  const { error } = await supabase
    .from("item_videos")
    .delete()
    .eq("id", videoId);
  if (error) throw error;
};

export const deleteItemVideo = async (itemId: string, userId: string) => {
  const { error } = await supabase.from("item_videos")
    .delete().eq("item_id", itemId).eq("user_id", userId);
  if (error) throw error;
};

// Generate thumbnail from video first frame
async function generateThumbnail(
  file: File,
  userId: string,
  itemId: string
): Promise<{ url: string; path: string } | null> {
  return new Promise((resolve) => {
    const video = document.createElement("video");
    const canvas = document.createElement("canvas");
    const objectUrl = URL.createObjectURL(file);
    let settled = false;
    const finish = (value: { url: string; path: string } | null) => {
      if (settled) return;
      settled = true;
      window.clearTimeout(timeoutId);
      URL.revokeObjectURL(objectUrl);
      resolve(value);
    };
    const timeoutId = window.setTimeout(() => finish(null), 5_000);

    video.preload = "auto";
    video.muted = true;
    video.playsInline = true;

    video.onloadeddata = () => {
      video.currentTime = 0.5; // grab frame at 0.5s
    };

    video.onseeked = async () => {
      const scale = Math.min(1, 1280 / Math.max(video.videoWidth, video.videoHeight));
      canvas.width = Math.round(video.videoWidth * scale);
      canvas.height = Math.round(video.videoHeight * scale);
      const ctx = canvas.getContext("2d");
      if (!ctx) { finish(null); return; }
      ctx.drawImage(video, 0, 0, canvas.width, canvas.height);

      canvas.toBlob(async (blob) => {
        if (settled || !blob) { finish(null); return; }
        const path = `${userId}/${itemId}/thumb_${crypto.randomUUID()}.jpg`;
        try {
          const { error } = await supabase.storage
            .from("item-images")
            .upload(path, blob, { upsert: false, contentType: "image/jpeg" });
          if (error) throw error;
          if (!settled) {
            finish({ url: storedItemMediaUrl("item-images", path), path });
            return;
          }
        } catch (error) {
          logMediaError("storage.video.thumbnail_upload_failed", error);
        }
        // The caller already uses its fallback after timeout; this upload cannot be referenced.
        try {
          const { error } = await supabase.storage.from("item-images").remove([path]);
          if (error) throw error;
        } catch (error) {
          logMediaError("storage.video.thumbnail_rollback_failed", error);
        }
        finish(null);
      }, "image/jpeg", 0.8);
    };

    video.onerror = () => finish(null);
    video.src = objectUrl;
  });
}
