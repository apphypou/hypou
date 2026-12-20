import { validQuantity, type ItemQuantities } from "@/lib/inventory";
import { supabase } from "@/integrations/supabase/client";
import { getErrorMessage } from "@/lib/utils";
import { trackProductEventSafely } from "@/services/productAnalyticsService";
import { resolveItemsMedia } from "@/services/itemMediaService";
import { clearWriteAttempt, getWriteAttempt } from "@/lib/writeAttempt";

export interface MatchWithDetails {
  id: string;
  status: string;
  created_at: string;
  cash_amount_cents?: number;
  cash_payer_user_id?: string | null;
  cancelled_at?: string | null;
  cancelled_by?: string | null;
  cancellation_reason?: string | null;
  confirmed_by_a?: boolean;
  confirmed_by_b?: boolean;
  item_a: {
    id: string;
    name: string;
    market_value: number;
    quantity?: number;
    category: string;
    location: string | null;
    item_images: { image_url: string; position: number }[];
  } | null;
  item_b: {
    id: string;
    name: string;
    market_value: number;
    quantity?: number;
    category: string;
    location: string | null;
    item_images: { image_url: string; position: number }[];
  };
  items_a?: Array<{
    id: string;
    name: string;
    market_value: number;
    quantity?: number;
    category: string;
    location: string | null;
    item_images: { image_url: string; position: number }[];
  }>;
  items_b?: Array<{
    id: string;
    name: string;
    market_value: number;
    quantity?: number;
    category: string;
    location: string | null;
    item_images: { image_url: string; position: number }[];
  }>;
  other_user: {
    user_id: string;
    display_name: string | null;
    avatar_url: string | null;
    location: string | null;
  };
  my_item_side: "a" | "b";
}

export const MATCH_PAGE_SIZE = 30;
export type MatchScope = "all" | "received" | "sent" | "cancelled" | "completed";
export type MatchCursor = { created_at: string; id: string };
export type MatchPage = { items: MatchWithDetails[]; next: MatchCursor | null };

