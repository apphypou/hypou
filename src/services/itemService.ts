import { confirmStorageUpload } from "@/lib/storageUploadReceipt";
import { supabase } from "@/integrations/supabase/client";
import { FunctionsFetchError } from "@supabase/supabase-js";
import { getBlockedUserIds } from "@/services/reportService";
import { validateImageFile, prepareImageForUpload } from "@/lib/fileValidation";
import { describeMediaFile, logMediaDiagnostic, logMediaError } from "@/lib/mediaDiagnostics";
import { createTraceId, logError, logInfo, logWarn } from "@/lib/observability";
import { trackProductEventSafely } from "@/services/productAnalyticsService";
import { resolveItemMedia, storedItemMediaUrl } from "@/services/itemMediaService";

const normalizeItemVideos = (videos: any) =>
  Array.isArray(videos) ? videos : videos ? [videos] : [];

// Keep an unconfirmed append tied to the same upload while its draft file is alive.
const pendingAppendedImages = new WeakMap<File, Map<string, string>>();

export const createItem = async (data: {
  user_id: string;
  name: string;
  description?: string;
  category: string;
  condition?: string;
  market_value: number;
  stock_quantity?: number;
  location?: string;
  latitude?: number | null;
  longitude?: number | null;
  margin_up: number;
  margin_down: number;
}, id: string = crypto.randomUUID()) => {
  if (!Number.isSafeInteger(data.market_value) || data.market_value < 100 || data.market_value > 2147483647) throw new Error("Valor deve ser entre R$ 1,00 e R$ 21.474.836,47.");
  const { data: item, error, status } = await supabase
    .from("items")
    .insert({ ...data, id })
    .select()
    .abortSignal(AbortSignal.timeout(8000))
    .single();
  if (error && (status === 0 || status >= 500 || error.code === "23505")) {
    try {
      const { data: saved, error: readError } = await supabase.from("items").select("*")
        .eq("id", id).eq("user_id", data.user_id).abortSignal(AbortSignal.timeout(5000)).maybeSingle();
      if (!readError && saved) return { ...saved, recovered: true };
    } catch {
      // Keep the original insert error when the readback is inconclusive.
    }
  }
  if (error) throw error;
  trackProductEventSafely("item_created", data.user_id, { category: data.category });
  return { ...item, recovered: false };
};

export const updateItem = async (itemId: string, data: {
  name?: string;
  description?: string | null;
  category?: string;
  condition?: string | null;
  location?: string | null;
  latitude?: number | null;
  longitude?: number | null;
  market_value?: number;
  stock_quantity?: number;
  status?: "pending_moderation";
  margin_up?: number;
  margin_down?: number;
}) => {
  if (data.market_value !== undefined && (!Number.isSafeInteger(data.market_value) || data.market_value < 100 || data.market_value > 2147483647)) throw new Error("Valor deve ser entre R$ 1,00 e R$ 21.474.836,47.");
  const { data: updated, error } = await supabase
    .from("items")
    .update(data)
    .eq("id", itemId)
    .is("deleted_at", null)
    .neq("status", "deleted")
    .select("id")
    .abortSignal(AbortSignal.timeout(8000))
    .maybeSingle();
  if (error) throw error;
  if (!updated) throw new Error("Este item não está mais disponível.");
};

export type ItemModerationResult = {
  queued?: boolean;
  approved: boolean;
  reason: string;
  reasonCode: string;
};

export class ItemModerationRejectedError extends Error {
  constructor(message: string) {
    super(message);
    this.name = "ItemModerationRejectedError";
  }
}

function completedModeration(data: {
  status: string;
  moderation_reason: string | null;
  moderation_reason_code: string | null;
}): ItemModerationResult | null {
  if (data.status === "pending_moderation") return null;
  if (data.status !== "active" && data.status !== "rejected") {
    throw new Error("O status do anúncio mudou. Confira seus itens antes de tentar novamente.");
  }
  return {
    approved: data.status === "active",
    queued: false,
    reason: data.moderation_reason ?? (data.status === "active" ? "Anúncio aprovado." : "Anúncio não aprovado."),
    reasonCode: data.moderation_reason_code ?? "other_policy_violation",
  };
}

