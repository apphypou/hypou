package app.hypou.explore

import app.hypou.shared.*
import kotlinx.coroutines.*
import kotlin.test.*

class ExploreSharedListingTest {
    private val first="c0000000-0000-4000-8000-000000000001"
    private val other="c0000000-0000-4000-8000-000000000002"
    private val seller="c0000000-0000-4000-8000-000000000003"
    private val viewer="c0000000-0000-4000-8000-000000000004"
    private fun row(id:String)=ExploreAd(id,seller,"Estante","Casa",4000)
    private class Delayed(val feed:ExploreAd):ExplorePort,ExploreAccessSignal{
        var deny:(()->Unit)?=null
        val lookups=mutableListOf<String>();val ok=mutableListOf<(ExploreAd?)->Unit>();val errors=mutableListOf<()->Unit>()
        override fun onAccessDenied(listener:(()->Unit)?){deny=listener}
        override fun page(criteria:ExploreCriteria,after:ExplorePageKey?,success:(ExploreBatch)->Unit,failure:()->Unit)=success(ExploreBatch(listOf(feed),null))
        override fun listing(id:String,success:(ExploreAd?)->Unit,failure:()->Unit){lookups+=id;ok+=success;errors+=failure}
        override fun advertiser(id:String,success:(Advertiser?)->Unit,failure:()->Unit)=error("no full profile read")
    }
    @Test fun outsideFeedStartsEmptyAndRestoresThePreviouslyAnchoredFeed(){
        val p=Delayed(row(first));val c=ExploreController(p);c.start();c.anchor(first,119)
        assertTrue(c.openSharedListing(other.uppercase()));assertNull(c.state.active)
        assertEquals(ExplorePhase.LOADING,c.state.surfacePhase);assertEquals(listOf(other),p.lookups)
        p.ok[0](row(other));assertEquals(other,c.state.active?.id);assertEquals(ExplorePhase.READY,c.state.surfacePhase)
        c.back();assertEquals(ExploreSurface.FEED,c.state.surface);assertEquals(listOf(first),c.state.rows.map{it.id})
        assertEquals(ExploreViewport(first,0,119),c.restoreViewport())
    }
    @Test fun validationNeverNavigatesOnRawURLOrNonUUID(){
        val p=Delayed(row(first));val c=ExploreController(p)
        listOf("","fixture-12","https://app.hypou.app/item/$first"," $first","$first/","$other?x=1").forEach{assertFalse(c.openSharedListing(it))}
        assertEquals(ExploreSurface.FEED,c.state.surface);assertTrue(p.lookups.isEmpty())
    }
    @Test fun mismatchOrTransportErrorDoesNotShowDataAndRetryUsesTheOriginalId(){
        val p=Delayed(row(first));val c=ExploreController(p)
        c.openSharedListing(other);p.ok[0](row(first));assertNull(c.state.active);assertEquals(ExplorePhase.FAILED,c.state.surfacePhase)
        c.retry();p.errors[1]();assertEquals(ExplorePhase.FAILED,c.state.surfacePhase)
        c.retry();p.ok[2](null);assertEquals(ExplorePhase.MISSING,c.state.surfacePhase);assertNull(c.state.active)
        assertEquals(listOf(other,other,other),p.lookups)
    }
    @Test fun newestTapWinsAndBackCancelsPendingLookup(){
        val p=Delayed(row(first));val c=ExploreController(p)
        c.openSharedListing(first);c.openSharedListing(other);p.ok[0](row(first));assertNull(c.state.active)
        c.back();p.ok[1](row(other));assertNull(c.state.active);assertEquals(ExploreSurface.FEED,c.state.surface)
    }
    @Test fun denialAndAccountSwitchDropLateCompletions(){
        val p=Delayed(row(first));val c=ExploreController(p);c.openSharedListing(first);p.deny!!()
        assertFalse(c.openSharedListing(other));p.ok[0](row(first));assertNull(c.state.active);assertTrue(c.state.accessDenied)
        val member=ExploreController(Delayed(row(first)));val p2=Delayed(row(first));val old=ExploreController(p2)
        old.openSharedListing(first);old.disposeSession();p2.ok[0](row(first))
        assertFalse(old.openSharedListing(other));assertNull(old.state.active);assertNull(member.state.active)
    }
    private fun real(owner:String?,reply:(ApiRequest)->ApiResponse)=ExploreController(ExploreReadPort(ApiTransport{reply(it)},owner,CoroutineScope(Dispatchers.Unconfined)))
    private fun jsonRow(id:String)="""[{"id":"$id","user_id":"$seller","name":"Estante","category":"Casa","market_value":4000,"item_images":[]}]"""
    @Test fun visitorLoadsOnlyTheScopedItemAndMinimalPublicOwnerPresence(){
        val seen=mutableListOf<ApiRequest>();val c=real(null){q->
            seen+=q;assertFalse(q.authenticated);assertEquals("GET",q.method)
            when(q.path.last()){
                "items"->{assertEquals("eq.$other",q.query["id"]);assertEquals("eq.active",q.query["status"]);assertEquals("gt.0",q.query["available_quantity"]);ApiResponse(200,jsonRow(other))}
                "public_profiles"->{assertEquals(mapOf("select" to "user_id","user_id" to "eq.$seller","limit" to "1"),q.query);ApiResponse(200,"""[{"user_id":"$seller"}]""")}
                else->error("unexpected route")
            }
        }
        assertTrue(c.openSharedListing(other));assertEquals(other,c.state.active?.id);assertEquals(2,seen.size)
    }
    @Test fun emptyRowsAndInvisibleSellerAreMissingButEndpoint404IsNotProofOfSale(){
        val empty=real(null){ApiResponse(200,"[]")};empty.openSharedListing(first);assertEquals(ExplorePhase.MISSING,empty.state.surfacePhase)
        val hidden=real(null){when(it.path.last()){"items"->ApiResponse(200,jsonRow(first));else->ApiResponse(200,"[]")}}
        hidden.openSharedListing(first);assertEquals(ExplorePhase.MISSING,hidden.state.surfacePhase);assertNull(hidden.state.active)
        val unavailableRestEndpoint=real(null){ApiResponse(404,"")};unavailableRestEndpoint.openSharedListing(first)
        assertEquals(ExplorePhase.FAILED,unavailableRestEndpoint.state.surfacePhase);assertNull(unavailableRestEndpoint.state.active)
    }
    @Test fun signedIn403StopsProtectedDisclosure(){
        val c=real(viewer){assertTrue(it.authenticated);ApiResponse(403,"")};c.openSharedListing(other)
        assertTrue(c.state.accessDenied);assertNull(c.state.active);assertFalse(c.openSharedListing(other))
    }
}
