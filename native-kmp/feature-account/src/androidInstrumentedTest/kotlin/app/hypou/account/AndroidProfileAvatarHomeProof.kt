package app.hypou.account

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import java.util.concurrent.atomic.AtomicReference
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** Synthetic actual AccountScreen HOME slot; no host/avatar network or user data. */
class AndroidProfileAvatarHomeProof {
    @get:Rule val ui=createAndroidComposeRule<ComponentActivity>()
    private val owner="00000000-0000-4000-8000-000000000001"
    private inner class Memory:AccountWire,AccountVault,AccountLifecycle {
        var raw:String?="""{"access_token":"fixture-access","refresh_token":"fixture-refresh","expires_at":9000,"user":{"id":"$owner","email":"fixture@example.invalid","identities":[{"provider":"email"}]}}"""
        val controller=AccountController(AccountService(this,this,this))
        val shareStarted=AtomicBoolean(false)
        @Volatile var sharePause:CompletableDeferred<Unit>?=null
        override fun load()=raw
        override fun store(session:String?){raw=session}
        override fun nowEpochSeconds()=1000L
        override suspend fun clearPrivateData(previousUserId:String?){}
        override suspend fun devicePushToken():String?=null
        override suspend fun forgetDevicePushToken(){}
        override suspend fun send(request:AccountRequest):AccountReply{
            check(request.method=="GET" && request.bearer=="fixture-access")
            return when(request.path){
                "rest/v1/profiles"->AccountReply(200,"""[{"user_id":"$owner","display_name":"Lia","location":"MG","bio":"Teste","onboarding_completed":true}]""")
                "rest/v1/public_profiles"->{
                    shareStarted.set(true);sharePause?.await()
                    AccountReply(503,"") // no chooser or real sharing
                }
                else->error("Unexpected fixture route")
            }
        }
    }
    @Test fun homeAvatarTicketRetiresOnEditAndPauseAndNeverRebindsOnReturn(){
        val p=Memory()
        val captured=AtomicReference<AndroidProfileAvatarHome?>()
        ui.setContent{MaterialTheme{
            val slot:@Composable (AndroidProfileAvatarHome)->Unit={binding->
                SideEffect{captured.set(binding)}
                Text("Avatar fixture",Modifier.testTag("fixture.profile.avatar"))
            }
            CompositionLocalProvider(LocalAndroidProfileAvatar provides slot){AccountScreen(p.controller)}
        }}
        ui.waitUntil(5_000){captured.get()?.ioCurrent?.invoke()==true}
        val first=checkNotNull(captured.get())
        ui.runOnIdle{assertEquals(owner,first.owner);assertEquals("Lia",first.displayName);assertTrue(first.stillVisible())}
        ui.onNodeWithText("Editar perfil").performScrollTo().performClick()
        ui.waitUntil(5_000){ui.onAllNodesWithTag("fixture.profile.avatar").fetchSemanticsNodes().isEmpty()}
        ui.onNodeWithTag("fixture.profile.avatar").assertDoesNotExist()
        assertFalse(first.ioCurrent())
        ui.onNodeWithText("Voltar").performScrollTo().performClick()
        ui.waitUntil(5_000){captured.get()?.let{it!==first && it.ioCurrent()}==true}
        val second=checkNotNull(captured.get())
        assertFalse(first.ioCurrent());assertTrue(second.ioCurrent())
        ui.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        assertFalse(second.ioCurrent())
        ui.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        ui.waitUntil(5_000){captured.get()?.let{it!==second && it.ioCurrent()}==true}
        ui.runOnIdle{assertTrue(checkNotNull(captured.get()).stillVisible());assertFalse(second.ioCurrent())}
        val third=checkNotNull(captured.get())
        val pending=CompletableDeferred<Unit>();p.sharePause=pending
        try{
            ui.onNodeWithText("Compartilhar meu perfil").performScrollTo().performClick()
            ui.waitUntil(5_000){p.shareStarted.get()}
            // A HOME share action retires the old ticket before a pending
            // owner read/chooser, not only when Compose later unmounts it.
            assertFalse(third.ioCurrent())
            ui.runOnIdle{assertFalse(third.stillVisible())}
        }finally{pending.complete(Unit)}
        ui.waitUntil(5_000){captured.get()?.let{it!==third && it.ioCurrent()}==true}
        ui.runOnIdle{assertFalse(third.ioCurrent());assertTrue(checkNotNull(captured.get()).stillVisible())}
    }
}