async function getCompletedModeration(itemId: string, userId: string) {
  const { data, error } = await supabase.from("items")
    .select("status,moderation_reason,moderation_reason_code")
    .eq("id", itemId).eq("user_id", userId)
    .abortSignal(AbortSignal.timeout(8000)).single();
  if (error) throw error;
  return completedModeration(data);
}

async function readModerationReceipt(itemId: string, userId: string) {
  const { data, error } = await supabase.rpc("my_item_moderation_receipt", { p_item_id: itemId })
    .abortSignal(AbortSignal.timeout(5000)).maybeSingle();
  // Older deployments may still only expose the final item status.
  if (error) return getCompletedModeration(itemId, userId);
  if (!data) return null;
  if (data.queued) {
    return { approved: false, queued: true, reason: "Anúncio recebido e aguardando análise", reasonCode: "queued" };
  }
  return completedModeration(data);
}

export const moderateItem = async (
  itemId: string,
  aiConsent = false,
  { ownerId, resume = false, onPendingConfirmed }: { ownerId?: string; resume?: boolean; onPendingConfirmed?: () => void } = {},
): Promise<ItemModerationResult> => {
  if (!aiConsent) throw new Error("Autorize o envio dos dados do anúncio para análise por IA.");
  if (resume && ownerId) {
    const completed = await readModerationReceipt(itemId, ownerId);
    if (completed) return completed;
  } else {
    const { error: queueError } = await supabase
      .from("items")
      .update({ status: "pending_moderation" })
      .eq("id", itemId)
      .neq("status", "pending_moderation")
      .abortSignal(AbortSignal.timeout(8000));
    if (queueError) throw queueError;
    onPendingConfirmed?.();
  }

  const { data, error } = await supabase.functions.invoke("moderate-item", {
    body: { item_id: itemId, ai_consent_version: "2026-09-27" },
    timeout: 12_000,
  });
  if (error) {
    const context = (error as { context?: Response }).context;
    const uncertain = error instanceof FunctionsFetchError ||
      (context instanceof Response && (context.status === 409 || context.status >= 500));
    if (ownerId && uncertain) {
      const completed = await readModerationReceipt(itemId, ownerId).catch(() => null);
      if (completed) return completed;
    }
    let message = "Não foi possível analisar o anúncio agora. Tente novamente.";
    if (context instanceof Response) {
      try {
        const body = await context.clone().json();
        if (typeof body?.error === "string") message = body.error;
      } catch {
        // Network and gateway errors are not guaranteed to contain JSON.
      }
    }
    throw new Error(message);
  }
  if (typeof data?.approved !== "boolean" || typeof data?.reason !== "string") {
    throw new Error("A moderação retornou uma resposta inválida. Tente novamente.");
  }
  return {
    approved: data.approved,
    queued: data.queued === true,
    reason: data.reason,
    reasonCode: typeof data.reason_code === "string" ? data.reason_code : "other_policy_violation",
  };
};

const ITEM_DETAIL_SELECT = "*, item_images (id, image_url, position, focal_x, focal_y, focal_scale), item_videos (id, video_url, thumbnail_url)";

export const getEditableItemById = async (itemId: string, ownerId: string, signal: AbortSignal) => {
  const { data, error } = await supabase.from("items")
    .select(ITEM_DETAIL_SELECT)
    .eq("id", itemId)
    .eq("user_id", ownerId)
    .is("deleted_at", null)
    .neq("status", "deleted")
    .abortSignal(signal)
    .maybeSingle();
  if (error) throw error;
  return data ? { ...data, item_videos: normalizeItemVideos(data.item_videos) } : null;
};

