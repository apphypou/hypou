package app.hypou.market

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.junit.Rule
import org.junit.Test

/** Actual native dialog against a typed owner-scoped synthetic transport; never a real URL. */
class AndroidTradeItemPreviewTest {
    @get:Rule val ui=createComposeRule()
    private val me="11111111-1111-4111-8111-111111111111"
    private val peer="22222222-2222-4222-8222-222222222222"
    private val match="33333333-3333-4333-8333-333333333333"
    private val item="44444444-4444-4444-8444-444444444444"
    private val outside="55555555-5555-4555-8555-555555555555"
    private inner class Wire:MarketTransport {
        @Volatile var ordinaryReads=0
        @Volatile var previewReads=0
        @Volatile var lateReturned=false
        var heldFirst:CompletableDeferred<Unit>?=null
        var wrongOwner=false
        private fun listing(owner:String=peer)=mapOf<String,Any?>(
            "id" to item,"user_id" to owner,"name" to "Livro de teste",
            "market_value" to 5000L,"category" to "Livros","condition" to "used",
            "location" to "Cidade sintética","description" to "Descrição atual da outra pessoa")
        private fun head()=mapOf<String,Any?>(
            "id" to match,"user_a_id" to me,"user_b_id" to peer,"status" to "accepted",
            "confirmed_by_a" to false,"confirmed_by_b" to false,
            "item_a_id" to null,"item_b_id" to item,"item_a" to null,"item_b" to listing(),
            "cash_amount_cents" to 5000,"cash_payer_user_id" to me)
        override suspend fun send(request:MarketRequest):MarketReply {
            check(request.method=="GET" && request.body.isEmpty() && request.uploadPhotoID==null)
            check(request.path in setOf("rest/v1/matches","rest/v1/match_items"))
            val isPreview=request.query.containsKey("limit")
            if(isPreview){
                previewReads++
                if(previewReads==1)heldFirst?.let{withContext(NonCancellable){it.await();lateReturned=true}}
            }else ordinaryReads++
            return if(request.path.endsWith("/matches")){
                check(request.query["id"]=="eq."+match &&
                    request.query["or"]=="(user_a_id.eq."+me+",user_b_id.eq."+me+")")
                MarketReply(200,listOf(head()))
            }else {
                check(request.query["match_id"]=="eq."+match)
                MarketReply(200,listOf(mapOf("match_id" to match,"item_id" to item,"user_id" to peer,
                    "side" to "b","quantity" to 1,"item" to listing(if(isPreview && wrongOwner)outside else peer))))
            }
        }
    }
    private fun mount(wire:Wire,back:()->Unit={}){
        val source=RemoteMarketplace(me,"https://example.invalid",wire)
        ui.setContent{MaterialTheme{MarketContractScreen(source,match,onBack=back)}}
        ui.onNodeWithText("Negociação aceita").assertExists()
        ui.runOnIdle{check(wire.ordinaryReads==2 && wire.previewReads==0)}
    }
    private fun open()=ui.onNodeWithTag("market.contract.preview.open").performClick()
    private fun close()=ui.onNodeWithText("Fechar").performClick()

    @Test fun metadataReadsOnlyAfterExplicitTapAndCloseReturnsToSameContract(){
        val w=Wire();mount(w)
        open();ui.onNodeWithText("Descrição atual da outra pessoa").assertExists()
        ui.onNodeWithText("Valor atual por unidade: R$ 50,00").assertExists()
        ui.onNodeWithText("Cidade sintética").assertExists()
        ui.runOnIdle{check(w.previewReads==3 && w.ordinaryReads==2)}
        close();ui.onNodeWithTag("market.contract.preview.dialog").assertDoesNotExist()
        ui.onNodeWithText("Negociação aceita").assertExists()
        open();ui.onNodeWithText("Descrição atual da outra pessoa").assertExists()
        ui.runOnIdle{check(w.previewReads==6 && w.ordinaryReads==2)}
    }
    @Test fun wrongNestedOwnerShowsOnlyUnavailableAndNoMetadata(){
        val w=Wire();w.wrongOwner=true;mount(w)
        open();ui.onNodeWithText("Não foi possível conferir os itens desta negociação.").assertExists()
        ui.onNodeWithText("Descrição atual da outra pessoa").assertDoesNotExist()
        ui.onNodeWithText("Cidade sintética").assertDoesNotExist()
        ui.runOnIdle{check(w.previewReads==2 && w.ordinaryReads==2)}
        close();ui.onNodeWithText("Negociação aceita").assertExists()
    }
    @Test fun closingPendingPreviewDropsLateResponseAndDoesNotLeaveContract(){
        val w=Wire();val hold=CompletableDeferred<Unit>();w.heldFirst=hold
        var back=0;mount(w){back++}
        try{
            open();ui.waitUntil(timeoutMillis=5000){w.previewReads==1}
            close();ui.onNodeWithTag("market.contract.preview.dialog").assertDoesNotExist()
            ui.runOnIdle{check(back==0 && w.ordinaryReads==2)}
            hold.complete(Unit)
            ui.waitUntil(timeoutMillis=5000){w.lateReturned}
            ui.waitForIdle()
            ui.onNodeWithText("Descrição atual da outra pessoa").assertDoesNotExist()
            ui.runOnIdle{check(w.previewReads==1)}
            open();ui.onNodeWithText("Descrição atual da outra pessoa").assertExists()
            ui.runOnIdle{check(w.previewReads==4 && w.ordinaryReads==2 && back==0)}
        }finally{hold.complete(Unit)}
    }
}
