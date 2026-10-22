import { useEffect } from "react";
import { Capacitor, type PluginListenerHandle } from "@capacitor/core";
import { useAuth } from "@/hooks/useAuth";
import { supabase } from "@/integrations/supabase/client";
import { ensureAndroidNotificationChannel } from "@/lib/androidPush";
import { createTraceId, logError, logInfo, logWarn } from "@/lib/observability";
import { rememberDevicePushToken } from "@/lib/devicePushToken";

/**
 * Registers the native device for push and stores the token in `device_tokens`.
 * No-op on web — we keep in-app realtime notifications there.
 *
 * Also handles taps on incoming notifications (foreground & background) and
 * navigates to the right screen via window.location (works from outside Router).
 */
export function usePushRegistration() {
  const { user } = useAuth();
  const userId = user?.id;

  useEffect(() => {
    if (!userId) return;
    if (!Capacitor.isNativePlatform()) return;

    let cancelled = false;
    const listeners: PluginListenerHandle[] = [];
    const remove = (listener: PluginListenerHandle) => {
      void listener.remove().catch(() => undefined);
    };
    const track = (listener: PluginListenerHandle) => {
      if (cancelled) remove(listener);
      else listeners.push(listener);
    };
    const cleanup = () => {
      cancelled = true;
      listeners.splice(0).forEach(remove);
    };
    const traceId = createTraceId("push-registration");

    (async () => {
      try {
        logInfo("push.registration_started", "push_registration", traceId);
        const { PushNotifications } = await import("@capacitor/push-notifications");
        if (cancelled) return;

        await ensureAndroidNotificationChannel(PushNotifications);
        if (cancelled) return;

        // Permission
        let perm = await PushNotifications.checkPermissions();
        if (cancelled) return;
        if (perm.receive === "prompt" || perm.receive === "prompt-with-rationale") {
          perm = await PushNotifications.requestPermissions();
        }
        if (cancelled) return;
        if (perm.receive !== "granted") {
          logWarn("push.permission_not_granted", "push_registration", traceId);
          return;
        }

        track(await PushNotifications.addListener("registration", async (token) => {
          if (cancelled) return;
          const platform = Capacitor.getPlatform() === "ios" ? "ios" : "android";
          const { error } = await supabase.rpc("register_device_token", {
            p_token: token.value,
            p_platform: platform,
          });

          if (error) {
            logError("push.token_store_failed", "push_registration", traceId, error, { platform });
            return;
          }

          rememberDevicePushToken(token.value);
          logInfo("push.registration_completed", "push_registration", traceId, { platform });
        }));
        if (cancelled) return;

        track(await PushNotifications.addListener("registrationError", (e) => {
          logError("push.native_registration_failed", "push_registration", traceId, e);
        }));
        if (cancelled) return;

        // Realtime remains the primary path, but iOS can deliver the native push
        // before its websocket event. Ask the call listener to re-query the
        // server immediately rather than waiting for its polling interval.
        track(await PushNotifications.addListener("pushNotificationReceived", (notification) => {
          const data: any = notification.data || {};
          if (data.type === "call" && data.call_session_id) {
            window.dispatchEvent(new CustomEvent("hypou:incoming-call-push"));
          }
        }));
        if (cancelled) return;

        // User tapped a notification → navigate
        track(await PushNotifications.addListener("pushNotificationActionPerformed", (action) => {
          const data: any = action.notification?.data || {};
          const type = data.type;
          if (type === "call" && data.conversation_id) {
            // Send to /chat — the IncomingCallSheet will handle the active session via realtime
            window.location.assign(`/chat/${data.conversation_id}`);
          } else if ((type === "message" || type === "missed_call") && data.conversation_id) {
            window.location.assign(`/chat/${data.conversation_id}`);
          } else if ((type === "match" || type === "proposal") && data.match_id) {
            window.location.assign(`/match/${data.match_id}`);
          } else if (type === "wishlist_item" && data.item_id) {
            window.location.assign(`/explorar?item=${data.item_id}`);
          } else {
            window.location.assign("/chat");
          }
        }));
        if (cancelled) return;

        // The native registration callback can fire immediately. Subscribe before
        // registering so the token is never lost on a fast iOS/Android response.
        await PushNotifications.register();

      } catch (e) {
        cleanup();
        logError("push.registration_failed", "push_registration", traceId, e);
      }
    })();

    return cleanup;
  }, [userId]);
}
