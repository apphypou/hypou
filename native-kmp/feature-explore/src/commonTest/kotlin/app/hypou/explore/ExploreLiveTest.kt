package app.hypou.explore

import app.hypou.shared.*
import kotlinx.coroutines.*
import kotlin.test.*

class ExploreLiveTest {
    private val ad=ExploreAd("a","s","Item","Livros",1000)
    private inner class Live(override val signedIn:Boolean):ExplorePort,ExploreLivePort {
        lateinit var stock:(Boolean)->Unit; lateinit var stockFail:()->Unit
        lateinit var offer:(ExploreAd?)->Unit;var candidates=0
        lateinit var summary:(SellerReputation)->Unit; lateinit var summaryFail:()->Unit
        override fun page(criteria:ExploreCriteria, after:ExplorePageKey?,success:(ExploreBatch)->Unit,failure:()->Unit)=success(ExploreBatch(listOf(ad),null))
        override fun listing(id:String,success:(ExploreAd?)->Unit,failure:()->Unit)=success(ad)
        override fun advertiser(id:String,success:(Advertiser?)->Unit,failure:()->Unit)=success(Advertiser("s","Anunciante"))
        override fun availability(id:String,success:(Boolean)->Unit,failure:()->Unit) { stock=success;stockFail=failure }
        override fun offerCandidate(id:String,success:(ExploreAd?)->Unit,failure:()->Unit) { offer=success;candidates++ }
        override fun reputation(sellerId:String,success:(SellerReputation)->Unit,failure:()->Unit) { summary=success;summaryFail=failure }
    }
    @Test fun validatedTargetForwardedOnceNotTabOrSubmission() {
        val port=Live(true);val c=ExploreController(port);c.start();c.openListing("a")
        val selected=mutableListOf<ExploreAd>();repeat(2){c.requestOffer({selected+=it},{fail()})}
        assertEquals(1,port.candidates);assertTrue(selected.isEmpty())
        val fresh=ad.copy(cents=1750);port.offer(fresh);port.offer(fresh)
        assertEquals(listOf(fresh),selected);assertEquals(ExploreSurface.DETAIL,c.state.surface)
    }
    @Test fun guestGetsLoginForSameItemButNeverPrivilegedRequest() {
        val port=Live(false); val c=ExploreController(port);c.start();c.openListing("a")
        var selected="";c.requestOffer({fail()},{selected=it.id})
        assertEquals("a",selected);assertEquals(0,port.candidates)
    }
    @Test fun mismatchedOwnerOrSoldTargetNeverNavigates() {
        for(candidate in listOf(null,ad.copy(sellerId="other"),ad.copy(id="other"))) {
            val port=Live(true);val c=ExploreController(port);c.start();c.openListing("a");c.requestOffer({fail()},{fail()})
            port.offer(candidate);assertEquals(ExplorePhase.MISSING,c.state.surfacePhase);assertTrue(c.state.rows.isEmpty())
        }
    }
    @Test fun disposalInvalidatesPendingNavigationAndReadbacks() {
        val port=Live(true);val c=ExploreController(port);c.start();c.openListing("a")
        c.requestOffer({fail()},{fail()});c.revalidateVisible("a");c.disposeSession()
        port.offer(ad);port.stock(true)
        assertTrue(c.state.rows.isEmpty());assertNull(c.state.active);assertEquals(ExplorePhase.IDLE,c.state.feedPhase)
    }
    @Test fun eventVerifiesAvailabilityAndClearsStaleSellerOnRemoval() {
        val port=Live(true);val c=ExploreController(port);c.start();c.openListing("a");c.showSeller(46)
        c.revalidateVisible("a");assertEquals(ExploreSurface.SELLER,c.state.surface)
        port.stockFail();assertTrue(c.state.stockCheckFailed);assertNotNull(c.state.seller)
        c.revalidateVisible("a");port.stock(false);port.summary(SellerReputation(1,50,3))
        assertEquals(ExploreSurface.DETAIL,c.state.surface);assertEquals(ExplorePhase.MISSING,c.state.surfacePhase)
        assertNull(c.state.seller);assertNull(c.state.reputation);assertTrue(c.state.rows.isEmpty())
    }
    @Test fun profileSurvivesRatingErrorRetryAndLateCallbacks() {
        val port=Live(true);val c=ExploreController(port);c.start();c.openListing("a");c.showSeller(0)
        port.summaryFail();assertNotNull(c.state.seller);assertEquals(ExplorePhase.FAILED,c.state.reputationPhase)
        c.retryReputation();port.summary(SellerReputation(0,null,0));assertEquals("Sem avaliações",c.state.reputation!!.label())
        c.back();c.showSeller(0);val old=port.summary;c.back();old(SellerReputation(6,47,9));assertNull(c.state.seller)
    }
    @Test fun previousSessionEventsCannotTouchNewAudienceOrStaleScreen() {
        val live=Live(true);val c=ExploreController(live);var painted:ExploreState?=null
        c.attach {painted=it};c.start()
        var listener:((String)->Unit)?=null;var closed=0
        c.bindEvents(ExploreEventSource { fn->listener=fn;ExploreEventSubscription{closed++} })
        val old=listener!!;old("unrelated");old("a");val pending=live.stock
        c.disposeSession();old("a");pending(false)
        assertEquals(1,closed);assertTrue(painted!!.rows.isEmpty());assertEquals(ExploreState(),c.state)
    }
    private val id="10000000-0000-4000-8000-000000000001"
    @Test fun completeRatingsPaginatesAndRoundsIncludingSecondPage() {
        val calls=mutableListOf<ApiRequest>();var summary:SellerReputation?=null
        val p=ExploreReadPort(ApiTransport { q ->
            calls+=q
            if(q.method=="POST"){assertEquals("get_profile_completed_trades",q.path.last());ApiResponse(200,"3")}
            else{
                assertEquals("ratings",q.path.last());assertEquals("id.asc",q.query["order"]);assertEquals("eq.$id",q.query["rated_id"])
                val last=q.query["id"];val indexes=if(last==null) 1..1000 else 1001..1001
                if(last!=null) assertTrue(last.endsWith("000000001000"))
                ApiResponse(200,indexes.joinToString(",","[","]"){
                    """{"id":"20000000-0000-4000-8000-${it.toString().padStart(12,'0')}","score":${if(it%2==0)5 else 4}}"""
                })
            }
        },id,CoroutineScope(Dispatchers.Unconfined))
        p.reputation(id,{summary=it},{fail()})
        assertEquals(3,calls.size);assertEquals(SellerReputation(1001,45,3),summary)
    }
    @Test fun guestEmptyRatingsDoNotInventZeroAverageOrFetchPrivateTrades() {
        var calls=0;val p=ExploreReadPort(ApiTransport { q ->calls++;assertFalse(q.authenticated);ApiResponse(200,"[]")},null,CoroutineScope(Dispatchers.Unconfined))
        var r:SellerReputation?=null;p.reputation(id,{r=it},{fail()});assertEquals(1,calls);assertEquals(SellerReputation(0,null,null),r)
    }
    @Test fun stockQueryUsesAuthenticatedVisibilityAndOfferExcludesSelfAndDeleted() {
        val calls=mutableListOf<ApiRequest>()
        val port=ExploreReadPort(ApiTransport{q->calls+=q;ApiResponse(200,"[]")},id,CoroutineScope(Dispatchers.Unconfined))
        port.availability(id,{assertFalse(it)},{fail()});port.offerCandidate(id,{assertNull(it)},{fail()})
        assertTrue(calls.all{it.method=="GET" && it.authenticated && it.query["available_quantity"]=="gt.0" && it.query["status"]=="eq.active"})
        assertEquals("neq.$id",calls.last().query["user_id"]);assertEquals("is.null",calls.last().query["deleted_at"])
    }
}
