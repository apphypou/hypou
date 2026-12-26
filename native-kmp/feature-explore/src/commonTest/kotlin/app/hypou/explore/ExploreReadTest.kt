package app.hypou.explore

import app.hypou.shared.*
import kotlinx.coroutines.*
import kotlin.test.*

/** All synthetic, in-memory transport. No network, token, service account or user data. */
class ExploreReadTest {
    private val id="10000000-0000-4000-8000-000000000001"
    private val seller="10000000-0000-4000-8000-000000000002"
    private val viewer="10000000-0000-4000-8000-000000000003"
    private val row="""{"id":"$id","user_id":"$seller","name":"Exemplo","category":"Livros","market_value":999,"item_images":[{"image_url":"https://media.example/a","position":0},{"image_url":"https://media.example.other/b","position":1}]}"""
    private fun port(uid:String?=null, respond:(ApiRequest)->ApiResponse)=ExploreReadPort(ApiTransport{ respond(it) },uid,
        CoroutineScope(Dispatchers.Unconfined),listOf("https://media.example"),1)
    @Test fun guestIsAnonymousStockFilteredQuotedAndOriginBound() {
        val p=port { q->
            assertFalse(q.authenticated); assertEquals("GET",q.method);assertEquals("eq.active",q.query["status"])
            assertEquals("gt.0",q.query["available_quantity"]);assertEquals("(market_value.gte.0,market_value.lte.999)",q.query["and"])
            assertEquals("created_at.desc,id.desc",q.query["order"]);assertTrue(q.query.getValue("or").contains("""name.ilike."%a,b"""))
            ApiResponse(200,"[$row]")
        }
        var result:ExploreBatch?=null
        p.page(ExploreCriteria(term="a,b%_",max=999),null,{result=it},{fail()})
        assertEquals(listOf("https://media.example/a"),result!!.items.single().imageUrls)
        assertEquals(ExplorePageKey(1),result!!.next)
    }
    @Test fun loggedInFeedRanksThenHydratesStock() {
        val requests=mutableListOf<ApiRequest>()
        val p=port(viewer){q->
            requests+=q
            if(q.method=="POST") ApiResponse(200,"""{"has_more":true,"items":[{"id":"$id"}]}""") else ApiResponse(200,"[$row]")
        }
        var result:ExploreBatch?=null
        p.page(ExploreCriteria(),null,{result=it},{fail()})
        assertEquals(listOf("adaptive_feed","items"),requests.map{it.path.last()});assertTrue(requests.all{it.authenticated})
        assertEquals(listOf(id),result!!.next!!.seen); assertEquals(id,result!!.items.first().id)
    }
    @Test fun adaptiveCompatibilityIsOwnerBoundAndKeepsAllowedThumbnailOnly() {
        val own="10000000-0000-4000-8000-000000000009"
        fun one(sellerInRank:String,photo:String,matched:String=own,uid:String?=viewer): ExploreAd {
            val rank="""{"id":"$id","user_id":"$sellerInRank","matched_item_id":"$matched","matched_item_name":"Bicicleta","matched_items_count":3,"matched_item_image":"$photo"}"""
            val r=port(uid){q->if(q.method=="POST") ApiResponse(200,"""{"has_more":false,"items":[$rank]}""") else ApiResponse(200,"[$row]")}
            var result:ExploreBatch?=null;r.page(ExploreCriteria(),null,{result=it},{fail()});return result!!.items.single()
        }
        assertEquals(ExploreCompatibility("Bicicleta",3,"https://media.example/mine"),one(seller,"https://media.example/mine").compatibility)
        assertEquals("Compatível com Bicicleta e +2 itens seus",one(seller,"https://other/mine").compatibility?.label)
        assertNull(one(seller,"https://other/mine").compatibility?.thumbnail)
        assertNull(one(viewer,"https://media.example/mine").compatibility)
        assertNull(one(seller,"https://media.example/mine",matched=id).compatibility)
        assertNull(one(seller,"https://media.example/mine",uid=null).compatibility)
    }
    @Test fun detailNotFoundDoesNotFabricateSellerAndFailurePreservesDistinction() {
        var missing=false
        port { ApiResponse(200,"[]") }.listing(id,{missing=it==null},{fail()})
        assertTrue(missing)
        var failed=false
        port { ApiResponse(503,"{}") }.listing(id,{fail()},{failed=true})
        assertTrue(failed)
    }
    @Test fun blockedLookupFailureNeverRunsUnfilteredSearch() {
        val seen=mutableListOf<String>(); var failed=false
        port(viewer) {seen+=it.path.last(); ApiResponse(403,"{}")}.page(ExploreCriteria(term="teste"),null,{fail()},{failed=true})
        assertTrue(failed);assertEquals(listOf("blocked_users"),seen)
    }
}
