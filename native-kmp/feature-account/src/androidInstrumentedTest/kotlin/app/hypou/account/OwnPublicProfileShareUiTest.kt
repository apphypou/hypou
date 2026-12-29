package app.hypou.account

import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.lifecycle.Lifecycle
import kotlinx.coroutines.CompletableDeferred
import java.util.concurrent.CopyOnWriteArrayList
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** No live backend, account, activity launcher or recipient: fake wire + chooser. */
@RunWith(AndroidJUnit4::class)
class OwnPublicProfileShareUiTest {
    @get:Rule val ui=createAndroidComposeRule<ComponentActivity>()
    private val a="00000000-0000-4000-8000-000000000001"
    private inner class Fixture(val publicReply:AccountReply):AccountWire,AccountVault,AccountLifecycle {
        var raw:String?="""{"user":{"id":"$a","email":"private@example.invalid","identities":[]},"access_token":"fixture","refresh_token":"fixture-r","expires_at":9000}"""
        val calls=CopyOnWriteArrayList<AccountRequest>()
        var pending:CompletableDeferred<Unit>?=null
        override suspend fun send(request:AccountRequest):AccountReply {
            calls+=request
            return when(request.path){
                "rest/v1/profiles"->AccountReply(200,"""[{"user_id":"$a","display_name":"Nome privado","location":"local privado","bio":"bio privada","onboarding_completed":true}]""")
                "rest/v1/public_profiles"->{pending?.await();publicReply}
                else->error("Unexpected wire operation")
            }
        }
        override fun load()=raw;override fun store(session:String?){raw=session}
        override fun nowEpochSeconds()=1000L
        override suspend fun clearPrivateData(previousUserId:String?){}
        override suspend fun devicePushToken():String?=null
        override suspend fun forgetDevicePushToken(){}
        val controller=AccountController(AccountService(this,this,this))
    }
    private val intents=CopyOnWriteArrayList<Intent>()
    private fun show(f:Fixture){
        ui.setContent{MaterialTheme{
            CompositionLocalProvider(LocalOwnProfileShareLauncher provides {intent:Intent->intents.add(intent);Unit}){
                AccountScreen(controller=f.controller)
            }
        }}
        ui.waitForIdle()
    }
    @Suppress("DEPRECATION")
    @Test fun explicitTapReadsPublicProfileThenBuildsExactChooserWithoutSending() {
        val f=Fixture(AccountReply(200,"""[{"user_id":"$a","display_name":"Nome público"}]"""));show(f)
        assertEquals(listOf("rest/v1/profiles"),f.calls.map{it.path});assertTrue(intents.isEmpty())
        ui.onNodeWithTag("account.share.public").performScrollTo().performClick()
        ui.waitForIdle()
        ui.runOnIdle{
            assertEquals(listOf("rest/v1/profiles","rest/v1/public_profiles"),f.calls.map{it.path})
            val request=f.calls.last()
            assertEquals(mapOf("select" to "user_id,display_name","user_id" to "eq."+a,"limit" to "2"),request.query)
            val chooser=intents.single();assertEquals(Intent.ACTION_CHOOSER,chooser.action)
            val send=checkNotNull(chooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT))
            assertEquals(Intent.ACTION_SEND,send.action);assertEquals("text/plain",send.type)
            assertEquals("Nome público — HYPOU",send.getStringExtra(Intent.EXTRA_SUBJECT))
            assertEquals("Veja meu perfil e meus itens no HYPOU.\nhttps://app.hypou.app/usuario/"+a,send.getStringExtra(Intent.EXTRA_TEXT))
            assertEquals(setOf(Intent.EXTRA_SUBJECT,Intent.EXTRA_TEXT),send.extras?.keySet())
            assertNull(send.data);assertNull(send.clipData);assertNull(send.component);assertNull(send.getPackage())
            assertEquals(0,send.flags and (Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION))
        }
    }
    @Test fun missingPublicRowNeverLaunchesChooserOrFallsBackToDisplayedPrivateName() {
        val f=Fixture(AccountReply(200,"[]"));show(f)
        ui.onNodeWithTag("account.share.public").performScrollTo().performClick()
        ui.waitForIdle()
        ui.onNodeWithText("Não foi possível confirmar seu perfil público para compartilhar.").assertExists()
        ui.runOnIdle{
            assertTrue(intents.isEmpty())
            assertEquals(listOf("rest/v1/profiles","rest/v1/public_profiles"),f.calls.map{it.path})
        }
    }
    @Test fun lifecycleRouteEpochRetiresOldTapEvenAfterSameOwnerResumes() {
        val route=OwnProfileShareRoute()
        val old=route.ticket();assertTrue(route.accepts(old));route.retire()
        assertFalse(route.accepts(old));val fresh=route.ticket();assertTrue(route.accepts(fresh));route.retire()
        assertFalse(route.accepts(fresh))
    }
    @Test fun pendingPublicReadCannotLaunchAfterActivityRetiresAndResumesUntilNewExplicitTap() {
        val f=Fixture(AccountReply(200,"""[{"user_id":"$a","display_name":"Nome público"}]"""))
        val release=CompletableDeferred<Unit>();f.pending=release;show(f)
        ui.onNodeWithTag("account.share.public").performScrollTo().performClick()
        ui.waitUntil(timeoutMillis=5_000L){f.calls.count{it.path=="rest/v1/public_profiles"}==1}
        assertTrue(intents.isEmpty())
        ui.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        ui.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        release.complete(Unit)
        ui.waitForIdle()
        ui.onNodeWithTag("account.share.public").assertIsEnabled()
        ui.runOnIdle{assertTrue(intents.isEmpty())}
        ui.onNodeWithTag("account.share.public").performScrollTo().performClick();ui.waitForIdle()
        ui.runOnIdle{
            assertEquals(2,f.calls.count{it.path=="rest/v1/public_profiles"})
            assertEquals(1,intents.size)
        }
    }

}
