package app.hypou.market

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import kotlin.test.*

/** Existing page source and owner-lifetime wrapper, only synthetic transport values. */
class MarketTradePaginationSourceTest {
    private fun id(n:Int)="00000000-0000-4000-8000-"+n.toString().padStart(12,'0')
    private val owner=id(1);private val other=id(2)
    private val origin="https://fixture.example.invalid"
    private val firstCursor=MarketCursor("2026-12-29T09:00:00Z",id(71))
    private class NoLocal:MarketJournalStorage,MarketPhotoVault,MarketReplay {
        override fun read(owner:String,key:String):String?=error("No journal")
        override fun keys(owner:String):List<String> =error("No journal")
        override fun replace(owner:String,key:String,expected:String?,next:String?):Boolean=error("No journal")
        override fun stage(owner:String,id:String,jpeg:ByteArray)=error("No photos")
        override fun load(owner:String,id:String):ByteArray?=error("No photos")
        override fun remove(owner:String,id:String)=error("No photos")
        override suspend fun priorOffer(requestId:String):String?=error("No offer")
        override suspend fun writeListing(listing:MarketListing,journal:MarketProgress?,retry:Boolean):MarketModeration=error("No listing")
    }
    @Test fun optionalPageSourceDoesNotReplaceFullContractAndRejectsRetiredLease()=runTest {
        val local=NoLocal()
        assertNull(DurableMarketplace(owner,MarketFixture(),local,local,local).tradePages())
        val entered=CompletableDeferred<Unit>();val release=CompletableDeferred<Unit>()
        var reads=0;var full=0
        val api=object:MarketRepository by MarketFixture(),MarketPages {
            override suspend fun trades():List<MarketTrade>{full++;return emptyList()}
            override suspend fun tradePage(before:MarketCursor?,scope:MarketScope):MarketTradePage {
                assertNull(before);assertEquals(MarketScope.RECEIVED,scope);reads++
                entered.complete(Unit);release.await()
                return MarketTradePage(emptyList(),null)
            }
        }
        val service=DurableMarketplace(owner,api,local,local,local)
        val pages=assertNotNull(service.tradePages())
        val pending=async{runCatching{pages.tradePage(null,MarketScope.RECEIVED)}}
        entered.await()
        service.closeProposalSession()
        release.complete(Unit)
        assertTrue(pending.await().isFailure)
        assertFailsWith<IllegalStateException>{pages.tradePage(null,MarketScope.RECEIVED)}
        assertEquals(1,reads);assertEquals(0,full)
    }
    @Test fun everyScopeUsesExactMembershipAndStatusPredicate()=runTest {
        val seen=mutableListOf<MarketScope>()
        for(scope in MarketScope.entries){
            val remote=RemoteMarketplace(owner,origin,MarketTransport{request->
                assertEquals("GET",request.method);assertEquals("rest/v1/matches",request.path)
                val q=request.query
                assertEquals("(user_a_id.eq.$owner,user_b_id.eq.$owner)",q["or"])
                assertEquals("created_at.desc,id.desc",q["order"]);assertEquals("31",q["limit"])
                when(scope){
                    MarketScope.RECEIVED->{assertEquals("eq.$owner",q["user_b_id"]);assertNull(q["user_a_id"]);assertEquals("not.in.(rejected,completed,cancelled)",q["status"])}
                    MarketScope.SENT->{assertEquals("eq.$owner",q["user_a_id"]);assertNull(q["user_b_id"]);assertEquals("not.in.(rejected,completed,cancelled)",q["status"])}
                    MarketScope.CANCELLED->{assertEquals("in.(rejected,cancelled)",q["status"]);assertNull(q["user_a_id"]);assertNull(q["user_b_id"])}
                    MarketScope.COMPLETED->{assertEquals("eq.completed",q["status"]);assertNull(q["user_a_id"]);assertNull(q["user_b_id"])}
                    MarketScope.ALL->{assertNull(q["status"]);assertNull(q["user_a_id"]);assertNull(q["user_b_id"])}
                }
                seen+=scope;MarketReply(200,emptyList())
            })
            val page=remote.tradePage(null,scope)
            assertTrue(page.trades.isEmpty());assertNull(page.next)
        }
        assertEquals(MarketScope.entries.toList(),seen)
    }
    private fun row(n:Int,status:String="proposal",sideA:Boolean=false)=mapOf<String,Any?>(
        "id" to id(n),"created_at" to "2026-12-29T09:00:00Z","status" to status,
        "user_a_id" to if(sideA)owner else other,"user_b_id" to if(sideA)other else owner,
        "confirmed_by_a" to false,"confirmed_by_b" to false,"cash_amount_cents" to 0,
        "cash_payer_user_id" to null,"item_a" to null,"item_b" to null)
    @Test fun existingRemotePageUsesExactProductionScopeAndKeysetLookahead()=runTest {
        val calls=mutableListOf<MarketRequest>()
        val remote=RemoteMarketplace(owner,origin,MarketTransport{request->
            calls+=request;assertEquals("GET",request.method)
            when(request.path){
                "rest/v1/matches"->{
                    val q=request.query
                    assertEquals("created_at.desc,id.desc",q["order"]);assertEquals("31",q["limit"])
                    assertEquals("eq.$owner",q["user_b_id"]);assertEquals("not.in.(rejected,completed,cancelled)",q["status"])
                    if(q["and"]==null){
                        assertEquals("(user_a_id.eq.$owner,user_b_id.eq.$owner)",q["or"])
                        MarketReply(200,(100 downTo 70).map{row(it)})
                    }else{
                        assertNull(q["or"])
                        assertEquals("(or(user_a_id.eq.$owner,user_b_id.eq.$owner),or(created_at.lt.\"2026-12-29T09:00:00Z\",and(created_at.eq.\"2026-12-29T09:00:00Z\",id.lt.${id(71)})))",q["and"])
                        MarketReply(200,listOf(row(70)))
                    }
                }
                "rest/v1/public_profiles","rest/v1/match_items"->MarketReply(200,emptyList())
                else->error("Unexpected route")
            }
        })
        val first=remote.tradePage(null,MarketScope.RECEIVED)
        assertEquals((100 downTo 71).map(::id),first.trades.map{it.id})
        assertEquals(firstCursor,first.next)
        val last=remote.tradePage(first.next,MarketScope.RECEIVED)
        assertEquals(listOf(id(70)),last.trades.map{it.id});assertNull(last.next)
        assertEquals(2,calls.count{it.path=="rest/v1/matches"})
    }
}
