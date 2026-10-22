import { useQuery, useQueryClient } from "@tanstack/react-query";
import { useEffect } from "react";
import { useAuth } from "@/hooks/useAuth";
import { supabase } from "@/integrations/supabase/client";
import { trackChannel } from "@/lib/realtimeManager";

export const useUnreadCount = () => {
  const { user } = useAuth();
  const queryClient = useQueryClient();

  const query = useQuery({
    queryKey: ["unread-count", user?.id],
    queryFn: async () => {
      if (!user) return 0;

      const { data, error } = await supabase.rpc("my_unread_count");
      if (error) throw error;
      return data || 0;
    },
    enabled: !!user,
    staleTime: 30_000,
  });

  // Subscribe to new messages for real-time badge updates
  useEffect(() => {
    if (!user) return;

    const channel = supabase
      .channel("unread-badge")
      .on(
        "postgres_changes",
        { event: "INSERT", schema: "public", table: "messages", filter: `recipient_id=eq.${user.id}` },
        (payload) => {
          if ((payload.new as any).sender_id !== user.id) {
            queryClient.invalidateQueries({ queryKey: ["unread-count"] });
          }
        }
      )
      .on(
        "postgres_changes",
        { event: "UPDATE", schema: "public", table: "messages", filter: `recipient_id=eq.${user.id}` },
        () => {
          queryClient.invalidateQueries({ queryKey: ["unread-count"] });
        }
      )
      .subscribe();

    return trackChannel(channel);
  }, [user, queryClient]);

  return query.isError ? null : query.data || 0;
};
