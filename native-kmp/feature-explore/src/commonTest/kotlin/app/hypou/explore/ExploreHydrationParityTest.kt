package app.hypou.explore

import kotlin.test.*

class ExploreHydrationParityTest {
    private val id="10000000-0000-4000-8000-000000000001"
    private val target=ExploreAd(id,"seller","Mesa","Itens de Casa",5000)
    private val good=ExploreAd("book","seller","Livro","Livros",700)
    private class Deferred(override val signedIn:Boolean=true):ExplorePort,ExploreLivePort {
        val pages=mutableListOf<(ExploreBatch)->Unit>()
        val details=mutableListOf<(ExploreAd?)->Unit>()
        override fun page(criteria:ExploreCriteria,after:ExplorePageKey?,success:(ExploreBatch)->Unit,failure:()->Unit){pages+=success}
        override fun listing(id:String,success:(ExploreAd?)->Unit,failure:()->Unit){details+=success}
        override fun advertiser(id:String,success:(Advertiser?)->Unit,failure:()->Unit)=error("unexpected")
        override fun availability(id:String,success:(Boolean)->Unit,failure:()->Unit)=error("unexpected")
        override fun offerCandidate(id:String,success:(ExploreAd?)->Unit,failure:()->Unit)=error("unexpected")
        override fun reputation(sellerId:String,success:(SellerReputation)->Unit,failure:()->Unit)=error("unexpected")
    }
    private fun prefs(c:ExploreController)=c.restorePreferences(listOf("Livros"),"","10,00","","recent")
    private fun assertDetail(c:ExploreController) {assertEquals(ExploreSurface.DETAIL,c.state.surface);assertEquals(target,c.state.active);assertEquals(ExplorePhase.READY,c.state.surfacePhase)}
    @Test fun openingFeedMatchKeepsHintOnlyForSameSellerAndNeverForPublicLink(){
        val p=Deferred();val c=ExploreController(p);c.start()
        val hint=ExploreCompatibility("Bicicleta",2,null)
        p.pages.single()(ExploreBatch(listOf(target.copy(compatibility=hint)),null,adaptive=true))
        c.openListing(id);p.details.last()(target);assertEquals("Compatível com Bicicleta e +1 item seu",c.state.active?.compatibility?.label)
        c.back();c.openListing(id);p.details.last()(target.copy(sellerId="changed"));assertNull(c.state.active?.compatibility)
        c.back();assertTrue(c.openSharedListing(id));p.details.last()(target);assertNull(c.state.active?.compatibility)
    }
    @Test fun hydratedPriceAndCategoryMustStillMatchOnLaterPage(){
        val p=Deferred();val c=ExploreController(p);prefs(c)
        p.pages.single()(ExploreBatch(listOf(good),ExplorePageKey(seen=listOf("book")),adaptive=true));c.more()
        p.pages.last()(ExploreBatch(listOf(good.copy(cents=5000),good.copy(id="wrong",category="Imóveis"),good.copy(id="edge",cents=1000)),null,adaptive=true))
        assertEquals(listOf("edge"),c.state.rows.map{it.id})
    }
    @Test fun restoredFiltersAfterResolvedGuestLinkMustNotCloseItsOutOfRangeListing(){
        val p=Deferred(false);val c=ExploreController(p);assertTrue(c.openSharedListing(id));p.details.single()(target);prefs(c);c.start()
        p.pages.single()(ExploreBatch(listOf(good),null));assertDetail(c);c.back()
        assertEquals(listOf(good),c.state.rows);assertNull(c.state.active)
    }
    @Test fun restoreWhileSignedInLinkIsLoadingKeepsBothRequestsInEitherCompletionOrder(){
        for(feedFirst in listOf(true,false)){
            val p=Deferred();val c=ExploreController(p);assertTrue(c.openSharedListing(id));prefs(c);c.start()
            assertEquals(ExploreSurface.DETAIL,c.state.surface);assertEquals(ExplorePhase.LOADING,c.state.surfacePhase)
            val feed={p.pages.single()(ExploreBatch(listOf(good),null,adaptive=true))}
            if(feedFirst)feed();p.details.single()(target);if(!feedFirst)feed()
            assertDetail(c);assertEquals(listOf(good),c.state.rows)
        }
    }
    @Test fun filtersMountedBeforeLinkDoNotRestrictFocus(){
        val p=Deferred(false);val c=ExploreController(p);prefs(c);c.start();assertTrue(c.openSharedListing(id))
        p.pages.single()(ExploreBatch(listOf(good),null));p.details.single()(target);assertDetail(c)
    }
    @Test fun changingAccountDuringLoadingIgnoresBothOldResponses(){
        val a=Deferred();val ca=ExploreController(a);assertTrue(ca.openSharedListing(id));prefs(ca);ca.disposeSession()
        val b=Deferred(false);val cb=ExploreController(b);cb.start()
        a.pages.single()(ExploreBatch(listOf(target),null));a.details.single()(target)
        b.pages.single()(ExploreBatch(listOf(good),null))
        assertEquals(ExploreState(),ca.state);assertEquals(listOf(good),cb.state.rows);assertNull(cb.state.active);assertEquals(ExploreSurface.FEED,cb.state.surface)
    }
}
