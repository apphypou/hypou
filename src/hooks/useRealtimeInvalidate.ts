import { useEffect } from "react";
import { useQueryClient } from "@tanstack/react-query";
import { supabase } from "@/integrations/supabase/client";
import { trackChannel } from "@/lib/realtimeManager";

type Subscription = {
  table: string;
  /** Postgres-style filter, e.g. `user_id=eq.${uid}`. Optional. */
  filter?: string;
  /** Query keys to invalidate when any change happens. */
  invalidateKeys: (string | (string | undefined | null)[])[];
  /** Listen to specific events. Defaults to all. */
  event?: "*" | "INSERT" | "UPDATE" | "DELETE";
};

/**
 * Subscribes to one or more Postgres tables and invalidates the given
 * React Query keys whenever a row changes. Cleans up on unmount.
 *
 * Usage:
 *   useRealtimeInvalidate([
 *     { table: "matches", invalidateKeys: [["matches", userId]] },
 *     { table: "ratings", filter: `rated_id=eq.${userId}`, invalidateKeys: [["ratings", userId]] },
 *   ], !!userId);
 */
export function useRealtimeInvalidate(
  subs: Subscription[],
  enabled = true,
  { reconcileOnFirstJoin = false }: { reconcileOnFirstJoin?: boolean } = {},
) {
  const queryClient = useQueryClient();

  // Stable signature so we don't reconnect on every render.
  const sig = JSON.stringify(
    subs.map((s) => ({ t: s.table, f: s.filter ?? null, e: s.event ?? "*" }))
  );

  useEffect(() => {
    if (!enabled || subs.length === 0) return;

    const channelName = `rt-${sig.replace(/[^a-z0-9]/gi, "").slice(0, 40)}-${Math.random()
      .toString(36)
      .slice(2, 6)}`;
    let channel = supabase.channel(channelName);

    let active = true;
    let joined = false;
    const subscribedKeys = new Map<string, string[]>();
    const refresh = async (queryKey: string[]) => {
      if (!active) return;
      // Invalidation only replaces an in-flight request once it has cached data.
      await queryClient.cancelQueries({
        queryKey,
        predicate: ({ state }) => state.data === undefined && state.fetchStatus === "fetching",
      });
      // Keep an explicitly requested page so the refresh can include it.
      const pageRequests = queryClient.getQueryCache().findAll({
        queryKey,
        predicate: ({ state }) => state.fetchStatus === "fetching" && !!state.fetchMeta?.fetchMore,
      });
      if (pageRequests.length) {
        await Promise.allSettled(pageRequests.map(query => query.promise));
      }
      if (active) await queryClient.invalidateQueries({ queryKey });
    };

    subs.forEach((s) => {
      const keys = s.invalidateKeys.map(key => typeof key === "string"
        ? [key]
        : key.filter((part): part is string => !!part));
      keys.forEach(key => subscribedKeys.set(JSON.stringify(key), key));
      channel = channel.on(
        "postgres_changes" as any,
        {
          event: s.event ?? "*",
          schema: "public",
          table: s.table,
          ...(s.filter ? { filter: s.filter } : {}),
        },
        () => Promise.all(keys.map(refresh))
      );
    });

    channel.subscribe((status) => {
      if (status !== "SUBSCRIBED") return;
      // The initial snapshot may predate the subscription becoming active.
      if (joined || reconcileOnFirstJoin) void Promise.all([...subscribedKeys.values()].map(refresh));
      joined = true;
    });
    const cleanup = trackChannel(channel);
    return () => {
      active = false;
      cleanup();
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [sig, enabled, queryClient, reconcileOnFirstJoin]);
}
