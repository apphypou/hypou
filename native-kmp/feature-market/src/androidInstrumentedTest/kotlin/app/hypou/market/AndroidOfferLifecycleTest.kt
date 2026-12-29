package app.hypou.market

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** Explicit proposal review only; a synthetic repository verifies pre-dispatch persistence gate. */
class AndroidOfferLifecycleTest {
    @get:Rule val ui=createAndroidComposeRule<ComponentActivity>()
    private val target="eed630e2-2bb1-438a-8206-a68684f60f6c"
    private val seller="2fe6e0a7-5c31-4cf2-8c7f-c9c75e6154cf"
    private val buyer="a7712d44-c91f-4bc1-a87c-a7594f34385e"
    private val receipt="0f714470-5504-4675-8ebd-988c19db7904"
    private inner class Port:MarketRepository by MarketFixture(),MarketProposals {
        var writes=0
        override suspend fun proposalContext(target:String)=MarketProposalContext(buyer,MarketTarget(target,seller,"Livro",2000,0,0),emptyList(),true)
        override suspend fun confirmProposal(context:MarketProposalContext,offer:MarketOffer):String {
            check(context.buyer==buyer && offer.target==target && offer.cash==2000 && offer.lines.isEmpty())
            writes++;return receipt
        }
    }
    private fun review(){
        ui.onNode(hasSetTextAction()).performTextInput("20,00")
        ui.onNodeWithText("Enviar proposta").performScrollTo().performClick()
        ui.onNodeWithText("Revisar proposta").assertIsDisplayed()
    }
    @Test fun unconfirmedReminderPersistencePreventsActualProposalDispatch(){
        val p=Port();val events=mutableListOf<MarketOfferLifecycle>()
        ui.setContent{MaterialTheme{MarketScreen(p,{_,_->},fixture=true,offerTarget=target,expectedSeller=seller,
            onOfferLifecycle={id,event->assertEquals(target,id);events+=event;false})}}
        review();ui.runOnIdle{assertEquals(0,p.writes);assertTrue(events.isEmpty())}
        ui.onNodeWithText("Confirmar proposta").performClick()
        ui.onNodeWithText("Não foi possível preparar o estado do lembrete. Tente novamente.").performScrollTo().assertIsDisplayed()
        ui.runOnIdle{assertEquals(0,p.writes);assertEquals(listOf(MarketOfferLifecycle.DISPATCHED),events)}
    }
    @Test fun verifiedProposalReceiptNotifiesConfirmedOnlyAfterExplicitDispatch(){
        val p=Port();val events=mutableListOf<MarketOfferLifecycle>()
        ui.setContent{MaterialTheme{MarketScreen(p,{_,_->},fixture=true,offerTarget=target,expectedSeller=seller,
            onOfferLifecycle={id,event->assertEquals(target,id);events+=event;true})}}
        review();ui.runOnIdle{assertEquals(0,p.writes);assertTrue(events.isEmpty())}
        ui.onNodeWithText("Confirmar proposta").performClick()
        ui.onNodeWithText("Comprovante: "+receipt).assertIsDisplayed()
        ui.runOnIdle{assertEquals(1,p.writes);assertEquals(listOf(MarketOfferLifecycle.DISPATCHED,MarketOfferLifecycle.CONFIRMED),events)}
    }
}
