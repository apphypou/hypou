package app.hypou.account

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** Actual Android deletion UI with synthetic local session and fixed in-memory backend receipts only. */
class AndroidScheduledDeletionUiProof {
    @get:Rule val ui=createAndroidComposeRule<ComponentActivity>()
    private companion object{
        const val owner="00000000-0000-4000-8000-000000000001"
        const val session="""{"access_token":"fixture-access","refresh_token":"fixture-refresh","expires_at":9000,"user":{"id":"00000000-0000-4000-8000-000000000001","identities":[{"provider":"apple"}],"email":"fixture@example.invalid"}}"""
        const val profile="""[{"user_id":"00000000-0000-4000-8000-000000000001","display_name":"Synthetic","onboarding_completed":true}]"""
        const val valid="""{"success":true,"scheduled":true,"apple_revocation":"manual_required"}"""
    }
    private class Fixture:AccountVault,AccountWire,AccountLifecycle {
        @Volatile var raw:String?=session
        val responses=ConcurrentLinkedQueue<AccountReply>()
        val requests=ConcurrentLinkedQueue<AccountRequest>()
        val cleared=ConcurrentLinkedQueue<String>()
        val providerCalls=AtomicInteger()
        var held:CompletableDeferred<Unit>?=null
        val entered=CompletableDeferred<Unit>()
        val returned=CompletableDeferred<Unit>()
        val controller=AccountController(AccountService(this,this,this))
        override fun load()=raw
        override fun store(session:String?){raw=session}
        override suspend fun send(request:AccountRequest):AccountReply{
            requests+=request
            if(request.path=="functions/v1/delete-account"){entered.complete(Unit);held?.await()}
            val reply=checkNotNull(responses.poll())
            if(request.path=="functions/v1/delete-account")returned.complete(Unit)
            return reply
        }
        override fun nowEpochSeconds()=1000L
        override suspend fun clearPrivateData(previousUserId:String?){previousUserId?.let{cleared+=it}}
        override suspend fun devicePushToken():String?=null
        override suspend fun forgetDevicePushToken(){}
        val googleOnly=object:AndroidSocialFlow{
            override fun supports(provider:SocialProvider)=provider==SocialProvider.GOOGLE
            override suspend fun authorize(provider:SocialProvider):AndroidSocialReceipt{
                providerCalls.incrementAndGet();error("provider forbidden in synthetic deletion")
            }
        }
    }
    private fun open(f:Fixture){
        f.responses+=AccountReply(200,profile)
        ui.setContent{MaterialTheme{AccountScreen(controller=f.controller,social=f.googleOnly)}}
        ui.waitForIdle()
        ui.onNodeWithText("Excluir conta").performScrollTo().performClick()
        ui.waitForIdle()
        ui.onNodeWithText("Como remover o acesso da Apple").performScrollTo().assertExists()
        ui.onNodeWithTag("account.submit").performScrollTo().assertIsNotEnabled()
        assertEquals(listOf("rest/v1/profiles"),f.requests.map{it.path})
    }
    private fun confirm(f:Fixture,body:String){
        ui.onNode(isToggleable()).performScrollTo().performClick()
        f.responses+=AccountReply(200,body)
        ui.onNodeWithTag("account.submit").performScrollTo().assertIsEnabled().performClick()
        ui.waitForIdle()
        val req=f.requests.single{it.path=="functions/v1/delete-account"}
        assertEquals("POST",req.method);assertEquals("{}",req.payload)
        assertEquals("fixture-access",req.bearer);assertTrue(req.query.isEmpty())
        assertEquals(0,f.providerCalls.get())
    }
    @Test fun appleLinkedAndroidConfirmsScheduleWithoutProviderAndExplainsManualRevocation(){
        val f=Fixture();open(f);confirm(f,valid)
        ui.onNodeWithText("Entre no Hypou").assertExists()
        ui.onNodeWithText(ANDROID_APPLE_DELETION_SCHEDULED).performScrollTo().assertExists()
        ui.onNodeWithText("Como remover o acesso da Apple").performScrollTo().assertExists()
        assertNull(f.raw);assertEquals(listOf(owner),f.cleared.toList())
    }
    @Test fun successOnlyReceiptDoesNotClearOrClaimScheduledDeletion(){
        val f=Fixture();open(f);confirm(f,"""{"success":true}""")
        ui.onNodeWithText("Excluir conta").assertExists()
        ui.onNodeWithText(ANDROID_APPLE_DELETION_SCHEDULED).assertDoesNotExist()
        ui.onNodeWithText(ANDROID_DELETION_UNCONFIRMED).performScrollTo().assertExists()
        assertNotNull(f.raw);assertTrue(f.cleared.isEmpty())
    }
    @Test fun foregroundRetirementDuringHeldReceiptCannotPublishOrClearAndRequiresFreshConsent(){
        val release=CompletableDeferred<Unit>();val f=Fixture().also{it.held=release}
        try{
            open(f);ui.onNode(isToggleable()).performScrollTo().performClick()
            f.responses+=AccountReply(200,valid)
            ui.onNodeWithTag("account.submit").performScrollTo().assertIsEnabled().performClick()
            runBlocking{withTimeout(5000){f.entered.await()}}
            ui.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
            ui.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
            // Reentry precedes delivery, so a bare foreground boolean would rearm.
            release.complete(Unit)
            runBlocking{withTimeout(5000){f.returned.await()}}
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            ui.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
            ui.waitForIdle()
            ui.onNodeWithText("Excluir conta").assertExists()
            ui.onNodeWithText(ANDROID_APPLE_DELETION_SCHEDULED).assertDoesNotExist()
            ui.onNodeWithTag("account.submit").performScrollTo().assertIsNotEnabled()
            assertNotNull(f.raw);assertTrue(f.cleared.isEmpty())
            assertEquals(1,f.requests.count{it.path=="functions/v1/delete-account"})
            assertEquals(0,f.providerCalls.get())
        }finally{release.complete(Unit);ui.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)}
    }
}