export const getItemById = async (itemId: string, activeOnly = false, signal?: AbortSignal, { resolveMedia = true } = {}) => {
  let query = supabase
    .from("items")
    .select(ITEM_DETAIL_SELECT)
    .eq("id", itemId);
  if (activeOnly) query = query.eq("status", "active").gt("available_quantity", 0);
  if (signal) query.abortSignal(signal);
  const { data, error } = activeOnly ? await query.maybeSingle() : await query.single();
  if (error) throw error;
  if (!data) return data;

  const profileQuery = supabase
    .from("public_profiles" as any)
    .select("user_id, display_name, avatar_url, location, created_at")
    .eq("user_id", data.user_id);
  if (signal) profileQuery.abortSignal(signal);
  const { data: profile, error: profileError } = await profileQuery.maybeSingle();
  if (profileError) throw profileError;
  if (activeOnly && !profile) return null;

  const item = {
    ...data,
    item_videos: normalizeItemVideos(data.item_videos),
    profiles: profile || {},
  };
  return resolveMedia ? resolveItemMedia(item) : item;
};

export const deleteItemImage = async (imageId: string, itemId: string, userId: string) => {
  const { error, status } = await supabase
    .from("item_images")
    .delete()
    .eq("id", imageId)
    .eq("item_id", itemId)
    .abortSignal(AbortSignal.timeout(8000));
  if (!error) return;
  if (status === 0 || status >= 500) {
    try {
      const { data: item, error: readError } = await supabase.from("items")
        .select("item_images(id)")
        .eq("id", itemId).eq("user_id", userId).is("deleted_at", null)
        .eq("item_images.id", imageId)
        .abortSignal(AbortSignal.timeout(5000)).maybeSingle();
      if (!readError && item?.item_images.length === 0) return;
    } catch {
      // Keep the original delete error when the readback is inconclusive.
    }
  }
  throw error;
};

export const deleteItemImagesFromPosition = async (itemId: string, position: number) => {
  const { error } = await supabase.from("item_images")
    .delete().eq("item_id", itemId).gte("position", position)
    .abortSignal(AbortSignal.timeout(8000));
  if (error) throw error;
};

export const softDeleteItem = async (itemId: string, userId: string) => {
  const { error, status } = await supabase
    .rpc("soft_delete_item" as any, { p_item_id: itemId })
    .abortSignal(AbortSignal.timeout(8000));
  if (!error) return;
  if (status === 0 || status >= 500) {
    try {
      const { data, error: readError } = await supabase.from("items").select("id")
        .eq("id", itemId).eq("user_id", userId).eq("status", "deleted")
        .abortSignal(AbortSignal.timeout(5000)).maybeSingle();
      if (!readError && data) return;
    } catch {
      // Keep the original failure when the deletion cannot be verified.
    }
  }
  throw error;
};

