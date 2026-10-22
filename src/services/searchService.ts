import { supabase } from "@/integrations/supabase/client";
import { getBlockedUserIds } from "@/services/reportService";
import { trackProductEventSafely } from "@/services/productAnalyticsService";

export interface SearchFilters {
  query?: string;
  category?: string;
  condition?: string;
  minPrice?: number;
  maxPrice?: number;
  sort?: "recent" | "price_asc" | "price_desc" | "relevance";
  page?: number;
  pageSize?: number;
}

export const searchItems = async (userId: string, filters: SearchFilters) => {
  trackProductEventSafely("search_performed", userId, {
    has_query: Boolean(filters.query?.trim()),
    has_category: Boolean(filters.category),
    has_condition: Boolean(filters.condition),
  });
  const blockedUserIds = await getBlockedUserIds(userId);

  let q = supabase
    .from("items")
    .select(`*, item_images!inner (id, image_url, position)`)
    .eq("status", "active")
    .gt("available_quantity", 0)
    .neq("user_id", userId);

  if (blockedUserIds.length > 0) {
    const blockedFilter = `(${blockedUserIds.map((id) => `"${id}"`).join(",")})`;
    q = q.not("user_id", "in", blockedFilter);
  }

  if (filters.query && filters.query.trim()) {
    // PostgREST logic uses commas and parentheses as syntax. Quote the value,
    // including escaped quotes/backslashes, rather than interpolating raw text.
    const term = JSON.stringify(`%${filters.query.trim().replace(/[\\%_]/g, "\\$&")}%`);
    q = q.or(`name.ilike.${term},description.ilike.${term},location.ilike.${term},category.ilike.${term}`);
  }

  if (filters.category) {
    q = q.eq("category", filters.category);
  }

  if (filters.condition) {
    q = q.eq("condition", filters.condition);
  }

  if (filters.minPrice != null && filters.minPrice > 0) {
    q = q.gte("market_value", filters.minPrice);
  }

  if (filters.maxPrice != null && filters.maxPrice > 0) {
    q = q.lte("market_value", filters.maxPrice);
  }

  switch (filters.sort) {
    case "price_asc":
      q = q.order("market_value", { ascending: true });
      break;
    case "price_desc":
      q = q.order("market_value", { ascending: false });
      break;
    case "recent":
    default:
      q = q.order("created_at", { ascending: false });
      break;
  }

  const page = Math.max(0, Math.floor(filters.page ?? 0));
  const pageSize = Math.min(100, Math.max(1, Math.floor(filters.pageSize ?? 20)));
  const from = page * pageSize;
  const to = from + pageSize - 1;

  const { data, error } = await q.order("id", { ascending: false }).range(from, to);

  if (error) throw error;

  const ownerIds = [...new Set((data || []).map((i) => i.user_id))];
  let profileMap: Record<string, any> = {};
  if (ownerIds.length > 0) {
    const { data: profiles, error: profilesError } = await supabase
      .from("public_profiles" as any)
      .select("user_id, display_name, avatar_url, location")
      .in("user_id", ownerIds);
    if (profilesError) throw profilesError;
    (profiles || []).forEach((p: any) => { profileMap[p.user_id] = p; });
  }

  return (data || [])
    .filter((item) => item.item_images && item.item_images.length > 0)
    .map((item) => ({
      ...item,
      profiles: profileMap[item.user_id] || { display_name: null, avatar_url: null, location: null },
    }));
};
