import { useQuery, useMutation, useQueryClient } from "@tanstack/react-query";
import { subDays } from "date-fns";
import { supabase } from "@/integrations/supabase/client";

export interface SystemIncident {
  id: string;
  title: string;
  status: "investigating" | "identified" | "monitoring" | "resolved";
  severity: "minor" | "major" | "critical";
  created_at: string;
  updated_at: string;
  resolved_at: string | null;
  created_by: string;
}

export interface IncidentUpdate {
  id: string;
  incident_id: string;
  status: string;
  message: string;
  created_at: string;
  created_by: string;
}

export interface UptimeSummary {
  component: string;
  status: string;
  latencyMs: number | null;
  checkedAt: string;
  checks30d: number;
  operational30d: number;
  days: ("operational" | "degraded" | "unknown")[];
}

export function useIncidents() {
  return useQuery({
    queryKey: ["system-incidents"],
    queryFn: async ({ signal }) => {
      const since = subDays(new Date(), 30).toISOString();
      const [recent, total, unresolved] = await Promise.all([
        supabase.from("system_incidents").select("*")
          .order("created_at", { ascending: false }).order("id").limit(20).abortSignal(signal),
        supabase.from("system_incidents").select("id", { count: "exact", head: true })
          .gte("created_at", since).abortSignal(signal),
        supabase.from("system_incidents").select("id", { count: "exact", head: true })
          .gte("created_at", since).neq("status", "resolved").abortSignal(signal),
      ]);
      if (recent.error || total.error || unresolved.error) throw recent.error || total.error || unresolved.error;
      return {
        incidents: recent.data as SystemIncident[],
        last30: total.count ?? 0,
        unresolved: unresolved.count ?? 0,
      };
    },
    refetchInterval: 30_000,
  });
}

export function useIncidentUpdates(incidentId: string, enabled: boolean) {
  return useQuery({
    queryKey: ["system-incident-updates", incidentId],
    enabled,
    queryFn: async ({ signal }) => {
      const updates: IncidentUpdate[] = [];
      const pageSize = 250;
      for (let offset = 0;; offset += pageSize) {
        const { data, error } = await supabase.from("incident_updates").select("*")
          .eq("incident_id", incidentId).order("created_at", { ascending: false }).order("id")
          .range(offset, offset + pageSize - 1).abortSignal(signal);
        if (error) throw error;
        updates.push(...data);
        if (data.length < pageSize) return updates;
      }
    },
  });
}

export function useUptimeSummary() {
  return useQuery<UptimeSummary[]>({
    queryKey: ["admin-uptime-summary"],
    queryFn: async ({ signal }) => {
      const { data, error } = await supabase.rpc("admin_uptime_summary").abortSignal(signal);
      if (error) throw error;
      return data as unknown as UptimeSummary[];
    },
    refetchInterval: 30_000,
  });
}

export function useCreateIncident() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (input: { title: string; severity: string; message: string }) => {
      const { error } = await supabase.rpc("admin_save_incident", {
        p_incident_id: null, p_status: "investigating", p_message: input.message,
        p_title: input.title, p_severity: input.severity,
      });
      if (error) throw error;
    },
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ["system-incidents"] }),
  });
}

export function useUpdateIncidentStatus() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (input: { incidentId: string; status: string; message: string }) => {
      const { error } = await supabase.rpc("admin_save_incident", {
        p_incident_id: input.incidentId, p_status: input.status, p_message: input.message,
      });
      if (error) throw error;
    },
    onSuccess: (_, input) => Promise.all([
      queryClient.invalidateQueries({ queryKey: ["system-incidents"] }),
      queryClient.invalidateQueries({ queryKey: ["system-incident-updates", input.incidentId] }),
    ]),
  });
}
