import { supabase } from "@/integrations/supabase/client";

const RATING_PAGE_SIZE = 1_000;

export async function getRatingSummary(userId: string, signal: AbortSignal) {
  let count = 0;
  let sum = 0;
  let after: string | undefined;

  while (true) {
    let query = supabase.from("ratings").select("id,score")
      .eq("rated_id", userId).order("id").limit(RATING_PAGE_SIZE);
    if (after) query = query.gt("id", after);
    const { data, error } = await query.abortSignal(signal);
    if (error) throw error;
    const rows = data ?? [];
    count += rows.length;
    sum += rows.reduce((total, row) => total + row.score, 0);
    if (rows.length < RATING_PAGE_SIZE) break;
    after = rows.at(-1)!.id;
  }

  return count ? { average: Math.round(sum / count * 10) / 10, count } : null;
}
