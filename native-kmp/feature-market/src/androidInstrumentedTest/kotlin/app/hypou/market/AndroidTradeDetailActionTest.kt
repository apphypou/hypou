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

/** Synthetic owner-bound read/write fixtures only; no network, payment, provider, or account. */
class AndroidTradeDetailActionTest {
    @get:Rule val ui=createComposeRule()
    private val id="11111111-1111-4111-8111-111111111111"
    private val detailLine=MarketContractLine("Livro",1,2000,false)
    private inner class Port(sideA:Boolean=false,status:String="proposal"):MarketRepository by MarketFixture(),MarketTradeDetailsSource {
        var row=MarketTrade(id,"Livro ↔ Dinheiro",status,sideA)
        @Volatile var listReads=0
        @Volatile var detailReads=0
        @Volatile var lateDetailReturned=false
        var holdThirdDetail:CompletableDeferred<Unit>?=null
        @Volatile var writes=0
        @Volatile var heldReturned=false
        var holdSecondRead:CompletableDeferred<Unit>?=null
        var failedWrite=false
        var failReadback=false
        var receivedAction:MarketAction?=null
        var quantity=1
        var cash=2000
        override suspend fun listings()=emptyList<MarketListing>()
        override suspend fun trades():List<MarketTrade>{
            listReads++
            if(listReads==2)holdSecondRead?.let{
                withContext(NonCancellable){it.await();heldReturned=true}
            }
            if(failReadback && writes>0)error("read unavailable")
            return listOf(row)
        }
        override suspend fun tradeDetail(id:String):MarketTradeDetail{
            check(id==this@AndroidTradeDetailActionTest.id)
            detailReads++
            if(detailReads==3)holdThirdDetail?.let{
                withContext(NonCancellable){it.await();lateDetailReturned=true}
            }
            return MarketTradeDetail(row.id,row.status,listOf(detailLine.copy(quantity=quantity)),emptyList(),0,cash,0,
                row.mineConfirmed,row.otherConfirmed,null)
        }
        override suspend fun act(action:MarketAction,trade:MarketTrade){
            check(trade==row && action in row.actions())
            writes++;receivedAction=action
            if(failedWrite)error("unconfirmed")
            row=when(action){
                MarketAction.ACCEPT->row.copy(status="accepted")
                MarketAction.REJECT->row.copy(status="rejected")
                MarketAction.CANCEL->row.copy(status="cancelled")
                MarketAction.CONFIRM->{
                    val next=if(row.sideA)row.copy(confirmedA=true) else row.copy(confirmedB=true)
                    if(next.confirmedA&&next.confirmedB)next.copy(status="completed") else next
                }
            }
        }
    }
    private fun mount(p:Port){ui.setContent{MaterialTheme{MarketScreen(p,{_,_->},fixture=true)}}}
    private fun action(value:String){
        ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(value))
        ui.onNodeWithText(value).performClick()
    }
    private fun details(){action("Ver detalhes");ui.onNodeWithText("Detalhes da proposta").assertExists()}
    private fun confirm(p:Port){
        ui.runOnIdle{check(p.writes==0)}
        ui.onNodeWithText("Confirmar").performClick()
    }
    private fun checkWrites(p:Port,n:Int,which:MarketAction?=null){ui.runOnIdle{
        check(p.writes==n && (which==null || p.receivedAction==which))
    }}
    @Test fun listActionShortcutOpensFreshTermsAndRequiresIndependentConfirmation(){
        val p=Port();mount(p)
        ui.runOnIdle{p.quantity=2;p.cash=3000}
        action("Aceitar proposta")
        ui.onNodeWithText("Detalhes da proposta").assertExists()
        ui.onNodeWithText("Aceitar proposta?").assertDoesNotExist()
        ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("2 × Livro",substring=true))
        ui.onNode(hasText("2 × Livro",substring=true)).assertExists()
        ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Em dinheiro: R$ 30,00"))
        ui.onNodeWithText("Em dinheiro: R$ 30,00").assertExists()
        checkWrites(p,0)
        action("Aceitar proposta")
        ui.onNodeWithText("Aceitar proposta?").assertIsDisplayed()
        confirm(p)
        ui.onNodeWithText("Negociação aceita").assertExists()
        checkWrites(p,1,MarketAction.ACCEPT)
    }
    @Test fun listActionShortcutNeverInheritsAnObsoleteAction(){
        val p=Port();mount(p)
        ui.runOnIdle{p.row=p.row.copy(status="accepted")}
        action("Aceitar proposta")
        ui.onNodeWithText("Detalhes da proposta").assertExists()
        ui.onNodeWithText("Negociação aceita").assertExists()
        ui.onNodeWithText("Aceitar proposta?").assertDoesNotExist()
        ui.onNodeWithText("Aceitar proposta").assertDoesNotExist()
        ui.onNodeWithText("Confirmar entrega").assertDoesNotExist()
        checkWrites(p,0)
        action("Atualizar proposta")
        ui.onNodeWithText("Confirmar entrega").assertExists()
        checkWrites(p,0)
    }
    @Test fun receivedDetailAcceptsOnlyAfterReviewAndReturnsFreshList(){
        val p=Port();mount(p);details()
        action("Aceitar proposta")
        ui.onNodeWithText("Aceitar proposta?").assertIsDisplayed()
        confirm(p)
        ui.onNodeWithText("Negociação aceita").assertExists()
        ui.onNodeWithText("Confirmar entrega").assertExists()
        ui.onNodeWithText("Aceitar proposta").assertDoesNotExist()
        checkWrites(p,1,MarketAction.ACCEPT)
        ui.runOnIdle{check(p.listReads==3)}
        action("Voltar")
        ui.onNodeWithText("Aguardando entrega").assertExists()
        checkWrites(p,1)
    }
    @Test fun sentProposalShowsCancelButNeverAcceptOrReject(){
        val p=Port(sideA=true);mount(p);action("Enviadas");details()
        ui.onNodeWithText("Aceitar proposta").assertDoesNotExist()
        ui.onNodeWithText("Recusar proposta").assertDoesNotExist()
        action("Cancelar negociação")
        ui.onNodeWithText("Cancelar negociação?").assertIsDisplayed()
        // Dismiss the review itself, not the detail screen.
        ui.onNode(hasText("Voltar") and hasAnyAncestor(isDialog())).performClick()
        ui.onNodeWithText("Detalhes da proposta").assertExists()
        checkWrites(p,0)
        action("Cancelar negociação")
        confirm(p)
        ui.onNodeWithText("Cancelada").assertExists()
        checkWrites(p,1,MarketAction.CANCEL)
        action("Voltar")
        ui.onNodeWithText("Nenhuma proposta nesta aba.").assertExists()
    }
    @Test fun confirmingDeliveryDoesNotClaimOtherPartyConfirmed(){
        val p=Port(status="accepted");mount(p);details()
        action("Confirmar entrega")
        ui.onNodeWithText("Confirme somente se você já entregou a sua parte. A troca termina quando os dois participantes confirmarem.").assertIsDisplayed()
        confirm(p)
        ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Sua confirmação: registrada · Outra pessoa: pendente"))
        ui.onNodeWithText("Sua confirmação: registrada · Outra pessoa: pendente").assertExists()
        ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Detalhes da proposta"))
        ui.onNodeWithText("Concluída").assertDoesNotExist()
        ui.onNodeWithText("Confirmar entrega").assertDoesNotExist()
        checkWrites(p,1,MarketAction.CONFIRM)
    }
    @Test fun explicitRefreshUpdatesCounterpartWithoutMutating(){
        val p=Port(status="accepted");mount(p);details()
        ui.runOnIdle{
            check(p.detailReads==1 && p.listReads==1 && p.writes==0)
            p.row=p.row.copy(confirmedA=true)
        }
        ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Sua confirmação: pendente · Outra pessoa: pendente"))
        ui.onNodeWithText("Sua confirmação: pendente · Outra pessoa: pendente").assertExists()
        action("Atualizar proposta")
        ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Sua confirmação: pendente · Outra pessoa: confirmou"))
        ui.onNodeWithText("Sua confirmação: pendente · Outra pessoa: confirmou").assertExists()
        ui.runOnIdle{check(p.detailReads==2 && p.listReads==2 && p.writes==0)}
        ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Confirmar entrega"))
        ui.onNodeWithText("Confirmar entrega").assertExists()
        checkWrites(p,0)
    }
    @Test fun readOnlyContractRefreshesAndLateDetailAfterBackIsDropped(){
        val p=Port(status="accepted");val held=CompletableDeferred<Unit>();p.holdThirdDetail=held
        var backs=0
        // Keep the composable mounted after Back to exercise the synchronous route fence,
        // not merely cancellation of a removed composable.
        ui.setContent{MaterialTheme{MarketContractScreen(p,id,onBack={backs++})}}
        try {
            ui.onNodeWithText("Negociação aceita").assertExists()
            ui.runOnIdle{check(p.detailReads==1 && p.listReads==0);p.row=p.row.copy(confirmedA=true)}
            action("Atualizar proposta")
            ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Sua confirmação: pendente · Outra pessoa: confirmou"))
            ui.onNodeWithText("Sua confirmação: pendente · Outra pessoa: confirmou").assertExists()
            ui.runOnIdle{check(p.detailReads==2 && p.listReads==0);p.row=p.row.copy(status="completed",confirmedB=true)}
            action("Atualizar proposta")
            ui.waitUntil(timeoutMillis=5_000L){p.detailReads==3}
            action("Voltar")
            ui.runOnIdle{check(backs==1)}
            held.complete(Unit)
            ui.waitUntil(timeoutMillis=5_000L){p.lateDetailReturned}
            ui.waitForIdle()
            ui.onNodeWithText("Concluída").assertDoesNotExist()
            ui.onNodeWithText("Avaliar a troca").assertDoesNotExist()
            ui.runOnIdle{check(p.detailReads==3 && p.listReads==0 && p.writes==0)}
        }finally{held.complete(Unit)}
    }
    @Test fun leavingDuringManualListRefreshCannotApplyLateReceipt(){
        val p=Port(status="accepted");val held=CompletableDeferred<Unit>();p.holdSecondRead=held
        mount(p)
        try {
            details()
            ui.runOnIdle{p.row=p.row.copy(status="completed",confirmedA=true,confirmedB=true)}
            action("Atualizar proposta")
            ui.waitUntil(timeoutMillis=5_000L){p.listReads==2}
            action("Voltar")
            ui.onNodeWithText("Aguardando entrega").assertExists()
            held.complete(Unit)
            ui.waitUntil(timeoutMillis=5_000L){p.heldReturned}
            ui.waitForIdle()
            ui.onNodeWithText("Aguardando entrega").assertExists()
            ui.runOnIdle{check(p.detailReads==1 && p.listReads==2 && p.writes==0)}
        }finally{held.complete(Unit)}
    }
    @Test fun statusChangeAfterReviewNeverInheritsConfirmation(){
        val p=Port();mount(p);details();action("Aceitar proposta")
        ui.runOnIdle{p.row=p.row.copy(status="cancelled")}
        confirm(p)
        ui.onNodeWithText("A proposta mudou. Confira os dados antes de agir.").assertExists()
        ui.onNodeWithText("Cancelada").assertExists()
        ui.onNodeWithText("Aceitar proposta").assertDoesNotExist()
        checkWrites(p,0)
    }
    @Test fun changedDetailTermsWithSameStatusAndRoleNeverInheritConfirmation(){
        val p=Port();mount(p);details();action("Aceitar proposta")
        // Only the independently reread detail changes; the list snapshot/role/status stays identical.
        ui.runOnIdle{p.quantity=2;p.cash=3000}
        confirm(p)
        ui.onNodeWithText("A proposta mudou. Confira os dados antes de agir.").assertExists()
        ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("2 × Livro",substring=true))
        ui.onNode(hasText("2 × Livro",substring=true)).assertExists()
        ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Em dinheiro: R$ 30,00"))
        ui.onNodeWithText("Em dinheiro: R$ 30,00").assertExists()
        checkWrites(p,0)
    }
    @Test fun uncertainWriteAndLostReadbackRequireOrdinaryReadBeforeAnotherAction(){
        val p=Port();p.failedWrite=true;p.failReadback=true;mount(p);details()
        action("Aceitar proposta");confirm(p)
        ui.onNodeWithText("Não foi possível conferir o resultado. Atualize a proposta.").assertExists()
        ui.onNodeWithText("Aceitar proposta").assertDoesNotExist()
        ui.onNodeWithText("Atualizar proposta").assertExists()
        checkWrites(p,1,MarketAction.ACCEPT)
        action("Voltar")
        ui.onNodeWithText("Atualize a proposta antes de agir novamente.").assertExists()
        ui.onNodeWithText("Aceitar proposta").assertDoesNotExist()
        ui.runOnIdle{p.failReadback=false}
        action("Atualizar")
        ui.onNodeWithText("Aceitar proposta").assertExists()
        checkWrites(p,1)
    }
    @Test fun replacedOwnerCannotSendLatePrecheck(){
        val old=Port();val held=CompletableDeferred<Unit>();old.holdSecondRead=held
        val replacement=Port();val active=mutableStateOf(old)
        ui.setContent{MaterialTheme{MarketScreen(active.value,{_,_->},fixture=true)}}
        try {
            details();action("Aceitar proposta");confirm(old)
            ui.waitUntil(timeoutMillis=5_000L){old.listReads==2}
            ui.runOnIdle{active.value=replacement}
            ui.onNodeWithText("Propostas").assertExists()
            held.complete(Unit)
            ui.waitUntil(timeoutMillis=5_000L){old.heldReturned}
            ui.runOnIdle{check(old.writes==0 && replacement.writes==0)}
        } finally {held.complete(Unit)}
    }
}
