package app.hypou.mobile;

import android.Manifest;
import com.capacitorjs.plugins.pushnotifications.PushNotificationsPlugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.annotation.Permission;

@CapacitorPlugin(
    name = "PushNotifications",
    permissions = @Permission(strings = { Manifest.permission.POST_NOTIFICATIONS }, alias = "receive")
)
public final class HypouPushNotifications extends PushNotificationsPlugin {
    @Override
    @PluginMethod
    public void register(PluginCall call) {
        try {
            super.register(call);
        } catch (IllegalStateException exception) {
            // Firebase can be unavailable in local builds. Report it through the bridge.
            call.reject("O registro de notificações não está disponível.", "push_unavailable", exception);
        }
    }
}
