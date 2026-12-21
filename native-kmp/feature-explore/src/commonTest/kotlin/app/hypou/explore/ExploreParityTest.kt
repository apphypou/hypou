package app.hypou.explore

import app.hypou.shared.*
import kotlinx.coroutines.*
import kotlin.test.*

class ExploreParityTest {
    private fun ad(id:String)=ExploreAd(id,"s","Produto $id","Livros",1500)
    private class Port:ExplorePort {
        val keys=mutableListOf<ExplorePageKey?>()
        val pages=ArrayDeque<ExploreBatch>()
        var missing=false
        override fun page(criteria:ExploreCriteria,after:ExplorePageKey?,success:(ExploreBatch)->Unit,failure:()->Unit) {
            keys+=after; success(pages.removeFirst())
        }
        override fun listing(id:String,success:(ExploreAd?)->Unit,failure:()->Unit)=success(if(missing)null else ExploreAd(id,"s",id,"Livros",1500))
        override fun advertiser(id:String,success:(Advertiser?)->Unit,failure:()->Unit)=success(Advertiser(id,"Pessoa"))
    }
    @Test fun anchorSurvivesReorderAndChoosesNearestOldNeighbourWhenMissing() {
        val p=Port(); val c=ExploreController(p)
        p.pages.add(ExploreBatch(listOf("a","b","c","d","e").map(::ad),null));c.start();c.anchor("c",77);c.openListing("c");c.showSeller(201)
        p.pages.add(ExploreBatch(listOf("x","y","a","b","d","e","c").map(::ad),null)); c.refresh()
        c.back();c.back()
        assertEquals(ExploreViewport("c",6,77),c.restoreViewport())
        p.pages.add(ExploreBatch(listOf("x","y","d","a","e","b").map(::ad),null));c.refresh()
        assertEquals(ExploreViewport("d",2,0),c.restoreViewport())
        p.pages.add(ExploreBatch(listOf(ad("y")),null));c.refresh();assertNull(c.restoreViewport())
    }
    @Test fun changedFilterResetsPassAndPreviouslyDismissedRows() {
        val c=ExploreController(ExploreFixturePort());c.start();c.dismiss("guitar")
        c.filters("",listOf("Instrumentos"),"","1250","","recent")
        assertEquals("guitar",c.state.rows.single().id); assertTrue(c.state.dismissed.isEmpty())
    }
    @Test fun temporaryUnavailabilityIsNotUserDismissal() {
        val p=Port(); val c=ExploreController(p);p.pages.add(ExploreBatch(listOf(ad("a")),null));c.start()
        p.missing=true;c.openListing("a");c.back()
        assertTrue(c.state.rows.isEmpty());assertTrue(c.state.dismissed.isEmpty())
        p.missing=false;p.pages.add(ExploreBatch(listOf(ad("a")),null));c.refresh()
        assertEquals("a",c.state.rows.single().id)
    }
    @Test fun earlierAvailabilityPrunesPageAndRefreshesNewMetadata() {
        val p=Port();val c=ExploreController(p)
        p.pages.add(ExploreBatch(listOf(ad("a"),ad("b")),ExplorePageKey(2)));c.start()
        p.pages.add(ExploreBatch(listOf(ad("b").copy(name="Atualizado"),ad("c")),null,unavailable=setOf("a")));c.more()
        assertEquals(listOf("a","b"),p.keys.last()!!.verifyVisible)
        assertEquals(listOf("b","c"),c.state.rows.map{it.id});assertEquals("Atualizado",c.state.rows.first().name)
    }
    @Test fun exhaustedAdaptiveFeedRevisitsOnceEvenWhenStillEmpty() {
        val p=Port();val c=ExploreController(p)
        repeat(2) {p.pages.add(ExploreBatch(emptyList(),null,adaptive=true))};c.start()
        assertEquals(2,p.keys.size);assertNull(p.keys.first());assertTrue(p.keys.last()!!.revisit)
        assertEquals(ExplorePhase.READY,c.state.feedPhase)
    }
    @Test fun exhaustedGuestPassRestartsAfterLastDismissalWithoutSendingRevisitRPC() {
        val p=Port();val c=ExploreController(p)
        repeat(2){p.pages.add(ExploreBatch(listOf(ad("a")),null))};c.start();c.dismiss("a")
        assertEquals(listOf<ExplorePageKey?>(null,null),p.keys);assertEquals("a",c.state.rows.single().id)
    }
    @Test fun guestDefaultsUnboundedAndAdaptiveHardCeiling() {
        val u="10000000-0000-4000-8000-000000000001"
        val id="10000000-0000-4000-8000-000000000002"
        val scope=CoroutineScope(Dispatchers.Unconfined)
        var batch:ExploreBatch?=null
        ExploreReadPort(ApiTransport{r ->
            assertFalse(r.authenticated);assertEquals("(market_value.gte.0)",r.query["and"]);assertFalse("category" in r.query)
            assertEquals("30",r.query["limit"]);ApiResponse(200,"[]")
        },null,scope).page(ExploreCriteria(),null,{batch=it},{fail()})
        assertNotNull(batch);assertFalse(batch!!.adaptive)
        val history=(1..1999).map{ "20000000-0000-4000-8000-"+it.toString().padStart(12,'0') }
        ExploreReadPort(ApiTransport{r->
            if(r.method=="POST"){assertTrue(r.body!!.contains("\"revisit\":true"))
                ApiResponse(200,"""{"items":[{"id":"$id"}],"has_more":true}""")
            } else ApiResponse(200,"[]")
        },u,scope).page(ExploreCriteria(),ExplorePageKey(seen=history,revisit=true),{batch=it},{fail()})
        assertTrue(batch!!.adaptive); assertNull(batch!!.next)
    }
    @Test fun identityResetDoesNotStoreSearchAndInvalidPreferenceCannotWidenDuringActiveSession() {
        val c=ExploreController(ExploreFixturePort());c.restorePreferences(listOf("Livros"),"0","100","","recent")
        assertEquals("books",c.state.rows.single().id);assertEquals("",c.state.criteria.term)
        c.search("inexistente"); c.restorePreferences(emptyList(),"","","","recent")
        assertEquals("inexistente",c.state.criteria.term);assertTrue(c.state.rows.isEmpty())
    }
}
