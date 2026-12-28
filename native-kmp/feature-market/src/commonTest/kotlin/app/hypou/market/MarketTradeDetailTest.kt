package app.hypou.market
import kotlin.test.*
import kotlinx.coroutines.runBlocking

class MarketTradeDetailTest {
    @Test fun tradeRpcAcknowledgesOnlyTheJsonBooleanTrue()=runBlocking {
        val specs=listOf(
            MarketAction.ACCEPT to MarketTrade(M,"", "proposal",false),
            MarketAction.REJECT to MarketTrade(M,"", "proposal",false),
            MarketAction.CANCEL to MarketTrade(M,"", "proposal",true),
            MarketAction.CONFIRM to MarketTrade(M,"", "accepted",true))
        for ((action,trade) in specs) {
            val owner=if(trade.sideA) A else B
            for (raw in listOf("true","false","null","1","\"true\"","\"false\"","{}","[]","")) {
                var emitted=0
                val wire=A1MarketTransport(owner,app.hypou.shared.ApiTransport { req ->
                    check(++emitted==1 && req.authenticated && req.method=="POST")
                    check(req.path==listOf("rest","v1","rpc",action.rpc))
                    app.hypou.shared.ApiResponse(200,raw)
                },MarketBinaryGateway{error("unexpected media")})
                val remote=RemoteMarketplace(owner,"https://example.invalid",wire)
                if (raw=="true") remote.act(action,trade) else assertFailsWith<IllegalStateException>{ remote.act(action,trade) }
                assertEquals(1,emitted)
            }
        }
    }

