package app.hypou.nativepreview

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Guard checked BEFORE launching activity. No staging endpoint, account, mic or photo-library permission. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class HostSmokeTest {
    @get:Rule val compose=createEmptyComposeRule()
    @Test fun orbitalNavigationReturnsToSameFourTabsAfterRecreation() {
        assertFalse("Smoke requires offline debug build", BuildConfig.HYPOU_STAGING_ENABLED)
        ActivityScenario.launch(MainActivity::class.java).use { activity ->
            compose.onNodeWithText("Abrir demonstração").assertExists().performClick()
            fun tab(name:String)=compose.onNodeWithTag("host-tab-"+name)
            tab("EXPLORE").assertIsSelected()
            for (id in listOf("CHAT","PROFILE","TRADES","EXPLORE")) {
                tab(id).performClick().assertIsSelected()
            }
            tab("CHAT").performClick().assertIsSelected()
            activity.recreate()
            tab("CHAT").assertIsSelected()
            activity.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            tab("EXPLORE").assertIsSelected()
            tab("CHAT").performClick().assertIsSelected()
        }
    }
}
