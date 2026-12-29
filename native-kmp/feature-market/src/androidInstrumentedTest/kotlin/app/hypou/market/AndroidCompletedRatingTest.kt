package app.hypou.market

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Rule
import org.junit.Test

class AndroidCompletedRatingTest {
    @get:Rule val ui=createComposeRule()
    private val id="33333333-3333-4333-8333-333333333333"
    private val owner="11111111-1111-4111-8111-111111111111"
    private val peer="22222222-2222-4222-8222-222222222222"
    private inner class Port(val status:String="completed",val missingReceipt:Boolean=false,val statusOnly:Boolean=false):MarketTradeDetailsSource,MarketRatingSource {
        var posts=0
        var saved:MarketRating?=null
        override suspend fun tradeDetail(id:String)=MarketTradeDetail(id,status,emptyList(),emptyList(),0,0,0,true,status=="completed",null)
        override suspend fun ratingContext(id:String):MarketRatingContext {
            check(status=="completed")
            return MarketRatingContext(id,owner,peer,saved)
        }
        override suspend fun sendRating(review:MarketRatingContext,score:Int,comment:String):MarketRating {
            check(review.match==id && review.rater==owner && review.subject==peer && saved==null)
            posts++
            if(missingReceipt) error("Sem comprovante")
            return MarketRating(score,comment.trim().ifBlank{null}).also { if(!statusOnly)saved=it }
        }
    }
    private fun mount(p:Port){ ui.setContent { MaterialTheme { MarketContractScreen(p,id){} } } }
    @Test fun completedPartyRatesOnceAndGetsSameReceiptWhenReopened(){
        val p=Port();mount(p)
        ui.onNodeWithText("Avaliar a troca").performClick()
        ui.onNodeWithText("Revisar avaliação").assertIsNotEnabled()
        ui.onNodeWithContentDescription("4 de 5 estrelas").performClick()
        ui.onNodeWithTag("market.rating.comment").performTextInput("Certo")
        ui.onNodeWithText("Revisar avaliação").performScrollTo().performClick()
        ui.runOnIdle{check(p.posts==0)}
        ui.onNodeWithText("Confirmar envio").performClick()
        ui.onNodeWithText("Avaliação registrada").assertIsDisplayed()
        ui.onNodeWithText("Sua nota: 4 de 5").assertIsDisplayed()
        ui.onNodeWithText("Voltar").performClick()
        ui.onNodeWithText("Avaliar a troca").performClick()
        ui.onNodeWithText("Certo").assertIsDisplayed()
        ui.onNodeWithText("Revisar avaliação").assertDoesNotExist()
        ui.runOnIdle{check(p.posts==1)}
    }
    @Test fun acceptedTradeHasNoRatingEntry(){val p=Port("accepted");mount(p)
        ui.onNodeWithText("Negociação aceita").assertIsDisplayed()
        ui.onNodeWithText("Avaliar a troca").assertDoesNotExist()
        ui.runOnIdle{check(p.posts==0)}
    }
    @Test fun uncertainWriteRequiresManualReadBeforeAnotherAttempt(){
        val p=Port(missingReceipt=true);mount(p)
        ui.onNodeWithText("Avaliar a troca").performClick()
        ui.onNodeWithContentDescription("5 de 5 estrelas").performClick()
        ui.onNodeWithText("Revisar avaliação").performScrollTo().performClick()
        ui.onNodeWithText("Confirmar envio").performClick()
        ui.onNodeWithText("Conferir registro").assertIsDisplayed()
        ui.onNodeWithText("Confirmar envio").assertDoesNotExist()
        ui.onNodeWithText("Conferir registro").performClick()
        ui.onNodeWithText("Revisar avaliação").assertExists()
        ui.runOnIdle{check(p.posts==1)}
    }

    @Test fun successfulStatusWithoutReadbackDoesNotClaimPersistedRating(){
        val p=Port(statusOnly=true);mount(p)
        ui.onNodeWithText("Avaliar a troca").performClick()
        ui.onNodeWithContentDescription("3 de 5 estrelas").performClick()
        ui.onNodeWithText("Revisar avaliação").performScrollTo().performClick()
        ui.onNodeWithText("Confirmar envio").performClick()
        ui.onNodeWithText("Conferir registro").assertIsDisplayed()
        ui.onNodeWithText("Avaliação registrada").assertDoesNotExist()
        ui.runOnIdle{check(p.posts==1 && p.saved==null)}
    }
}
