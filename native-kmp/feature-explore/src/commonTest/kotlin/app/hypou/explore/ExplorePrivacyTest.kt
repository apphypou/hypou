package app.hypou.explore

import app.hypou.shared.*
import kotlin.test.*
import kotlinx.coroutines.*

class ExplorePrivacyTest {
    private val viewer="10000000-0000-4000-8000-000000000001"
    private val item="10000000-0000-4000-8000-000000000002"
    private val owner="10000000-0000-4000-8000-000000000003"
    private val row="""{"id":"$item","user_id":"$owner","name":"Privado","category":"Livros","market_value":100,"item_images":[{"image_url":"https://cdn.example/photo"}]}"""
    private fun response(q:ApiRequest) = when(q.path.last()) {
        "adaptive_feed" -> """{"has_more":false,"items":[{"id":"$item"}]}"""
        "items" -> "[$row]"
        "public_profiles" -> """[{"user_id":"$owner","display_name":"Pessoa","bio":"Descrição privada do perfil"}]"""
        "ratings","blocked_users" -> "[]"
        else -> "0"
    }
    private fun port(uid:String?, responder:(ApiRequest)->ApiResponse) =
        ExploreReadPort(ApiTransport{ responder(it) },uid,CoroutineScope(Dispatchers.Unconfined),listOf("https://cdn.example"))
    @Test fun guestCanReadListingButDoesNotFetchSellerBioOrReputation() {
        val calls=mutableListOf<ApiRequest>()
        val c=ExploreController(port(null){q->calls+=q;ApiResponse(200,response(q))})
        c.start();c.openListing(item)
        assertEquals(ExplorePhase.READY,c.state.surfacePhase)
        assertEquals(listOf("user_id"),calls.filter{it.path.last()=="public_profiles"}.map{it.query["select"]})
        val count=calls.size; var login:String?=null;c.requestSeller(7){login=it.id};assertEquals(item,login);c.showSeller(7)
        assertEquals(ExploreSurface.DETAIL,c.state.surface);assertNull(c.state.seller)
        assertEquals(count,calls.size,"protected seller route should not even call the guest transport")
    }
    @Test fun directAnonymousCallsToProtectedProfileFailBeforeAnyHTTP() {
        var hits=0;val p=port(null){q->hits++;ApiResponse(200,response(q))}
        var failures=0
        p.advertiser(owner,{fail("private profile exposed")},{failures++})
        p.reputation(owner,{fail("private reputation exposed")},{failures++})
        assertEquals(2,failures);assertEquals(0,hits)
    }
    @Test fun serverDeniedProtectedRefetchEvictsBufferedAdsAndMedia() {
        for(code in listOf(401,403)){
            var denied=false
            val c=ExploreController(port(viewer){q->if(denied) ApiResponse(code,"{}") else ApiResponse(200,response(q))})
            c.start();c.openListing(item);c.showSeller(11)
            assertEquals("https://cdn.example/photo",c.state.active!!.imageUrls.single());assertNotNull(c.state.seller)
            denied=true;c.refresh()
            assertTrue(c.state.rows.isEmpty(),"HTTP $code cannot be treated as an offline cache")
            assertNull(c.state.active);assertNull(c.state.seller);assertNull(c.state.reputation);assertEquals(ExploreSurface.FEED,c.state.surface)
            denied=false;c.retry();assertEquals(item,c.state.rows.single().id)
        }
    }
    @Test fun confirmedBlockedSellerCannotHydrateBioOrRatings() {
        var blocked=false
        val calls=mutableListOf<ApiRequest>();val c=ExploreController(port(viewer){q->
            calls+=q;ApiResponse(200,if(blocked && q.path.last()=="blocked_users") """[{"blocked_id":"$owner"}]""" else response(q))
        })
        c.start();c.openListing(item);blocked=true;calls.clear()
        c.requestSeller(0){fail("not anonymous")}
        assertEquals(listOf("blocked_users"),calls.map{it.path.last()});assertNull(c.state.seller);assertNull(c.state.reputation)
        assertEquals(ExplorePhase.MISSING,c.state.surfacePhase)
    }
    @Test fun thrownApiExceptionLikeKtorAlsoRevokesScreensAndDoesNotResetFilters() {
        var denied=false
        val c=ExploreController(port(viewer){q->if(denied) throw ApiHttpException(403) else ApiResponse(200,response(q))})
        c.start();c.filters("",listOf("Livros"),"0","2,00","","recent")
        c.openListing(item);assertNotNull(c.state.active);denied=true;c.refresh()
        assertEquals(ExploreCriteria(categories=setOf("Livros"),max=200),c.state.criteria)
        assertTrue(c.state.accessDenied);assertNull(c.state.active);assertTrue(c.state.rows.isEmpty())
    }
    @Test fun offlineNotAnAuthorizationRevocationKeepsCurrentListing() {
        var offline=false
        val c=ExploreController(port(viewer){q->if(offline)error("no network") else ApiResponse(200,response(q))})
        c.start();c.openListing(item);offline=true;c.refresh()
        assertEquals(item,c.state.rows.single().id);assertEquals(item,c.state.active!!.id);assertEquals(ExplorePhase.FAILED,c.state.feedPhase)
    }
}