export const getMatchesPage = async (userId: string, scope: MatchScope = "all", before?: MatchCursor): Promise<MatchPage> => {
  const signal = AbortSignal.timeout(8000);
  let query = supabase
    .from("matches")
    .select(`
      id, status, created_at, updated_at, user_a_id, user_b_id, confirmed_by_a, confirmed_by_b, cash_amount_cents, cash_payer_user_id, cancelled_at, cancelled_by, cancellation_reason,
      item_a:items!matches_item_a_id_fkey (id, status, name, market_value, category, location, item_images (image_url, position)),
      item_b:items!matches_item_b_id_fkey (id, status, name, market_value, category, location, item_images (image_url, position))
    `)
    .or(`user_a_id.eq.${userId},user_b_id.eq.${userId}`)
    .order("created_at", { ascending: false }).order("id", { ascending: false }).limit(MATCH_PAGE_SIZE + 1).abortSignal(signal);

  if (scope === "received" || scope === "sent") {
    query = query.eq(scope === "received" ? "user_b_id" : "user_a_id", userId)
      .not("status", "in", "(rejected,completed,cancelled)");
  } else if (scope === "cancelled") query = query.in("status", ["rejected", "cancelled"]);
  else if (scope === "completed") query = query.eq("status", "completed");
  if (before) query = query.or(`created_at.lt.${JSON.stringify(before.created_at)},and(created_at.eq.${JSON.stringify(before.created_at)},id.lt.${JSON.stringify(before.id)})`);
  const { data, error } = await query;

  if (error) throw error;

  // Conversations remain available after a block for safety, moderation and evidence.
  const filteredData = (data || []).slice(0, MATCH_PAGE_SIZE);
  const last = filteredData.at(-1);
  const next = data && data.length > MATCH_PAGE_SIZE && last ? { created_at: last.created_at, id: last.id } : null;

  const otherUserIds = filteredData.map((m: any) =>
    m.user_a_id === userId ? m.user_b_id : m.user_a_id
  ).filter(Boolean);

  const uniqueIds = [...new Set(otherUserIds)];
  
  const matchIds = filteredData.map((m: any) => m.id);
  const [profilesResult, matchItemsResult] = await Promise.all([
    uniqueIds.length > 0 ? supabase
      .from("public_profiles" as any)
      .select("user_id, display_name, avatar_url, location")
      .in("user_id", uniqueIds).abortSignal(signal) : Promise.resolve({ data: [] }),
    matchIds.length > 0 ? supabase
      .from("match_items" as any)
      .select(`
        match_id, side, quantity,
        item:item_id (id, status, name, market_value, category, location, item_images (image_url, position))
      `)
      .in("match_id", matchIds).abortSignal(signal) : Promise.resolve({ data: [] }),
  ]);
  if ("error" in profilesResult && profilesResult.error) throw profilesResult.error;
  if ("error" in matchItemsResult && matchItemsResult.error) throw matchItemsResult.error;

  const profilesMap: Record<string, any> = {};
  (((profilesResult as any).data || []) as any[]).forEach((p) => {
    profilesMap[p.user_id] = p;
  });

  // Load match_items (multi-item proposals) for these matches
  const itemsBySideMap: Record<string, { a: any[]; b: any[] }> = {};
  ((((matchItemsResult as any).data || []) as any[])).forEach((row: any) => {
    const bucket = (itemsBySideMap[row.match_id] = itemsBySideMap[row.match_id] || { a: [], b: [] });
    if (row.item) bucket[row.side as "a" | "b"].push({ ...row.item, quantity: row.quantity ?? 1 });
  });

  const items: MatchWithDetails[] = filteredData.map((m: any) => {
    const isUserA = m.user_a_id === userId;
    const otherUserId = isUserA ? m.user_b_id : m.user_a_id;
    const buckets = itemsBySideMap[m.id] || { a: [], b: [] };
    const items_a = buckets.a.length > 0 ? buckets.a : (m.item_a ? [m.item_a] : []);
    const items_b = buckets.b.length > 0 ? buckets.b : (m.item_b ? [m.item_b] : []);
    return {
      id: m.id,
      status: m.status,
      created_at: m.created_at,
      cash_amount_cents: m.cash_amount_cents || 0,
      cash_payer_user_id: m.cash_payer_user_id || null,
      cancelled_at: m.cancelled_at || null,
      cancelled_by: m.cancelled_by || null,
      cancellation_reason: m.cancellation_reason || null,
      confirmed_by_a: m.confirmed_by_a,
      confirmed_by_b: m.confirmed_by_b,
      item_a: items_a.find(it => it.id === m.item_a?.id) || m.item_a,
      item_b: items_b.find(it => it.id === m.item_b?.id) || m.item_b,
      items_a,
      items_b,
      other_user: profilesMap[otherUserId] || { user_id: otherUserId, display_name: null, avatar_url: null, location: null },
      my_item_side: isUserA ? "a" : "b",
    };
  });
  const mediaItems = await resolveItemsMedia(items.flatMap(match => [...(match.items_a || []), ...(match.items_b || [])]));
  const mediaById = new Map(mediaItems.map(item => [item.id, item]));
  return { next, items: items.map(match => ({ ...match,
    item_a: match.item_a ? { ...(mediaById.get(match.item_a.id) || match.item_a), quantity: match.item_a.quantity ?? 1 } : null,
    item_b: match.item_b ? { ...(mediaById.get(match.item_b.id) || match.item_b), quantity: match.item_b.quantity ?? 1 } : match.item_b,
    items_a: match.items_a?.map(item => ({ ...(mediaById.get(item.id) || item), quantity: item.quantity ?? 1 })),
    items_b: match.items_b?.map(item => ({ ...(mediaById.get(item.id) || item), quantity: item.quantity ?? 1 })),
  })) };
};

/** Compatibility for callers that only need the first page. */
export const getMatches = async (userId: string) => (await getMatchesPage(userId)).items;

