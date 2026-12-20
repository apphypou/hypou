package app.hypou.mobile;

import android.content.Context;
import android.content.SharedPreferences;

import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

@CapacitorPlugin(name = "HypouProposalReminder")
public final class HypouProposalReminder extends Plugin {
    private static final String DISABLED_KEY = "disabled";

    @PluginMethod
    public void read(PluginCall call) {
        SharedPreferences prefs = preferences();
        JSObject result = new JSObject();
        if (prefs.contains(DISABLED_KEY)) {
            result.put(DISABLED_KEY, prefs.getBoolean(DISABLED_KEY, false));
        }
        call.resolve(result);
    }

    @PluginMethod
    public void write(PluginCall call) {
        Boolean disabled = call.getBoolean(DISABLED_KEY);
        if (disabled == null || !preferences().edit().putBoolean(DISABLED_KEY, disabled).commit()) {
            call.reject("Não foi possível salvar o lembrete.");
            return;
        }
        call.resolve();
    }

    private SharedPreferences preferences() {
        return getContext().getSharedPreferences("hypou_proposal_reminder", Context.MODE_PRIVATE);
    }
}
