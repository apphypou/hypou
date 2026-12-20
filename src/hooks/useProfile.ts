import { useMemo } from "react";
import { useQuery } from "@tanstack/react-query";
import { supabase } from "@/integrations/supabase/client";
import { useAuth } from "./useAuth";
import { useRealtimeInvalidate } from "./useRealtimeInvalidate";
import { isTradedProfileItem, sortProfileItemsByTradeStatus } from "@/lib/profileItems";
import { getRatingSummary } from "@/services/ratingSummaryService";
import { previewItemMediaUrls } from "@/services/itemMediaService";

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
            // User edits to item media also update the parent item.
            table: "items",
            filter: `user_id=eq.${user.id}`,
            invalidateKeys: [["my-items", user.id], ["profile-stats", user.id]],
          },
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
    queryFn: async ({ signal }) => {
      const { data, error } = await supabase
        .from("profiles")
        .select("*")
        .eq("user_id", user!.id)
        .abortSignal(AbortSignal.any([signal, AbortSignal.timeout(8000)]))
        .single();
      if (error) throw error;
      return data;
    },
    enabled: !!user,
    networkMode: "always",
    retry: false,
    refetchOnReconnect: true,
  });

  const itemsQuery = useQuery({
    queryKey: ["my-items", user?.id],
    queryFn: async ({ signal }) => {
      const deadline = AbortSignal.any([signal, AbortSignal.timeout(8000)]);
      const [{ data, error }, { data: completedMatches, error: completedError }] = await Promise.all([
        supabase
          .from("items")
          .select("*, item_images(*)")
          .eq("user_id", user!.id)
          .neq("status", "deleted")
          .order("created_at", { ascending: false })
          .abortSignal(deadline),
        supabase
          .from("matches")
          .select("id,item_a_id,item_b_id,status")
          .or(`user_a_id.eq.${user!.id},user_b_id.eq.${user!.id}`)
          .eq("status", "completed")
          .abortSignal(deadline),
      ]);
      if (error) throw error;
      if (completedError) throw completedError;

      const items = data ?? [];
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
          .in("match_id", completedMatchIds)
          .abortSignal(deadline);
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
    networkMode: "always",
    retry: false,
    refetchOnReconnect: true,
  });

  const previewUrls = useMemo(() => [...new Set(
    (itemsQuery.data ?? []).flatMap(item => item.status === "active"
      ? []
      : item.item_images.map(image => image.image_url)),
  )], [itemsQuery.data]);

  const itemPreviewsQuery = useQuery({
    queryKey: ["my-item-previews", user?.id, previewUrls],
    queryFn: () => previewItemMediaUrls(previewUrls),
    enabled: !!user && previewUrls.length > 0,
    staleTime: 5 * 60_000,
    retry: false,
    refetchOnReconnect: true,
  });

  const statsQuery = useQuery({
    queryKey: ["profile-stats", user?.id],
    queryFn: async ({ signal }) => {
      const deadline = AbortSignal.any([signal, AbortSignal.timeout(8000)]);
      const [proposalsResult, tradesResult, ratings] = await Promise.all([
        supabase
          .from("matches")
          .select("id", { count: "exact", head: true })
          .or(`user_a_id.eq.${user!.id},user_b_id.eq.${user!.id}`)
          .abortSignal(deadline),
        supabase
          .from("matches")
          .select("id", { count: "exact", head: true })
          .or(`user_a_id.eq.${user!.id},user_b_id.eq.${user!.id}`)
          .eq("status", "completed")
          .abortSignal(deadline),
        getRatingSummary(user!.id, deadline),
      ]);
      for (const result of [proposalsResult, tradesResult]) {
        if (result.error) throw result.error;
      }
      const totalProposals = proposalsResult.count;
      const totalTrades = tradesResult.count;
      return {
        totalProposals: totalProposals ?? 0,
        totalTrades: totalTrades ?? 0,
        rating: ratings?.average ?? null,
        ratingCount: ratings?.count ?? 0,
      };
    },
    enabled: !!user,
    networkMode: "always",
    retry: false,
    refetchOnReconnect: true,
  });

  return {
    profile: profileQuery.data,
    items: itemsQuery.data ?? [],
    itemPreviewUrls: itemPreviewsQuery.data,
    isItemPreviewsError: itemPreviewsQuery.isError,
    refetchItemPreviews: itemPreviewsQuery.refetch,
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