    val A="11111111-1111-4111-8111-111111111111";val B="22222222-2222-4222-8222-222222222222"
    val M="33333333-3333-4333-8333-333333333333";val I="44444444-4444-4444-8444-444444444444";val J="55555555-5555-4555-8555-555555555555"
    fun item(id:String,title:String,cents:Int)=mapOf("id" to id,"name" to title,"market_value" to cents)
    fun row()=mapOf<String,Any?>("id" to M,"user_a_id" to A,"user_b_id" to B,"status" to "accepted","confirmed_by_a" to true,"confirmed_by_b" to false,"item_a" to item(I,"Jogo",4000),"item_b" to item(J,"Console",15000),"cash_amount_cents" to 1000,"cash_payer_user_id" to A)
    fun line(side:String,count:Int,obj:Map<String,Any>?):Map<String,Any?> =mapOf("match_id" to M,"side" to side,"quantity" to count,"item" to obj)
    @Test fun sidesCashQuantitiesAndConfirmationsComeFromSelectedMemberContract()=runBlocking{
        val calls=mutableListOf<MarketRequest>();val r=RemoteMarketplace(B,"https://m.invalid",MarketTransport{q->
            calls+=q;check(q.method=="GET")
            if(q.path.endsWith("/matches")){assertEquals("eq."+M,q.query["id"]);assertTrue(q.query["or"]!!.contains(B));MarketReply(200,listOf(row()))}
            else {assertEquals("rest/v1/match_items",q.path);assertEquals("eq."+M,q.query["match_id"]);MarketReply(200,listOf(line("a",3,item(I,"Jogo",4000)),line("a",1,null),line("b",1,item(J,"Console",15000))))}
        })
        val d=r.tradeDetail(M)!!;assertEquals("Console",d.mine.single().name);assertEquals(0,d.myCash);assertEquals(1000,d.theirCash)
        assertEquals("3 × Jogo · R$ 40,00 por unidade no anúncio",d.describe(d.theirs.first()));assertTrue(d.theirs.last().unavailable);assertEquals("Subtotal identificado: R$ 150,00",d.subtotalText(true));assertTrue(d.subtotalText(false).contains("indisponível"))
        assertFalse(d.mineConfirmed);assertTrue(d.otherConfirmed);assertEquals(2,calls.size)
    }
    @Test fun deliveryFlagsAreMemberRelativeForAllFourAcceptedStates()=runBlocking{
        for (aConfirmed in listOf(false,true)) for (bConfirmed in listOf(false,true)) {
            val state=row()+mapOf("confirmed_by_a" to aConfirmed,"confirmed_by_b" to bConfirmed)
            var reads=0
            val transport=MarketTransport{q->
                assertEquals("GET",q.method);reads++
                if(q.path.endsWith("/matches"))MarketReply(200,listOf(state))else MarketReply(200)
            }
            val a=RemoteMarketplace(A,"https://m.invalid",transport).tradeDetail(M)!!
            val b=RemoteMarketplace(B,"https://m.invalid",transport).tradeDetail(M)!!
            assertEquals("accepted",a.status);assertEquals("accepted",b.status)
            assertEquals(aConfirmed,a.mineConfirmed);assertEquals(bConfirmed,a.otherConfirmed)
            assertEquals(bConfirmed,b.mineConfirmed);assertEquals(aConfirmed,b.otherConfirmed)
            assertEquals(4,reads)
        }
    }
    @Test fun cashOnlyLegacyFallbackNoFakeItemOrPayer()=runBlocking{
        var state=row()+mapOf("item_a" to null,"cash_payer_user_id" to null,"status" to "cancelled","cancellation_reason" to "withdrawn_proposal")
        val r=RemoteMarketplace(A,"https://m.invalid",MarketTransport{q->if(q.path.endsWith("/matches"))MarketReply(200,listOf(state))else MarketReply(200)})
        val d=r.tradeDetail(M)!!;assertTrue(d.mine.isEmpty());assertEquals("Console",d.theirs.single().name);assertEquals(1000,d.unassignedCash);assertNotNull(d.closure);assertNull(d.confirmations)
        state=state+("cash_payer_user_id" to A);assertEquals(1000,r.tradeDetail(M)!!.myCash)
    }
    @Test fun goneOrUnrelatedNeverLoadsPrivateContractLines()=runBlocking{
        var returned=emptyList<Map<String,Any?>>();var count=0;val r=RemoteMarketplace(A,"https://m.invalid",MarketTransport{q->count++;assertTrue(q.path.endsWith("/matches"));MarketReply(200,returned)})
        assertNull(r.tradeDetail(M));returned=listOf(row()+("user_a_id" to I));assertFails{r.tradeDetail(M)};returned=listOf(row()+("id" to I));assertFails{r.tradeDetail(M)};assertEquals(3,count)
    }
    @Test fun anotherMatchLineOrQuantityCannotBeDisplayedAsThisDeal()=runBlocking{
        var next=line("a",2,item(I,"Jogo",100))+("match_id" to J);val r=RemoteMarketplace(A,"https://m.invalid",MarketTransport{q->if(q.path.endsWith("/matches"))MarketReply(200,listOf(row()))else MarketReply(200,listOf(next))})
        assertFails{r.tradeDetail(M)};next=line("b",0,item(J,"Jogo",100));assertFails{r.tradeDetail(M)};Unit
    }
    @Test fun ambiguousCancelNeedsExactlySameMemberReceiptAndNeverPostsAgain()=runBlocking{
        var cancelledBy:String?=B;var posts=0;val r=RemoteMarketplace(A,"https://m.invalid",MarketTransport{q->
            if(q.method=="POST"){posts++;assertEquals("rest/v1/rpc/cancel_match",q.path);assertEquals(mapOf("p_match_id" to M),q.body);MarketReply(503)}else {
                assertTrue(q.query["select"]!!.contains("cancelled_by"));MarketReply(200,listOf(row()+mapOf("status" to "cancelled","cancelled_by" to cancelledBy)))}})
        val t=MarketTrade(M,"Troca","accepted",true);assertFails{r.act(MarketAction.CANCEL,t)};assertEquals(1,posts);cancelledBy=null;assertFails{r.act(MarketAction.CANCEL,t)};assertEquals(2,posts)
        cancelledBy=A;r.act(MarketAction.CANCEL,t);assertEquals(3,posts)
    }
}
