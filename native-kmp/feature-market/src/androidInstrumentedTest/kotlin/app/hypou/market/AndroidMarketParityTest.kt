package app.hypou.market

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test

class AndroidMarketParityTest {
    @get:Rule val ui=createComposeRule()
    private val fixture=MarketFixture()

    @Test fun receivedOfferRequiresTwoSeparateDeliveryConfirmations() {
        ui.setContent { MaterialTheme { MarketScreen(fixture,{_,_->},fixture=true) } }
        ui.onNodeWithText("Aceitar proposta").performClick()
        ui.onNodeWithText("Confirmar").performClick()
        ui.onNodeWithText("Confirmar entrega").performClick()
        ui.onNodeWithText("Confirmar").performClick()
        ui.onNodeWithText("Aguardando a outra pessoa").assertIsDisplayed()
        ui.onNodeWithText("Confirmar entrega").assertDoesNotExist()
        ui.onNodeWithText("Concluída").assertDoesNotExist()
    }

    @Test fun contractReadsTheSelectedTradeAndReturnsToSameTab() {
        val source=object: MarketRepository by fixture, MarketTradeDetailsSource {
            override suspend fun tradeDetail(id:String):MarketTradeDetail{
                check(id=="8accf634-9664-443e-8567-2670a44d0001")
                return MarketTradeDetail(id,"proposal",listOf(MarketContractLine("Livro",2,1500L,false)),emptyList(),
                    0,3000,0,false,false,null)
            }
        }
        ui.setContent { MaterialTheme { MarketScreen(source,{_,_->},fixture=true) } }
        ui.onNodeWithText("Ver detalhes").performClick()
        ui.onNodeWithText("Detalhes da proposta").assertIsDisplayed()
        ui.onNode(hasText("2 × Livro",substring=true)).assertIsDisplayed()
        ui.onNodeWithText("Voltar").performClick()
        ui.onNodeWithText("Proposta recebida").assertIsDisplayed()
        ui.onNodeWithText("Enviadas").performClick()
        ui.onNodeWithText("Nenhuma proposta nesta aba.").assertIsDisplayed()
    }

    @Test fun cashProposalIsSentOnlyAfterExplicitReviewAndShowsItsReceipt() {
        val target="eed630e2-2bb1-438a-8206-a68684f60f6c"
        val seller="2fe6e0a7-5c31-4cf2-8c7f-c9c75e6154cf"
        val buyer="a7712d44-c91f-4bc1-a87c-a7594f34385e"
        val receipt="0f714470-5504-4675-8ebd-988c19db7904"
        var writes=0
        val source=object:MarketRepository by fixture, MarketProposals {
            override suspend fun proposalContext(target:String)=MarketProposalContext(buyer, MarketTarget(target,seller,"Livro",2000,0,0), emptyList(),true)
            override suspend fun confirmProposal(context:MarketProposalContext,offer:MarketOffer):String {
                check(context.buyer==buyer && offer.target==target && offer.cash==2000 && offer.lines.isEmpty())
                writes++
                return receipt
            }
        }
        ui.setContent { MaterialTheme { MarketScreen(source,{_,_->},fixture=true,offerTarget=target,expectedSeller=seller) } }
        ui.onNode(hasSetTextAction()).performTextInput("20,00")
        ui.onNodeWithText("Enviar proposta").performScrollTo().performClick()
        ui.onNodeWithText("Revisar proposta").assertIsDisplayed()
        ui.runOnIdle { check(writes==0) }
        ui.onNodeWithText("Confirmar proposta").performClick()
        ui.onNodeWithText("Comprovante: "+receipt).assertIsDisplayed()
        ui.onNodeWithText("Confirmar proposta").assertDoesNotExist()
        ui.runOnIdle { check(writes==1) }
        ui.onNodeWithText("Ver propostas").performClick()
        ui.onNodeWithText("Nenhuma proposta nesta aba.").assertIsDisplayed()
    }
}
