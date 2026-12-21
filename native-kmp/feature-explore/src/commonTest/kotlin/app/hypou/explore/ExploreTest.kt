package app.hypou.explore

import kotlin.test.*

class ExploreTest {
    @Test fun exactCentsAndCurrencyFormat() {
        listOf("R$ 1.234,56" to 123456L,"2.50" to 250L,"1.000" to 100000L,"0,1" to 10L).forEach {
            assertEquals(it.second,ExploreRules.parseCents(it.first)); assertEquals(it.second,ExploreRules.parseCents(ExploreRules.formatCents(it.second)))
        }
        listOf("","-5","1,234","0..2","100000000000000000000000","NaN").forEach { assertNull(ExploreRules.parseCents(it)) }
    }
    @Test fun returnPreservesItemScrollAndDismissal() {
        val c=ExploreController(ExploreFixturePort())
        c.start(); c.more(); c.anchor("guitar",41); c.openListing("guitar"); c.showSeller(92)
        assertEquals(ExploreSurface.SELLER,c.state.surface); assertEquals("fixture-author",c.state.seller?.id)
        c.back(); assertEquals("guitar",c.state.active?.id); assertEquals(92,c.state.detailScrollOffset)
        c.back(); assertEquals(ExploreSurface.FEED,c.state.surface); assertEquals("guitar",c.state.feedAnchorId); assertEquals(41,c.state.feedAnchorOffset)
        c.dismiss("guitar"); c.refresh(); assertFalse(c.state.rows.any { it.id=="guitar" })
    }
    @Test fun boundariesAccentAndPriceOrder() {
        val c=ExploreController(ExploreFixturePort()); c.start()
        assertTrue(c.filters("guitárra",listOf("Instrumentos"),"1.250","1250,00","used","recent"))
        assertEquals(listOf("guitar"),c.state.rows.map { it.id })
        assertFalse(c.filters("",emptyList(),"20","19,99","","recent"))
        assertFalse(c.filters("",listOf("not-in-catalog"),"","","","recent"))
        assertEquals("guitárra",c.state.criteria.term)
        c.filters("", emptyList(),"","","","price_asc")
        assertEquals(listOf("books","bike"),c.state.rows.map { it.id })
    }
    private class Deferred : ExplorePort {
        val pages=mutableListOf<(ExploreBatch)->Unit>(); val failures=mutableListOf<()->Unit>()
        lateinit var detail:(ExploreAd?)->Unit; lateinit var seller:(Advertiser?)->Unit
        override fun page(criteria:ExploreCriteria,after:ExplorePageKey?,success:(ExploreBatch)->Unit,failure:()->Unit){pages+=success;failures+=failure}
        override fun listing(id:String, success:(ExploreAd?)->Unit,failure:()->Unit){detail=success}
        override fun advertiser(id:String,success:(Advertiser?)->Unit,failure:()->Unit){seller=success}
    }
    @Test fun deepPageReturnKeepsOffscreenAnchorAndPosition() {
        val c=ExploreController(ExploreFixturePort()); c.start()
        while(c.state.cursor!=null) c.more()
        assertEquals(15,c.state.rows.size)
        val id=c.state.rows[12].id; c.anchor(id,123); c.openListing(id); c.showSeller(241); c.back(); c.back()
        assertEquals(id,c.state.rows[12].id); assertEquals(id,c.state.feedAnchorId); assertEquals(123,c.state.feedAnchorOffset)
    }
    private val row=ExploreAd("a","s","Item","Livros",3000)
    @Test fun oldSearchCannotOverwriteNewSearchEvenOnNestedCallbacks() {
        val p=Deferred(); val c=ExploreController(p); c.start(); c.search("novo")
        p.pages[1](ExploreBatch(listOf(row.copy(id="new")),null)); p.pages[0](ExploreBatch(listOf(row),null)); p.failures[1]()
        assertEquals(listOf("new"),c.state.rows.map { it.id }); assertEquals(ExplorePhase.READY,c.state.feedPhase)
    }
    @Test fun disconnectedRetryRetainsCachedRowsAndPageCursor() {
        val p=Deferred(); val c=ExploreController(p); c.start()
        val k=ExplorePageKey(2); p.pages[0](ExploreBatch(listOf(row),k)); c.more(); p.failures[1]()
        assertEquals(ExplorePhase.FAILED,c.state.feedPhase); assertEquals(listOf(row),c.state.rows); assertEquals(k,c.state.cursor)
        c.retry(); p.pages[2](ExploreBatch(listOf(row,row.copy(id="b")),k))
        assertEquals(listOf("a","b"),c.state.rows.map { it.id }); assertNull(c.state.cursor)
    }
    @Test fun confirmedAbsenceDiscardsOnlyWhenLeaving() {
        val p=Deferred(); val c=ExploreController(p); c.start(); p.pages[0](ExploreBatch(listOf(row),null))
        c.openListing("a"); p.detail(null); assertEquals(ExplorePhase.MISSING,c.state.surfacePhase)
        c.back(); assertTrue(c.state.rows.isEmpty()); assertFalse("a" in c.state.dismissed)
    }
    @Test fun navigatingBackRejectsLateSellerOrDetailResponses() {
        val p=Deferred(); val c=ExploreController(p); c.start(); p.pages[0](ExploreBatch(listOf(row),null))
        c.openListing("a"); p.detail(row); c.showSeller(21); c.back()
        p.seller(Advertiser("s","Late")); assertEquals(ExploreSurface.DETAIL,c.state.surface); assertNull(c.state.seller)
        c.back(); c.openListing("a"); c.back(); p.detail(null)
        assertEquals(ExploreSurface.FEED,c.state.surface); assertFalse("a" in c.state.dismissed)
    }
}
