package app.hypou.market

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.junit.Rule
import org.junit.Test

/** Exact scoped first/next-page rendering with inert synthetic Market reads only. */
class AndroidTradePaginationTest {
    @get:Rule val ui=createComposeRule()
    private fun id(n:Int)="00000000-0000-4000-8000-"+n.toString().padStart(12,'0')
    private fun trade(n:Int,sideA:Boolean=false,status:String="proposal")=
        MarketTrade(id(n),"Proposta sintética "+n,status,sideA)
    private val first=(100 downTo 71).map{trade(it)}
    private val cursor=MarketCursor("2026-12-29T09:00:00Z",first.last().id)
    private inner class Port(private val received:List<MarketTrade> = first):MarketRepository by MarketFixture(),MarketPages,MarketTradeDetailsSource {
        val calls=mutableListOf<Pair<MarketCursor?,MarketScope>>()
        @Volatile var pageReads=0
        @Volatile var fullReads=0
        @Volatile var returnedHeld=false
        var held:CompletableDeferred<Unit>?=null
        var failMore=false
        var malformedMore=false
        var nonProgressMore=false
        var writes=0
        var current=received.first()
        override suspend fun listings()=emptyList<MarketListing>()
        override suspend fun wishes()=emptyList<MarketWish>()
        override suspend fun tradePage(before:MarketCursor?,scope:MarketScope):MarketTradePage {
            calls+=before to scope;pageReads++
            if(scope==MarketScope.RECEIVED && before==null){
                held?.let{withContext(NonCancellable){it.await();returnedHeld=true}}
                val rows=received.map{if(it.id==current.id)current else it}
                return MarketTradePage(rows,if(rows.size==30)cursor else null)
            }
            if(scope==MarketScope.RECEIVED && before==cursor){
                if(failMore)error("Unavailable append")
                if(malformedMore)return MarketTradePage(listOf(first.first()),null)
                if(nonProgressMore){
                    val rows=(999 downTo 970).map{trade(it)}
                    return MarketTradePage(rows,MarketCursor("2026-12-29T09:00:01Z",rows.last().id))
                }
                return MarketTradePage(listOf(trade(70),trade(69)),null)
            }
            check(before==null && scope==MarketScope.SENT)
            return MarketTradePage(listOf(trade(200,sideA=true)),null)
        }
        override suspend fun trades():List<MarketTrade>{fullReads++;return listOf(current)}
        override suspend fun tradeDetail(id:String):MarketTradeDetail {
            check(id==current.id)
            return MarketTradeDetail(id,current.status,emptyList(),emptyList(),0,0,0,current.mineConfirmed,current.otherConfirmed,null)
        }
        override suspend fun act(action:MarketAction,trade:MarketTrade){
            check(action==MarketAction.ACCEPT && trade==current)
            writes++;current=current.copy(status="accepted")
        }
    }
    private fun mount(p:Port){ui.setContent{MaterialTheme{MarketScreen(p,{_,_->},fixture=true)}}}
    private fun show(text:String){
        ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(text))
        ui.onNodeWithText(text).assertExists()
    }
    private fun click(text:String){show(text);ui.onNodeWithText(text).performClick()}
    private fun more(){
        ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag("market.trade.more"))
        ui.onNodeWithTag("market.trade.more").performClick()
    }
    @Test fun firstPageAndManualAppendFailureRetryKeepExactScopedRows(){
        val p=Port();mount(p);show("Proposta sintética 100")
        ui.runOnIdle{check(p.calls==listOf(null to MarketScope.RECEIVED) && p.fullReads==0);p.failMore=true}
        more()
        show("Não foi possível carregar mais propostas. A lista anterior foi mantida.")
        show("Proposta sintética 100")
        ui.runOnIdle{check(p.calls.last()==(cursor to MarketScope.RECEIVED));p.failMore=false;p.malformedMore=true}
        more()
        show("Não foi possível carregar mais propostas. A lista anterior foi mantida.")
        ui.runOnIdle{p.malformedMore=false;p.nonProgressMore=true}
        more()
        show("Não foi possível carregar mais propostas. A lista anterior foi mantida.")
        ui.runOnIdle{p.nonProgressMore=false}
        more()
        show("Proposta sintética 69")
        show("Proposta sintética 100")
        ui.runOnIdle{check(p.calls==listOf(null to MarketScope.RECEIVED,cursor to MarketScope.RECEIVED,
            cursor to MarketScope.RECEIVED,cursor to MarketScope.RECEIVED,cursor to MarketScope.RECEIVED) && p.fullReads==0 && p.writes==0)}
        click("Enviadas")
        show("Proposta sintética 200")
        ui.onNodeWithText("Proposta sintética 100").assertDoesNotExist()
        ui.runOnIdle{check(p.calls.last()==(null to MarketScope.SENT) && p.fullReads==0)}
    }
    @Test fun delayedPreviousScopeCannotReplaceNewScope(){
        val p=Port();val hold=CompletableDeferred<Unit>();p.held=hold
        mount(p)
        try{
            ui.waitUntil(timeoutMillis=5_000L){p.pageReads==1}
            click("Enviadas")
            show("Proposta sintética 200")
            hold.complete(Unit);ui.waitUntil(timeoutMillis=5_000L){p.returnedHeld}
            ui.waitForIdle()
            show("Proposta sintética 200")
            ui.onNodeWithText("Proposta sintética 100").assertDoesNotExist()
            ui.runOnIdle{check(p.calls==listOf(null to MarketScope.RECEIVED,null to MarketScope.SENT) && p.fullReads==0 && p.writes==0)}
        }finally{hold.complete(Unit)}
    }
    @Test fun delayedPreviousOwnerCannotPublishIntoReplacement(){
        val old=Port(listOf(trade(300)));val hold=CompletableDeferred<Unit>();old.held=hold
        val replacement=Port(listOf(trade(400)));val active=mutableStateOf(old)
        ui.setContent{MaterialTheme{MarketScreen(active.value,{_,_->},fixture=true)}}
        try{
            ui.waitUntil(timeoutMillis=5_000L){old.pageReads==1}
            ui.runOnIdle{active.value=replacement}
            show("Proposta sintética 400")
            hold.complete(Unit);ui.waitUntil(timeoutMillis=5_000L){old.returnedHeld}
            ui.waitForIdle()
            show("Proposta sintética 400")
            ui.onNodeWithText("Proposta sintética 300").assertDoesNotExist()
            ui.runOnIdle{check(old.fullReads==0 && replacement.fullReads==0 && old.writes==0 && replacement.writes==0)}
        }finally{hold.complete(Unit)}
    }
    @Test fun pagedDetailStillUsesFreshFullReadOnlyForExplicitActionAndReceipt(){
        val p=Port(listOf(trade(500)));mount(p);click("Ver detalhes")
        ui.onNodeWithText("Detalhes da proposta").assertExists()
        ui.runOnIdle{check(p.pageReads==1 && p.fullReads==0 && p.writes==0)}
        click("Aceitar proposta")
        ui.runOnIdle{check(p.fullReads==0 && p.writes==0)}
        ui.onNodeWithText("Confirmar").performClick()
        ui.onNodeWithText("Negociação aceita").assertExists()
        ui.runOnIdle{check(p.fullReads==2 && p.writes==1)}
        click("Voltar")
        show("Proposta sintética 500")
        ui.runOnIdle{check(p.pageReads==2 && p.fullReads==2 && p.writes==1 && p.calls.all{it==(null to MarketScope.RECEIVED)})}
    }
}
