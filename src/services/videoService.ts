import { confirmStorageUpload } from "@/lib/storageUploadReceipt";
import { supabase } from "@/integrations/supabase/client";
import { getBlockedUserIds } from "@/services/reportService";
import { normalizeVideoFile, verifyVideoDecoding } from "@/lib/fileValidation";
import { describeMediaFile, logMediaDiagnostic, logMediaError } from "@/lib/mediaDiagnostics";
import { canonicalItemMediaUrl, storedItemMediaUrl } from "@/services/itemMediaService";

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

export type VideoReplacement = { expectedVideoUrl: string | null; uploadId: string };
const VIDEO_CHANGED_MESSAGE = "O vídeo deste anúncio mudou em outra sessão. Reabra a edição para ver a versão atual.";

export const uploadVideo = async (
  userId: string,
  itemId: string,
  file: File,
  fallbackThumbnailUrl?: string | null,
  traceId?: string,
  replacement?: VideoReplacement,
): Promise<{ videoUrl: string; videoId: string }> => {
  logMediaDiagnostic("storage.video.validation_started", describeMediaFile(file), traceId);
  let uploadFile: File;
  try {
    uploadFile = normalizeVideoFile(file);
  } catch (error) {
    logMediaError("storage.video.validation_rejected", error, undefined, traceId);
    throw error;
  }
  await verifyVideoDecoding(uploadFile);

  const ext = uploadFile.name.slice(uploadFile.name.lastIndexOf(".") + 1);
  const path = `${userId}/${itemId}/${replacement?.uploadId ?? crypto.randomUUID()}.${ext}`;

  logMediaDiagnostic("storage.video.upload_started", { extension: ext }, traceId);
  const { error: uploadError } = await supabase.storage
    .from("item-videos")
    .upload(path, uploadFile, {
      upsert: false,
      contentType: uploadFile.type,
    });
  if (uploadError) {
    logMediaError("storage.video.upload_failed", uploadError, undefined, traceId);
    await confirmStorageUpload("item-videos", path, uploadError);
  }
  logMediaDiagnostic("storage.video.upload_completed", undefined, traceId);

  const videoUrl = storedItemMediaUrl("item-videos", path);

  // Generate thumbnail from video
  let generatedThumbnail: { url: string; path: string } | null = null;
  let thumbnailUrl: string | null = fallbackThumbnailUrl ? canonicalItemMediaUrl(fallbackThumbnailUrl) : null;
  try {
    logMediaDiagnostic("storage.video.thumbnail_started", undefined, traceId);
    generatedThumbnail = await generateThumbnail(uploadFile, userId, itemId, replacement?.uploadId);
    thumbnailUrl = generatedThumbnail?.url ?? thumbnailUrl;
  } catch (e) {
    logMediaError("storage.video.thumbnail_failed", e, undefined, traceId);
  }

  const write = replacement
    ? supabase.rpc("replace_item_video_if_current", {
        p_item_id: itemId,
        p_expected_video_url: replacement.expectedVideoUrl,
        p_video_url: videoUrl,
        p_thumbnail_url: thumbnailUrl,
      })
    : supabase.from("item_videos").upsert({
        item_id: itemId,
        user_id: userId,
        video_url: videoUrl,
        thumbnail_url: thumbnailUrl,
      }, { onConflict: "item_id" }).select();
  const { data: record, error: dbError, status } = await write
    .abortSignal(AbortSignal.timeout(8000))
    .single();
  if (dbError) {
    logMediaError("storage.video.record_write_failed", dbError, undefined, traceId);
    // A failed response can hide a committed upsert; read back before removing bytes.
    try {
      const { data: saved, error: readbackError } = await supabase.from("item_videos")
        .select("id").eq("item_id", itemId).eq("video_url", videoUrl).abortSignal(AbortSignal.timeout(5000)).maybeSingle();
      if (readbackError) throw readbackError;
      if (saved) return { videoUrl, videoId: saved.id };
      // A replacement reuses its paths on retry; the staged-media worker cleans abandoned uploads.
      const uploads = replacement || status === 0 || status >= 500 ? [] : [["item-videos", path], ...(generatedThumbnail ? [["item-images", generatedThumbnail.path]] : [])];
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
    if (dbError.message === "item_video_changed") {
      throw new Error(VIDEO_CHANGED_MESSAGE);
    }
    throw dbError;
  }
  logMediaDiagnostic("storage.video.record_write_completed", undefined, traceId);

  return { videoUrl, videoId: record.id };
};

export const deleteVideo = async (videoId: string, expectedVideoUrl: string) => {
  const { data: removed, error, status } = await supabase
    .from("item_videos")
    .delete()
    .eq("id", videoId)
    .eq("video_url", expectedVideoUrl)
    .select("id")
    .abortSignal(AbortSignal.timeout(8000))
    .maybeSingle();
  if (removed) return;
  if (error && status > 0 && status < 500) throw error;

  const current = await supabase.from("item_videos")
    .select("video_url").eq("id", videoId).abortSignal(AbortSignal.timeout(5000)).maybeSingle();
  if (current.error) throw error ?? current.error;
  if (!current.data) return;
  if (current.data.video_url !== expectedVideoUrl) throw new Error(VIDEO_CHANGED_MESSAGE);
  throw error ?? new Error("Não foi possível confirmar a remoção do vídeo.");
};

export const deleteItemVideo = async (itemId: string, userId: string) => {
  const { error } = await supabase.from("item_videos")
    .delete().eq("item_id", itemId).eq("user_id", userId)
    .abortSignal(AbortSignal.timeout(8000));
  if (error) throw error;
};

// Generate thumbnail from video first frame
async function generateThumbnail(
  file: File,
  userId: string,
  itemId: string,
  uploadId?: string,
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
        const path = `${userId}/${itemId}/thumb_${uploadId ?? crypto.randomUUID()}.jpg`;
        try {
          const { error } = await supabase.storage
            .from("item-images")
            .upload(path, blob, { upsert: false, contentType: "image/jpeg" });
          if (error && !settled) await confirmStorageUpload("item-images", path, error);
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
