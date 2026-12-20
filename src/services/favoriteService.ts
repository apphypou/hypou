import { supabase } from "@/integrations/supabase/client";
import { trackProductEventSafely } from "@/services/productAnalyticsService";

async function confirmedFavoriteState(userId: string, itemId: string, status: number, saved: boolean) {
  if (status !== 0 && status < 500) return false;
  try {
    const signal = AbortSignal.timeout(5000);
    for (const delay of [0, 400, 800, 1200]) {
      if (delay) await new Promise<void>((resolve) => setTimeout(resolve, delay));
      if (signal.aborted) break;
      const { data, error, status: readStatus } = await supabase
        .from("favorites")
        .select("id")
        .eq("user_id", userId)
        .eq("item_id", itemId)
        .abortSignal(signal)
        .maybeSingle();
      if (!error && Boolean(data) === saved) return true;
      if (error && readStatus !== 0 && readStatus < 500) break;
    }
    return false;
  } catch {
    return false;
  }
}

export const addFavorite = async (userId: string, itemId: string) => {
  const { error, status } = await supabase
    .from("favorites")
    .insert({ user_id: userId, item_id: itemId })
    .abortSignal(AbortSignal.timeout(8000));
  if (error && !error.message?.includes("duplicate")
      && !(await confirmedFavoriteState(userId, itemId, status, true))) throw error;
  trackProductEventSafely("favorite_created", userId);
};

export const removeFavorite = async (userId: string, itemId: string) => {
  const { error, status } = await supabase
    .from("favorites")
    .delete()
    .eq("user_id", userId)
    .eq("item_id", itemId)
    .abortSignal(AbortSignal.timeout(8000));
  if (error && !(await confirmedFavoriteState(userId, itemId, status, false))) throw error;
};

export const getFavorites = async (userId: string, callerSignal?: AbortSignal) => {
  const timeout = AbortSignal.timeout(8000);
  const signal = callerSignal ? AbortSignal.any([callerSignal, timeout]) : timeout;
  const data = [];
  let before: { created_at: string; id: string } | undefined;
  while (true) {
    signal.throwIfAborted();
    let query = supabase
    .from("favorites")
    .select("id, created_at, items!inner(*, item_images(id, image_url, position))")
    .eq("user_id", userId)
    .eq("items.status", "active")
    .gt("items.available_quantity", 0)
    .order("created_at", { ascending: false }).order("id", { ascending: false }).limit(500);
    if (before) query = query.or(`created_at.lt.${before.created_at},and(created_at.eq.${before.created_at},id.lt.${before.id})`);
    const { data: page, error } = await query.abortSignal(signal);
    if (error) throw error;
    data.push(...(page || []));
    if (!page || page.length < 500) break;
    before = page[page.length - 1];
  }

  if (!data || data.length === 0) return [];

  const items = data.map((favorite) => favorite.items);

  // Fetch profiles
  const ownerIds = [...new Set((items || []).map((i) => i.user_id))];
  let profileMap: Record<string, any> = {};
  for (let offset = 0; offset < ownerIds.length; offset += 100) {
    signal.throwIfAborted();
    const { data: profiles, error: profilesError } = await supabase
      .from("public_profiles" as any)
      .select("user_id, display_name, avatar_url, location")
      .in("user_id", ownerIds.slice(offset, offset + 100))
      .abortSignal(signal);
    if (profilesError) throw profilesError;
    ((profiles || []) as any[]).forEach((p) => { profileMap[p.user_id] = p; });
  }

  return (items || []).filter(item => profileMap[item.user_id]).map((item) => ({
    ...item,
    profiles: profileMap[item.user_id] || { display_name: null, avatar_url: null, location: null },
  }));
};

export const getFavoriteItemIds = async (userId: string, callerSignal?: AbortSignal) => {
  const timeout = AbortSignal.timeout(8000);
  const signal = callerSignal ? AbortSignal.any([callerSignal, timeout]) : timeout;
  const ids: string[] = [];
  let before: string | undefined;
  while (true) {
    signal.throwIfAborted();
    let query = supabase.from("favorites").select("item_id").eq("user_id", userId)
      .order("item_id", { ascending: true }).limit(500);
    if (before) query = query.gt("item_id", before);
    const { data, error } = await query.abortSignal(signal);
    if (error) throw error;
    ids.push(...(data || []).map(row => row.item_id));
    if (!data || data.length < 500) return ids;
    before = data[data.length - 1].item_id;
  }
};

export const isFavorited = async (userId: string, itemId: string): Promise<boolean> => {
  const { data } = await supabase
    .from("favorites")
    .select("id")
    .eq("user_id", userId)
    .eq("item_id", itemId)
    .maybeSingle();
  return !!data;
};
