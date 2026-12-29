package app.hypou.nativepreview

import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PublicItemLinkTest {
    @get:Rule val ui=createEmptyComposeRule()
    private val id="00000000-0000-4000-8000-000000000abc"
    private val url="https://app.hypou.app/item/$id"
    private val blocked="Esta demonstração não consulta anúncios por link."
    @Test fun exactCanonicalParsingRejectsUnsafeVariants() {
        assertEquals(id,PublicItemLink.id(url))
        assertEquals(id,PublicItemLink.id("https://app.hypou.app/item/"+id.uppercase()))
        for(raw in listOf(null,""," "+url,url+" ",url+"/",url+"?x=1",url+"#auth",url.replace("https:","http:"),
            url.replace("app.hypou.app","app.hypou.app.evil.invalid"),url.replace("app.hypou.app","app.hypou.app:443"),
            url.replace("app.hypou.app","user@app.hypou.app"),url.replace("/item/","/usuario/"),url.replace("/item/","/item/%2f"),
            url.replace("0000-","%3000-"),"hypou://reset-password?token=fixture")){
            assertNull(raw,PublicItemLink.id(raw))
        }
    }
    private fun view()=Intent(ApplicationProvider.getApplicationContext(),MainActivity::class.java).apply{
        action=Intent.ACTION_VIEW
        data=Uri.parse(url)
    }
    @Test fun offlineColdIntentDoesNotUseNetwork() {
        assertFalse(BuildConfig.HYPOU_STAGING_ENABLED)
        ActivityScenario.launch<MainActivity>(view()).use {
            ui.onNodeWithText(blocked).assertExists()
            ui.onNodeWithText("Entendi").performClick()
            ui.onNodeWithText(blocked).assertDoesNotExist()
            ui.onNodeWithText("Abrir demonstração").assertExists()
            it.recreate()
            ui.onNodeWithText(blocked).assertDoesNotExist()
        }
    }
    @Test fun offlineWarmIntentDoesNotReplayAfterRecreate() {
        assertFalse(BuildConfig.HYPOU_STAGING_ENABLED)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            ui.onNodeWithText("Abrir demonstração").assertExists().performClick()
            scenario.onActivity { it.startActivity(view().addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)) }
            ui.waitUntil(5000) { ui.onAllNodesWithText(blocked).fetchSemanticsNodes().isNotEmpty() }
            ui.onNodeWithText("Entendi").performClick()
            ui.onNodeWithTag("host-tab-EXPLORE").assertIsSelected()
            scenario.recreate()
            ui.onNodeWithText(blocked).assertDoesNotExist()
            ui.onNodeWithTag("host-tab-EXPLORE").assertIsSelected()
        }
    }
}
