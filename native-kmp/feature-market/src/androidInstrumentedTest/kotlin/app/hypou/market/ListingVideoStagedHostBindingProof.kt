package app.hypou.market

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import app.hypou.shared.ApiRequest
import app.hypou.shared.ApiResponse
import app.hypou.shared.ApiTransport
import kotlinx.coroutines.CompletableDeferred
import org.junit.Rule
import org.junit.Test

/** Actual Market list/edit entry and staged read adapter with synthetic owner
 * state and in-memory API only. No real credentials or provider.
 */
class ListingVideoStagedHostBindingProof {
    @get:Rule val ui=createAndroidComposeRule<ComponentActivity>()
    private val owner="00000000-0000-4000-8000-000000000001"
    private val item="00000000-0000-4000-8000-000000000002"
    private val other="00000000-0000-4000-8000-000000000003"
    private val photo="00000000-0000-4000-8000-000000000004"
    private val origin="https://fixture.example.invalid"
    private val listing=MarketListing(item,"Livro de teste","Descricao","Livros","used","BH",2000,1,
        listOf(MarketPhoto(photo,true)),false,editing=true)
    private fun present()=ApiResponse(200,"""[{"id":"$item","user_id":"$owner","status":"active","deleted_at":null,"item_videos":{"id":"$other","item_id":"$item","user_id":"$owner","video_url":"$origin/functions/v1/item-media/item-videos/$owner/$item/$other.mp4","thumbnail_url":null}}]""")
    private inner class Port:MarketRepository by MarketFixture(){
        var prices=0;var saves=0;var staged=0;var captures=0;var checks=0
        val requests=mutableListOf<ApiRequest>()
        override suspend fun listings()=listOf(listing)
        override suspend fun trades()=emptyList<MarketTrade>()
        override suspend fun price(listing:MarketListing):MarketPriceReview{prices++;return MarketPriceReview()}
        override suspend fun save(listing:MarketListing):MarketModeration{saves++;return MarketModeration("queued","Salvo")}
    }
    private fun access(port:Port,enabled:Boolean=true,current:()->Boolean={true},matches:()->Boolean={true},reply:suspend ()->ApiResponse={present()})=
        AndroidListingVideoStatusAccess(port,owner,origin,ApiTransport{q->port.requests+=q;reply()},current,{
            port.captures++
            ListingVideoLocalCredentialWitness{port.checks++;matches()}
        },enabled)
    private fun mount(port:Port,access:AndroidListingVideoStatusAccess?){
        ui.setContent{MaterialTheme{CompositionLocalProvider(LocalListingVideoStatusAccess provides access){
            MarketScreen(port,{_,_->port.staged++},fixture=false)
        }}}
    }
    private fun scroll(m:SemanticsMatcher)=ui.onNode(hasScrollToIndexAction()).performScrollToNode(m)
    private fun action(text:String){scroll(hasText(text));ui.onNodeWithText(text).performClick()}
    private fun status(text:String){scroll(hasTestTag("listing.video.status"));ui.onNodeWithTag("listing.video.status").assertTextEquals(text)}
    private fun enter(){action("Livro de teste · Editar");scroll(hasText("Voltar"))}
    private fun noWrites(port:Port){ui.runOnIdle{check(port.saves==0 && port.prices==0 && port.staged==0)}}
    private fun exactRead(port:Port){ui.runOnIdle{
        val q=port.requests.single()
        check(q==ApiRequest("GET",listOf("rest","v1","items"),mapOf(
            "id" to "eq.$item","user_id" to "eq.$owner",
            "select" to "id,user_id,status,deleted_at,item_videos(id,user_id,item_id,video_url,thumbnail_url)",
            "deleted_at" to "is.null","status" to "neq.deleted"),authenticated=true))
    }}
    @Test fun defaultOffNoHostReadOrCredentialCapture(){
        val port=Port();mount(port,access(port,enabled=false))
        enter();ui.onNodeWithTag("listing.video.check").assertDoesNotExist()
        ui.runOnIdle{check(port.captures==0 && port.checks==0 && port.requests.isEmpty())};noWrites(port)
    }
    @Test fun admittedExistingEditorOnlyReadsAfterExplicitAction(){
        val port=Port();mount(port,access(port));enter()
        status("Vídeo ainda não consultado.")
        ui.runOnIdle{check(port.captures==0 && port.requests.isEmpty())}
        action("Consultar vídeo");status("Vídeo existente. Edição indisponível nesta prévia.")
        exactRead(port);ui.runOnIdle{check(port.captures==1 && port.checks>=2)};noWrites(port)
        action("Voltar");ui.onNodeWithText("Descartar alterações?").assertDoesNotExist()
    }
    @Test fun generationReplacementWhileVisibleRetiresOldStatusWithoutImplicitRead(){
        val port=Port();val epoch=mutableStateOf<Any?>(Any());val captured=epoch.value
        mount(port,access(port,current={epoch.value===captured}));enter()
        action("Consultar vídeo");status("Vídeo existente. Edição indisponível nesta prévia.")
        ui.runOnIdle{epoch.value=null;epoch.value=Any()}
        ui.waitForIdle();scroll(hasText("Voltar"));ui.onNodeWithTag("listing.video.status").assertDoesNotExist()
        exactRead(port);noWrites(port)
    }
    @Test fun deniedLocalCredentialCannotStartMetadataGet(){
        val port=Port();mount(port,access(port,matches={false}));enter()
        action("Consultar vídeo")
        ui.waitUntil(timeoutMillis=5000){ui.onAllNodesWithTag("listing.video.check").fetchSemanticsNodes().isEmpty()}
        ui.runOnIdle{check(port.captures==1 && port.checks==1 && port.requests.isEmpty())}
        noWrites(port)
    }
    @Test fun changedBearerDuringReadReturnsNoStatusAndCannotRearm(){
        val port=Port();val valid=mutableStateOf(true);val response=CompletableDeferred<ApiResponse>()
        mount(port,access(port,matches={valid.value}){response.await()});enter()
        action("Consultar vídeo");status("Consultando vídeo…")
        ui.runOnIdle{valid.value=false};check(response.complete(present()))
        ui.waitUntil(timeoutMillis=5000){ui.onAllNodesWithTag("listing.video.status").fetchSemanticsNodes().isEmpty()}
        ui.runOnIdle{valid.value=true}
        scroll(hasText("Voltar"));ui.onNodeWithTag("listing.video.check").assertDoesNotExist()
        exactRead(port);noWrites(port)
    }
    @Test fun routeRetirementBeforeLateReplyNeverReopensEditorStatus(){
        val port=Port();val response=CompletableDeferred<ApiResponse>()
        val admitted=access(port){response.await()}
        mount(port,admitted);enter();action("Consultar vídeo");status("Consultando vídeo…")
        ui.runOnIdle{admitted.retire()}
        check(response.complete(present()))
        ui.waitForIdle();scroll(hasText("Voltar"));ui.onNodeWithTag("listing.video.status").assertDoesNotExist()
        exactRead(port);noWrites(port)
    }
}