type PendingTradeRow = MatchCursor & { user_a_id: string; user_b_id: string; item_b: { name: string } | null };

export const getPendingTradeConfirmations = async (userId: string) => {
  const pending: PendingTradeRow[] = [];
  const signal = AbortSignal.timeout(8000);
  let before: MatchCursor | undefined;
  while (true) {
    let query = supabase.from("matches")
      .select("id,created_at,user_a_id,user_b_id,item_b:items!matches_item_b_id_fkey(name)")
      .eq("status", "accepted")
      .or([
        `and(user_a_id.eq.${userId},confirmed_by_a.not.is.true,confirmed_by_b.is.true)`,
        `and(user_b_id.eq.${userId},confirmed_by_b.not.is.true,confirmed_by_a.is.true)`,
      ].join(","))
      .order("created_at", { ascending: false }).order("id", { ascending: false })
      .limit(MATCH_PAGE_SIZE).abortSignal(signal);
    if (before) query = query.or(`created_at.lt.${JSON.stringify(before.created_at)},and(created_at.eq.${JSON.stringify(before.created_at)},id.lt.${JSON.stringify(before.id)})`);
    const { data, error } = await query;
    if (error) throw error;
    pending.push(...data);
    if (data.length < MATCH_PAGE_SIZE) break;
    before = data[data.length - 1];
  }

  if (!pending.length) return [];
  const otherUserId = (trade: PendingTradeRow) => trade.user_a_id === userId ? trade.user_b_id : trade.user_a_id;
  const { data: profiles } = await supabase.from("public_profiles")
    .select("user_id,display_name")
    .in("user_id", [...new Set(pending.map(otherUserId))])
    .abortSignal(signal);
  const names = new Map(profiles?.map(profile => [profile.user_id, profile.display_name?.trim()]));
  return pending.map(trade => ({
    id: trade.id,
    created_at: trade.created_at,
    itemName: trade.item_b?.name.trim() || null,
    otherUserName: names.get(otherUserId(trade)) || null,
  }));
};

export const getMatchCounts = async (): Promise<Record<MatchScope, number>> => {
  const { data, error } = await supabase.rpc("my_match_counts" as any).abortSignal(AbortSignal.timeout(8000));
  if (error) throw error;
  return data as unknown as Record<MatchScope, number>;
};

const activeProposalSubmissions = new Map<string, Promise<{ id: string }>>();

export const createProposal = async (
  userId: string,
  myItemIds: string | string[],
  theirItemId: string,
  theirUserId: string,
  cashAmountCents = 0,
  quantities: ItemQuantities = {}
) => {
  const ids = Array.isArray(myItemIds) ? myItemIds : [myItemIds];
  if (!Number.isSafeInteger(cashAmountCents) || cashAmountCents < 0 || cashAmountCents > 2147483647) {
    throw new Error("Valor em dinheiro inválido");
  }
  if (ids.length === 0 && cashAmountCents === 0) throw new Error("Selecione um item ou informe um valor em dinheiro");
  if (ids.length > 3) throw new Error("Máximo de 3 itens por proposta");

  const units = ids.map(id => quantities[id] ?? 1);
  if (units.some(q => !validQuantity(q))) throw new Error("Quantidade inválida");
  if (new Set(ids).size !== ids.length) throw new Error("Itens duplicados");
  const sortedIds = [...ids].sort();
  const sortedUnits = sortedIds.map(id => quantities[id] ?? 1);
  const attemptKey = "hypou:proposal-attempt:" + JSON.stringify([
    userId, theirUserId, theirItemId, cashAmountCents, sortedIds, sortedUnits,
  ]);
  const activeSubmission = activeProposalSubmissions.get(attemptKey);
  if (activeSubmission) return activeSubmission;

  const submission = (async () => {
    const requestId = getWriteAttempt(attemptKey);
    const { data, error, status } = await supabase.rpc("create_proposal_with_receipt", {
      p_request_id: requestId,
      p_my_item_ids: ids,
      p_their_item_id: theirItemId,
      p_cash_amount_cents: cashAmountCents,
      p_quantities: units,
    }).abortSignal(AbortSignal.timeout(8000));
    let id = data;
    const responseUncertain = isUncertainResponse(status);
    if (error && responseUncertain) {
      try {
        const { data: saved, error: receiptError } = await supabase
          .rpc("get_proposal_submission_receipt", { p_request_id: requestId })
          .abortSignal(AbortSignal.timeout(5000));
        if (!receiptError) id = saved;
      } catch {
        // Preserve the original failure when the receipt is unavailable.
      }
    }
    if (error && !id) {
      if (!responseUncertain) clearWriteAttempt(attemptKey, requestId);
      throw new Error(getProposalErrorMessage(error));
    }
    if (typeof id !== "string" || !id.trim()) throw new Error("Não foi possível enviar a proposta.");
    clearWriteAttempt(attemptKey, requestId);
    trackProductEventSafely("trade_started", userId, { item_count: ids.length, has_cash: cashAmountCents > 0, offer_kind: ids.length === 0 ? "cash" : cashAmountCents > 0 ? "mixed" : "items" });
    return { id };
  })();
  activeProposalSubmissions.set(attemptKey, submission);
  try {
    return await submission;
  } finally {
    activeProposalSubmissions.delete(attemptKey);
  }
};

