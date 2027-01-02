package app.hypou.nativepreview

import androidx.activity.ComponentActivity
import androidx.compose.runtime.*
import androidx.compose.material3.Text
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.hypou.account.*
import app.hypou.bridge.*
import app.hypou.comms.*
import app.hypou.shared.*
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Actual optional host root and existing Comms renderer over an admitted injected
 * HostGraph and a local CommsFixture only. No provider, socket or media. */
@RunWith(AndroidJUnit4::class)
class HostGlobalIncomingCallAlertProof {
    @get:Rule val ui=createAndroidComposeRule<ComponentActivity>()
    private val a="00000000-0000-4000-8000-000000000001"
    private val caller="00000000-0000-4000-8000-000000000003"
    private val call="00000000-0000-4000-8000-000000000004"
    private val staleThread="00000000-0000-4000-8000-000000000005"
    private class Memory:AccountVault,AccountLifecycle,AccountWire {
        var raw:String?=null
        var owner=""
        override fun load()=raw
        override fun store(session:String?){raw=session}
        override fun nowEpochSeconds()=1000L
        override suspend fun clearPrivateData(previousUserId:String?){}
        override suspend fun devicePushToken():String?=null
        override suspend fun forgetDevicePushToken(){}
        override suspend fun send(request:AccountRequest):AccountReply=when(request.path){
            "auth/v1/token"->AccountReply(200,"""{"access_token":"synthetic-$owner","refresh_token":"fixture","expires_at":9000,"user":{"id":"$owner","identities":[{"provider":"email"}]}}""")
            "rest/v1/profiles"->AccountReply(200,"""[{"user_id":"$owner","display_name":"Synthetic","onboarding_completed":true}]""")
            else->error("Unexpected synthetic account route")
        }
    }
    private inner class Fixture {
        val memory=Memory().apply{owner=a}
        val account=AccountService(memory,memory,memory)
        val comms=CommsFixture()
        val chat=object:CommsGateway by comms{
            override suspend fun send(p:PendingSend):CommsMessage=error("Unexpected chat mutation")
        }
        val calls=mutableListOf<ApiRequest>()
        val revision=mutableLongStateOf(0)
        val cap=HostGlobalIncomingReadCapability(initiallyEnabled=true,refreshSignal=revision)
        val capability=mutableStateOf<HostGlobalIncomingReadCapability?>(cap)
        val journey=mutableStateOf(AndroidHostJourney(),referentialEqualityPolicy())
        val heldEntered=CompletableDeferred<Unit>()
        val heldRelease=CompletableDeferred<Unit>()
        var holdFirstList=false
        val graph=HostGraph.injected(StagingConfig("https://fixture.example.invalid","sb_publishable_synthetic"),
            account,SessionGate(),CredentialSource(account::tokenFor)){provider->
            checkNotNull(provider)
            ClientSlot(ApiTransport{request->
                check(provider.accessToken()!=null)
                check(request.method=="GET" && request.authenticated && request.body==null &&
                    request.path==listOf("rest","v1","call_sessions"))
                calls+=request
                val columns="id,conversation_id,caller_id,callee_id,kind,status"
                val list="id" !in request.query
                if(list)check(request.query==mapOf("callee_id" to "eq.$a","kind" to "eq.audio",
                    "status" to "eq.ringing","select" to columns,"limit" to "2"))
                else check(request.query==mapOf("id" to "eq.$call","or" to "(caller_id.eq.$a,callee_id.eq.$a)","select" to columns))
                val stale=list && holdFirstList
                if(stale){holdFirstList=false;heldEntered.complete(Unit);heldRelease.await()}
                val thread=if(stale)staleThread else comms.thread
                ApiResponse(200,"""[{"id":"$call","conversation_id":"$thread","caller_id":"$caller","callee_id":"$a","kind":"audio","status":"ringing"}]""")
            },{})
        }
        fun admit()=runBlocking{
            withContext(Dispatchers.Main.immediate){
                account.login("fixture@example.invalid","Synthetic-password1")
                comms.acceptTerms()
                val start=journey.value.beginRefresh(a)
                journey.value=start.finishRefresh(start.generation,graph.refresh(a))
                check(journey.value.member!=null)
            }
        }
        fun replace()=runBlocking{
            withContext(Dispatchers.Main.immediate){
                val before=journey.value.member
                journey.value=journey.value.clear();graph.invalidate()
                val start=journey.value.beginRefresh(a)
                journey.value=start.finishRefresh(start.generation,graph.refresh(a))
                check(journey.value.member!=null && journey.value.member!==before)
            }
        }
        fun close()=runBlocking{withContext(Dispatchers.Main.immediate){
            heldRelease.complete(Unit);journey.value=journey.value.clear();graph.close()
        }}
    }
    private fun mount(f:Fixture){
        ui.setContent{
            HypouTheme{
                val now=f.journey.value;val member=now.member
                if(member==null){
                    HostGlobalIncomingCallRoot(f.graph,null,f.capability.value,{f.journey.value},{false},{_,_->error("Anonymous navigation")}){Text("Sem sessão")}
                }else{
                    val chrome=rememberCommsChildChrome(member,now.tab,now.routeGeneration){
                        val fresh=f.journey.value;CommsChildChromeWitness(fresh.member,fresh.tab,fresh.routeGeneration)
                    }
                    val reporter=remember(chrome){chrome::report}
                    HypouScaffold(now.tab,onTab={tab->f.journey.value=f.journey.value.select(tab)},hideChrome=chrome.focused){
                        HostGlobalIncomingCallRoot(f.graph,member,f.capability.value,{f.journey.value},
                            { !chrome.focused },{before,next->if(f.journey.value===before)f.journey.value=next}){
                            if(now.tab==Tab.CHAT)CompositionLocalProvider(LocalAndroidCommsChildChrome provides reporter){
                                CommsScreen(service=f.chat,conversation=now.chatConversation,
                                    conversationRouteSignal=now.incomingCallRouteSignal)
                            } else Text(now.tab.label)
                        }
                    }
                }
            }
        }
    }
    private fun waitAlert(){
        ui.waitUntil(6000){ui.onAllNodesWithTag("incoming.global.alert").fetchSemanticsNodes().size==1}
        ui.onNodeWithTag("incoming.global.alert").assertIsDisplayed()
    }
    private fun detail(){
        ui.waitUntil(6000){ui.onAllNodes(hasSetTextAction() and isEnabled()).fetchSemanticsNodes().size==1}
    }
    private fun capturedInspect():()->Boolean =
        requireNotNull(ui.onNodeWithText("Abrir conversa").fetchSemanticsNode().config[SemanticsActions.OnClick].action)

