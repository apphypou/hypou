import { useEffect, useRef } from "react";
import { useNavigate } from "react-router-dom";
import { toast } from "sonner";
import { supabase } from "@/integrations/supabase/client";
import { useAuth } from "@/hooks/useAuth";
import { notificationPath } from "@/lib/notificationPath";

/**
 * Mounts global realtime listeners that surface in-app toasts for new
 * notifications and chat messages — without requiring
 * a page reload. Should be mounted once near the root, inside AuthProvider.
 */
export function useGlobalRealtimeAlerts() {
  const { user } = useAuth();
  const navigate = useNavigate();
  const mountedAt = useRef<number>(Date.now());

  useEffect(() => {
    if (!user) return;
    mountedAt.current = Date.now();

    const channel = supabase
      .channel(`global-alerts-${user.id}`)
      // New notifications addressed to this user
      .on(
        "postgres_changes",
        {
          event: "INSERT",
          schema: "public",
          table: "notifications",
          filter: `user_id=eq.${user.id}`,
        },
        (payload: any) => {
          const n = payload.new;
          if (!n) return;
          // Skip events that happened before this session mounted
          if (n.created_at && new Date(n.created_at).getTime() < mountedAt.current - 5000) return;
          toast(n.title || "Nova notificação", {
            description: n.body || undefined,
            action: {
              label: "Ver",
              onClick: () => navigate(notificationPath(n)),
            },
          });
        }
      )
      // New messages (we filter sender on client)
      .on(
        "postgres_changes",
        { event: "INSERT", schema: "public", table: "messages", filter: `recipient_id=eq.${user.id}` },
        async (payload: any) => {
          const msg = payload.new;
          if (!msg || msg.sender_id === user.id) return;
          if (msg.message_type === "system") return;
          if (msg.created_at && new Date(msg.created_at).getTime() < mountedAt.current - 5000) return;

          // Avoid alerting if user is already in that conversation
          if (window.location.pathname === `/chat/${msg.conversation_id}`) return;

          const preview =
            msg.message_type === "text"
              ? (msg.content || "").slice(0, 80)
              : msg.message_type === "image"
              ? "📷 Imagem"
              : msg.message_type === "video"
              ? "🎬 Vídeo"
              : msg.message_type === "audio"
              ? "🎤 Áudio"
              : "Nova mensagem";

          toast("Nova mensagem 💬", {
            description: preview,
            action: {
              label: "Abrir",
              onClick: () => navigate(`/chat/${encodeURIComponent(msg.conversation_id)}`),
            },
          });
        }
      )
      .subscribe();

    return () => {
      supabase.removeChannel(channel);
    };
  }, [user, navigate]);
}