export const getProposalErrorMessage = (error: { code?: string; message?: string }) => {
  if (error.code === "23505") return "Você já tem uma proposta em andamento para este item. Confira a aba Trocas.";
  const message = error.message || "";
  if (
    error.code === "PGRST202" &&
    message.includes("create_proposal") &&
    message.includes("p_cash_amount_cents")
  ) {
    return "O banco do Hypou precisa ser atualizado para aceitar proposta com dinheiro. A migration de completar com dinheiro ainda não foi aplicada no Supabase.";
  }
  return getErrorMessage(message, "Não foi possível enviar a proposta.");
};

function isUncertainResponse(status: number) {
  return status === 0 || status >= 500;
}

async function readProposalOutcome(
  matchId: string,
  expected: "accepted" | "rejected" | "cancelled",
  cancelledBy?: string,
) {
  try {
    const { data, error } = await supabase.from("matches").select("status, cancelled_by")
      .eq("id", matchId).abortSignal(AbortSignal.timeout(5000)).maybeSingle();
    if (error || !data) return null;
    if (expected === "accepted" && data.status === "completed") return "completed";
    if (data.status !== expected || (expected === "cancelled" && data.cancelled_by !== cancelledBy)) return null;
    return expected;
  } catch {
    return null;
  }
}

export const acceptProposal = async (matchId: string, userId?: string) => {
  const { data, error, status } = await supabase.rpc("accept_match", { p_match_id: matchId }).abortSignal(AbortSignal.timeout(8000));
  const outcome = error
    ? isUncertainResponse(status) && await readProposalOutcome(matchId, "accepted")
    : data && "accepted";
  if (outcome !== "accepted" && outcome !== "completed") {
    throw error ?? new Error("Não foi possível aceitar esta proposta");
  }
  if (userId) trackProductEventSafely("trade_accepted", userId);
  return outcome;
};

export const rejectProposal = async (matchId: string) => {
  const { data, error, status } = await supabase.rpc("reject_match", { p_match_id: matchId }).abortSignal(AbortSignal.timeout(8000));
  if (error && isUncertainResponse(status) && await readProposalOutcome(matchId, "rejected")) return;
  if (error) throw error;
  if (!data) throw new Error("Não foi possível recusar esta proposta");
};

export const cancelProposal = async (matchId: string, userId?: string) => {
  const { data, error, status } = await supabase.rpc("cancel_match", {
    p_match_id: matchId,
  }).abortSignal(AbortSignal.timeout(8000));

  if (error && isUncertainResponse(status) && userId && await readProposalOutcome(matchId, "cancelled", userId)) return;
  if (error) throw error;
  if (!data) throw new Error("Não foi possível cancelar esta negociação");
};

