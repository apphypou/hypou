import { useInfiniteQuery, useQuery } from "@tanstack/react-query";
import { useRealtimeInvalidate } from "@/hooks/useRealtimeInvalidate";
import { getRatingSummary } from "@/services/ratingSummaryService";
import { supabase } from "@/integrations/supabase/client";

export interface Rating {
  id: string;
  match_id: string;
  rater_id: string;
  rated_id: string;
  score: number;
  comment: string | null;
  created_at: string;
}

export interface RatingItemInfo {
  id: string;
  name: string;
  image_url: string | null;
}

export interface RatingWithRater extends Rating {
  rater?: { display_name: string | null; avatar_url: string | null } | null;
  rater_item?: RatingItemInfo | null;
  rated_item?: RatingItemInfo | null;
}

export const useUserRating = (userId: string | undefined) => {
  return useQuery({
    queryKey: ["user-rating", userId],
    queryFn: ({ signal }) => getRatingSummary(userId!, AbortSignal.any([signal, AbortSignal.timeout(8000)])),
    enabled: !!userId,
    staleTime: 1000 * 60 * 30,
  });
};

export const useUserRatingsList = (userId: string | undefined) => {
  useRealtimeInvalidate(userId ? [{
    table: "ratings",
    filter: `rated_id=eq.${userId}`,
    invalidateKeys: [["user-rating", userId], ["user-ratings-list", userId]],
  }] : [], !!userId, { reconcileOnFirstJoin: true });

  const pageSize = 50;
  return useInfiniteQuery({
    queryKey: ["user-ratings-list", userId],
    initialPageParam: null as Pick<Rating, "created_at" | "id"> | null,
    queryFn: async ({ pageParam, signal }) => {
      let query = supabase.rpc("get_user_ratings_with_items", { _user_id: userId! })
        .order("created_at", { ascending: false }).order("id", { ascending: false })
        .limit(pageSize + 1);
      if (pageParam) {
        const timestamp = JSON.stringify(pageParam.created_at);
        query = query.or(`created_at.lt.${timestamp},and(created_at.eq.${timestamp},id.lt.${pageParam.id})`);
      }
      const { data, error } = await query.abortSignal(AbortSignal.any([signal, AbortSignal.timeout(8000)]));
      if (error) throw error;
      const rows = data ?? [];
      const items = rows.slice(0, pageSize).map(r => ({
        id: r.id,
        match_id: r.match_id,
        rater_id: r.rater_id,
        rated_id: r.rated_id,
        score: r.score,
        comment: r.comment,
        created_at: r.created_at,
        rater: { display_name: r.rater_display_name, avatar_url: r.rater_avatar_url },
        rater_item: r.rater_item_id
          ? { id: r.rater_item_id, name: r.rater_item_name, image_url: r.rater_item_image }
          : null,
        rated_item: r.rated_item_id
          ? { id: r.rated_item_id, name: r.rated_item_name, image_url: r.rated_item_image }
          : null,
      })) satisfies RatingWithRater[];
      const last = items.at(-1);
      return { items, next: rows.length > pageSize && last ? { id: last.id, created_at: last.created_at } : undefined };
    },
    getNextPageParam: page => page.next,
    select: data => data.pages.flatMap(page => page.items),
    enabled: !!userId,
    networkMode: "always",
    retry: false,
  });
};

function readMatchRating(matchId: string, raterId: string, signal: AbortSignal) {
  return supabase.from("ratings").select("*")
    .eq("match_id", matchId).eq("rater_id", raterId)
    .abortSignal(signal).maybeSingle();
}

export const useMatchRating = (matchId: string | undefined, raterId: string | undefined) => {
  return useQuery({
    queryKey: ["match-rating", matchId, raterId],
    queryFn: async ({ signal }) => {
      const { data, error } = await readMatchRating(
        matchId!, raterId!, AbortSignal.any([signal, AbortSignal.timeout(8000)]),
      );
      if (error) throw error;
      return data;
    },
    enabled: !!matchId && !!raterId,
  });
};

export const submitRating = async (data: {
  match_id: string;
  rater_id: string;
  rated_id: string;
  score: number;
  comment?: string;
}) => {
  const { data: match, error: matchError } = await supabase
    .from("matches")
    .select("status, user_a_id, user_b_id")
    .eq("id", data.match_id)
    .maybeSingle();

  if (matchError) throw matchError;
  if (!match) throw new Error("Troca não encontrada");
  if (match.status !== "completed") {
    throw new Error("A avaliação estará disponível quando os dois confirmarem a entrega.");
  }
  if (data.rater_id !== match.user_a_id && data.rater_id !== match.user_b_id) {
    throw new Error("Você não faz parte desta troca");
  }

  try {
    const { error } = await supabase.from("ratings").insert(data).abortSignal(AbortSignal.timeout(8000));
    if (error) throw error;
  } catch (writeError) {
    // One rating per trade and author. A matching row proves the write committed.
    const saved = await Promise.resolve(readMatchRating(
      data.match_id, data.rater_id, AbortSignal.timeout(8000),
    )).catch(() => null);
    if (saved?.error || saved?.data?.rated_id !== data.rated_id ||
      saved.data.score !== data.score || saved.data.comment !== (data.comment ?? null)) {
      throw writeError;
    }
  }
};
