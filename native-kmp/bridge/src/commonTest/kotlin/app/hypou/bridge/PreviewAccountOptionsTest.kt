package app.hypou.bridge

import app.hypou.account.*
import io.ktor.client.engine.mock.*
import kotlinx.coroutines.test.runTest
import kotlin.test.*

class PreviewAccountOptionsTest {
    private class Vault : AccountVault {
        var value:String?=null
        override fun load()=value
        override fun store(session:String?){value=session}
    }
    @Test fun configuringOptionsMakesNoRequestAndScopesStagingState()=runTest {
        var requests=0
        val e=MockEngine { requests++;error("Unexpected network") }
        val session=Vault();val pending=Vault()
        val host=InstalledHost.create(StagingConfig("https://preview.example","sb_publishable_fixturevalue"),e,session)
        try {
            val prefs=object:AccountPreferences {
                override fun reminderDisabled()=false
                override fun setReminderDisabled(disabled:Boolean){error("Unexpected write")}
                override fun clearPendingProposal(){error("Unexpected write")}
            }
            val settings=assertNotNull(host.graph.settings(prefs))
            assertFalse(settings.load("00000000-0000-4000-8000-000000000123").ready)
            host.graph.enablePreviewLinks(pending,AccountPKCEFactory {AccountPKCE("v".repeat(45),"c".repeat(43))})
            val url=host.graph.account.beginOAuth(SocialProvider.GOOGLE)
            assertTrue(url.startsWith("https://preview.example/auth/v1/authorize"))
            assertNotNull(pending.value)
            assertNull(session.value)
            assertTrue(host.graph.accountBridge.acceptsCallback("app.hypou.nativepreview://auth-callback/explorar?code=fixture"))
            assertFalse(host.graph.accountBridge.acceptsCallback("hypou://auth-callback/explorar?code=fixture"))
            assertEquals(0,requests)
        } finally {host.close()}
    }
}
