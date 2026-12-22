import { useQuery } from "@tanstack/react-query";
import { useAuth } from "@/hooks/useAuth";
import { supabase } from "@/integrations/supabase/client";

export function useAdminActivePlatforms(days: number, start?: string, end?: string) {
  const { user } = useAuth();
  return useQuery({
    queryKey: ["admin-active-platforms", user?.id, days, start, end],
    enabled: Boolean(user?.id),
    queryFn: async ({ signal }) => {
      const { data, error } = await supabase.rpc("admin_active_platforms", {
        p_days: days,
        p_start: start,
        p_end: end,
      }).abortSignal(signal);
      if (error) throw error;
      return data;
    },
    refetchInterval: 30_000,
  });
}
