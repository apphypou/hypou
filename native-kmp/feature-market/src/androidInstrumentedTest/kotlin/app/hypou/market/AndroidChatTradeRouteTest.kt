package app.hypou.market

import app.hypou.shared.*
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

/** Synthetic owner-scoped read tests only. No account, provider or external network. */
class AndroidChatTradeRouteTest {
    @get:Rule val ui=createAndroidComposeRule<ComponentActivity>()
    private val owner="00000000-0000-4000-8000-000000000001"
    private val peer="00000000-0000-4000-8000-000000000002"
    private val thread="00000000-0000-4000-8000-000000000003"
    private val match="00000000-0000-4000-8000-000000000004"
    private val other="00000000-0000-4000-8000-000000000005"
    private fun json(status:String="accepted",a:String=owner,b:String=peer,id:String=thread,foreign:String=match,nested:String=match)=
        """[{"id":"$id","match_id":"$foreign","matches":{"id":"$nested","user_a_id":"$a","user_b_id":"$b","status":"$status"}}]"""
    private fun verify(q:ApiRequest){
        assertEquals("GET",q.method);assertTrue(q.authenticated);assertEquals(listOf("rest","v1","conversations"),q.path)
        assertEquals(mapOf("select" to "id,match_id,matches:match_id(id,user_a_id,user_b_id,status)","id" to "eq.$thread","limit" to "2"),q.query)
    }
    @Test fun exactFkCurrentOwnerAndKnownConversationStatusRequired()=runBlocking {
        for(status in listOf("accepted","completed","cancelled","rejected")){
            val resolver=MarketConversationTradeResolver(owner,ApiTransport{q->verify(q);ApiResponse(200,json(status))}){}
            val r=requireNotNull(resolver.resolve(thread){true});assertEquals(owner,r.owner);assertEquals(thread,r.conversation);assertEquals(match,r.match)
        }
        val valid=json()
        val invalid=listOf("[]",json("proposal"),json("unknown"),json(a=peer,b=other),json(a=owner,b=owner),
            json(id=other),json(nested=other),valid.replace("\"match_id\":\"$match\"","\"match_id\":123"),
            "[\"not a row\"]","["+valid.removeSurrounding("[","]")+","+valid.removeSurrounding("[","]")+"]")
        for(body in invalid){
            val r=MarketConversationTradeResolver(owner,ApiTransport{q->verify(q);ApiResponse(200,body)}){}
            assertNull(r.resolve(thread){true})
        }
        val blocked=MarketConversationTradeResolver(owner,ApiTransport{q->verify(q);ApiResponse(403,"")}){}
        assertNull(blocked.resolve(thread){true})
    }
    @Test fun staleRouteOrRetiredOwnerCannotReturnNavigationReceipt()=runBlocking {
        val entered=CompletableDeferred<Unit>();val release=CompletableDeferred<Unit>();var current=true;var owned=true
        val resolver=MarketConversationTradeResolver(owner,ApiTransport{q->verify(q);entered.complete(Unit);release.await();ApiResponse(200,json())}){check(owned)}
        val result=async(start=CoroutineStart.UNDISPATCHED){runCatching{resolver.resolve(thread){current}}}
        entered.await();current=false;release.complete(Unit)
        assertTrue(result.await().exceptionOrNull() is CancellationException)
        current=true;owned=false
        assertTrue(runCatching{resolver.resolve(thread){current}}.isFailure)
    }
    @Test fun onlyExplicitTapCanOpenAndLeavingEntryDropsDelayedReceipt(){
        val calls=AtomicInteger();val first=CompletableDeferred<Unit>()
        val resolver=MarketConversationTradeResolver(owner,ApiTransport{q->verify(q);if(calls.incrementAndGet()==1)first.await();ApiResponse(200,json())}){}
        var mounted by mutableStateOf(true);val receipts=mutableListOf<MarketChatTradeRoute>()
        ui.setContent{MaterialTheme{if(mounted)MarketChatTradeEntry(resolver,thread,{mounted}){receipts+=it}}}
        ui.runOnIdle{assertEquals(0,calls.get());assertTrue(receipts.isEmpty())}
        ui.onNodeWithTag("comms.trade.open").performClick()
        ui.waitUntil(6000){calls.get()==1}
        ui.runOnIdle{mounted=false};first.complete(Unit);ui.waitForIdle()
        ui.runOnIdle{assertTrue(receipts.isEmpty());mounted=true}
        ui.onNodeWithTag("comms.trade.open").performClick()
        ui.waitUntil(6000){receipts.isNotEmpty()}
        ui.runOnIdle{assertEquals(2,calls.get());assertEquals(match,receipts.single().match)}
    }
    @Test fun chatContractUsesFreshExistingDetailAndCannotMutateOnEntryOrBack(){
        var reads=0;var actions=0;var backs=0
        val service=object:MarketRepository by MarketFixture(),MarketTradeDetailsSource {
            override suspend fun trades()=listOf(MarketTrade(match,"Livro ↔ Mesa","accepted",true,false,true))
            override suspend fun tradeDetail(id:String):MarketTradeDetail {
                assertEquals(match,id);reads++
                return MarketTradeDetail(match,"accepted",listOf(MarketContractLine("Livro",1,2000,false)),
                    listOf(MarketContractLine("Mesa",1,2000,false)),0,0,0,false,true,null)
            }
            override suspend fun act(action:MarketAction,trade:MarketTrade){actions++}
        }
        ui.setContent{MaterialTheme{MarketChatTradeContent(service,match,onBack={backs++})}}
        ui.onNodeWithText("Negociação aceita").assertIsDisplayed()
        ui.runOnIdle{assertEquals(1,reads);assertEquals(0,actions)}
        ui.onNodeWithText("Voltar").performClick()
        ui.runOnIdle{assertEquals(1,backs);assertEquals(0,actions)}
    }
}
