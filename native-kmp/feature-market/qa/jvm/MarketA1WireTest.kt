package app.hypou.market.qa
import app.hypou.market.*
import app.hypou.shared.*
import io.ktor.client.engine.mock.*
import io.ktor.http.*
import kotlinx.coroutines.runBlocking
import kotlin.test.*

/** Real A1 Ktor + A4 Ktor clients run against one in-process engine. No DNS or production traffic. */
class MarketA1WireTest {
    private val owner="11111111-1111-4111-8111-111111111111";private val item="22222222-2222-4222-8222-222222222222";private val photo="33333333-3333-4333-8333-333333333333"
    @Test fun stalePickerDoesNotWriteAfterMemberClosed() {
        val vault=MemoryOnlyVault();val engine=MockEngine{error("no HTTP allowed")}
        val c=MarketConnection(owner,"https://member.invalid",null,AccessTokenProvider{null},engine,vault,vault)
        val repository=c.repository;val callback:(ByteArray)->Unit={repository.stagePhoto(photo,it)}
        try { c.close();assertFails{callback(byteArrayOf(1,2,3))};assertTrue(vault.bytes.isEmpty()) } finally {engine.close()}
    }
    @Test fun staleSheetCannotReadPrivateMediaOrInspectAndAcknowledgePriorOwnerJournal()=runBlocking {
        val vault=MemoryOnlyVault();val engine=MockEngine{error("no HTTP allowed")}
        val c=MarketConnection(owner,"https://member.invalid",null,AccessTokenProvider{null},engine,vault,vault)
        val r=c.repository
        try { r.stagePhoto(photo,byteArrayOf(1,2,3));c.close()
            assertFails{r.photoForUpload(photo)};assertFails{r.pending()};assertFails{r.acknowledge("l-"+item)}
            assertContentEquals(byteArrayOf(1,2,3),vault.bytes[owner to photo])
        } finally {engine.close()}; Unit
    }
    @Test fun stagedMediaRequiresTheMatchingLiveAccountAndRetainedViewsCannotReachNetwork()=runBlocking {
        val media=MemoryOnlyVault();var calls=0;val engine=MockEngine{calls++;error("no HTTP allowed")}
        val c=MarketConnection(owner,"https://member.invalid",null,AccessTokenProvider{"not-used"},engine,media,media)
        val r=c.repository
        try {r.requireActiveOwner(owner);assertFails{r.requireActiveOwner(item)}
            c.close();assertFails{r.requireActiveOwner(owner)};assertFails{r.listings()};assertFails{r.previews(item)}
            assertEquals(0,calls)
        } finally{engine.close()}; Unit
    }
    @Test fun actualA1AndMediaClientSendAuthenticatedScopedRequestsWithoutLoggingOrRedirects()=runBlocking {
        val captured=mutableListOf<String>();var photoWrites=0;var received:ByteArray?=null
        val media=MemoryOnlyVault()
        val engine=MockEngine { req->
            assertEquals("market.example.invalid",req.url.host);assertEquals("Bearer test-session",req.headers[HttpHeaders.Authorization])
            assertEquals("public-test",req.headers["apikey"]);captured+=req.method.value+" "+req.url.encodedPath
            val body=when(req.url.encodedPath) {
                "/rest/v1/items"->{assertEquals("return=representation",req.headers["Prefer"]);assertContains(req.body.toByteArray().decodeToString(),"pending_moderation");"[{}]"}
                "/rest/v1/item_images"->"[]"
                "/storage/v1/object/item-images/$owner/$item/$photo.jpg"->{photoWrites++;assertEquals("false",req.headers["x-upsert"]);assertEquals(ContentType.Image.JPEG,req.body.contentType);received=req.body.toByteArray();"{}"}
                "/functions/v1/moderate-item"->"""{"approved":true,"reason":""}"""
                else->error("unexpected request")
            }
            respond(body,HttpStatusCode.OK,headersOf(HttpHeaders.ContentType,"application/json"))
        }
        val c=MarketConnection(owner,"https://market.example.invalid","public-test",AccessTokenProvider{"test-session"},engine,media,media)
        try {
            val jpeg=byteArrayOf(-1,-40,1,-1,-39);c.repository.stagePhoto(photo,jpeg)
            assertTrue(captured.isEmpty());assertTrue(c.repository.pending().isEmpty())
            val d=MarketListing(item,"Violão","Acústico","Instrumentos","used","BH",200,1,listOf(MarketPhoto(photo,false,jpeg.size)),true)
            assertEquals("approved",c.repository.save(d).state);assertEquals(1,photoWrites);assertContentEquals(jpeg,received)
            assertEquals("POST /functions/v1/moderate-item",captured.last())
        } finally{c.close();engine.close()}
    }
    @Test fun missingSessionDoesNotReachEngine()=runBlocking {
        var calls=0;val engine=MockEngine{calls++;error("Should not send")}
        val media=MemoryOnlyVault();val c=MarketConnection(owner,"https://market.example.invalid",null,AccessTokenProvider{null},engine,media,media)
        try {assertFailsWith<SignInRequired>{c.repository.trades()};assertEquals(0,calls)}finally{c.close();engine.close()}
    }
    @Test fun ownedAssetAndHeaderOverridesAreRejectedBeforeEitherLane()=runBlocking {
        var calls=0;val wire=A1MarketTransport(owner,ApiTransport {calls++;ApiResponse(200,"[]")},MarketBinaryGateway {calls++;200})
        assertFails{wire.send(MarketRequest("POST","storage/v1/object/item-images/$item/$item/$photo.jpg",headers=mapOf("x-upsert" to "false","Content-Type" to "image/jpeg"),uploadPhotoID=photo))}
        assertFails{wire.send(MarketRequest("GET","rest/v1/items",headers=mapOf("Authorization" to "test")))}
        assertFails{wire.send(MarketRequest("GET","https://example.invalid/other"))}
        assertEquals(0,calls)
    }
    @Test fun boundedRedirectAndHttpErrorsBecomeStatusNotJSONOrSuccess()=runBlocking {
        var calls=0;val engine=MockEngine {calls++; respond("",HttpStatusCode.TemporaryRedirect,headersOf(HttpHeaders.Location,"https://other.invalid/"))}
        val json=KtorApiTransport("https://market.example.invalid",null,AccessTokenProvider{"test"},engine)
        try {val wire=A1MarketTransport(owner,json,MarketBinaryGateway {error("no upload")})
            assertEquals(307,wire.send(MarketRequest("GET","rest/v1/items")).status);assertEquals(1,calls)
        }finally{json.close();engine.close()}
    }
}
private class MemoryOnlyVault:MarketJournalStorage,MarketPhotoVault {
    val rows=mutableMapOf<Pair<String,String>,String>();val bytes=mutableMapOf<Pair<String,String>,ByteArray>()
    override fun keys(owner:String)=rows.keys.filter{it.first==owner}.map{it.second}
    override fun read(owner:String,key:String)=rows[owner to key]
    override fun replace(owner:String,key:String,expected:String?,next:String?):Boolean{
        if(rows[owner to key]!=expected)return false;if(next==null)rows.remove(owner to key) else rows[owner to key]=next;return true
    }
    override fun stage(owner:String,id:String,jpeg:ByteArray){bytes[owner to id]=jpeg}
    override fun load(owner:String,id:String)=bytes[owner to id]
    override fun remove(owner:String,id:String){bytes.remove(owner to id)}
}
