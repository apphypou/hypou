package app.hypou.market

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.assertEquals

/** Independent section failures, explicit read-only retries and owner-composition
 * retirement. All data and reads are local fixtures; no backend or provider. */
class AndroidMarketIndependentSectionsTest {
    @get:Rule val ui=createComposeRule()
    private fun id(n:Int)="00000000-0000-4000-8000-"+n.toString().padStart(12,'0')
    private fun listing(name:String)=MarketListing(id(1),name,"Descrição","Livros","used","Cidade",1000,1,
        listOf(MarketPhoto(id(2),true,0)),false,editing=true)
    private fun trade(name:String)=MarketTrade(id(3),name,"proposal",false)
    private fun wish(name:String)=MarketWish(id(4),name)
    private class Source(private val item:MarketListing,private val negotiation:MarketTrade,
        private val desired:MarketWish):MarketRepository by MarketFixture(){
        val listingsRead=AtomicInteger();val tradesRead=AtomicInteger();val wishesRead=AtomicInteger();val writes=AtomicInteger()
        @Volatile var failListings=false
        @Volatile var failTrades=false
        @Volatile var failWishes=false
        @Volatile var heldListings:CompletableDeferred<Unit>?=null
        @Volatile var heldTrades:CompletableDeferred<Unit>?=null
        @Volatile var holdAcrossCancellation=false
        @Volatile var heldTradesReturned=false
        override suspend fun listings():List<MarketListing>{
            listingsRead.incrementAndGet()
            heldListings?.let{if(holdAcrossCancellation)withContext(NonCancellable){it.await()}else it.await()}
            check(!failListings){"Fixture listings unavailable"}
            return listOf(item)
        }
        override suspend fun trades():List<MarketTrade>{
            tradesRead.incrementAndGet()
            heldTrades?.let{if(holdAcrossCancellation)withContext(NonCancellable){it.await();heldTradesReturned=true}else it.await()}
            check(!failTrades){"Fixture trades unavailable"}
            return listOf(negotiation)
        }
        override suspend fun wishes():List<MarketWish>{
            wishesRead.incrementAndGet();check(!failWishes){"Fixture wishes unavailable"}
            return listOf(desired)
        }
        override suspend fun price(listing:MarketListing):MarketPriceReview {writes.incrementAndGet();error("No price")}
        override suspend fun save(listing:MarketListing):MarketModeration {writes.incrementAndGet();error("No save")}
        override suspend fun saveWish(wish:MarketWish){writes.incrementAndGet();error("No wish write")}
        override suspend fun submit(offer:MarketOffer):String{writes.incrementAndGet();error("No offer")}
        override suspend fun act(action:MarketAction,trade:MarketTrade){writes.incrementAndGet();error("No trade action")}
        fun counts()=listOf(listingsRead.get(),tradesRead.get(),wishesRead.get(),writes.get())
    }
    private fun source(label:String)=Source(listing("Anúncio $label"),trade("Proposta $label"),wish("Desejo $label"))
    private fun show(s:Source){ui.setContent{MaterialTheme{MarketScreen(s,{_,_->error("No stage")},fixture=true)}}}
    private fun scroll(text:String):SemanticsNodeInteraction {
        ui.onNodeWithTag("market.root").performScrollToNode(hasText(text))
        return ui.onNodeWithText(text)
    }
    private fun counts(s:Source,expected:List<Int>){ui.waitUntil(5000){s.counts()==expected};ui.waitForIdle();assertEquals(expected,s.counts())}

    @Test fun heldListingDoesNotBlockTradeOrWishAndRetryOnlyReadsListings(){
        val s=source("A");val gate=CompletableDeferred<Unit>()
        s.heldListings=gate;s.failListings=true
        try{
            show(s)
            counts(s,listOf(1,1,1,0))
            scroll("Proposta A").assertIsDisplayed()
            scroll("Carregando anúncios…").assertIsDisplayed()
            ui.onNodeWithText("Nenhum anúncio cadastrado.").assertDoesNotExist()
            scroll("Desejo A").assertIsDisplayed()
            gate.complete(Unit)
            ui.waitForIdle()
            scroll("Não foi possível carregar os anúncios.").assertIsDisplayed()
            ui.onNodeWithText("Nenhum anúncio cadastrado.").assertDoesNotExist()
            s.failListings=false
            scroll("Tentar anúncios novamente").performClick()
            counts(s,listOf(2,1,1,0))
            scroll("Anúncio A · Editar").assertIsEnabled()
            scroll("Proposta A").assertIsDisplayed()
            scroll("Desejo A").assertIsDisplayed()
        }finally{gate.complete(Unit)}
    }