export const confirmTrade = async (matchId: string, userId?: string) => {
  const { data, error, status } = await supabase.rpc("confirm_trade_delivery", { p_match_id: matchId }).abortSignal(AbortSignal.timeout(8000));
  if (error && !(isUncertainResponse(status) && userId && await hasTradeConfirmation(matchId, userId))) throw error;
  if (!data && !error) throw new Error("Não foi possível confirmar esta troca");
};

async function hasTradeConfirmation(matchId: string, userId: string) {
  try {
    const { data, error } = await supabase.from("matches")
      .select("status, user_a_id, user_b_id, confirmed_by_a, confirmed_by_b")
      .eq("id", matchId).abortSignal(AbortSignal.timeout(5000)).maybeSingle();
    if (error || !data || (data.status !== "accepted" && data.status !== "completed")) return false;
    return (data.user_a_id === userId && data.confirmed_by_a === true)
      || (data.user_b_id === userId && data.confirmed_by_b === true);
  } catch {
    return false;
  }
}

export const getMatch = async (matchId: string, userId: string, signal = AbortSignal.timeout(8000)): Promise<MatchWithDetails | null> => {
  const { data, error } = await supabase
    .from("matches")
    .select(`
      id, status, created_at, updated_at, user_a_id, user_b_id, confirmed_by_a, confirmed_by_b, cash_amount_cents, cash_payer_user_id, cancelled_at, cancelled_by, cancellation_reason,
      item_a:items!matches_item_a_id_fkey (id, status, name, market_value, category, location, item_images (image_url, position)),
      item_b:items!matches_item_b_id_fkey (id, status, name, market_value, category, location, item_images (image_url, position))
    `)
    .eq("id", matchId)
    .abortSignal(signal)
    .maybeSingle();

  if (error) throw error;
  if (!data) return null;

  const isUserA = data.user_a_id === userId;
  const { data: lines, error: linesError } = await supabase.from("match_items").select("quantity, side, item:items (id, name, market_value, category, location, item_images (image_url, position))").eq("match_id", matchId).abortSignal(signal);
  if (linesError) throw linesError;
  const contractItems = (lines || []).filter(line => line.item).map(line => ({ ...line.item!, quantity: line.quantity ?? 1, side: line.side }));
  const legacyItems = [data.item_a ? { ...data.item_a, quantity: 1, side: "a" } : null, data.item_b ? { ...data.item_b, quantity: 1, side: "b" } : null].filter(Boolean) as typeof contractItems;
  const media = await resolveItemsMedia(contractItems.length ? contractItems : legacyItems);
  const otherUserId = isUserA ? data.user_b_id : data.user_a_id;

  const { data: profile } = await supabase
    .from("public_profiles" as any)
    .select("user_id, display_name, avatar_url, location")
    .eq("user_id", otherUserId)
    .abortSignal(signal)
    .single();

  return {
    id: data.id,
    status: data.status,
    created_at: data.created_at,
    cash_amount_cents: (data as any).cash_amount_cents || 0,
    cash_payer_user_id: (data as any).cash_payer_user_id || null,
    cancelled_at: (data as any).cancelled_at || null,
    cancelled_by: (data as any).cancelled_by || null,
    cancellation_reason: (data as any).cancellation_reason || null,
    confirmed_by_a: (data as any).confirmed_by_a,
    confirmed_by_b: (data as any).confirmed_by_b,
    items_a: media.filter(item => (item as any).side === "a") as any,
    items_b: media.filter(item => (item as any).side === "b") as any,
    item_a: media.find(item => item.id === data.item_a?.id) as any || null,
    item_b: media.find(item => item.id === data.item_b?.id) as any || null,
    other_user: (profile as any) || { user_id: otherUserId, display_name: null, avatar_url: null, location: null },
    my_item_side: isUserA ? "a" : "b",
  };
};
