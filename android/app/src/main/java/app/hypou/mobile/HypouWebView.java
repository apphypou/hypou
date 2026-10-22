package app.hypou.mobile;

import android.content.Context;
import android.os.Build;
import android.util.AttributeSet;
import android.view.View;
import android.view.WindowInsets;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import androidx.core.view.WindowInsetsCompat;
import com.getcapacitor.CapacitorWebView;

public final class HypouWebView extends CapacitorWebView {
    public HypouWebView(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    @Override
    public WindowInsets dispatchApplyWindowInsets(WindowInsets insets) {
        // Modern WebView installs its own OnApplyWindowInsetsListener, bypassing
        // onApplyWindowInsets. Correct the parent before dispatching to it.
        // Before edge-to-edge enforcement, the window can already exclude the
        // navigation bar. Capacitor 8.3.2 still pads by the full IME inset,
        // which includes that bar. Only reserve the part overlapping our parent.
        if (Build.VERSION.SDK_INT < 35 && getParent() instanceof View) {
            WindowInsetsCompat compat = WindowInsetsCompat.toWindowInsetsCompat(insets, this);
            View parent = (View) getParent();
            int imeBottom = compat.getInsets(WindowInsetsCompat.Type.ime()).bottom;
            if (compat.isVisible(WindowInsetsCompat.Type.ime()) && parent.getPaddingBottom() == imeBottom) {
                int[] parentLocation = new int[2];
                int[] rootLocation = new int[2];
                parent.getLocationOnScreen(parentLocation);
                getRootView().getLocationOnScreen(rootLocation);
                int excludedBottom = Math.max(0,
                    rootLocation[1] + getRootView().getHeight() - parentLocation[1] - parent.getHeight());
                parent.setPadding(parent.getPaddingLeft(), parent.getPaddingTop(), parent.getPaddingRight(),
                    Math.max(0, imeBottom - excludedBottom));
            }
        }
        return super.dispatchApplyWindowInsets(insets);
    }

    @Override
    public InputConnection onCreateInputConnection(EditorInfo outAttrs) {
        InputConnection connection = super.onCreateInputConnection(outAttrs);
        outAttrs.imeOptions |= EditorInfo.IME_FLAG_NO_EXTRACT_UI;
        return connection;
    }
}
