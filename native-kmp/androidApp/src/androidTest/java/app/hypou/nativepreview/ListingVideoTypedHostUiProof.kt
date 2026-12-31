package app.hypou.nativepreview

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.hypou.account.*
import app.hypou.bridge.*
import app.hypou.market.*
import app.hypou.shared.*
import io.ktor.client.engine.mock.*
import io.ktor.http.*
import io.ktor.http.content.OutgoingContent
import io.ktor.utils.io.ByteReadChannel
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Actual Android Compose edit route with the typed host/account bridge and
 * Ktor MockEngine only. No network/provider, product flags or live credentials.
 * The default production renderer remains held by its BuildConfig gate and
 * default-null port. This proof explicitly mounts its typed rendering helper.
 */
@RunWith(AndroidJUnit4::class)
class ListingVideoTypedHostUiProof {
    @get:Rule val ui=createAndroidComposeRule<ComponentActivity>()
    private companion object {
        const val owner="00000000-0000-4000-8000-000000000001"
        const val item="00000000-0000-4000-8000-000000000002"
        const val photo="00000000-0000-4000-8000-000000000003"
        const val origin="https://fixture.example.invalid"
        const val key="sb_publishable_fixture_only"
        const val rawSession="""{"access_token":"fixture-access","refresh_token":"fixture-never-refresh","expires_at":9000,"user":{"id":"00000000-0000-4000-8000-000000000001","identities":[{"provider":"email"}]}}"""
    }
    private val listing=MarketListing(item,"Livro de teste","Descricao","Livros","used","BH",2000,1,listOf(MarketPhoto(photo,true)),false,editing=true)
    private class Memory:AccountVault,AccountLifecycle {
        var raw:String?=rawSession;var writes=0;var reads=0;var clears=0;var device=0
        override fun load():String? {reads++;return raw}
        override fun store(session:String?){writes++;raw=session}
        override fun nowEpochSeconds()=1000L
        override suspend fun clearPrivateData(previousUserId:String?){clears++}
        override suspend fun devicePushToken():String?{device++;return null}
        override suspend fun forgetDevicePushToken(){device++}
    }
    private inner class Repository:MarketRepository by MarketFixture(){
        var prices=0;var saves=0;var staged=0
        override suspend fun listings()=listOf(listing)
        override suspend fun trades()=emptyList<MarketTrade>()
        override suspend fun price(listing:MarketListing):MarketPriceReview{prices++;return MarketPriceReview()}
        override suspend fun save(listing:MarketListing):MarketModeration{saves++;return MarketModeration("queued","Salvo")}
    }
    private inner class Fixture(
        val memory:Memory,val slot:SyntheticListingVideoHost.Slot,val http:AccountHttp,
        val host:InstalledHost,val member:HostMember,val route:HostListingVideoRouteTicket,
        val port:ListingVideoHostReadPort,val metadata:AtomicInteger,val profile:AtomicInteger,
        val ordinary:AtomicInteger,val entered:CompletableDeferred<Unit>,
    ){
        val repository=Repository()
        val startingReads=memory.reads
        val startingWrites=memory.writes
        fun close()=runBlocking{withContext(Dispatchers.Main.immediate){route.lifetime.retire();member.close();http.close();host.close()}}
    }
    private fun fixture(held:CompletableDeferred<Unit>?=null):Fixture=runBlocking {
        withContext(Dispatchers.Main.immediate) {
            assertFalse(BuildConfig.HYPOU_STAGING_ENABLED)
            assertFalse(BuildConfig.HYPOU_ANDROID_LISTING_VIDEO_STATUS)
            assertFalse(BuildConfig.HYPOU_ANDROID_VOICE_SDK)
            assertFalse(BuildConfig.HYPOU_ANDROID_GOOGLE_ENABLED)
            val memory=Memory();val slot=SyntheticListingVideoHost.observed(memory)
            val metadata=AtomicInteger();val profile=AtomicInteger();val ordinary=AtomicInteger()
            val entered=CompletableDeferred<Unit>()
            val engine=MockEngine { request ->
                check(request.method==HttpMethod.Get && request.url.host=="fixture.example.invalid" &&
                    request.url.protocol==URLProtocol.HTTPS &&
                    request.headers.getAll(HttpHeaders.Authorization)==listOf("Bearer fixture-access") &&
                    request.headers.getAll("apikey")==listOf(key) && request.body is OutgoingContent.NoContent)
                when(request.url.encodedPath){
                    "/rest/v1/profiles"->{
                        check(request.url.parameters.names()==setOf("select","user_id","limit"))
                        check(request.url.parameters.getAll("select")==listOf("user_id,display_name,location,bio,onboarding_completed"))
                        check(request.url.parameters.getAll("user_id")==listOf("eq.$owner"))
                        check(request.url.parameters.getAll("limit")==listOf("1"))
                        check(profile.incrementAndGet()==1)
                        respond(ByteReadChannel("""[{"user_id":"$owner","display_name":"Synthetic","onboarding_completed":true}]""".encodeToByteArray()),
                            HttpStatusCode.OK,headersOf(HttpHeaders.ContentType,"application/json"))
                    }
                    "/rest/v1/items"->{
                        check(request.url.parameters.names()==setOf("id","user_id","select","deleted_at","status"))
                        check(request.url.parameters.getAll("id")==listOf("eq.$item"))
                        check(request.url.parameters.getAll("user_id")==listOf("eq.$owner"))
                        check(request.url.parameters.getAll("select")==listOf("id,user_id,status,deleted_at,item_videos(id,user_id,item_id,video_url,thumbnail_url)"))
                        check(request.url.parameters.getAll("deleted_at")==listOf("is.null"))
                        check(request.url.parameters.getAll("status")==listOf("neq.deleted"))
                        check(request.headers.getAll(HttpHeaders.AcceptEncoding)==listOf("identity"))
                        metadata.incrementAndGet();entered.complete(Unit);held?.await()
                        respond(ByteReadChannel("""[{"id":"$item","user_id":"$owner","status":"active","deleted_at":null,"item_videos":[]}]""".encodeToByteArray()),
                            HttpStatusCode.OK,headersOf(HttpHeaders.ContentType,"application/json"))
                    }
                    else->error("unexpected synthetic route")
                }
            }
            val http=AccountHttp(engine,origin,key)
            val service=AccountService(http,slot.vault,memory)
            val graph=HostGraph.injected(StagingConfig(origin,key),service,SessionGate(),
                CredentialSource{ordinary.incrementAndGet();error("ordinary token not permitted")}){
                ClientSlot(ApiTransport{ordinary.incrementAndGet();error("ordinary API not permitted")},{})
            }
            val host=SyntheticListingVideoHost.build(graph,engine,slot)
            try{
                val member=checkNotNull(graph.refresh(owner))
                check(profile.get()==1 && metadata.get()==0 && ordinary.get()==0)
                val state=AvatarHostJourneyState(AndroidHostJourney().beginRefresh(owner).let{
                    it.finishRefresh(it.generation,member)
                }.select(Tab.TRADES),listingVideoEnabled=true)
                val journey by state
                val route=checkNotNull(state.captureListingVideo(member,journey.routeGeneration))
                val port=checkNotNull(ListingVideoHostReadPort.bind(host,member,route))
                Fixture(memory,slot,http,host,member,route,port,metadata,profile,ordinary,entered)
            }catch(t:Throwable){http.close();host.close();throw t}
        }
    }
    private fun mount(f:Fixture) {
        ui.setContent {
            MaterialTheme {
                val access=rememberListingVideoBoundAccess(f.host,f.member,f.route,f.repository,f.port)
                CompositionLocalProvider(LocalListingVideoStatusAccess provides access) {
                    MarketScreen(f.repository,{_,_->f.repository.staged++},fixture=false)
                }
            }
        }
        ui.waitUntil(timeoutMillis=5000){ui.activity.hasWindowFocus()}
    }
    private fun scroll(m:SemanticsMatcher)=ui.onNode(hasScrollToIndexAction()).performScrollToNode(m)
    private fun action(text:String){scroll(hasText(text));ui.onNodeWithText(text).performClick()}
    private fun enter(){action("Livro de teste · Editar");scroll(hasText("Voltar"))}
    private fun status(text:String){scroll(hasTestTag("listing.video.status"));ui.onNodeWithTag("listing.video.status").assertTextEquals(text)}
    private fun noWrites(f:Fixture,externalWrites:Int=0){ui.runOnIdle{
        check(f.repository.prices==0 && f.repository.saves==0 && f.repository.staged==0)
        check(f.memory.writes==f.startingWrites+externalWrites && f.memory.clears==0 && f.memory.device==0)
        check(f.ordinary.get()==0 && f.profile.get()==1)
    }}
    private fun noStatus(){
        ui.waitUntil(timeoutMillis=5000){ui.onAllNodesWithTag("listing.video.status").fetchSemanticsNodes().isEmpty()}
        ui.onNodeWithTag("listing.video.check").assertDoesNotExist()
    }
    @Test fun realDefaultOffWrapperCannotExposeOrDispatchEvenWithValidSyntheticPort(){
        val f=fixture()
        val market=AndroidMarketSession(ui.activity,owner,origin){_->MarketTransport{error("ordinary fixture transport forbidden")}}
        try {
            ui.setContent {
                MaterialTheme {
                    val access=rememberListingVideoHostAccess(f.host,f.member,f.route,market,f.port)
                    CompositionLocalProvider(LocalListingVideoStatusAccess provides access) {
                        MarketScreen(f.repository,{_,_->f.repository.staged++},fixture=false)
                    }
                }
            }
            enter();ui.onNodeWithTag("listing.video.check").assertDoesNotExist()
            ui.onNodeWithTag("listing.video.status").assertDoesNotExist()
            ui.runOnIdle{check(f.metadata.get()==0 && f.memory.reads==f.startingReads)}
            noWrites(f)
        }finally{ui.runOnUiThread{market.close()};f.close()}
    }
    @Test fun actualTypedOwnerEditorReadsOnlyAfterExplicitActionAndDoesNotWrite(){
        val f=fixture()
        try{
            mount(f);enter();status("Vídeo ainda não consultado.")
            ui.runOnIdle{check(f.metadata.get()==0 && f.memory.reads==f.startingReads)}
            action("Consultar vídeo");status("Nenhum vídeo neste anúncio.")
            ui.runOnIdle{check(f.metadata.get()==1 && f.memory.reads>f.startingReads)}
            action("Voltar");ui.onNodeWithText("Descartar alterações?").assertDoesNotExist()
            noWrites(f)
        }finally{f.close()}
    }
    @Test fun routeRetirementDuringActualHeldReadDropsLateReceiptAndCannotRearm(){
        val release=CompletableDeferred<Unit>();val f=fixture(release)
        try{
            mount(f);enter();action("Consultar vídeo");status("Consultando vídeo…")
            ui.waitUntil(timeoutMillis=5000){f.entered.isCompleted}
            ui.runOnIdle{f.route.lifetime.retire()}
            release.complete(Unit);noStatus()
            scroll(hasText("Voltar"));ui.onNodeWithTag("listing.video.check").assertDoesNotExist()
            ui.runOnIdle{check(f.metadata.get()==1)};noWrites(f)
        }finally{release.complete(Unit);f.close()}
    }
    @Test fun observedCredentialEpochReplacementDuringHeldReadDropsAndCannotRearm(){
        val release=CompletableDeferred<Unit>();val f=fixture(release)
        try{
            mount(f);enter();action("Consultar vídeo");status("Consultando vídeo…")
            ui.waitUntil(timeoutMillis=5000){f.entered.isCompleted}
            ui.runOnIdle{
                val raw=f.memory.raw;f.slot.vault.store(null);f.slot.vault.store(raw)
                check(f.memory.raw==raw)
            }
            release.complete(Unit);noStatus()
            scroll(hasText("Voltar"));ui.onNodeWithTag("listing.video.check").assertDoesNotExist()
            ui.runOnIdle{check(f.metadata.get()==1)};noWrites(f,externalWrites=2)
        }finally{release.complete(Unit);f.close()}
    }
}
