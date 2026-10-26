package app.hypou.mobile;

import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.Drawable;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class AdaptiveLauncherIconTest {
    @Test
    public void normalIconKeepsWholeLogoInsideSafeZone() {
        assertLogoIsSafe("ic_launcher");
    }

    @Test
    public void roundIconKeepsWholeLogoInsideSafeZone() {
        assertLogoIsSafe("ic_launcher_round");
    }

    private void assertLogoIsSafe(String name) {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        int id = context.getResources().getIdentifier(name, "mipmap", context.getPackageName());
        Drawable icon = context.getDrawable(id);
        assertTrue("Expected an adaptive launcher icon", icon instanceof AdaptiveIconDrawable);
        Drawable foreground = ((AdaptiveIconDrawable) icon).getForeground();
        Bitmap bitmap = Bitmap.createBitmap(1080, 1080, Bitmap.Config.ARGB_8888);
        foreground.setBounds(0, 0, 1080, 1080);
        foreground.draw(new Canvas(bitmap));
        int visiblePixels = 0;
        double maxRadius = 0;
        for (int y = 0; y < 1080; y++) {
            for (int x = 0; x < 1080; x++) {
                int pixel = bitmap.getPixel(x, y);
                if (Color.alpha(pixel) > 128 && Math.max(Color.red(pixel),
                        Math.max(Color.green(pixel), Color.blue(pixel))) > 80) {
                    visiblePixels++;
                    maxRadius = Math.max(maxRadius, Math.hypot(x + 0.5 - 540, y + 0.5 - 540));
                }
            }
        }
        bitmap.recycle();
        assertTrue("Logo must remain visible", visiblePixels > 1000 && maxRadius >= 240);
        // Android guarantees the centered 66dp circle inside each 108dp layer.
        assertTrue(name + " clips the logo: radius=" + maxRadius / 10 + "dp", maxRadius <= 330);
    }
}
