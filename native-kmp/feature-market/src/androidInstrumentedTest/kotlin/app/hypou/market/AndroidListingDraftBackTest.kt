package app.hypou.market

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import kotlinx.coroutines.CompletableDeferred
import org.junit.Rule
import org.junit.Test

/** Only a synthetic listing and in-memory receipts: no picker, network, backend or provider. */
class AndroidListingDraftBackTest {
    @get:Rule val ui=createAndroidComposeRule<ComponentActivity>()
    private val id="11111111-1111-4111-8111-111111111111"
    private val photo="22222222-2222-4222-8222-222222222222"
    private val existing=MarketListing(id,"Livro A","Descrição de teste","Livros","used","BH",2000,1,
        listOf(MarketPhoto(photo,true)),false,editing=true)
    private inner class Port(val ownsListing:Boolean=false):MarketRepository by MarketFixture() {
        val completion=CompletableDeferred<MarketModeration>()
        var prices=0
        @Volatile var saves=0
        var staged=0
        override suspend fun trades()=emptyList<MarketTrade>()
        override suspend fun listings()=if(ownsListing)listOf(existing) else emptyList()
        override suspend fun price(listing:MarketListing):MarketPriceReview {
            prices++
            return MarketPriceReview()
        }
        override suspend fun save(listing:MarketListing):MarketModeration {
            saves++
            return completion.await()
        }
    }
    private fun mount(p:Port){ui.setContent{MaterialTheme{MarketScreen(p,{_,_->p.staged++},fixture=true)}}}
    private fun scroll(matcher:SemanticsMatcher) =
        ui.onNode(hasScrollToIndexAction()).performScrollToNode(matcher)
    private fun action(text:String){
        scroll(hasText(text))
        ui.onNodeWithText(text).performClick()
    }
    private fun name(value:String){
        val field=hasSetTextAction() and hasText("Nome")
        scroll(field)
        ui.onNode(field).performTextReplacement(value)
    }
    private fun back(){
        ui.activityRule.scenario.onActivity{it.onBackPressedDispatcher.onBackPressed()}
    }
    private fun noWrites(p:Port){ui.runOnIdle{check(p.prices==0 && p.saves==0 && p.staged==0)}}
    private fun returned(){ui.onNodeWithText("Propostas").assertExists();ui.onNodeWithText("Descartar alterações?").assertDoesNotExist()}
    @Test fun systemBackKeepsDirtyCreateUntilExplicitDiscardViaVisibleBack(){
        val p=Port();mount(p);action("Criar anúncio")
        name("Livro em rascunho")
        back()
        ui.onNodeWithText("Descartar alterações?").assertIsDisplayed()
        noWrites(p)
        ui.onNodeWithText("Continuar editando").performClick()
        val field=hasSetTextAction() and hasText("Nome")
        scroll(field);ui.onNode(field).assertTextContains("Livro em rascunho")
        action("Voltar")
        ui.onNodeWithText("Descartar alterações?").assertIsDisplayed()
        ui.onNodeWithText("Descartar").performClick()
        returned();noWrites(p)
    }
    @Test fun emptyCreateAndRestoredExistingEditCloseWithoutDiscardPrompt(){
        val p=Port(true);mount(p);action("Criar anúncio")
        val field=hasSetTextAction() and hasText("Nome")
        // The parent also labels its button "Criar anúncio". Prove the actual
        // form is committed before dispatching Activity Back (not the parent).
        ui.onNode(hasText("Criar anúncio") and !hasClickAction()).assertExists()
        scroll(field)
        ui.onNode(field).assertIsDisplayed().assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText,AnnotatedString("")))
        ui.waitForIdle()
        back();returned();noWrites(p)
        action("Livro A · Editar")
        scroll(field);ui.onNode(field).assertTextContains("Livro A")
        action("Voltar");returned();noWrites(p)
        action("Livro A · Editar")
        name("Nome alterado");ui.onNode(field).assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText,AnnotatedString("Nome alterado")))
        name("Livro A");ui.onNode(field).assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText,AnnotatedString("Livro A")))
        ui.waitForIdle()
        back();returned();noWrites(p)
    }
    @Test fun removedExistingPhotoIsDirtyAndContinuingRetainsTheRemovalWithoutWrites(){
        val p=Port(true);mount(p);action("Livro A · Editar")
        action("Remover")
        action("Voltar")
        ui.onNodeWithText("Descartar alterações?").assertIsDisplayed()
        ui.onNodeWithText("Continuar editando").performClick()
        scroll(hasText("Fotos: 0/10"));ui.onNodeWithText("Fotos: 0/10").assertIsDisplayed()
        back();ui.onNodeWithText("Descartar").performClick()
        returned();noWrites(p)
        action("Livro A · Editar")
        scroll(hasText("Fotos: 1/10"));ui.onNodeWithText("Fotos: 1/10").assertIsDisplayed()
        noWrites(p)
    }
    private fun submitExisting(){
        action("Livro A · Editar")
        name("Livro B")
        scroll(isToggleable());ui.onNode(isToggleable()).performClick()
        action("Enviar para análise")
    }
    @Test fun busySaveConsumesBackAndUncertainSubmissionKeepsExistingRetryEscape(){
        val p=Port(true);mount(p);submitExisting()
        ui.waitUntil(timeoutMillis=5_000L){p.saves==1}
        ui.runOnIdle{check(p.prices==1 && p.saves==1 && p.staged==0)}
        back()
        ui.onNodeWithText("Descartar alterações?").assertDoesNotExist()
        ui.onNodeWithText("Propostas").assertDoesNotExist()
        check(p.completion.completeExceptionally(IllegalStateException("Envio não confirmado.")))
        ui.waitUntil(timeoutMillis=5_000L){ui.onAllNodesWithText("Envio não confirmado.").fetchSemanticsNodes().isNotEmpty()}
        scroll(hasText("Tentar novamente"));ui.onNodeWithText("Envio não confirmado.").assertExists()
        action("Voltar");returned()
        ui.runOnIdle{check(p.prices==1 && p.saves==1 && p.staged==0)}
    }
    @Test fun completedSubmissionClosesWithoutDiscardingOrSubmittingAgain(){
        val p=Port(true);mount(p);submitExisting()
        ui.waitUntil(timeoutMillis=5_000L){p.saves==1}
        ui.runOnIdle{check(p.prices==1 && p.saves==1 && p.staged==0)}
        check(p.completion.complete(MarketModeration("queued","Anúncio enviado para análise.")))
        ui.waitUntil(timeoutMillis=5_000L){ui.onAllNodesWithText("Concluir").fetchSemanticsNodes().isNotEmpty()}
        action("Concluir");returned()
        ui.runOnIdle{check(p.prices==1 && p.saves==1 && p.staged==0)}
    }
}
