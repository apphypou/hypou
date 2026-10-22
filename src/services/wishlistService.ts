import { supabase } from "@/integrations/supabase/client";
import type { Tables } from "@/integrations/supabase/types";

export type WishlistInput = {
  name: string;
  category?: string | null;
  brand_model?: string | null;
  details?: string | null;
  is_active?: boolean;
};

export const getWishlistItems = async (userId: string) => {
  const items: Tables<"wishlist_items">[] = [];
  const pageSize = 500;
  let before: Tables<"wishlist_items"> | undefined;
  while (true) {
    let query = supabase.from("wishlist_items").select("*").eq("user_id", userId)
      .order("created_at", { ascending: false }).order("id", { ascending: false }).limit(pageSize);
    if (before) query = query.or(`created_at.lt.${before.created_at},and(created_at.eq.${before.created_at},id.lt.${before.id})`);
    const { data, error } = await query;
    if (error) throw error;
    items.push(...(data || []));
    if (!data || data.length < pageSize) return items;
    before = data[data.length - 1];
  }
};

export const getProfileWishlist = async (userId: string) => {
  const { data, error } = await supabase.rpc("get_profile_wishlist", { p_user_id: userId });
  if (error) throw error;
  return data || [];
};

export const createWishlistItem = async (userId: string, input: WishlistInput, signal?: AbortSignal) => {
  const query = supabase
    .from("wishlist_items")
    .insert({ user_id: userId, ...input })
    .select();
  if (signal) query.abortSignal(signal);
  const { data, error } = await query.single();
  if (error) throw error;
  return data;
};

export const updateWishlistItem = async (wishId: string, input: Partial<WishlistInput>, signal?: AbortSignal) => {
  const query = supabase
    .from("wishlist_items")
    .update(input)
    .eq("id", wishId);
  if (signal) query.abortSignal(signal);
  const { error } = await query;
  if (error) throw error;
};

export const deleteWishlistItem = async (wishId: string) => {
  const { error } = await supabase
    .from("wishlist_items")
    .delete()
    .eq("id", wishId);
  if (error) throw error;
};
