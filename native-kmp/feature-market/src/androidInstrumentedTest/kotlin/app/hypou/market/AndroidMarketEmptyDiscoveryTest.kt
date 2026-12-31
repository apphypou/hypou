package app.hypou.market

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.*
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Scoped read-only proposal fixtures; no backend, media or external action. */
class AndroidMarketEmptyDiscoveryTest {
    @get:Rule val ui=createComposeRule()
    private fun id(n:Int)="00000000-0000-4000-8000-"+n.toString().padStart(12,'0')
    private class Port:MarketRepository by MarketFixture(),MarketPages {
        val pageReads=AtomicInteger();val writes=AtomicInteger();val returned=AtomicInteger()
        private val replies=java.util.concurrent.ConcurrentLinkedQueue<Pair<MarketScope,CompletableDeferred<MarketTradePage>>>()
        @Volatile var holdAcrossCancellation=false
        fun reply(scope:MarketScope)=CompletableDeferred<MarketTradePage>().also{replies.add(scope to it)}
        override suspend fun tradePage(before:MarketCursor?,scope:MarketScope):MarketTradePage{
            check(before==null);pageReads.incrementAndGet()
            val (expected,gate)=checkNotNull(replies.poll());check(expected==scope)
            if(holdAcrossCancellation)return withContext(NonCancellable){gate.await().also{returned.incrementAndGet()}}
            return gate.await().also{returned.incrementAndGet()}
        }
        override suspend fun listings()=emptyList<MarketListing>()
        override suspend fun wishes()=emptyList<MarketWish>()
        override suspend fun trades():List<MarketTrade> =error("Do not read full list")
        override suspend fun price(listing:MarketListing):MarketPriceReview{writes.incrementAndGet();error("No price")}
        override suspend fun save(listing:MarketListing):MarketModeration{writes.incrementAndGet();error("No save")}
        override suspend fun saveWish(wish:MarketWish){writes.incrementAndGet();error("No wish")}
        override suspend fun submit(offer:MarketOffer):String{writes.incrementAndGet();error("No submit")}
        override suspend fun act(action:MarketAction,trade:MarketTrade){writes.incrementAndGet();error("No trade action")}
    }
    private val empty=MarketTradePage(emptyList(),null)
    private fun mount(p:Port,opened:AtomicInteger){ui.setContent{MaterialTheme{
        CompositionLocalProvider(LocalMarketEmptyDiscovery provides {opened.incrementAndGet();Unit}){
            MarketScreen(p,{_,_->error("No media stage")})
        }
    }}}
    private fun calls(p:Port,n:Int){ui.waitUntil(5_000){p.pageReads.get()==n};ui.waitForIdle()}
    private fun show(text:String){ui.onNodeWithTag("market.root").performScrollToNode(hasText(text));ui.onNodeWithText(text).assertExists()}
    private fun click(text:String){show(text);ui.onNodeWithText(text).performClick()}
    private fun filter(text:String){ui.onNodeWithTag("market.root").performScrollToIndex(0);ui.onNodeWithText(text).performScrollTo().performClick()}
    private fun cta(){ui.onNodeWithTag("market.root").performScrollToNode(hasTestTag("market.empty.explore"));ui.onNodeWithTag("market.empty.explore").assertIsDisplayed()}
    private fun noCta(){ui.onNodeWithTag("market.root").performScrollToIndex(0);ui.onNodeWithTag("market.empty.explore").assertDoesNotExist()}
    @Test fun explicitDiscoveryOnlyOnFinalFreshActiveEmptyNeverPartialTerminalOrFailed(){
        val p=Port();val opened=AtomicInteger();val received=p.reply(MarketScope.RECEIVED)
        val sent=p.reply(MarketScope.SENT);val cancelled=p.reply(MarketScope.CANCELLED);val completed=p.reply(MarketScope.COMPLETED)
        val invalid=p.reply(MarketScope.ALL);val retry=p.reply(MarketScope.ALL)
        try{
            mount(p,opened);calls(p,1);noCta()
            received.complete(empty);show("Nenhuma proposta nesta aba.");cta()
            val stale=checkNotNull(ui.onNodeWithTag("market.empty.explore").fetchSemanticsNode().config[SemanticsActions.OnClick].action)
            assertEquals(0,opened.get());ui.onNodeWithTag("market.empty.explore").performClick();assertEquals(1,opened.get())
            click("Criar anúncio");ui.onNodeWithTag("market.root").assertDoesNotExist()
            val name=hasSetTextAction() and hasText("Nome")
            ui.onNode(hasScrollToIndexAction()).performScrollToNode(name)
            ui.onNode(name).performTextReplacement("Rascunho local")
            ui.runOnIdle{stale.invoke()}
            assertEquals(1,opened.get());ui.onNode(name).assertTextContains("Rascunho local")
            ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Voltar"))
            ui.onNodeWithText("Voltar").performClick()
            ui.onNodeWithText("Descartar alterações?").assertExists()
            ui.onNodeWithText("Descartar").performClick();cta()
            filter("Enviadas");calls(p,2);noCta()
            val rows=(70 downTo 41).map{MarketTrade(id(it),"Sintética "+it,"proposal",true)}
            sent.complete(MarketTradePage(rows,MarketCursor("2026-12-29T09:00:00Z",rows.last().id)))
            show("Sintética 70");noCta()
            filter("Canceladas");calls(p,3);cancelled.complete(empty);show("Nenhuma proposta nesta aba.");noCta()
            filter("Concluídas");calls(p,4);completed.complete(empty);show("Nenhuma proposta nesta aba.");noCta()
            filter("Todas");calls(p,5)
            invalid.complete(MarketTradePage(emptyList(),MarketCursor("2026-12-29T08:00:00Z",id(999))))
            show("Não foi possível carregar as propostas.");noCta()
            click("Tentar propostas novamente");calls(p,6);retry.complete(empty);show("Nenhuma proposta nesta aba.");cta()
            assertEquals(1,opened.get());assertEquals(0,p.writes.get())
        }finally{listOf(received,sent,cancelled,completed,invalid,retry).forEach{it.complete(empty)}}
    }
    @Test fun lateEmptyPreviousScopeNeverCreatesDiscoveryForCurrentNonempty(){
        val p=Port();val opened=AtomicInteger();p.holdAcrossCancellation=true
        val old=p.reply(MarketScope.RECEIVED);val current=p.reply(MarketScope.SENT)
        try{
            mount(p,opened);calls(p,1);noCta()
            filter("Enviadas");calls(p,2)
            current.complete(MarketTradePage(listOf(MarketTrade(id(100),"Enviada agora","proposal",true)),null))
            show("Enviada agora");noCta()
            old.complete(empty);ui.waitUntil(5_000){p.returned.get()==2};ui.waitForIdle()
            show("Enviada agora");noCta();assertEquals(0,opened.get());assertEquals(0,p.writes.get())
        }finally{old.complete(empty);current.complete(empty)}
    }
    @Test fun closedOfferWithHostRetainedHintDoesNotShowDeadDiscovery(){
        val target=id(201);val seller=id(202);val buyer=id(203)
        val closed=AtomicInteger();val writes=AtomicInteger()
        val source=object:MarketRepository by MarketFixture(),MarketProposals{
            override suspend fun trades()=emptyList<MarketTrade>()
            override suspend fun listings()=emptyList<MarketListing>()
            override suspend fun wishes()=emptyList<MarketWish>()
            override suspend fun proposalContext(targetID:String):MarketProposalContext{
                check(targetID==target)
                return MarketProposalContext(buyer,MarketTarget(target,seller,"Livro",2000,0,0),emptyList(),true)
            }
            override suspend fun confirmProposal(context:MarketProposalContext,offer:MarketOffer):String{
                writes.incrementAndGet();error("No proposal expected")
            }
        }
        ui.setContent{MaterialTheme{
            // This is the host's actual null-provider contract for a retained
            // offer route, independently checked by HostRouteJourneyTest.
            CompositionLocalProvider(LocalMarketEmptyDiscovery provides null){
                MarketScreen(source,{_,_->error("No media stage")},offerTarget=target,expectedSeller=seller,
                    onOfferLifecycle={item,event->
                        check(item==target && event==MarketOfferLifecycle.CLOSED)
                        closed.incrementAndGet();true
                    })
            }
        }}
        ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Voltar"))
        ui.onNodeWithText("Voltar").performClick()
        show("Nenhuma proposta nesta aba.");noCta()
        assertEquals(1,closed.get());assertEquals(0,writes.get())
    }

}
