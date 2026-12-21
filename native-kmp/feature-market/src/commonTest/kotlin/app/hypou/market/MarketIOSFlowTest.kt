package app.hypou.market
import kotlin.test.*
import kotlinx.coroutines.runBlocking

/** Fixture journeys invoke the same KMP classes as the iOS adapters. No UI runtime, Apple Photos, or live service. */
class MarketIOSFlowTest {
    private val owner="11111111-1111-4111-8111-111111111111";private val other="22222222-2222-4222-8222-222222222222"
    private val id="33333333-3333-4333-8333-333333333333";private val item="44444444-4444-4444-8444-444444444444"
    private val target="55555555-5555-4555-8555-555555555555";private val photo="66666666-6666-4666-8666-666666666666"
    private val nextPhoto="77777777-7777-4777-8777-777777777777"
    private inner class Reviews {
        var status="completed";var b=other;var code=201;var saved:Map<String,Any?>?=null;var commit=true;var posts=0;val calls=mutableListOf<MarketRequest>()
        val api=RemoteMarketplace(owner,"https://ratings.invalid",MarketTransport{q->
            calls+=q
            when(q.path){
                "rest/v1/matches"->{assertEquals("eq."+id,q.query["id"]);MarketReply(200,listOf(mapOf("id" to id,"user_a_id" to owner,"user_b_id" to b,"status" to status)))}
                "rest/v1/ratings"->if(q.method=="GET"){
                    assertEquals("eq."+id,q.query["match_id"]);assertEquals("eq."+owner,q.query["rater_id"]);MarketReply(200,listOfNotNull(saved))
                }else{assertEquals("POST",q.method);posts++;if(commit)saved=q.body;MarketReply(code)}
                else->error("unrecognized")
            }
        })
    }
    @Test fun completesRatesOnlyOnExplicitConfirmationAndShowsSameReceipt()=runBlocking{
        val r=Reviews();val c=r.api.ratingContext(id);assertNull(c.previous);assertEquals(other,c.subject);assertEquals(0,r.posts)
        val result=r.api.sendRating(c,4,"  Tudo certo  ");assertEquals(MarketRating(4,"Tudo certo"),result);assertEquals(1,r.posts)
        assertEquals(result,r.api.ratingContext(id).previous);assertEquals(result,r.api.sendRating(c,4,"Tudo certo"));assertEquals(1,r.posts)
        assertFails{r.api.sendRating(c,5,"Outra nota")};assertEquals(1,r.posts)
    }
    @Test fun changedMatchAndInvalidScoresNeverPost()=runBlocking{
        val r=Reviews();val original=r.api.ratingContext(id)
        assertFails{r.api.sendRating(original,0,"")};assertFails{r.api.sendRating(original,6,"")};assertFails{r.api.sendRating(original,3,"x".repeat(301))}
        r.status="accepted";assertFails{r.api.sendRating(original,3,"")};r.status="completed";r.b=target
        assertFails{r.api.sendRating(original,3,"")};assertEquals(0,r.posts)
    }
    @Test fun uncertainRatingRequiresExactReadbackAndDoesNotAutoRetry()=runBlocking{
        val r=Reviews();val c=r.api.ratingContext(id);r.code=503;assertEquals(MarketRating(5,null),r.api.sendRating(c,5,"  "))
        assertEquals(1,r.posts);val failed=Reviews();val prior=failed.api.ratingContext(id);failed.code=503;failed.commit=false
        assertFails{failed.api.sendRating(prior,4,"ok")};assertEquals(1,failed.posts)
    }
    @Test fun fixtureCreateEditPhotoReviewOfferAndReadBothSides()=runBlocking{
        val local=MarketFixture()
        val d=MarketListing(item,"Jogo","Peça de teste","Eletrônicos","used","BH",4000,3,listOf(MarketPhoto(photo,false,8)),true)
        val queued=local.save(d);assertEquals("queued",queued.state)
        val edit=local.listings().single().copy(photos=listOf(MarketPhoto(nextPhoto,false,9)),consent=true);local.save(edit)
        assertEquals(nextPhoto,local.listings().single().photos.single().id)
        var posts=0;val wire=MarketTransport{q->
            fun row(i:String,who:String,n:String,cents:Int,qty:Int)=mapOf<String,Any?>("id" to i,"user_id" to who,"name" to n,"status" to "active","deleted_at" to null,"market_value" to cents,"available_quantity" to qty,"margin_down" to 10,"margin_up" to 15)
            val mine=row(item,owner,edit.name,edit.priceCents,edit.stock);val theirs=row(target,other,"Controle",10000,1)
            when(q.path){
                "rest/v1/items"->MarketReply(200,listOf(if(q.query.containsKey("id"))theirs else mine))
                "rest/v1/rpc/create_proposal_with_receipt"->{posts++;assertEquals(listOf(2),q.body["p_quantities"]);assertEquals(2000,q.body["p_cash_amount_cents"]);MarketReply(200,value=id)}
                "rest/v1/matches"->MarketReply(200,listOf(mapOf("id" to id,"user_a_id" to owner,"user_b_id" to other,"status" to "proposal","cash_amount_cents" to 2000,"cash_payer_user_id" to owner)))
                "rest/v1/match_items"->MarketReply(200,listOf(mapOf("match_id" to id,"side" to "a","quantity" to 2,"item" to mine),mapOf("match_id" to id,"side" to "b","quantity" to 1,"item" to theirs)))
                else->error("unexpected")
            }
        }
        val remote=RemoteMarketplace(owner,"https://flow.invalid",wire);val guarded=ScopedProposalMarket(owner,remote,wire)
        val disk=object:MarketJournalStorage,MarketPhotoVault{
            val entries=mutableMapOf<Pair<String,String>,String>();override fun read(owner:String,key:String)=entries[owner to key];override fun keys(owner:String)=entries.keys.filter{it.first==owner}.map{it.second}
            override fun replace(owner:String,key:String,expected:String?,next:String?):Boolean {val k=owner to key;if(entries[k]!=expected)return false;if(next==null)entries.remove(k)else entries[k]=next;return true}
            override fun stage(owner:String,id:String,jpeg:ByteArray)=error("unexpected stage");override fun remove(owner:String,id:String)=Unit;override fun load(owner:String,id:String):ByteArray?=null
        }
        val service=DurableMarketplace(owner,guarded,guarded,disk,disk)
        val review=service.reviewedTarget(target,other);val offer=MarketOffer(id,target,listOf(MarketOfferLine(item,2)),2000)
        assertEquals(10000L,review.assess(offer.lines,offer.cash).totalCents);assertEquals(0,posts)
        assertEquals(id,service.confirmProposal(review,offer));assertEquals(1,posts)
        val detail=service.tradeDetail(id)!!;assertEquals("Subtotal identificado: R$ 100,00",detail.subtotalText(true))
        assertEquals("Controle",detail.theirs.single().name);assertEquals(1,posts)
    }
}
