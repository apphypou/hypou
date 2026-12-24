package app.hypou.explore

import kotlin.test.*

class ExploreFeedOfferTest {
    private val a=ExploreAd("a","seller-a","A","Livros",1000)
    private val b=ExploreAd("b","seller-b","B","Livros",2000)
    private inner class Port(override val signedIn:Boolean):ExplorePort,ExploreLivePort,ExploreAccessSignal {
        var reads=0;var details=0
        lateinit var result:(ExploreAd?)->Unit
        lateinit var reject:()->Unit
        lateinit var stock:(Boolean)->Unit
        var denied:(()->Unit)?=null
        override fun onAccessDenied(listener:(()->Unit)?) { denied=listener }
        override fun page(criteria:ExploreCriteria,after:ExplorePageKey?,success:(ExploreBatch)->Unit,failure:()->Unit)=success(ExploreBatch(listOf(a,b),null))
        override fun listing(id:String,success:(ExploreAd?)->Unit,failure:()->Unit){ details++;success(if(id==a.id)a else b) }
        override fun advertiser(id:String,success:(Advertiser?)->Unit,failure:()->Unit)=error("Unexpected seller request")
        override fun offerCandidate(id:String,success:(ExploreAd?)->Unit,failure:()->Unit){reads++;result=success;reject=failure}
        override fun availability(id:String,success:(Boolean)->Unit,failure:()->Unit){stock=success}
        override fun reputation(sellerId:String,success:(SellerReputation)->Unit,failure:()->Unit)=error("Unexpected rating request")
    }
    private fun controller(p:Port)=ExploreController(p).also{it.start()}
    @Test fun memberSelectsFreshTargetOnceWithoutOpeningDetails(){
        val p=Port(true);val c=controller(p);val drafts=mutableListOf<ExploreAd>()
        repeat(3){c.requestFeedOffer(a.id,{drafts+=it},{fail()})}
        assertEquals(1,p.reads);assertTrue(drafts.isEmpty());assertEquals(ExplorePhase.LOADING,c.state.offerPhase)
        val fresh=a.copy(cents=1750);p.result(fresh);p.result(fresh);p.reject()
        assertEquals(listOf(fresh),drafts);assertEquals(0,p.details);assertEquals(ExploreSurface.FEED,c.state.surface);assertNull(c.state.active)
        assertEquals(fresh,c.state.rows.first())
    }
    @Test fun guestGetsLoginWithoutPrivilegedRead(){
        val p=Port(false);val c=controller(p);val selected=mutableListOf<ExploreAd>()
        c.requestFeedOffer(a.id,{fail()},{selected+=it})
        assertEquals(listOf(a),selected);assertEquals(0,p.reads);assertEquals(0,p.details)
        assertEquals(ExploreSurface.FEED,c.state.surface);assertNull(c.state.active)
    }
    @Test fun offscreenUnknownAndDetailCannotStartFeedOffer(){
        val p=Port(true);val c=controller(p)
        for(id in listOf(b.id,"missing"))c.requestFeedOffer(id,{fail()},{fail()})
        c.openListing(a.id);c.requestFeedOffer(a.id,{fail()},{fail()})
        assertEquals(0,p.reads);assertEquals(1,p.details)
    }
    @Test fun unavailableWrongIDOrChangedOwnerNeverOpensDraft(){
        for(candidate in listOf(null,a.copy(id=b.id),a.copy(sellerId=b.sellerId))){
            val p=Port(true);val c=controller(p);c.requestFeedOffer(a.id,{fail()},{fail()})
            p.result(candidate);assertEquals(ExploreSurface.FEED,c.state.surface);assertEquals(listOf(b),c.state.rows);assertEquals(ExplorePhase.IDLE,c.state.offerPhase)
        }
    }
    @Test fun transientFailureRequiresAnotherExplicitTap(){
        val p=Port(true);val c=controller(p);c.requestFeedOffer(a.id,{fail()},{fail()});val late=p.result
        p.reject();assertEquals(ExplorePhase.FAILED,c.state.offerPhase)
        val drafts=mutableListOf<ExploreAd>();c.requestFeedOffer(a.id,{drafts+=it},{fail()});late(a)
        assertTrue(drafts.isEmpty());assertEquals(2,p.reads)
        p.result(a);assertEquals(listOf(a),drafts)
    }
    @Test fun navigatingAwayInvalidatesOutstandingIntent(){
        for(leave in listOf<(ExploreController)->Unit>({it.openListing(a.id)},{it.dismiss(a.id)},{it.refresh()},{it.filters("abc",emptyList(),"","","","recent")},{it.back()},{it.detach()},{it.cancelFeedOffer()},{it.disposeSession()})){
            val p=Port(true);val c=controller(p);c.requestFeedOffer(a.id,{fail("Stale draft")},{fail()})
            leave(c);p.result(a);p.reject()
            assertNotEquals(ExplorePhase.LOADING,c.state.offerPhase)
        }
    }
    @Test fun accessRevocationCancelsAndCannotRestart(){
        val p=Port(true);val c=controller(p);c.requestFeedOffer(a.id,{fail()},{fail()})
        p.denied!!();p.result(a);c.requestFeedOffer(a.id,{fail()},{fail()})
        assertTrue(c.state.accessDenied);assertEquals(1,p.reads);assertTrue(c.state.rows.isEmpty())
    }
    @Test fun availabilityRemovalCancelsDraftAndNextCardCanBeUsed(){
        val p=Port(true);val c=controller(p);c.requestFeedOffer(a.id,{fail()},{fail()});val stale=p.result
        c.revalidateVisible(a.id);p.stock(false)
        val drafts=mutableListOf<ExploreAd>()
        c.requestFeedOffer(b.id,{drafts+=it},{fail()});stale(a)
        assertTrue(drafts.isEmpty());p.result(b);assertEquals(listOf(b),drafts)
    }
    @Test fun cancellationWhileObserverPaintsCannotDispatchOrNavigate(){
        val p=Port(true);val c=controller(p);c.attach{ if(it.offerPhase==ExplorePhase.LOADING)c.cancelFeedOffer() }
        c.requestFeedOffer(a.id,{fail()},{fail()});assertEquals(0,p.reads)
        c.detach();c.attach{if(it.offerPhase==ExplorePhase.READY)c.cancelFeedOffer()}
        c.requestFeedOffer(a.id,{fail()},{fail()});p.result(a)
        assertEquals(ExplorePhase.IDLE,c.state.offerPhase)
    }
}
