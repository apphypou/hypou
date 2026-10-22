import { supabase } from "@/integrations/supabase/client";
import { trackProductEventSafely } from "@/services/productAnalyticsService";

export const addFavorite = async (userId: string, itemId: string) => {
  const { error } = await supabase
    .from("favorites")
    .insert({ user_id: userId, item_id: itemId });
  if (error && !error.message?.includes("duplicate")) throw error;
  trackProductEventSafely("favorite_created", userId);
};

export const removeFavorite = async (userId: string, itemId: string) => {
  const { error } = await supabase
    .from("favorites")
    .delete()
    .eq("user_id", userId)
    .eq("item_id", itemId);
  if (error) throw error;
};

export const getFavorites = async (userId: string) => {
  const data = [];
  let before: { created_at: string; id: string } | undefined;
  while (true) {
    let query = supabase
    .from("favorites")
    .select("id, created_at, items!inner(*, item_images(id, image_url, position))")
    .eq("user_id", userId)
    .eq("items.status", "active")
    .order("created_at", { ascending: false }).order("id", { ascending: false }).limit(500);
    if (before) query = query.or(`created_at.lt.${before.created_at},and(created_at.eq.${before.created_at},id.lt.${before.id})`);
    const { data: page, error } = await query;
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
    const { data: profiles, error: profilesError } = await supabase
      .from("public_profiles" as any)
      .select("user_id, display_name, avatar_url, location")
      .in("user_id", ownerIds.slice(offset, offset + 100));
    if (profilesError) throw profilesError;
    ((profiles || []) as any[]).forEach((p) => { profileMap[p.user_id] = p; });
  }

  return (items || []).filter(item => profileMap[item.user_id]).map((item) => ({
    ...item,
    profiles: profileMap[item.user_id] || { display_name: null, avatar_url: null, location: null },
  }));
};

export const getFavoriteItemIds = async (userId: string) => {
  const ids: string[] = [];
  let before: string | undefined;
  while (true) {
    let query = supabase.from("favorites").select("item_id").eq("user_id", userId)
      .order("item_id", { ascending: true }).limit(500);
    if (before) query = query.gt("item_id", before);
    const { data, error } = await query;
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
