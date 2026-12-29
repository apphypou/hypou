package app.hypou.market

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Rule
import org.junit.Test

class AndroidListingRemovalTest {
    @get:Rule val ui=createComposeRule()
    private val id="11111111-1111-4111-8111-111111111111"
    private val photo="22222222-2222-4222-8222-222222222222"
    private inner class Port:MarketRepository by MarketFixture(),MarketOwnedListingActions {
        var removed=false
        var posts=0
        var reads=0
        var commit=false
        override suspend fun trades()=emptyList<MarketTrade>()
        override suspend fun listings()=if(removed)emptyList() else listOf(
            MarketListing(id,"Livro A","Descrição de teste","Livros","used","BH",2000,1,
                listOf(MarketPhoto(photo,true)),false,editing=true))
        override suspend fun removeOwnedListing(id:String,userConfirmed:Boolean){
            check(id==this@AndroidListingRemovalTest.id && userConfirmed)
            posts++
            removed=commit
        }
        override suspend fun isOwnedListingRemoved(id:String):MarketRemovalState {
            check(id==this@AndroidListingRemovalTest.id)
            reads++
            return MarketRemovalState(removed)
        }
    }
    private fun mount(p:Port){ui.setContent{MaterialTheme{MarketScreen(p,{_,_->},fixture=true)}}}
    private fun action(text:String){
        ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(text))
        ui.onNodeWithText(text).performScrollTo().performClick()
    }
    @Test fun ownerRemovalNeedsExplicitConfirmationAndVerifiedTombstone(){
        val p=Port();p.commit=true;mount(p)
        action("Remover anúncio")
        ui.runOnIdle{check(p.posts==0)}
        ui.onNodeWithText("Voltar").performClick()
        ui.runOnIdle{check(p.posts==0)}
        action("Remover anúncio")
        ui.onNodeWithText("Confirmar remoção").performClick()
        ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Anúncio removido."))
        ui.onNodeWithText("Anúncio removido.").assertIsDisplayed()
        ui.onNodeWithText("Remover anúncio").assertDoesNotExist()
        ui.runOnIdle{check(p.posts==1 && p.reads==1 && p.removed)}
    }
    @Test fun statusOnlyRemovalRemainsUnconfirmedAndManualCheckNeverPosts(){
        val p=Port();mount(p)
        action("Remover anúncio")
        ui.onNodeWithText("Confirmar remoção").performClick()
        ui.runOnIdle{check(p.posts==1 && p.reads==1 && !p.removed)}
        ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Conferir remoção"))
        ui.onNodeWithText("Conferir remoção").assertIsDisplayed()
        ui.onNodeWithText("Anúncio removido.").assertDoesNotExist()
        action("Conferir remoção")
        ui.runOnIdle{check(p.posts==1 && p.reads==2 && !p.removed)}
        // A new explicit confirmation is allowed only after the read says it still exists.
        ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Remover anúncio"))
        ui.onNodeWithText("Remover anúncio").assertIsEnabled()
    }
}
