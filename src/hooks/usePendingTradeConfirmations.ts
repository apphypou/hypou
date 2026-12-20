import { useQuery } from "@tanstack/react-query";
import { useAuth } from "@/hooks/useAuth";
import { useRealtimeInvalidate } from "@/hooks/useRealtimeInvalidate";
import { getPendingTradeConfirmations } from "@/services/matchService";

export function usePendingTradeConfirmations() {
  const { user } = useAuth();
  const userId = user?.id;
  const queryKey = ["pending-trade-confirmations", userId];

  useRealtimeInvalidate(userId ? [
    { table: "matches", event: "UPDATE", filter: `user_a_id=eq.${userId}`, invalidateKeys: [queryKey] },
    { table: "matches", event: "UPDATE", filter: `user_b_id=eq.${userId}`, invalidateKeys: [queryKey] },
  ] : [], !!userId);

  return useQuery({
    queryKey,
    enabled: !!userId,
    queryFn: () => getPendingTradeConfirmations(userId!),
    staleTime: 15_000,
  });
}
