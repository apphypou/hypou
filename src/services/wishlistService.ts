import { supabase } from "@/integrations/supabase/client";
import type { Tables } from "@/integrations/supabase/types";

export type WishlistInput = {
  name: string;
  category?: string | null;
  brand_model?: string | null;
  details?: string | null;
  is_active?: boolean;
};

export class WishlistRequestConflictError extends Error {}
export class WishlistUnavailableError extends Error {
  name = "WishlistUnavailableError";
}

export class WishlistEditConflictError extends Error {
  name = "WishlistEditConflictError";

  constructor(readonly latest: Tables<"wishlist_items">) {
    super();
  }
}

const matchesWishlistInput = (saved: Tables<"wishlist_items">, input: Partial<WishlistInput>) =>
  Object.entries(input).every(([key, value]) =>
    value === undefined || saved[key as keyof WishlistInput] === value,
  );

export const getWishlistItems = async (userId: string, callerSignal?: AbortSignal) => {
  const timeout = AbortSignal.timeout(8000);
  const signal = callerSignal ? AbortSignal.any([callerSignal, timeout]) : timeout;
  const items: Tables<"wishlist_items">[] = [];
  const pageSize = 500;
  let before: Tables<"wishlist_items"> | undefined;
  while (true) {
    signal.throwIfAborted();
    let query = supabase.from("wishlist_items").select("*").eq("user_id", userId)
      .order("created_at", { ascending: false }).order("id", { ascending: false }).limit(pageSize);
    if (before) query = query.or(`created_at.lt.${before.created_at},and(created_at.eq.${before.created_at},id.lt.${before.id})`);
    const { data, error } = await query.abortSignal(signal);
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

const uncertainWishlistWrite = (status: number) => status === 0 || status >= 500;

const readWishlistItem = (userId: string, wishId: string, signal: AbortSignal) =>
  supabase.from("wishlist_items").select()
    .eq("user_id", userId).eq("id", wishId)
    .abortSignal(signal).maybeSingle();

async function confirmWishlistWrite(
  userId: string,
  wishId: string,
  matches: (item: Tables<"wishlist_items"> | null) => boolean,
  uncertain: boolean,
) {
  const signal = AbortSignal.timeout(uncertain ? 4000 : 5000);
  for (const delay of uncertain ? [0, 400, 800, 1200] : [0]) {
    if (delay) await new Promise<void>((resolve) => setTimeout(resolve, delay));
    if (signal.aborted) break;
    const result = await readWishlistItem(userId, wishId, signal);
    if (!result.error && matches(result.data)) return result;
    if (result.error && !uncertainWishlistWrite(result.status)) break;
  }
}

export const createWishlistItem = async (
  userId: string,
  input: WishlistInput,
  signal?: AbortSignal,
  requestId: string = crypto.randomUUID(),
) => {
  const query = supabase
    .from("wishlist_items")
    .insert({ ...input, id: requestId, user_id: userId })
    .select();
  if (signal) query.abortSignal(signal);
  const { data, error, status } = await query.single();
  if (!error) return data;

  const uncertain = uncertainWishlistWrite(status);
  if (uncertain || error.code === "23505") {
    const confirmed = await confirmWishlistWrite(userId, requestId, Boolean, uncertain);
    const saved = confirmed?.data;
    if (saved) {
      if (!matchesWishlistInput(saved, input)) throw new WishlistRequestConflictError();
      return saved;
    }
  }
  throw error;
};

export const updateWishlistItem = async (
  userId: string,
  wishId: string,
  input: Partial<WishlistInput>,
  signal = AbortSignal.timeout(15000),
  expectedUpdatedAt?: string,
) => {
  const query = supabase
    .from("wishlist_items")
    .update(input)
    .eq("user_id", userId)
    .eq("id", wishId);
  if (expectedUpdatedAt) query.eq("updated_at", expectedUpdatedAt);
  const { data, error, status } = await query.select().abortSignal(signal).maybeSingle();
  if (!error) {
    if (data) return data;
    if (expectedUpdatedAt) {
      const latest = await readWishlistItem(userId, wishId, AbortSignal.timeout(5000));
      if (latest.error) throw latest.error;
      if (latest.data) throw new WishlistEditConflictError(latest.data);
    }
    throw new WishlistUnavailableError();
  }

  if (uncertainWishlistWrite(status)) {
    const confirmed = await confirmWishlistWrite(userId, wishId, (saved) =>
      saved !== null && matchesWishlistInput(saved, input), true);
    if (confirmed?.data) return confirmed.data;
  }
  throw error;
};

export const deleteWishlistItem = async (userId: string, wishId: string, expectedUpdatedAt?: string) => {
  const query = supabase
    .from("wishlist_items")
    .delete()
    .eq("user_id", userId)
    .eq("id", wishId)
    .abortSignal(AbortSignal.timeout(15000));
  const { data, error, status } = await (expectedUpdatedAt
    ? query.eq("updated_at", expectedUpdatedAt).select("id").maybeSingle()
    : query);
  if (!error) {
    if (expectedUpdatedAt && !data) {
      const latest = await readWishlistItem(userId, wishId, AbortSignal.timeout(5000));
      if (latest.error) throw latest.error;
      if (latest.data) throw new WishlistEditConflictError(latest.data);
    }
    return;
  }

  if (uncertainWishlistWrite(status)) {
    const confirmed = await confirmWishlistWrite(userId, wishId, (saved) => saved === null, true);
    if (confirmed) return;
  }
  throw error;
};

export async function getWishMatches(offset: number, signal: AbortSignal) {
  const { data, error } = await supabase.rpc("get_wish_matches", { p_offset: offset })
    .abortSignal(AbortSignal.any([signal, AbortSignal.timeout(8000)]));
  if (error) throw error;
  return { total: data?.[0]?.total ?? 0, items: data ?? [] };
}