export const uploadItemImage = async (
  userId: string,
  itemId: string,
  file: File,
  position: number | "append",
  focalPoint?: { focal_x?: number; focal_y?: number; focal_scale?: number },
  traceId?: string,
): Promise<{ id: string; imageUrl: string; position: number }> => {
  logMediaDiagnostic("storage.image.validation_started", { position, ...describeMediaFile(file) }, traceId);
  const validationError = validateImageFile(file);
  if (validationError) {
    logMediaDiagnostic("storage.image.validation_rejected", { position, validationError }, traceId);
    throw new Error(validationError);
  }
  // Convert HEIC/HEIF (iOS default) to JPEG when running on the web.
  let finalFile: File;
  try {
    logMediaDiagnostic("storage.image.prepare_started", { position }, traceId);
    finalFile = await prepareImageForUpload(file);
    logMediaDiagnostic("storage.image.prepare_completed", { position, ...describeMediaFile(finalFile) }, traceId);
  } catch (error) {
    logMediaError("storage.image.prepare_failed", error, { position }, traceId);
    throw error;
  }
  const ext = finalFile.name.split(".").pop();
  const folder = `${userId}/${itemId}`;
  let pendingPaths = pendingAppendedImages.get(file);
  if (position === "append" && !pendingPaths) {
    pendingPaths = new Map();
    pendingAppendedImages.set(file, pendingPaths);
  }
  const appendedPaths = position === "append" ? pendingPaths : undefined;
  const path = appendedPaths?.get(folder) ?? `${folder}/${crypto.randomUUID()}.${ext}`;
  appendedPaths?.set(folder, path);

  logMediaDiagnostic("storage.image.upload_started", { position, extension: ext || "unknown" }, traceId);
  const bucket = supabase.storage.from("item-images");
  const { error: uploadError } = await bucket.upload(path, finalFile, { upsert: false, contentType: finalFile.type });
  if (uploadError) {
    logMediaError("storage.image.upload_failed", uploadError, { position }, traceId);
    await confirmStorageUpload("item-images", path, uploadError);
  }
  logMediaDiagnostic("storage.image.upload_completed", { position }, traceId);

  const removeUnreferencedUpload = async () => {
    try {
      const { error } = await bucket.remove([path]);
      if (error) throw error;
    } catch (error) {
      logMediaError("storage.image.rollback_failed", error, { position }, traceId);
    }
  };

  const imageUrl = storedItemMediaUrl("item-images", path);

  const imageData = {
    item_id: itemId,
    image_url: imageUrl,
    focal_x: focalPoint?.focal_x ?? 50,
    focal_y: focalPoint?.focal_y ?? 50,
    focal_scale: focalPoint?.focal_scale ?? 1,
  };
  let result;
  if (position === "append") {
    result = await supabase.rpc("append_item_image", {
      p_item_id: itemId,
      p_image_url: imageUrl,
      p_focal_x: imageData.focal_x,
      p_focal_y: imageData.focal_y,
      p_focal_scale: imageData.focal_scale,
    }).abortSignal(AbortSignal.timeout(8000)).single();
  } else {
    const { data: existing, error: lookupError } = await supabase
      .from("item_images").select("id").eq("item_id", itemId).eq("position", position)
      .abortSignal(AbortSignal.timeout(8000)).maybeSingle();
    if (lookupError) {
      await removeUnreferencedUpload();
      logMediaError("storage.image.record_lookup_failed", lookupError, { position }, traceId);
      throw lookupError;
    }
    logMediaDiagnostic("storage.image.record_write_started", { position, mode: existing ? "update" : "insert" }, traceId);
    const write = existing
      ? supabase.from("item_images").update({ ...imageData, position }).eq("id", existing.id)
      : supabase.from("item_images").insert({ ...imageData, position });
    result = await write.select("id,position").abortSignal(AbortSignal.timeout(8000)).single();
  }

  const { data: record, error: dbError, status } = result;
  if (dbError) {
    logMediaError("storage.image.record_write_failed", dbError, { position }, traceId);
    // A lost response can hide a committed write; never delete its photo without a successful readback.
    try {
      const { data: persisted, error: readbackError } = await supabase.from("item_images")
        .select("id,position").eq("item_id", itemId).eq("image_url", imageUrl).abortSignal(AbortSignal.timeout(5000)).maybeSingle();
      if (readbackError) throw readbackError;
      if (persisted) {
        appendedPaths?.delete(folder);
        return { id: persisted.id, imageUrl, position: persisted.position };
      }
      // The server may still commit after a transport timeout.
      if (status !== 0 && status < 500) {
        appendedPaths?.delete(folder);
        await removeUnreferencedUpload();
      }
    } catch (readbackError) {
      logMediaError("storage.image.record_readback_failed", readbackError, { position }, traceId);
    }
    throw dbError;
  }
  logMediaDiagnostic("storage.image.record_write_completed", { position }, traceId);
  appendedPaths?.delete(folder);

  return { id: record.id, imageUrl, position: record.position };
};

