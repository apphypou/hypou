import { useQuery } from "@tanstack/react-query";
import { supabase } from "@/integrations/supabase/client";
import { useAuth } from "./useAuth";
import { useRealtimeInvalidate } from "./useRealtimeInvalidate";
import { isTradedProfileItem, sortProfileItemsByTradeStatus } from "@/lib/profileItems";
import { resolveItemsMedia } from "@/services/itemMediaService";

export const useProfile = () => {
  const { user } = useAuth();

  // Keep profile, my items, and stats in sync via realtime
  useRealtimeInvalidate(
    user
      ? [
          {
            table: "profiles",
            filter: `user_id=eq.${user.id}`,
            invalidateKeys: [["profile", user.id]],
          },
          {
            table: "items",
            filter: `user_id=eq.${user.id}`,
            invalidateKeys: [["my-items", user.id], ["profile-stats", user.id]],
          },
          { table: "item_images", invalidateKeys: [["my-items", user.id]] },
          { table: "matches", invalidateKeys: [["profile-stats", user.id]] },
          {
            table: "ratings",
            filter: `rated_id=eq.${user.id}`,
            invalidateKeys: [["profile-stats", user.id]],
          },
        ]
      : [],
    !!user
  );

  const profileQuery = useQuery({
    queryKey: ["profile", user?.id],
    queryFn: async () => {
      const { data, error } = await supabase
        .from("profiles")
        .select("*")
        .eq("user_id", user!.id)
        .single();
      if (error) throw error;
      return data;
    },
    enabled: !!user,
  });

  const itemsQuery = useQuery({
    queryKey: ["my-items", user?.id],
    queryFn: async () => {
      const [{ data, error }, { data: completedMatches, error: completedError }] = await Promise.all([
        supabase
          .from("items")
          .select("*, item_images(*)")
          .eq("user_id", user!.id)
          .neq("status", "deleted")
          .order("created_at", { ascending: false }),
        supabase
          .from("matches")
          .select("id,item_a_id,item_b_id,status")
          .or(`user_a_id.eq.${user!.id},user_b_id.eq.${user!.id}`)
          .eq("status", "completed"),
      ]);
      if (error) throw error;
      if (completedError) throw completedError;

      const items = await resolveItemsMedia(data || []);
      if (items.length === 0) return items;

      const itemIds = new Set(items.map((item) => item.id));
      const completedMatchItemIds = new Set<string>();

      const completedMatchIds = (completedMatches || []).map((match: any) => match.id);
      for (const match of completedMatches || []) {
        if (match.item_a_id && itemIds.has(match.item_a_id)) completedMatchItemIds.add(match.item_a_id);
        if (match.item_b_id && itemIds.has(match.item_b_id)) completedMatchItemIds.add(match.item_b_id);
      }

      if (completedMatchIds.length > 0) {
        const { data: matchItems, error: matchItemsError } = await (supabase as any)
          .from("match_items")
          .select("item_id,match_id")
          .in("match_id", completedMatchIds);
        if (matchItemsError) throw matchItemsError;

        for (const row of (matchItems || []) as Array<{ item_id: string }>) {
          if (itemIds.has(row.item_id)) completedMatchItemIds.add(row.item_id);
        }
      }

      return sortProfileItemsByTradeStatus(
        items.map((item) => ({
          ...item,
          is_traded: isTradedProfileItem(item, completedMatchItemIds),
        }))
      );
    },
    enabled: !!user,
  });

  const statsQuery = useQuery({
    queryKey: ["profile-stats", user?.id],
    queryFn: async () => {
      const [proposalsResult, tradesResult, ratingsResult] = await Promise.all([
        supabase
          .from("matches")
          .select("id", { count: "exact", head: true })
          .or(`user_a_id.eq.${user!.id},user_b_id.eq.${user!.id}`),
        supabase
          .from("matches")
          .select("id", { count: "exact", head: true })
          .or(`user_a_id.eq.${user!.id},user_b_id.eq.${user!.id}`)
          .eq("status", "completed"),
        supabase
          .from("ratings")
          .select("score")
          .eq("rated_id", user!.id),
      ]);
      for (const result of [proposalsResult, tradesResult, ratingsResult]) {
        if (result.error) throw result.error;
      }
      const totalProposals = proposalsResult.count;
      const totalTrades = tradesResult.count;
      const ratings = ratingsResult.data;

      let avgRating: number | null = null;
      if (ratings && ratings.length > 0) {
        avgRating = Math.round((ratings.reduce((s, r) => s + r.score, 0) / ratings.length) * 10) / 10;
      }

      return {
        totalProposals: totalProposals ?? 0,
        totalTrades: totalTrades ?? 0,
        rating: avgRating,
        ratingCount: ratings?.length ?? 0,
      };
    },
    enabled: !!user,
  });

  return {
    profile: profileQuery.data,
    items: itemsQuery.data ?? [],
    stats: statsQuery.data,
    isLoading: profileQuery.isLoading,
    isProfileError: profileQuery.isError,
    isItemsLoading: itemsQuery.isLoading,
    isItemsError: itemsQuery.isError,
    isStatsLoading: statsQuery.isLoading,
    isStatsError: statsQuery.isError,
    refetchStats: statsQuery.refetch,
    refetchProfile: profileQuery.refetch,
    refetchItems: itemsQuery.refetch,
  };
};
