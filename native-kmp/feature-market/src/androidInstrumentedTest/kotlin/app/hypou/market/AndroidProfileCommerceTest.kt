package app.hypou.market

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Rule
import org.junit.Test

/** Existing Profile commerce routes over an injected synthetic repository only.
 * No account/provider/network, photo selection, publication or real storage. */
class AndroidProfileCommerceTest {
    @get:Rule val ui=createAndroidComposeRule<ComponentActivity>()
    private val listingId="11111111-1111-4111-8111-111111111111"
    private val photoId="22222222-2222-4222-8222-222222222222"
    private val wishId="33333333-3333-4333-8333-333333333333"
    private val listing=MarketListing(listingId,"Livro Perfil","Descrição sintética","Livros","used","BH",2000,1,
        listOf(MarketPhoto(photoId,true)),false,editing=true)
    private inner class Port:MarketRepository by MarketFixture(),MarketWishManagement {
        var listingReads=0;var wishReads=0;var unexpectedTradeReads=0;var writes=0
        override suspend fun listings():List<MarketListing>{listingReads++;return listOf(listing)}
        override suspend fun trades():List<MarketTrade>{unexpectedTradeReads++;error("No proposal reads in Profile commerce")}
        override suspend fun wishes():List<MarketWish>{error("No legacy wish read")}
        override suspend fun wishPage(before:MarketCursor?):MarketWishPage{
            check(before==null);wishReads++
            return MarketWishPage(listOf(MarketWishRow(wishId,"Desejo Perfil","Descrição",true,"2026-12-29T09:00:00Z")),null)
        }
        override suspend fun price(listing:MarketListing):MarketPriceReview{writes++;error("No price request")}
        override suspend fun save(listing:MarketListing):MarketModeration{writes++;error("No listing writes")}
        override suspend fun saveManagedWish(wish:MarketWish){writes++;error("No desire writes")}
        override suspend fun setWishActive(id:String,version:String,active:Boolean){writes++;error("No desire writes")}
        override suspend fun deleteWish(id:String,version:String){writes++;error("No desire writes")}
    }
    private fun mount(p:Port,entry:MarketProfileDestination){
        val route=mutableStateOf<MarketProfileDestination?>(entry)
        ui.setContent{MaterialTheme{
            if(route.value==null)androidx.compose.material3.Text("Perfil inicial")
            else MarketProfileCommerceContent(p,{_,_->error("No photo staging")},checkNotNull(route.value)){route.value=null}
        }}
    }
    private fun clickInList(text:String){
        ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(text))
        ui.onNodeWithText(text).performClick()
    }
    @Test fun directCreateOpensExistingListingFormAndBackReturnsProfile(){
        val p=Port();mount(p,MarketProfileDestination.CREATE)
        ui.onNodeWithText("Criar anúncio").assertIsDisplayed()
        ui.onNodeWithText("Propostas").assertDoesNotExist()
        clickInList("Voltar")
        ui.onNodeWithText("Perfil inicial").assertIsDisplayed()
        ui.runOnIdle{check(p.listingReads==0 && p.wishReads==0 && p.unexpectedTradeReads==0 && p.writes==0)}
    }
    @Test fun ownedItemsOpensExistingEditThenReturnsItemsAndProfileWithoutProposalReads(){
        val p=Port();mount(p,MarketProfileDestination.ITEMS)
        ui.onNodeWithText("Meus Itens").assertIsDisplayed()
        ui.onNodeWithText("Propostas").assertDoesNotExist()
        clickInList("Livro Perfil · Editar")
        ui.onNodeWithText("Editar anúncio").assertIsDisplayed()
        clickInList("Voltar")
        ui.onNodeWithText("Meus Itens").assertIsDisplayed()
        clickInList("Voltar ao perfil")
        ui.onNodeWithText("Perfil inicial").assertIsDisplayed()
        ui.runOnIdle{check(p.listingReads==1 && p.wishReads==0 && p.unexpectedTradeReads==0 && p.writes==0)}
    }
    @Test fun directWishesOpensExistingManagementAndBackReturnsProfile(){
        val p=Port();mount(p,MarketProfileDestination.WISHES)
        ui.onNodeWithText("Meus desejos").assertIsDisplayed()
        ui.onNodeWithText("Desejo Perfil").assertExists()
        ui.onNodeWithText("Propostas").assertDoesNotExist()
        ui.onNodeWithText("Voltar").performClick()
        ui.onNodeWithText("Perfil inicial").assertIsDisplayed()
        ui.runOnIdle{check(p.listingReads==0 && p.wishReads==1 && p.unexpectedTradeReads==0 && p.writes==0)}
    }
}