export const validateItemPrice = async (
  name: string,
  category: string,
  condition: string,
  valueCents: number,
  description?: string,
  aiConsent = false,
): Promise<{
  valid: boolean;
  reason: string;
  suggestedMin: number;
  suggestedMax: number;
  /** C4: true quando o validador não conseguiu opinar (timeout, sem chave, parse falho) */
  unavailable?: boolean;
  traceId: string;
}> => {
  if (!aiConsent) throw new Error("Autorize o envio dos dados do anúncio para análise por IA.");
  const traceId = createTraceId("price");
  const startedAt = performance.now();
  logInfo("price.suggestion_started", "price_suggestion", traceId, { category, condition });

  try {
    const options = {
      body: { name, category, condition, value_cents: valueCents, description, ai_consent_version: "2026-09-27" },
      headers: { "x-hypou-trace-id": traceId },
      timeout: 90_000,
    };
    let response = await supabase.functions.invoke("validate-item-price", options);
    if (response.error instanceof FunctionsFetchError && response.error.context?.name !== "AbortError") {
      logWarn("price.transport_retry", "price_suggestion", traceId, { durationMs: Math.round(performance.now() - startedAt) });
      await new Promise((resolve) => setTimeout(resolve, 400));
      response = await supabase.functions.invoke("validate-item-price", options);
    }
    const { data, error } = response;
    if (error) {
      const context = (error as { context?: Response }).context;
      let reason = "Validação indisponível";
      let status: number | undefined;
      if (context instanceof Response) {
        status = context.status;
        try {
          const body = await context.clone().json();
          if (typeof body?.reason === "string") reason = body.reason;
          else if (typeof body?.error === "string") reason = body.error;
        } catch {
          // A function response is not guaranteed to be JSON on network failures.
        }
      }
      logError("price.suggestion_failed", "price_suggestion", traceId, error, { status, durationMs: Math.round(performance.now() - startedAt) });
      return { valid: true, reason, suggestedMin: 0, suggestedMax: 0, unavailable: true, traceId };
    }

    const result = {
      valid: data.valid ?? true,
      reason: data.reason ?? "",
      suggestedMin: data.suggested_min_cents ?? 0,
      suggestedMax: data.suggested_max_cents ?? 0,
      unavailable: !!data.unavailable,
      traceId,
    };
    const durationMs = Math.round(performance.now() - startedAt);
    if (result.unavailable) {
      logWarn("price.suggestion_unavailable", "price_suggestion", traceId, { durationMs });
    } else {
      logInfo("price.suggestion_completed", "price_suggestion", traceId, { durationMs });
    }
    return result;
  } catch (err) {
    logError("price.suggestion_failed", "price_suggestion", traceId, err, {
      durationMs: Math.round(performance.now() - startedAt),
    });
    return { valid: true, reason: "Validação indisponível", suggestedMin: 0, suggestedMax: 0, unavailable: true, traceId };
  }
};

