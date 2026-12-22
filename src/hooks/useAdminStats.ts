import { useQuery } from "@tanstack/react-query";
import { useAuth } from "@/hooks/useAuth";
import { supabase } from "@/integrations/supabase/client";

export interface AdminStats {
  meta: { periodDays: number; periodStart: string; periodEnd: string; updatedAt: string; comparison: { signupsDelta: number; matchesDelta: number } };
  kpis: {
    totalUsers: number;
    activeItems: number;
    totalMatches: number;
    totalMessages: number;
    swipesToday: number;
    pendingReports: number;
    waitlistCount: number;
    activationRate: number;
    completionRate: number;
    averageRating: number | null;
  };
  validation: {
    acquisition: { signups: number; attributedUsers: number; sourceConfigured: boolean; cpaCents: number | null };
    activation: { firstItem: number; firstSearch: number; firstTrade: number; activated: number };
    engagement: { dau: number; wau: number; mau: number; active90d: number; interactions: number; accessFrequency: number | null };
    liquidity: { itemsPublished: number; tradesOpen: number; tradesProgressed: number; completedTrades: number; progressRate: number };
    retention: { d7: number | null; d30: number | null; d90: number | null; configured: boolean };
    satisfaction: { averageRating: number | null; ratingsCount: number; nps: number | null; npsResponses: number; npsPromoters: number };
    monetization: { configured: boolean; paidUsers: number | null; arpuCents: number | null; mrrCents: number | null; ltvCents: number | null };
  };
  funnel: { signups: number; items: number; started: number; completed: number };
  charts: {
    usersByDay: { date: string; count: number }[];
    matchesByDay: { date: string; count: number }[];
    itemsByCategory: { name: string; value: number }[];
    waitlistByDay: { date: string; count: number }[];
    liquidityByCity: { name: string; value: number }[];
    acquisitionSources: { name: string; value: number }[];
  };
  activity: { name: string; occurredAt: string; platform: string | null }[];
}

export function useAdminStats(periodDays = 30, startDate?: string, endDate?: string) {
  const { user } = useAuth();
  return useQuery<AdminStats>({
    queryKey: ["admin-stats", user?.id, periodDays, startDate, endDate],
    enabled: !!user?.id,
    queryFn: async ({ signal }) => {
      const { data, error } = await supabase.rpc("admin_metrics_snapshot", {
        p_days: periodDays, p_start: startDate, p_end: endDate,
      }).abortSignal(signal);
      if (error) throw error;
      if (!data) throw new Error("Métricas indisponíveis");
      return data as unknown as AdminStats;
    },
    refetchInterval: 30000,
  });
}
