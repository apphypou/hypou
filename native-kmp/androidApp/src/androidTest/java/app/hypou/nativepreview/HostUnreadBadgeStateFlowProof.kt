package app.hypou.nativepreview

import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.hypou.account.*
import app.hypou.bridge.*
import app.hypou.shared.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.atomic.AtomicInteger

/** Mounted production unread-badge observer and Material scaffold using a synthetic
 * receipt signal. Separate gateway tests prove the real exact PATCH→signal seam.
 * Only the exact existing count request reaches admitted local fake transport. */
@RunWith(AndroidJUnit4::class)
class HostUnreadBadgeStateFlowProof {
    @get:Rule val ui=createAndroidComposeRule<ComponentActivity>()
    private val a="00000000-0000-4000-8000-000000000001"
    private class Memory(val owner:String):AccountVault,AccountLifecycle,AccountWire{
        var raw:String?=null
        override fun load()=raw
        override fun store(session:String?){raw=session}
        override fun nowEpochSeconds()=1000L
        override suspend fun clearPrivateData(previousUserId:String?){}
        override suspend fun devicePushToken():String?=null
        override suspend fun forgetDevicePushToken(){}
        override suspend fun send(request:AccountRequest):AccountReply=when(request.path){
            "auth/v1/token"->AccountReply(200,"""{"access_token":"synthetic-$owner","refresh_token":"fixture","expires_at":9000,"user":{"id":"$owner","identities":[{"provider":"email"}]}}""")
            "rest/v1/profiles"->AccountReply(200,"""[{"user_id":"$owner","display_name":"Synthetic","onboarding_completed":true}]""")
            else->error("Unexpected local account request")
        }
    }
    private inner class Fixture {
        val memory=Memory(a)
        val account=AccountService(memory,memory,memory)
        val journey=mutableStateOf(AndroidHostJourney(),referentialEqualityPolicy())
        val flow=mutableStateOf(MutableStateFlow<Any?>(null),referentialEqualityPolicy())
        val refresh=mutableLongStateOf(0L)
        val calls=AtomicInteger()
        val heldEntered=CompletableDeferred<Unit>()
        val heldRelease=CompletableDeferred<Unit>()
        val graph=HostGraph.injected(StagingConfig("https://fixture.example.invalid","sb_publishable_synthetic"),
            account,SessionGate(),CredentialSource(account::tokenFor)){provider->
            checkNotNull(provider)
            ClientSlot(ApiTransport{request->
                check(provider.accessToken()!=null)
                check(request==navigationUnreadCountRequest())
                when(calls.incrementAndGet()){
                    1->ApiResponse(200,"44")
                    2->ApiResponse(200,"7")
                    3->{heldEntered.complete(Unit);heldRelease.await();ApiResponse(200,"99")}
                    4->ApiResponse(200,"3")
                    5->ApiResponse(200,"2")
                    else->error("Unexpected unread count read")
                }
            },{})
        }
        fun admit()=runBlocking{withContext(Dispatchers.Main.immediate){
            account.login("fixture@example.invalid","Synthetic-password1")
            val start=journey.value.beginRefresh(a)
            journey.value=start.finishRefresh(start.generation,graph.refresh(a)).select(Tab.CHAT)
            check(journey.value.member!=null)
        }}
        fun replace()=runBlocking{withContext(Dispatchers.Main.immediate){
            val old=journey.value.member
            journey.value=journey.value.clear();graph.invalidate()
            flow.value=MutableStateFlow<Any?>(null)
            val start=journey.value.beginRefresh(a)
            journey.value=start.finishRefresh(start.generation,graph.refresh(a)).select(Tab.CHAT)
            check(journey.value.member!=null && journey.value.member!==old)
        }}
        fun close()=runBlocking{withContext(Dispatchers.Main.immediate){
            heldRelease.complete(Unit);journey.value=journey.value.clear();graph.close()
        }}
    }
    private fun badge(value:String):SemanticsMatcher = hasTestTag("host-tab-CHAT") and
        SemanticsMatcher.expectValue(SemanticsProperties.StateDescription,value)
    private fun waitBadge(value:String){
        ui.waitUntil(6000){ui.onAllNodes(badge(value)).fetchSemanticsNodes().size==1}
        ui.onNode(badge(value)).assertIsDisplayed()
    }
    @Test fun mountedSameTabBadgeReadsAuthoritativeCountAndRetiresOldSignal(){
        val f=Fixture();f.admit()
        try{
            ui.setContent{
                HypouTheme{
                    val now=f.journey.value;val member=now.member
                    if(member==null)Text("Sem sessão")else{
                        val count=rememberNavigationUnreadBadge(f.graph,member,now.tab,now.routeGeneration,f.refresh.longValue,
                            f.flow.value,{f.journey.value},{f.refresh.longValue})
                        HypouScaffold(now.tab,onTab={tab->f.journey.value=f.journey.value.select(tab)},chatCount=count){
                            Text(now.tab.label)
                        }
                    }
                }
            }
            waitBadge("44 mensagens não lidas")
            ui.runOnIdle{assertEquals(1,f.calls.get());assertEquals(Tab.CHAT,f.journey.value.tab);f.flow.value.value=Any()}
            waitBadge("7 mensagens não lidas")
            ui.runOnIdle{assertEquals(2,f.calls.get());assertEquals(Tab.CHAT,f.journey.value.tab);f.flow.value.value=Any()}
            ui.waitUntil(6000){f.heldEntered.isCompleted}
            // The same selected tab receives a newer invalidation before the
            // held response completes. Only its authoritative count may appear.
            ui.runOnIdle{f.flow.value.value=Any()}
            waitBadge("3 mensagens não lidas")
            f.heldRelease.complete(Unit);ui.waitForIdle()
            ui.onNode(badge("99 mensagens não lidas")).assertDoesNotExist()
            ui.onNode(badge("3 mensagens não lidas")).assertIsDisplayed()
            val old=f.flow.value
            f.replace();waitBadge("2 mensagens não lidas")
            ui.runOnIdle{old.value=Any()}
            ui.waitForIdle();ui.runOnIdle{assertEquals(5,f.calls.get())}
            ui.onNode(badge("2 mensagens não lidas")).assertIsDisplayed()
        }finally{f.close()}
    }
}
