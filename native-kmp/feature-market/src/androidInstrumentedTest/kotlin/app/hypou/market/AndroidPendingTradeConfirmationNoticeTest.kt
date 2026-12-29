package app.hypou.market

import app.hypou.shared.ApiRequest
import app.hypou.shared.ApiResponse
import app.hypou.shared.ApiTransport
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CompletableDeferred
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull

class AndroidPendingTradeConfirmationNoticeTest {
    @get:Rule val ui=createComposeRule()
    private fun id(n:Int)="00000000-0000-4000-8000-"+n.toString().padStart(12,'0')
    private val owner=id(1);private val peer=id(2);private val match=id(3);private val thread=id(4)
    private val list="""[{"id":"$match","created_at":"2026-12-29T18:00:00Z","status":"accepted","user_a_id":"$owner","user_b_id":"$peer","confirmed_by_a":false,"confirmed_by_b":true}]"""
    private val detail="""[{"id":"$thread","match_id":"$match","matches":{"id":"$match","status":"accepted","user_a_id":"$owner","user_b_id":"$peer","confirmed_by_a":false,"confirmed_by_b":true}}]"""
    private class Sink(private val response:suspend (ApiRequest)->ApiResponse):ApiTransport {
        val reads=AtomicInteger(0);val opens=AtomicInteger(0)
        override suspend fun execute(request:ApiRequest):ApiResponse {
            assertEquals("GET",request.method)
            when(request.path){
                listOf("rest","v1","matches")->reads.incrementAndGet()
                listOf("rest","v1","conversations")->opens.incrementAndGet()
                else->error("Unexpected route")
            }
            return response(request)
        }
    }
    private fun awaitNotice(){ui.waitUntil(5000){ui.onAllNodesWithTag("market.pending-trade.notice").fetchSemanticsNodes().isNotEmpty()}}

    @Test fun noticeExplicitOpenUsesOnlyFreshReadAndNoConfirmationControl() {
        val sink=Sink{if(it.path.last()=="matches")ApiResponse(200,list)else ApiResponse(200,detail)}
        val reader=PendingTradeConfirmationNoticeReader(owner,sink){}
        val opened=AtomicReference<MarketChatTradeRoute?>(null)
        ui.setContent{MaterialTheme{
            PendingTradeConfirmationNoticeCard(reader,1,0,true,{true}){opened.set(it)}
        }}
        awaitNotice()
        ui.onNodeWithText("A outra pessoa confirmou a entrega").assertIsDisplayed()
        ui.onNodeWithText("Confirmar",substring=false).assertDoesNotExist()
        ui.onNodeWithText("Cancelar negociação",substring=false).assertDoesNotExist()
        assertEquals(1,sink.reads.get());assertEquals(0,sink.opens.get());assertNull(opened.get())
        ui.onNodeWithTag("market.pending-trade.open").performClick()
        ui.waitUntil(5000){opened.get()!=null}
        val route=checkNotNull(opened.get())
        assertEquals(owner,route.owner);assertEquals(match,route.match);assertEquals(thread,route.conversation)
        assertEquals(1,sink.reads.get());assertEquals(1,sink.opens.get())
    }

    @Test fun ineligibleSurfaceNeverReadsAndDismissalStaysOwnerSessionLocal() {
        val sink=Sink{ApiResponse(200,list)}
        val reader=PendingTradeConfirmationNoticeReader(owner,sink){}
        val eligible=mutableStateOf(false);val generation=mutableStateOf(1L);val mounted=mutableStateOf(true)
        ui.setContent{MaterialTheme{
            if(mounted.value)PendingTradeConfirmationNoticeCard(reader,generation.value,0,eligible.value,{eligible.value}){
                error("No explicit open")
            }
        }}
        ui.waitForIdle()
        ui.onNodeWithTag("market.pending-trade.notice").assertDoesNotExist()
        assertEquals(0,sink.reads.get())
        ui.runOnIdle{eligible.value=true;generation.value++}
        awaitNotice()
        ui.onNodeWithTag("market.pending-trade.dismiss").performClick()
        ui.onNodeWithTag("market.pending-trade.notice").assertDoesNotExist()
        assertEquals(0,sink.opens.get())
        // Actual nested surface unmount/remount, not merely a new route key.
        ui.runOnIdle{mounted.value=false;generation.value++}
        ui.waitForIdle()
        ui.runOnIdle{mounted.value=true}
        ui.waitUntil(5000){sink.reads.get()>=2};ui.waitForIdle()
        ui.onNodeWithTag("market.pending-trade.notice").assertDoesNotExist()
        assertEquals(0,sink.opens.get())
    }

    @Test fun routeRetiredDuringOpenDropsFreshReceiptAndRemovesNotice() {
        val started=CompletableDeferred<Unit>();val release=CompletableDeferred<Unit>();val finished=CompletableDeferred<Unit>()
        val sink=Sink{request->
            if(request.path.last()=="matches")ApiResponse(200,list)
            else{
                started.complete(Unit)
                try{release.await();ApiResponse(200,detail)}finally{finished.complete(Unit)}
            }
        }
        val reader=PendingTradeConfirmationNoticeReader(owner,sink){}
        val eligible=mutableStateOf(true);val generation=mutableStateOf(1L)
        val opened=AtomicReference<MarketChatTradeRoute?>(null)
        ui.setContent{MaterialTheme{
            PendingTradeConfirmationNoticeCard(reader,generation.value,0,eligible.value,{eligible.value}){opened.set(it)}
        }}
        awaitNotice()
        ui.onNodeWithTag("market.pending-trade.open").performClick()
        ui.waitUntil(5000){started.isCompleted}
        ui.runOnIdle{eligible.value=false;generation.value++}
        release.complete(Unit)
        ui.waitUntil(5000){finished.isCompleted};ui.waitForIdle()
        ui.onNodeWithTag("market.pending-trade.notice").assertDoesNotExist()
        assertNull(opened.get());assertEquals(1,sink.opens.get())
    }
}
