import { useEffect, useRef, useState } from "react";
import { supabase } from "@/integrations/supabase/client";
import { useAuth } from "@/hooks/useAuth";

export interface IncomingCall {
  id: string;
  conversation_id: string;
  caller_id: string;
  callee_id: string;
  kind: "video" | "audio";
  room_name: string;
  status: string;
  caller?: { display_name: string | null; avatar_url: string | null };
}

/**
 * Subscribes to call_sessions where this user is the callee and status='ringing'.
 * Returns the most recent incoming ringing call (or null) plus a clear() helper
 * that the UI calls after accept/decline so the local state matches reality even
 * before realtime catches up.
 */
export function useIncomingCalls() {
  const { user } = useAuth();
  const userId = user?.id;
  const [incoming, setIncoming] = useState<IncomingCall | null>(null);
  const revision = useRef(0);

  const clear = () => {
    revision.current += 1;
    setIncoming(null);
  };

  useEffect(() => {
    revision.current += 1;
    setIncoming(null);
    if (!userId) return;
    let cancelled = false;
    let refreshing = false;
    let refreshQueued = false;
    let healthy = false;
    let retryDelay = 3_000;
    let retryTimer: number | undefined;

    const fetchProfile = async (userId: string) => {
      const { data } = await supabase
        .from("public_profiles" as any)
        .select("display_name, avatar_url")
        .eq("user_id", userId)
        .maybeSingle();
      return (data as any) ?? null;
    };

    const setWithProfile = async (row: any) => {
      const requestRevision = revision.current;
      const caller = await fetchProfile(row.caller_id).catch(() => null);
      if (cancelled || requestRevision !== revision.current) return;
      setIncoming({ ...row, caller });
    };

    const loadLatestRinging = async () => {
      if (cancelled || document.visibilityState === "hidden") return;
      if (refreshing) { refreshQueued = true; return; }
      refreshing = true;
      try {
        const requestRevision = revision.current;
        const { data, error } = await supabase
          .from("call_sessions")
          .select("*")
          .eq("callee_id", userId)
          .eq("status", "ringing")
          .order("started_at", { ascending: false })
          .limit(1)
          .maybeSingle();
        if (cancelled || requestRevision !== revision.current) return;
        if (error) {
          console.warn("[call] incoming-call-refresh-failed", {
            code: error.code,
            message: error.message,
          });
          return;
        }
        if (data) {
          await setWithProfile(data);
        } else {
          setIncoming((cur) => (cur?.status === "ringing" ? null : cur));
        }
      } catch {
        console.warn("[call] incoming-call-refresh-failed");
      } finally {
        refreshing = false;
        if (refreshQueued) { refreshQueued = false; void loadLatestRinging(); }
      }
    };

    // Reconcile on subscribe/resume/push. Poll only while the socket is degraded.
    const scheduleRetry = () => {
      window.clearTimeout(retryTimer);
      if (cancelled || healthy || document.visibilityState === "hidden") return;
      retryTimer = window.setTimeout(async () => {
        await loadLatestRinging();
        retryDelay = Math.min(retryDelay * 2, 30_000);
        scheduleRetry();
      }, retryDelay);
    };
    const onResume = () => {
      if (document.visibilityState === "hidden") { window.clearTimeout(retryTimer); return; }
      retryDelay = 3_000;
      void loadLatestRinging();
      scheduleRetry();
    };
    void loadLatestRinging();
    scheduleRetry();
    document.addEventListener("visibilitychange", onResume);
    window.addEventListener("online", onResume);
    window.addEventListener("hypou:app-resumed", onResume);
    const onIncomingCallPush = () => {
      void loadLatestRinging();
    };
    window.addEventListener("hypou:incoming-call-push", onIncomingCallPush);

    const channel = supabase
      .channel(`incoming-calls-${userId}`)
      .on(
        "postgres_changes",
        { event: "INSERT", schema: "public", table: "call_sessions", filter: `callee_id=eq.${userId}` },
        (payload) => {
          const row: any = payload.new;
          if (row.status === "ringing") { revision.current += 1; void setWithProfile(row); }
        },
      )
      .on(
        "postgres_changes",
        { event: "UPDATE", schema: "public", table: "call_sessions", filter: `callee_id=eq.${userId}` },
        (payload) => {
          const row: any = payload.new;
          // If the active incoming call moved to non-ringing, clear it
          if (row.status !== "ringing") revision.current += 1;
          setIncoming((cur) => {
            if (cur && cur.id === row.id && row.status !== "ringing") return null;
            return cur;
          });
        },
      )
      .subscribe((status, error) => {
        healthy = status === "SUBSCRIBED";
        window.clearTimeout(retryTimer);
        if (healthy) {
          retryDelay = 3_000;
          void loadLatestRinging();
        } else {
          scheduleRetry();
        }
        if (status === "CHANNEL_ERROR" || status === "TIMED_OUT") {
          console.warn("[call] incoming-call-realtime-unavailable", {
            status,
            message: error?.message,
          });
        }
      });

    return () => {
      cancelled = true;
      revision.current += 1;
      window.clearTimeout(retryTimer);
      document.removeEventListener("visibilitychange", onResume);
      window.removeEventListener("online", onResume);
      window.removeEventListener("hypou:app-resumed", onResume);
      window.removeEventListener("hypou:incoming-call-push", onIncomingCallPush);
      supabase.removeChannel(channel);
    };
  }, [userId]);

  return { incoming, clear };
}
