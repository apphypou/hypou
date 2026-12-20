package app.hypou.mobile;

import android.os.Bundle;
import androidx.core.view.WindowCompat;
import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Apply after the bridge initializes the legacy StatusBar plugin.
        WindowCompat.enableEdgeToEdge(getWindow());
    }

    @Override
    protected void load() {
        registerPlugin(HypouAuthStorage.class);
        registerPlugin(HypouPushNotifications.class);
        registerPlugin(HypouProposalReminder.class);
        super.load();
    }
}
