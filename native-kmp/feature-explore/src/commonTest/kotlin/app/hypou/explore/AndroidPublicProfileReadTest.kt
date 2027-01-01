package app.hypou.explore

import kotlin.test.*
import kotlinx.coroutines.CancellationException

/** Direct public profile route uses the already signed-in, owner-scoped read port.
 * No actual backend, public Intent, listing invention, share, report/block or catalog write. */
class AndroidPublicProfileReadTest {
    private val a="10000000-0000-4000-8000-000000000001"
    private val b="10000000-0000-4000-8000-000000000002"
    private val listing="10000000-0000-4000-8000-000000000003"
    private class Pending(val id:String,val success:(Advertiser?)->Unit,val failure:()->Unit)
    private class Wire(override val signedIn:Boolean=true):ExplorePort,ExploreLivePort,ExploreAccessSignal {
        val profiles=mutableListOf<Pending>();var listingReads=0;var reputationReads=0
        var nextListing:ExploreAd?=null;var denied:(()->Unit)?=null
        override fun page(criteria:ExploreCriteria,after:ExplorePageKey?,success:(ExploreBatch)->Unit,failure:()->Unit) =
            success(ExploreBatch(emptyList(),null))
        override fun listing(id:String,success:(ExploreAd?)->Unit,failure:()->Unit){listingReads++;success(nextListing)}
        override fun advertiser(id:String,success:(Advertiser?)->Unit,failure:()->Unit){profiles+=Pending(id,success,failure)}
        override fun offerCandidate(id:String,success:(ExploreAd?)->Unit,failure:()->Unit){error("No offer from direct profile")}
        override fun availability(id:String,success:(Boolean)->Unit,failure:()->Unit){error("No item from direct profile")}
        override fun reputation(sellerId:String,success:(SellerReputation)->Unit,failure:()->Unit){reputationReads++;success(SellerReputation(0,null,null))}
        override fun onAccessDenied(listener:(()->Unit)?){denied=listener}
    }
    private fun advertiser(id:String)=Advertiser(id,"Pessoa QA","Cidade QA","Bio QA")
    @Test fun directProfileReadHasNoListingOrListingDerivedCapabilities(){
        val w=Wire();val c=ExploreController(w)
        assertNotNull(c.openAndroidPublicProfile(a){true})
        assertEquals(ExploreSurface.SELLER,c.state.surface)
        assertEquals(ExplorePhase.LOADING,c.state.surfacePhase)
        assertNull(c.state.active);assertEquals(a,w.profiles.single().id)
        w.profiles.single().success(advertiser(a))
        assertEquals(ExplorePhase.READY,c.state.surfacePhase);assertEquals(a,c.state.seller?.id)
        assertNull(c.state.active);assertNull(ExploreProfileSharing.current(c,a))
        assertFalse(c.canManageSeller(a));assertFalse(c.supportsSellerCatalog(a))
        c.retryReputation();assertEquals(0,w.reputationReads);assertEquals(0,w.listingReads)
    }
    @Test fun guestMalformedOrRetiredRequestNeverReadsProfile(){
        val guest=Wire(false);val g=ExploreController(guest)
        assertNull(g.openAndroidPublicProfile(a){true});assertTrue(guest.profiles.isEmpty())
        val w=Wire();val c=ExploreController(w)
        for(id in listOf("", "wrong", "https://app.hypou.app/usuario/$a", "$a?token=fixture", a.replaceFirst("1","A"))){
            // Uppercase is normalized at the Android parser, not silently accepted here.
            assertNull(c.openAndroidPublicProfile(id){true})
        }
        assertNull(c.openAndroidPublicProfile(a){false});assertTrue(w.profiles.isEmpty())
        assertEquals(ExploreSurface.FEED,c.state.surface)
    }
    @Test fun replacementReadAndOldRetirementCannotAffectNewProfile(){
        val w=Wire();val c=ExploreController(w)
        val old=assertNotNull(c.openAndroidPublicProfile(a){true})
        val fresh=assertNotNull(c.openAndroidPublicProfile(b){true})
        assertFalse(c.retireAndroidPublicProfile(old))
        w.profiles[0].success(advertiser(a));assertNull(c.state.seller)
        w.profiles[1].success(advertiser(b));assertEquals(b,c.state.seller?.id)
        assertFalse(c.retireAndroidPublicProfile(old))
        assertTrue(c.retireAndroidPublicProfile(fresh));assertEquals(ExploreSurface.FEED,c.state.surface)
        assertNull(c.state.seller)
    }
    @Test fun failedOrForeignReadRetryOnlyExactOriginalProfileAndMissingRemainsAbsent(){
        val w=Wire();val c=ExploreController(w)
        assertNotNull(c.openAndroidPublicProfile(a){true})
        w.profiles[0].failure();assertEquals(ExplorePhase.FAILED,c.state.surfacePhase)
        c.retry();assertEquals(listOf(a,a),w.profiles.map{it.id})
        w.profiles[1].success(advertiser(b));assertEquals(ExplorePhase.FAILED,c.state.surfacePhase);assertNull(c.state.seller)
        c.retry();assertEquals(listOf(a,a,a),w.profiles.map{it.id})
        w.profiles[2].success(null);assertEquals(ExplorePhase.MISSING,c.state.surfacePhase);assertNull(c.state.seller)
        c.back();assertEquals(ExploreSurface.FEED,c.state.surface)
    }
    @Test fun routeRetirementDetachReadDenialAndSessionEndNeverPublishOldResult(){
        val w=Wire();val c=ExploreController(w);var live=true
        val old=assertNotNull(c.openAndroidPublicProfile(a){live})
        live=false;w.profiles[0].success(advertiser(a));live=true
        assertEquals(ExploreSurface.FEED,c.state.surface);assertNull(c.state.seller)
        assertFalse(c.retireAndroidPublicProfile(old))
        val detached=assertNotNull(c.openAndroidPublicProfile(a){true})
        // Exact host ticket is the direct-read retirement authority; a generic old
        // observer detach cannot clear a newer host-installed route.
        assertTrue(c.retireAndroidPublicProfile(detached));c.detach()
        w.profiles[1].success(advertiser(a));assertNull(c.state.seller)
        assertNotNull(c.openAndroidPublicProfile(a){true});w.denied?.invoke()
        w.profiles[2].success(advertiser(a));assertTrue(c.state.accessDenied);assertNull(c.state.seller)
        assertNull(c.openAndroidPublicProfile(b){true})
        c.disposeSession();assertEquals(ExploreSurface.FEED,c.state.surface);assertNull(c.state.seller)
    }
    @Test fun reentrantLoadingObserverCannotClearOrDispatchOldProfileAfterReplacement(){
        val w=Wire();val c=ExploreController(w);var first=true
        var fresh:AndroidPublicProfileRead?=null
        c.attach {state->
            if(first && state.surface==ExploreSurface.SELLER && state.surfacePhase==ExplorePhase.LOADING){
                first=false;fresh=c.openAndroidPublicProfile(b){true}
            }
        }
        assertNull(c.openAndroidPublicProfile(a){true})
        assertNotNull(fresh);assertEquals(listOf(b),w.profiles.map{it.id})
        // Old generic Compose observer detach is not the exact direct route ticket.
        c.detach();w.profiles.single().success(advertiser(b))
        assertEquals(b,c.state.seller?.id);assertEquals(ExplorePhase.READY,c.state.surfacePhase)
    }
    @Test fun reentrantRoutePredicateDuringCompletionCannotRetireOrPublishOverReplacement(){
        val w=Wire();val c=ExploreController(w);var replace=false
        val old=assertNotNull(c.openAndroidPublicProfile(a){
            if(replace){replace=false;assertNotNull(c.openAndroidPublicProfile(b){true})};true
        })
        replace=true;w.profiles[0].success(advertiser(a))
        assertEquals(listOf(a,b),w.profiles.map{it.id});assertNull(c.state.seller)
        assertFalse(c.retireAndroidPublicProfile(old))
        w.profiles[1].success(advertiser(b));assertEquals(b,c.state.seller?.id)
    }
    @Test fun witnessFailureAndCancellationAreFailClosedWithoutPublishingProfile(){
        val w=Wire();val c=ExploreController(w)
        assertNull(c.openAndroidPublicProfile(a){error("fixture route unavailable")});assertTrue(w.profiles.isEmpty())
        var fail=false
        val old=assertNotNull(c.openAndroidPublicProfile(a){if(fail)error("fixture route unavailable");true})
        fail=true;w.profiles[0].success(advertiser(a));assertNull(c.state.seller)
        assertEquals(ExploreSurface.FEED,c.state.surface);assertFalse(c.retireAndroidPublicProfile(old))
        var cancel=false
        assertNotNull(c.openAndroidPublicProfile(b){if(cancel)throw CancellationException("fixture");true})
        cancel=true
        assertFailsWith<CancellationException>{w.profiles[1].success(advertiser(b))}
        assertEquals(ExploreSurface.FEED,c.state.surface);assertNull(c.state.seller)
    }
    @Test fun existingListingOriginSellerAndBackKeepTheirOriginalShape(){
        val w=Wire();val c=ExploreController(w)
        w.nextListing=ExploreAd(listing,a,"Item","Livros",100)
        assertTrue(c.openSharedListing(listing));assertEquals(ExploreSurface.DETAIL,c.state.surface)
        c.showSeller(7);w.profiles.single().success(advertiser(a))
        assertEquals(listing,c.state.active?.id);assertEquals(a,c.state.seller?.id);assertEquals(1,w.reputationReads)
        assertNotNull(ExploreProfileSharing.current(c,a))
        c.back();assertEquals(ExploreSurface.DETAIL,c.state.surface);assertEquals(7,c.state.detailScrollOffset)
    }
}
