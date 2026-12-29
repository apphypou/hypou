package app.hypou.market

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Synthetic owner snapshots only: no storage, network, account or provider. */
class AndroidOwnerListingStockTest {
    @get:Rule val ui=createAndroidComposeRule<ComponentActivity>()
    private val id="11111111-1111-4111-8111-111111111111"
    private val photo="22222222-2222-4222-8222-222222222222"
    private val base=MarketListing(id,"Livro A","Descrição de teste","Livros","used","BH",2000,5,
        listOf(MarketPhoto(photo,true)),false,editing=true)
    private fun snapshot(status:String,reserved:Int,stock:Int=5):MarketListing {
        val listing=base.copy(stock=stock)
        return listing.copy(editContext=Revision(id,status,reserved,listing.fields().mapValues{it.value.toString()},
            listing.photos.map{it.id}).token())
    }
    @Test fun knownStatusesAndGenuineZeroNeverConfusedWithMissingOrInconsistentRevision(){
        val statuses=mapOf("active" to "Ativo","pending_moderation" to "Em análise","rejected" to "Não aprovado",
            "inactive" to "Inativo","completed" to "Concluído","future" to "Status indisponível")
        statuses.forEach{(status,label)->
            assertEquals(OwnerListingLabels(label,"Estoque total: 5","Reservadas: 2","Disponíveis no estoque: 3"),
                snapshot(status,2).ownerLabels())
        }
        assertEquals(OwnerListingLabels("Ativo","Estoque total: 5","Reservadas: 0","Disponíveis no estoque: 5"),
            snapshot("active",0).ownerLabels())
        assertEquals(OwnerListingLabels("Inativo","Estoque total: 0","Reservadas: 0","Disponíveis no estoque: 0"),
            snapshot("inactive",0,0).ownerLabels())
        val unknown=OwnerListingLabels("Status indisponível","Estoque total: 5","Reservadas: indisponível","Disponíveis no estoque: indisponível")
        assertEquals(unknown,base.ownerLabels())
        assertEquals(unknown,base.copy(editContext="broken").ownerLabels())
        assertEquals(unknown,snapshot("active",-1).ownerLabels())
        assertEquals(unknown.copy(status="Ativo"),snapshot("active",6).ownerLabels())
        assertEquals(unknown.copy(status="Ativo"),snapshot("active",2,4).copy(stock=5).ownerLabels())
        assertEquals(unknown.copy(status="Inativo",stock="Estoque total: indisponível"),snapshot("inactive",0,-1).ownerLabels())
    }

    private inner class Port:MarketRepository by MarketFixture(){
        var rows=listOf(snapshot("pending_moderation",2))
        var writes=0
        override suspend fun listings()=rows
        override suspend fun wishes()=emptyList<MarketWish>()
        override suspend fun trades()=emptyList<MarketTrade>()
        private fun unexpected():Nothing { writes++;error("Unexpected write") }
        override suspend fun price(listing:MarketListing):MarketPriceReview=unexpected()
        override suspend fun save(listing:MarketListing):MarketModeration=unexpected()
        override suspend fun saveWish(wish:MarketWish):Unit=unexpected()
        override suspend fun submit(offer:MarketOffer):String=unexpected()
        override suspend fun act(action:MarketAction,trade:MarketTrade):Unit=unexpected()
    }
    private fun visible(text:String){
        ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(text))
        ui.onNodeWithText(text).assertIsDisplayed()
    }
    @Test fun ownerCardDisplaysSnapshotAndRefreshShowsUnknownWithoutWrites(){
        val p=Port()
        var staged=0
        ui.setContent{MaterialTheme{MarketScreen(p,{_,_->staged++},fixture=true)}}
        visible("Em análise");visible("Estoque total: 5");visible("Reservadas: 2");visible("Disponíveis no estoque: 3")
        ui.runOnIdle{p.rows=listOf(base)}
        visible("Atualizar");ui.onNodeWithText("Atualizar").performClick()
        visible("Status indisponível");visible("Estoque total: 5");visible("Reservadas: indisponível")
        visible("Disponíveis no estoque: indisponível")
        ui.onNodeWithText("Reservadas: 0").assertDoesNotExist()
        ui.runOnIdle{assertEquals(0,p.writes);assertEquals(0,staged)}
    }
}
