package app.hypou.market

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import kotlinx.coroutines.CompletableDeferred
import org.junit.Rule
import org.junit.Test

/** Explicit synthetic binding only. No actual media, network, provider or backend. */
class ListingFormVideoStatusProof {
    @get:Rule val ui=createAndroidComposeRule<ComponentActivity>()
    private val origin="https://fixture.example.invalid"
    private val owner="00000000-0000-4000-8000-000000000001"
    private val item="00000000-0000-4000-8000-000000000002"
    private val other="00000000-0000-4000-8000-000000000003"
    private val photo="00000000-0000-4000-8000-000000000004"
    private val edit=MarketListing(item,"Livro A","Descrição de teste","Livros","used","BH",2000,1,
        listOf(MarketPhoto(photo,true)),false,editing=true)
    private val video=mapOf("id" to other,"item_id" to item,"user_id" to owner,
        "video_url" to "$origin/functions/v1/item-media/item-videos/$owner/$item/$other.mp4","thumbnail_url" to null)
    private fun reply(relation:Any?):MarketReply {
        val row=mapOf("id" to item,"user_id" to owner,"status" to "active","deleted_at" to null,"item_videos" to relation)
        val rows=listOf(row);return MarketReply(200,rows,value=rows)
    }
    private inner class Port:MarketRepository by MarketFixture() {
        var prices=0;var saves=0;var staged=0
        val requests=mutableListOf<MarketRequest>()
        override suspend fun price(listing:MarketListing):MarketPriceReview{prices++;return MarketPriceReview()}
        override suspend fun save(listing:MarketListing):MarketModeration{saves++;return MarketModeration("queued","Salvo")}
    }
    private fun binding(p:Port,current:()->Boolean={true},response:suspend ()->MarketReply)=
        ListingFormVideoStatusBinding(p,edit,ListingVideoScope(origin,owner,item),
            MarketTransport{p.requests+=it;response()},current,true)
    private fun mount(p:Port,b:ListingFormVideoStatusBinding?,initial:MarketListing?=edit){
        ui.setContent{
            val open=androidx.compose.runtime.remember{mutableStateOf(true)}
            MaterialTheme{
                if(open.value)ListingForm(p,initial,{_,_->p.staged++},b){open.value=false}
                else Text("Fechado")
            }
        }
    }
    private fun scroll(m:SemanticsMatcher)=ui.onNode(hasScrollToIndexAction()).performScrollToNode(m)
    private fun action(text:String){scroll(hasText(text));ui.onNodeWithText(text).performClick()}
    private fun status(text:String){scroll(hasTestTag("listing.video.status"));ui.onNodeWithTag("listing.video.status").assertTextEquals(text)}
    private fun noWrites(p:Port){ui.runOnIdle{check(p.saves==0 && p.prices==0 && p.staged==0)}}
    private fun exactRead(p:Port){ui.runOnIdle{
        val r=p.requests.single();check(r.method=="GET" && r.path=="rest/v1/items")
        check(r.query["user_id"]=="eq.$owner" && r.query["id"]=="eq.$item")
    }}
    @Test fun ordinaryEditContainsNoStatusAndNoRead(){
        val p=Port();mount(p,null)
        scroll(hasText("Voltar"));ui.onNodeWithTag("listing.video.check").assertDoesNotExist()
        ui.runOnIdle{check(p.requests.isEmpty())};noWrites(p)
    }
    @Test fun explicitExistingVideoCheckIsReadOnlyAndKeepsDraftClean(){
        val p=Port();mount(p,binding(p){reply(video)})
        status("Vídeo ainda não consultado.")
        ui.runOnIdle{check(p.requests.isEmpty())}
        action("Consultar vídeo");status("Vídeo existente. Edição indisponível nesta prévia.")
        exactRead(p);noWrites(p)
        action("Voltar");ui.onNodeWithText("Fechado").assertExists()
        ui.onNodeWithText("Descartar alterações?").assertDoesNotExist()
    }
    @Test fun ownedAbsentAndUnavailableNeverEnableEditing(){
        val p=Port();var available=true
        mount(p,binding(p){if(available)reply(null) else MarketReply(403)})
        action("Consultar vídeo");status("Nenhum vídeo neste anúncio.")
        ui.runOnIdle{available=false}
        action("Consultar vídeo");status("Não foi possível conferir o vídeo.")
        ui.runOnIdle{check(p.requests.size==2 && p.requests.all{it.method=="GET"})};noWrites(p)
    }
    @Test fun dirtyPhotoDraftRemainsDirtyWithoutStatusMutation(){
        val p=Port();mount(p,binding(p){reply(video)})
        action("Remover");action("Consultar vídeo")
        status("Vídeo existente. Edição indisponível nesta prévia.")
        action("Voltar");ui.onNodeWithText("Descartar alterações?").assertIsDisplayed()
        ui.onNodeWithText("Continuar editando").performClick()
        scroll(hasText("Fotos: 0/10"));ui.onNodeWithText("Fotos: 0/10").assertExists()
        noWrites(p);exactRead(p)
    }
    @Test fun mismatchedRepositoryCannotAdmitFixtureBinding(){
        val p=Port();val foreign=Port();mount(foreign,binding(p){error("unexpected read")})
        scroll(hasText("Voltar"));ui.onNodeWithTag("listing.video.check").assertDoesNotExist()
        ui.runOnIdle{check(p.requests.isEmpty() && foreign.requests.isEmpty())};noWrites(foreign)
    }
    @Test fun equalCopyMismatchPermanentlyRetiresEvenIfOriginalListingReturns(){
        val p=Port();val b=binding(p){error("unexpected read")}
        val candidate=mutableStateOf(edit.copy(),androidx.compose.runtime.referentialEqualityPolicy())
        check(candidate.value == edit && candidate.value !== edit)
        ui.setContent{MaterialTheme{ListingForm(p,candidate.value,{_,_->p.staged++},b){}}}
        scroll(hasText("Voltar"));ui.onNodeWithTag("listing.video.check").assertDoesNotExist()
        // Referential state policy is important: same-value replacement must recompose.
        ui.runOnIdle{candidate.value=edit}
        ui.waitForIdle();scroll(hasText("Voltar"));ui.onNodeWithTag("listing.video.check").assertDoesNotExist()
        ui.runOnIdle{check(!b.admits(p,edit));check(p.requests.isEmpty())}
        noWrites(p)
    }
    @Test fun ordinarySubmitAfterCheckStillUsesOnlyOriginalPriceAndSave(){
        val p=Port();mount(p,binding(p){reply(video)})
        action("Consultar vídeo");status("Vídeo existente. Edição indisponível nesta prévia.")
        val name=hasSetTextAction() and hasText("Nome")
        scroll(name);ui.onNode(name).performTextReplacement("Livro B")
        scroll(isToggleable());ui.onNode(isToggleable()).performClick()
        action("Enviar para análise")
        scroll(hasText("Concluir"));ui.onNodeWithText("Concluir").assertExists()
        ui.runOnIdle{check(p.prices==1 && p.saves==1 && p.staged==0)}
        exactRead(p);action("Concluir");ui.onNodeWithText("Fechado").assertExists()
    }
    @Test fun explicitStickyRetirementSurvivesImmediateRouteReturn(){
        val p=Port();val current=mutableStateOf(true);val waiting=CompletableDeferred<MarketReply>()
        val b=binding(p,{current.value}){waiting.await()}
        mount(p,b);action("Consultar vídeo");status("Consultando vídeo…")
        // Simulate host synchronous retirement even if snapshotFlow never sees
        // the intermediate false value. A fresh route must create a new binding.
        ui.runOnIdle{current.value=false;b.retire();current.value=true}
        check(waiting.complete(reply(video)))
        ui.waitForIdle();scroll(hasText("Voltar"))
        ui.onNodeWithTag("listing.video.status").assertDoesNotExist()
        ui.onNodeWithTag("listing.video.check").assertDoesNotExist()
        exactRead(p);noWrites(p)
    }
    @Test fun retiredLeaseNeverPublishesLateResultOrBlocksBack(){
        val p=Port();val current=mutableStateOf(true);val waiting=CompletableDeferred<MarketReply>()
        mount(p,binding(p,{current.value}){waiting.await()})
        action("Consultar vídeo");status("Consultando vídeo…")
        ui.runOnIdle{current.value=false}
        check(waiting.complete(reply(video)))
        ui.waitForIdle();scroll(hasText("Voltar"))
        ui.onNodeWithTag("listing.video.status").assertDoesNotExist()
        action("Voltar");ui.onNodeWithText("Fechado").assertExists();noWrites(p)
    }
}