    @Test fun globalRootTabsAndExplicitInspectOpenExistingThreadAndSameHintAgain(){
        val f=Fixture();f.admit()
        try{
            mount(f);waitAlert()
            ui.runOnIdle{assertEquals(Tab.EXPLORE,f.journey.value.tab);assertNull(f.journey.value.chatConversation);assertEquals(2,f.calls.size)}
            val oldTabClick=capturedInspect()
            ui.onNodeWithTag("host-tab-TRADES").performClick()
            waitAlert();ui.runOnIdle{oldTabClick();assertNull(f.journey.value.chatConversation)}
            ui.onNodeWithTag("host-tab-PROFILE").performClick()
            waitAlert()
            ui.runOnIdle{assertEquals(2,f.calls.size);assertNull(f.journey.value.chatConversation)}
            ui.onNodeWithText("Abrir conversa").performClick();detail()
            ui.onNodeWithTag("incoming.global.alert").assertDoesNotExist()
            ui.runOnIdle{assertEquals(Tab.CHAT,f.journey.value.tab);assertEquals(f.comms.thread,f.journey.value.chatConversation)}
            ui.onNodeWithText("Voltar").performClick()
            waitAlert()
            val firstRoute=f.journey.value.routeGeneration
            // Same route hint text still exists in the host; the explicit new
            // generation must re-open the same already known conversation.
            ui.onNodeWithText("Abrir conversa").performClick();detail()
            ui.runOnIdle{assertTrue(f.journey.value.routeGeneration>firstRoute);assertEquals(f.comms.thread,f.journey.value.chatConversation);assertEquals(4,f.calls.size)}
        }finally{f.close()}
    }
    @Test fun defaultOffAndOldForegroundOrOwnerSemanticsCannotRetargetFreshAlert(){
        val f=Fixture();f.admit();f.capability.value=null
        try{
            mount(f);ui.waitForIdle()
            ui.onNodeWithTag("incoming.global.alert").assertDoesNotExist()
            ui.runOnIdle{assertTrue(f.calls.isEmpty());f.cap.setEnabled(false);f.capability.value=f.cap}
            ui.waitForIdle();ui.onNodeWithTag("incoming.global.alert").assertDoesNotExist()
            ui.runOnIdle{assertTrue(f.calls.isEmpty());f.cap.setEnabled(true)}
            waitAlert();val refreshedOld=capturedInspect()
            ui.runOnIdle{f.revision.longValue++}
            waitAlert();ui.runOnIdle{assertEquals(4,f.calls.size);refreshedOld();assertNull(f.journey.value.chatConversation)}
            waitAlert();val disabledOld=capturedInspect()
            ui.runOnIdle{f.cap.setEnabled(false);f.cap.setEnabled(true);disabledOld();assertNull(f.journey.value.chatConversation)}
            waitAlert();val old=capturedInspect()
            ui.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
            ui.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
            waitAlert()
            ui.runOnIdle{old();assertNull(f.journey.value.chatConversation)}
            waitAlert();val oldOwner=capturedInspect()
            f.replace();waitAlert()
            ui.runOnIdle{oldOwner();assertNull(f.journey.value.chatConversation)}
            waitAlert();ui.onNodeWithText("Abrir conversa").performClick();detail()
            ui.runOnIdle{assertEquals(f.comms.thread,f.journey.value.chatConversation)}
        }finally{f.close()}
    }
    @Test fun pausedHeldListCannotConfirmStaleThreadAndFreshForegroundReadsOnlyExactGet(){
        val f=Fixture();f.admit();f.holdFirstList=true
        try{
            mount(f)
            ui.waitUntil(6000){f.heldEntered.isCompleted}
            ui.onNodeWithTag("incoming.global.alert").assertDoesNotExist()
            ui.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
            ui.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
            waitAlert();f.heldRelease.complete(Unit)
            ui.waitForIdle()
            ui.runOnIdle{assertEquals(3,f.calls.size);assertEquals(1,f.calls.count{"id" in it.query});assertNull(f.journey.value.chatConversation)}
            ui.onNodeWithText("Abrir conversa").performClick();detail()
            ui.runOnIdle{assertEquals(f.comms.thread,f.journey.value.chatConversation);assertNotEquals(staleThread,f.journey.value.chatConversation)}
        }finally{f.close()}
    }
}