    @Test fun tradeAndWishFailureStayIndependentAndEachRetryReadsOnlyItsScope(){
        val s=source("B");s.failTrades=true;s.failWishes=true
        show(s);counts(s,listOf(1,1,1,0))
        scroll("Não foi possível carregar as propostas.").assertIsDisplayed()
        ui.onNodeWithText("Nenhuma proposta nesta aba.").assertDoesNotExist()
        scroll("Anúncio B · Editar").assertIsEnabled()
        scroll("Não foi possível carregar os desejos.").assertIsDisplayed()
        ui.onNodeWithText("Nenhum desejo cadastrado.").assertDoesNotExist()
        s.failTrades=false
        scroll("Tentar propostas novamente").performClick()
        counts(s,listOf(1,2,1,0))
        scroll("Proposta B").assertIsDisplayed()
        scroll("Aceitar proposta").assertIsEnabled()
        scroll("Não foi possível carregar os desejos.").assertIsDisplayed()
        s.failWishes=false
        scroll("Tentar desejos novamente").performClick()
        counts(s,listOf(1,2,2,0))
        scroll("Desejo B").assertIsEnabled()
    }

    @Test fun failedRefreshRetainsLastConfirmedRowsWithoutStaleMutationControls(){
        val s=source("C");show(s);counts(s,listOf(1,1,1,0))
        scroll("Aceitar proposta").assertIsEnabled()
        scroll("Anúncio C · Editar").assertIsEnabled()
        scroll("Desejo C").assertIsEnabled()
        s.failTrades=true;s.failListings=true;s.failWishes=true
        scroll("Atualizar").performClick()
        counts(s,listOf(2,2,2,0))
        scroll("Proposta C").assertIsDisplayed()
        scroll("Atualize a proposta antes de agir novamente.").assertIsDisplayed()
        ui.onNodeWithText("Aceitar proposta").assertDoesNotExist()
        scroll("Anúncio C · Editar").assertIsNotEnabled()
        scroll("Desejo C").assertIsNotEnabled()
        s.failTrades=false
        scroll("Tentar propostas novamente").performClick()
        counts(s,listOf(2,3,2,0))
        scroll("Aceitar proposta").assertIsEnabled()
        scroll("Anúncio C · Editar").assertIsNotEnabled()
        scroll("Desejo C").assertIsNotEnabled()
    }

    @Test fun retiredOwnerLateReadCannotReplaceNewOwnersIndependentRows(){
        val old=source("antigo");val gate=CompletableDeferred<Unit>()
        old.heldTrades=gate;old.holdAcrossCancellation=true
        val new=source("novo");val active=mutableStateOf(old)
        try{
            ui.setContent{MaterialTheme{MarketScreen(active.value,{_,_->error("No stage")},fixture=true)}}
            counts(old,listOf(1,1,1,0));scroll("Carregando propostas…").assertIsDisplayed()
            ui.runOnIdle{active.value=new}
            counts(new,listOf(1,1,1,0))
            scroll("Proposta novo").assertIsDisplayed()
            gate.complete(Unit)
            ui.waitUntil(5000){old.heldTradesReturned}
            ui.waitForIdle()
            scroll("Proposta novo").assertIsDisplayed()
            ui.onNodeWithText("Proposta antigo").assertDoesNotExist()
            scroll("Anúncio novo · Editar").assertIsEnabled()
            scroll("Desejo novo").assertIsEnabled()
            assertEquals(listOf(1,1,1,0),old.counts())
            assertEquals(listOf(1,1,1,0),new.counts())
        }finally{gate.complete(Unit)}
    }
    @Test fun genuineEmptySectionsHaveEmptyLabelsNotFailureOrRetry(){
        val s=object:MarketRepository by MarketFixture(){
            override suspend fun trades():List<MarketTrade> = emptyList()
            override suspend fun listings():List<MarketListing> = emptyList()
            override suspend fun wishes():List<MarketWish> = emptyList()
        }
        ui.setContent{MaterialTheme{MarketScreen(s,{_,_->error("No stage")},fixture=true)}}
        scroll("Nenhuma proposta nesta aba.").assertIsDisplayed()
        ui.onNodeWithText("Tentar propostas novamente").assertDoesNotExist()
        scroll("Nenhum anúncio cadastrado.").assertIsDisplayed()
        ui.onNodeWithText("Tentar anúncios novamente").assertDoesNotExist()
        scroll("Nenhum desejo cadastrado.").assertIsDisplayed()
        ui.onNodeWithText("Tentar desejos novamente").assertDoesNotExist()
    }

}
