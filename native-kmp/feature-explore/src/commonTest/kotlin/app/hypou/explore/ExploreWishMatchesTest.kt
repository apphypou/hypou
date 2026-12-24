package app.hypou.explore

import app.hypou.shared.*
import kotlinx.coroutines.test.*
import kotlin.test.*

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class ExploreWishMatchesTest {
    private fun id(n:Int)="10000000-0000-4000-8000-"+n.toString().padStart(12,'0')
    private fun row(n:Int,total:Long,name:String="Mesa $n",image:String?=null)=
        """{"item_id":"${id(n)}","name":"$name","location":null,"market_value":701,"image_url":${image?.let{ "\"$it\"" } ?: "null"},"total":$total}"""
    private fun page(range:IntRange,total:Long)=range.joinToString(",","[","]"){row(it,total)}
    private class Queue:ApiTransport {
        val requests=mutableListOf<ApiRequest>()
        val replies=ArrayDeque<ApiResponse>()
        override suspend fun execute(request:ApiRequest):ApiResponse { requests+=request;return replies.removeFirst() }
        fun json(raw:String,status:Int=200){replies+=ApiResponse(status,raw)}
    }
    @Test fun projectionsNeverExposeGuestOrUnknownAsAConfirmedZero() {
        val disabled=ExploreWishMatchesState(false,ExplorePhase.READY,listOf(ExploreWishMatch(id(1),"Private",null,100,null)),9L,30)
        assertEquals("",disabled.entryTitle);assertFalse(disabled.hasMore);assertFalse(disabled.knownEmpty)
        val unknown=ExploreWishMatchesState(true,ExplorePhase.READY)
        assertEquals("",unknown.entryTitle);assertFalse(unknown.hasMore);assertFalse(unknown.knownEmpty)
        val zero=unknown.copy(total=0L)
        assertEquals("",zero.entryTitle);assertTrue(zero.knownEmpty)
        val positive=unknown.copy(total=1L,nextOffset=30)
        assertEquals("1 match realizado",positive.entryTitle);assertTrue(positive.hasMore)
        val many=positive.copy(total=Long.MAX_VALUE)
        assertEquals("9223372036854775807 matches realizados",many.entryTitle);assertFalse(many.knownEmpty)
        val loading=many.copy(phase=ExplorePhase.LOADING)
        assertEquals(many.entryTitle,loading.entryTitle);assertFalse(loading.hasMore)
        val failed=many.copy(phase=ExplorePhase.FAILED)
        assertEquals("Matches indisponíveis",failed.entryTitle);assertFalse(failed.hasMore);assertFalse(failed.knownEmpty)
    }
    @Test fun projectionTracksRealReadPaginationErrorAndRevocation()=runTest {
        val q=Queue();val c=ExploreController(ExploreReadPort(q,id(99),this))
        val store=c.wishMatches
        assertEquals("",store.state.entryTitle);assertFalse(store.state.knownEmpty)
        q.json(page(1..30,31));store.open();runCurrent()
        assertEquals("31 matches realizados",store.state.entryTitle);assertTrue(store.state.hasMore)
        q.json("{}",503);store.more();assertFalse(store.state.hasMore);runCurrent()
        assertEquals("Matches indisponíveis",store.state.entryTitle);assertFalse(store.state.knownEmpty)
        q.json("[${row(31,31)}]");store.retry();runCurrent()
        assertEquals("31 matches realizados",store.state.entryTitle);assertFalse(store.state.hasMore)
        q.json("{}",403);store.open();runCurrent()
        assertEquals("",store.state.entryTitle);assertFalse(store.state.knownEmpty);assertFalse(store.state.hasMore)
        assertTrue(store.state.items.isEmpty())
    }
    @Test fun emptyAndRemovedLastMatchAreNotTheSameConfirmation()=runTest {
        val q=Queue();val c=ExploreController(ExploreReadPort(q,id(99),this));val store=c.wishMatches
        q.json("[]");store.open();runCurrent()
        assertTrue(store.state.knownEmpty)
        q.json("[${row(1,1)}]");store.open();runCurrent()
        assertEquals("1 match realizado",store.state.entryTitle)
        q.json("[]");assertTrue(c.openWishMatch(id(1)));runCurrent()
        assertTrue(store.state.items.isEmpty());assertFalse(store.state.knownEmpty);assertEquals("",store.state.entryTitle)
        c.disposeSession();assertEquals("",store.state.entryTitle);assertFalse(store.state.knownEmpty)
    }
    @Test fun realPortRequestsThirtyPlusOneAndDeduplicatesUsingRawOffsets()=runTest {
        val q=Queue();val r=ExploreReadPort(q,id(99),this,listOf("https://cdn.example.invalid"));val c=ExploreController(r)
        q.json(page(1..30,61));q.json(page(30..59,61));q.json("[${row(60,61, image="https://other.example.invalid/private")}]")
        c.wishMatches.open();runCurrent();assertEquals(30,c.wishMatches.state.items.size)
        c.wishMatches.more();c.wishMatches.more();runCurrent();assertEquals(59,c.wishMatches.state.items.size);assertEquals(60,c.wishMatches.state.nextOffset)
        c.wishMatches.more();runCurrent()
        assertEquals(60,c.wishMatches.state.items.size);assertNull(c.wishMatches.state.nextOffset)
        assertEquals(701L,c.wishMatches.state.items.last().cents);assertNull(c.wishMatches.state.items.last().thumbnail)
        assertEquals(listOf("""{"p_offset":0}""","""{"p_offset":30}""","""{"p_offset":60}"""),q.requests.map{it.body})
        assertTrue(q.requests.all {it.authenticated&&it.method=="POST"&&it.path==listOf("rest","v1","rpc","get_wish_matches")&&it.query.isEmpty()&&it.headers.isEmpty()})
    }
    @Test fun emptyPageAfterOverlappingChangesStopsInsteadOfLooping()=runTest {
        val q=Queue();val c=ExploreController(ExploreReadPort(q,id(99),this))
        q.json(page(1..30,31));q.json("[]");c.wishMatches.open();runCurrent();c.wishMatches.more();runCurrent()
        assertEquals(30,c.wishMatches.state.items.size);assertNull(c.wishMatches.state.nextOffset);assertNull(c.wishMatches.state.total)
        c.wishMatches.more();runCurrent();assertEquals(2,q.requests.size)
    }
    @Test fun emptyFirstPageIsKnownZeroBut503OrMalformedIsNotEmptyAndRetryDoesNotWrite()=runTest {
        val q=Queue();val c=ExploreController(ExploreReadPort(q,id(99),this))
        q.json("{}",503);q.json("[${row(1,-1)}]");q.json("[]")
        c.wishMatches.open();runCurrent();assertEquals(ExplorePhase.FAILED,c.wishMatches.state.phase);assertNull(c.wishMatches.state.total)
        c.wishMatches.retry();runCurrent();assertEquals(ExplorePhase.FAILED,c.wishMatches.state.phase);assertNull(c.wishMatches.state.total)
        c.wishMatches.retry();runCurrent();assertEquals(ExplorePhase.READY,c.wishMatches.state.phase);assertEquals(0L,c.wishMatches.state.total)
        assertEquals(List(3){"""{"p_offset":0}"""},q.requests.map{it.body})
    }
    @Test fun guestCannotReadEvenWithDirectPortCall()=runTest {
        val q=Queue();val port=ExploreReadPort(q,null,this);val c=ExploreController(port)
        var failures=0
        port.wishMatches(0,{error("guest success")},{failures++})
        c.wishMatches.open();c.wishMatches.more();c.wishMatches.retry();runCurrent()
        assertFalse(c.wishMatches.state.enabled);assertTrue(q.requests.isEmpty());assertEquals(1,failures)
    }
    @Test fun stockDisappearancePrunesMatchButNetworkFailureDoesNot()=runTest {
        val q=Queue();val c=ExploreController(ExploreReadPort(q,id(99),this))
        q.json("[${row(1,1)}]");c.wishMatches.open();runCurrent()
        assertFalse(c.openWishMatch(id(2)));assertEquals(1,q.requests.size)
        q.json("{}",503);assertTrue(c.openWishMatch(id(1)));runCurrent()
        assertEquals(ExplorePhase.FAILED,c.state.surfacePhase);assertEquals(1,c.wishMatches.state.items.size)
        q.json("[]");c.retry();runCurrent()
        assertEquals(ExplorePhase.MISSING,c.state.surfacePhase);assertTrue(c.wishMatches.state.items.isEmpty())
        assertFalse(c.openWishMatch(id(1)));assertNull(c.wishMatches.state.total)
        assertEquals(listOf("GET","GET"),q.requests.drop(1).map{it.method})
        assertTrue(q.requests.drop(1).all{it.query["available_quantity"]=="gt.0" && it.query["status"]=="eq.active" && it.query["deleted_at"]=="is.null" && it.query["id"]=="eq.${id(1)}"})
    }
    @Test fun authDenialClearsAllPrivateCardsInsteadOfSignalEmptyMatchList()=runTest {
        val q=Queue();val c=ExploreController(ExploreReadPort(q,id(99),this))
        q.json("[${row(1,2)}]");c.wishMatches.open();runCurrent();assertEquals(1,c.wishMatches.state.items.size)
        q.json("{}",403);c.wishMatches.more();runCurrent()
        assertTrue(c.state.accessDenied);assertFalse(c.wishMatches.state.enabled)
        assertTrue(c.wishMatches.state.items.isEmpty());assertNull(c.wishMatches.state.total)
        assertFalse(c.openWishMatch(id(1)));c.wishMatches.retry();runCurrent();assertEquals(2,q.requests.size)
    }
    @Test fun availableRecommendationOpensFreshDetailWithoutOfferOrSave()=runTest {
        val q=Queue();val c=ExploreController(ExploreReadPort(q,id(99),this,listOf("https://cdn.example.invalid")))
        q.json("[${row(1,1,image="https://cdn.example.invalid/large.jpg")}]");c.wishMatches.open();runCurrent()
        assertEquals("https://cdn.example.invalid/large.jpg",c.wishMatches.state.items.single().thumbnail)
        q.json("""[{"id":"${id(1)}","user_id":"${id(2)}","name":"Título confirmado","category":"Livros","market_value":990,"item_images":[{"position":0,"image_url":"https://cdn.example.invalid/thumb.jpg"}]}]""")
        q.json("[]");q.json("""[{"user_id":"${id(2)}"}]""")
        assertTrue(c.openWishMatch(id(1)));runCurrent()
        assertEquals(ExplorePhase.READY,c.state.surfacePhase);assertEquals("Título confirmado",c.state.active?.name)
        assertEquals(990L,c.state.active?.cents);assertEquals(ExplorePhase.IDLE,c.state.offerPhase)
        assertEquals(listOf("get_wish_matches","items","blocked_users","public_profiles"),q.requests.map{it.path.last()})
    }
    private class Deferred:ExploreWishMatchesPort,ExplorePort {
        override val supportsWishMatches=true
        val callbacks=mutableListOf<(ExploreWishMatchPage)->Unit>()
        override fun wishMatches(offset:Int,ok:(ExploreWishMatchPage)->Unit,fail:()->Unit){callbacks+=ok}
        override fun page(criteria:ExploreCriteria,after:ExplorePageKey?,success:(ExploreBatch)->Unit,failure:()->Unit)=error("unexpected feed")
        override fun listing(id:String,success:(ExploreAd?)->Unit,failure:()->Unit)=error("unexpected listing")
        override fun advertiser(id:String,success:(Advertiser?)->Unit,failure:()->Unit)=error("unexpected advertiser")
    }
    private fun fixture(n:Int)=ExploreWishMatchPage(listOf(ExploreWishMatch(id(n),"Mesa $n",null,100,null)),1)
    @Test fun latePageFromAIsNotAppliedOrCarriedIntoB() {
        val a=Deferred();val ca=ExploreController(a);ca.wishMatches.open();ca.disposeSession()
        val b=Deferred();val cb=ExploreController(b);cb.wishMatches.open();b.callbacks.single()(fixture(2));a.callbacks.single()(fixture(1))
        assertEquals(ExploreWishMatchesState(),ca.wishMatches.state)
        assertEquals("",ca.wishMatches.state.entryTitle);assertFalse(ca.wishMatches.state.hasMore)
        assertEquals("1 match realizado",cb.wishMatches.state.entryTitle)
        assertEquals(listOf(id(2)),cb.wishMatches.state.items.map{it.itemId});assertFalse(cb.openWishMatch(id(1)))
    }
    @Test fun reopeningUsesFreshMembershipAndNewestRefreshWins() {
        val p=Deferred();val c=ExploreController(p);c.wishMatches.open();c.wishMatches.open()
        p.callbacks[1](fixture(2));p.callbacks[0](fixture(1));assertEquals(listOf(id(2)),c.wishMatches.state.items.map{it.itemId})
    }
}