/** Fetch recommended items for a logged-in user via RPC */
export const getRecommendedItems = async (userId: string, limit = 50) => {
  const blockedIdsPromise = getBlockedUserIds(userId);
  const recommendationsPromise = supabase.rpc("recommended_items", {
    p_user_id: userId,
    p_limit: limit,
  });
  const [blockedIds, { data, error }] = await Promise.all([blockedIdsPromise, recommendationsPromise]);
  if (error) throw error;

  const loadFallbackRows = async () => {
    const { data: fallback } = await supabase
      .from("items")
      .select("*, item_images!inner(id)")
      .eq("status", "active").gt("available_quantity", 0)
      .neq("user_id", userId)
      .order("created_at", { ascending: false })
      .limit(limit);
    return ((fallback || []) as any[]).filter((i) => !blockedIds.includes(i.user_id));
  };

  const hydrateRows = async (sourceRows: any[]) => {
    const itemIds = sourceRows.map((i) => i.id);
    const ownerIds = [...new Set(sourceRows.map((i) => i.user_id))];

    let imageMap: Record<string, any[]> = {};
    let videoMap: Record<string, any[]> = {};
    let profileMap: Record<string, any> = {};

    if (itemIds.length > 0) {
      const [{ data: images }, { data: videos }] = await Promise.all([
        supabase.from("item_images").select("id, item_id, image_url, position, focal_x, focal_y, focal_scale").in("item_id", itemIds),
        supabase.from("item_videos").select("id, item_id, video_url, thumbnail_url").in("item_id", itemIds),
      ]);
      (images || []).forEach((img) => {
        if (!imageMap[img.item_id]) imageMap[img.item_id] = [];
        imageMap[img.item_id].push(img);
      });
      (videos || []).forEach((vid) => {
        if (!videoMap[vid.item_id]) videoMap[vid.item_id] = [];
        videoMap[vid.item_id].push(vid);
      });
    }

    if (ownerIds.length > 0) {
      const { data: profiles } = await supabase
        .from("public_profiles" as any)
        .select("user_id, display_name, avatar_url, location, created_at")
        .in("user_id", ownerIds as string[]);
      (profiles || []).forEach((p: any) => { profileMap[p.user_id] = p; });
    }

    return sourceRows.filter((item) => imageMap[item.id]?.length > 0).map((item) => ({
      ...item,
      item_images: imageMap[item.id] || [],
      item_videos: videoMap[item.id] || [],
      profiles: profileMap[item.user_id] || { display_name: null, avatar_url: null, location: null },
      matched_own_item: item.matched_item_id
        ? { id: item.matched_item_id, name: item.matched_item_name, image_url: item.matched_item_image }
        : null,
      matched_items_count: item.matched_items_count ?? 0,
    }));
  };

  let rows = ((data || []) as any[]).filter((i) => !blockedIds.includes(i.user_id));
  let items = await hydrateRows(rows);

  if (items.length < 3) {
    const fallbackItems = await hydrateRows(await loadFallbackRows());
    const seen = new Set(items.map((item) => item.id));
    items = [...items, ...fallbackItems.filter((item) => !seen.has(item.id))];
  }

  // Fallback after hydration: the RPC can return only items without photos,
  // which are hidden from Explorar. In that case, load active photographed items.
  if (items.length === 0) {
    rows = await loadFallbackRows();
    items = await hydrateRows(rows);
  }

  // Loop fallback: if the user already swiped through everything new,
  // re-surface items they previously interacted with so the feed never feels empty.
  if (items.length === 0) {
    const { data: swipes } = await supabase
      .from("swipes")
      .select("item_id")
      .eq("swiper_id", userId)
      .order("created_at", { ascending: false })
      .limit(limit);
    const swipedIds = [...new Set((swipes || []).map((s: any) => s.item_id))];
    if (swipedIds.length > 0) {
      const { data: seen } = await supabase
        .from("items")
        .select("*")
        .in("id", swipedIds)
        .eq("status", "active").gt("available_quantity", 0);
      const seenRows = ((seen || []) as any[]).filter(
        (i) => !blockedIds.includes(i.user_id) && i.user_id !== userId
      );
      items = await hydrateRows(seenRows);
    }
  }

  return items;
};

/** Public version for guest mode - no user filtering */
export const getPublicExploreItems = async (page = 0, pageSize = 50, filters?: { categories: string[]; valueRange: [number, number | null] }, signal = AbortSignal.timeout(8000)) => {
  const from = page * pageSize;
  const to = from + pageSize - 1;

  let query = supabase.from("items")
    .select(`*, item_images!inner (id, image_url, position, focal_x, focal_y, focal_scale), item_videos (id, video_url, thumbnail_url)`)
    .eq("status", "active").gt("available_quantity", 0);
  if (filters?.categories.length) query = query.in("category", filters.categories);
  if (filters) {
    query = query.gte("market_value", filters.valueRange[0]);
    if (filters.valueRange[1] !== null) query = query.lte("market_value", filters.valueRange[1]);
  }
  const { data, error } = await query.order("created_at", { ascending: false }).order("id", { ascending: false }).abortSignal(signal).range(from, to);
  if (error) throw error;

  const ownerIds = [...new Set((data || []).map((i) => i.user_id))];
  let profileMap: Record<string, any> = {};
  if (ownerIds.length > 0) {
    const { data: profiles } = await supabase
      .from("public_profiles" as any)
      .select("user_id, display_name, avatar_url, location, created_at")
      .abortSignal(signal).in("user_id", ownerIds);
    signal.throwIfAborted();
    (profiles || []).forEach((p: any) => { profileMap[p.user_id] = p; });
  }

  return (data || [])
    .filter((item) => item.item_images && item.item_images.length > 0)
    .map((item) => ({
      ...item,
      item_videos: normalizeItemVideos(item.item_videos),
      profiles: profileMap[item.user_id] || { display_name: null, avatar_url: null, location: null },
      matched_own_item: null,
    }));
};
