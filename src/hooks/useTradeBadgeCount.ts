import { useQuery } from "@tanstack/react-query";
import { useAuth } from "@/hooks/useAuth";
import { useRealtimeInvalidate } from "@/hooks/useRealtimeInvalidate";
import { supabase } from "@/integrations/supabase/client";

export const useTradeBadgeCount = () => {
  const { user } = useAuth();
  useRealtimeInvalidate(
    [{ table: "matches", invalidateKeys: [["trade-badge", user?.id]] }],
    !!user,
    { reconcileOnFirstJoin: true },
  );

  const { data = 0, isError } = useQuery({
    queryKey: ["trade-badge", user?.id],
    queryFn: async ({ signal }) => {
      const userId = user!.id;
      const { count, error } = await supabase
        .from("matches")
        .select("id", { count: "exact", head: true })
        .or([
          `and(status.eq.proposal,user_b_id.eq.${userId},user_a_id.neq.${userId})`,
          `and(status.eq.accepted,user_a_id.eq.${userId},confirmed_by_a.not.is.true,confirmed_by_b.is.true)`,
          `and(status.eq.accepted,user_b_id.eq.${userId},user_a_id.neq.${userId},confirmed_by_b.not.is.true,confirmed_by_a.is.true)`,
        ].join(","))
        .abortSignal(AbortSignal.any([signal, AbortSignal.timeout(8000)]));
      if (error) throw error;
      return count ?? 0;
    },
    enabled: !!user,
    staleTime: 30_000,
  });

  return isError ? null : data;
};
