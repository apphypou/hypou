package app.hypou.account

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import androidx.test.platform.app.InstrumentationRegistry
import io.ktor.client.engine.mock.*
import io.ktor.http.*
import io.ktor.utils.io.ByteReadChannel
import java.net.UnknownHostException
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** Actual Compose account screen with fixed in-memory MockEngine only. */
class AndroidLogoutParityUiProof {
    @get:Rule val ui=createAndroidComposeRule<ComponentActivity>()
    private companion object {
        const val owner="00000000-0000-4000-8000-000000000001"
        const val rawSession="""{"access_token":"fixture-access","refresh_token":"fixture-refresh","expires_at":9000,"user":{"id":"00000000-0000-4000-8000-000000000001","identities":[{"provider":"email"}],"email":"fixture@example.invalid"}}"""
        const val profile="""[{"user_id":"00000000-0000-4000-8000-000000000001","display_name":"Synthetic","onboarding_completed":true}]"""
    }
    private class Mem:AccountVault,AccountLifecycle{
        var clearBarrier:CompletableDeferred<Unit>?=null;var failClear=false;val clearEntered=CompletableDeferred<Unit>()
        @Volatile var raw:String?=rawSession
        override fun load()=raw
        override fun store(session:String?){raw=session}
        override fun nowEpochSeconds()=1000L
        override suspend fun clearPrivateData(previousUserId:String?){clearEntered.complete(Unit);clearBarrier?.await();if(failClear)throw java.io.IOException("synthetic cleanup failure")}
        override suspend fun devicePushToken():String?=null
        override suspend fun forgetDevicePushToken(){}
    }
    private class Fixture(httpFailure:Boolean=false,val held:CompletableDeferred<Unit>?=null){
        val mem=Mem();val profileCount=AtomicInteger();val revokeCount=AtomicInteger()
        val entered=CompletableDeferred<Unit>();val returned=CompletableDeferred<Unit>()
        val engine=MockEngine{request->
            check(request.url.host=="fixture.example.invalid" &&
                request.headers.getAll(HttpHeaders.Authorization)==listOf("Bearer fixture-access"))
            when(request.url.encodedPath){
                "/rest/v1/profiles"->{
                    check(request.method==HttpMethod.Get)
                    check(profileCount.incrementAndGet()==1)
                    respond(ByteReadChannel(profile.encodeToByteArray()),HttpStatusCode.OK,headersOf(HttpHeaders.ContentType,"application/json"))
                }
                "/auth/v1/logout"->{
                    check(request.method==HttpMethod.Post && request.url.parameters.names()==setOf("scope") &&
                        request.url.parameters.getAll("scope")==listOf("global"))
                    check(revokeCount.incrementAndGet()==1);entered.complete(Unit);held?.await()
                    if(httpFailure)respond(ByteReadChannel.Empty,HttpStatusCode.ServiceUnavailable,Headers.Empty)
                    else {returned.complete(Unit);throw UnknownHostException("synthetic pre-header DNS")}
                }
                else->error("unexpected synthetic request")
            }
        }
        val http=AccountHttp(engine,"https://fixture.example.invalid","sb_publishable_fixture_only")
        val controller=AccountController(AccountService(http,mem,mem))
        fun close(){http.close();engine.close()}
    }
    private fun mount(f:Fixture){
        ui.setContent{MaterialTheme{AccountScreen(controller=f.controller)}}
        ui.waitForIdle();ui.onNodeWithText("Minha conta").assertExists()
        assertEquals(0,f.revokeCount.get())
    }
    private fun signOut(){ui.onNodeWithText("Sair").performScrollTo().performClick()}
    @Test fun androidActualRetryableTransportClearsOnlyDeviceAndShowsDistinctStatus(){
        val f=Fixture()
        try{
            mount(f);signOut();ui.waitForIdle()
            ui.onNodeWithText("Entre no Hypou").assertExists()
            ui.onNodeWithText(ANDROID_LOGOUT_LOCAL_ONLY).performScrollTo().assertExists()
            assertNull(f.mem.raw);assertEquals(1,f.revokeCount.get())
        }finally{f.close()}
    }
    @Test fun androidActualHttpResponseKeepsSessionAndDoesNotClaimLocalFallback(){
        val f=Fixture(httpFailure=true)
        try{
            mount(f);signOut();ui.waitForIdle()
            ui.onNodeWithText("Minha conta").assertExists()
            ui.onNodeWithText(ANDROID_LOGOUT_LOCAL_ONLY).assertDoesNotExist()
            assertNotNull(f.mem.raw);assertEquals(1,f.revokeCount.get())
        }finally{f.close()}
    }
    @Test fun actualHeldTransportFailureAfterPauseResumeDoesNotClearOrPublishOldLogout(){
        val release=CompletableDeferred<Unit>();val f=Fixture(held=release)
        try {
            mount(f);signOut();runBlocking{withTimeout(5000){f.entered.await()}}
            ui.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
            ui.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
            release.complete(Unit);runBlocking{withTimeout(5000){f.returned.await()}}
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();ui.waitForIdle()
            ui.onNodeWithText("Minha conta").assertExists()
            ui.onNodeWithText(ANDROID_LOGOUT_LOCAL_ONLY).assertDoesNotExist()
            assertNotNull(f.mem.raw);assertEquals(1,f.revokeCount.get())
        }finally{release.complete(Unit);ui.activityRule.scenario.moveToState(Lifecycle.State.RESUMED);f.close()}
    }
    @Test fun committedLocalClearDuringPauseResumeReconcilesWithoutOldReceipt(){
        val release=CompletableDeferred<Unit>();val f=Fixture();f.mem.clearBarrier=release
        try{
            mount(f);signOut();runBlocking{withTimeout(5000){f.mem.clearEntered.await()}}
            assertNull(f.mem.raw)
            ui.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
            ui.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
            release.complete(Unit)
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();ui.waitForIdle()
            ui.onNodeWithText("Entre no Hypou").assertExists()
            ui.onNodeWithText("Minha conta").assertDoesNotExist()
            ui.onNodeWithText(ANDROID_LOGOUT_LOCAL_ONLY).assertDoesNotExist()
            assertNull(f.mem.raw);assertEquals(1,f.revokeCount.get())
        }finally{release.complete(Unit);ui.activityRule.scenario.moveToState(Lifecycle.State.RESUMED);f.close()}
    }

    @Test fun currentLocalClearWithCleanupFailureShowsNeutralLoginNotGlobalOrLocalSuccess(){
        val f=Fixture();f.mem.failClear=true
        try{
            mount(f);signOut();ui.waitUntil(5000){ui.onAllNodesWithText("Entre no Hypou").fetchSemanticsNodes().isNotEmpty()}
            ui.onNodeWithText("Minha conta").assertDoesNotExist()
            ui.onNodeWithText(ANDROID_LOGOUT_LOCAL_ONLY).assertDoesNotExist()
            ui.onNodeWithText(ANDROID_LOGOUT_GLOBAL).assertDoesNotExist()
            ui.onNodeWithText(AccountController.ANDROID_LOCAL_CLEAR_UNCONFIRMED).performScrollTo().assertExists()
            assertNull(f.mem.raw);assertEquals(1,f.revokeCount.get())
        }finally{f.close()}
    }

}
