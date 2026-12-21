package app.hypou.market.qa
import app.hypou.explore.*
import app.hypou.market.*
import app.hypou.shared.*
import io.ktor.client.engine.mock.*
import io.ktor.http.*
import kotlinx.coroutines.runBlocking
import kotlin.test.*

/** Compile ONLY in the host-level test gate, never introduce an Explore→Market dependency in either feature. */
class MarketExploreHandoffTest {
    private val owner="11111111-1111-4111-8111-111111111111";private val seller="22222222-2222-4222-8222-222222222222"
    private val target="33333333-3333-4333-8333-333333333333";private val ownItem="44444444-4444-4444-8444-444444444444";private val request="55555555-5555-4555-8555-555555555555"
    private inner class Rig {
        var targetOwner=seller;var targetValue=10000;var ownValue=4000;var ownQuantity=3;var gone=false;var revoked=false;var wrongInventory=false;var inventoryStatus=200
        var afterInventory:()->Unit={};val requests=mutableListOf<String>();val writes=mutableListOf<String>();val disk=MemoryDisk()
        val engine=MockEngine { q->
            assertEquals("Bearer fixture-session",q.headers[HttpHeaders.Authorization]);assertEquals("member.invalid",q.url.host)
            var status=200; val body=when {
                q.url.encodedPath.endsWith("create_proposal_with_receipt")->{writes+=q.body.toByteArray().decodeToString();"\"$request\""}
                q.url.encodedPath.endsWith("get_proposal_submission_receipt")->"null"
                q.url.encodedPath=="/rest/v1/items" && q.url.parameters["id"]!=null->{
                    assertEquals("GET",q.method.value);assertEquals("eq."+target,q.url.parameters["id"]);assertEquals("gt.0",q.url.parameters["available_quantity"])
                    assertEquals("eq.active",q.url.parameters["status"]);assertEquals("is.null",q.url.parameters["deleted_at"])
                    if(gone)"[]" else """[{"id":"$target","user_id":"$targetOwner","name":"Console","status":"active","deleted_at":null,"market_value":$targetValue,"available_quantity":1,"margin_down":10,"margin_up":15}]"""
                }
                q.url.encodedPath=="/rest/v1/items" && q.url.parameters["user_id"]!=null->{
                    assertEquals("eq."+owner,q.url.parameters["user_id"]);assertEquals("eq.active",q.url.parameters["status"]);assertEquals("gt.0",q.url.parameters["available_quantity"])
                    status=inventoryStatus;afterInventory()
                    if(ownQuantity==0)"[]" else """[{"id":"$ownItem","user_id":"${if(wrongInventory)seller else owner}","name":"Jogo","status":"active","deleted_at":null,"market_value":$ownValue,"available_quantity":$ownQuantity}]"""
                }
                else->error("Unexpected request "+q.url)
            }
            requests+=q.method.value+" "+q.url.encodedPath
            respond(body,HttpStatusCode.fromValue(status),headersOf(HttpHeaders.ContentType,"application/json"))
        }
        val connection=MarketConnection(owner,"https://member.invalid",null,AccessTokenProvider{if(revoked)null else "fixture-session"},engine,disk,disk)
        val service=connection.repository
        fun close(){connection.close();engine.close()}
    }
    private inner class Feed(override val signedIn:Boolean):ExplorePort,ExploreLivePort {
        val ad=ExploreAd(target,seller,"Console · card antigo","Videogames",25000);var expected=ad;var liveReads=0
        override fun page(criteria:ExploreCriteria,after:ExplorePageKey?,success:(ExploreBatch)->Unit,failure:()->Unit)=success(ExploreBatch(listOf(ad),null))
        override fun listing(id:String,success:(ExploreAd?)->Unit,failure:()->Unit)=success(ad)
        override fun advertiser(id:String,success:(Advertiser?)->Unit,failure:()->Unit)=success(null)
        override fun offerCandidate(id:String,success:(ExploreAd?)->Unit,failure:()->Unit){liveReads++;success(expected)}
        override fun availability(id:String,success:(Boolean)->Unit,failure:()->Unit)=success(true)
        override fun reputation(sellerId:String,success:(SellerReputation)->Unit,failure:()->Unit)=success(SellerReputation(0,null,null))
    }
    @Test fun actualExploreDetailNavigatesByIDAndSellerNotCardPrice()=runBlocking {
        val feed=Feed(true);val detail=ExploreController(feed);detail.start();detail.openListing(target)
        var selected:ExploreAd?=null;detail.requestOffer(ready={selected=it},guest={fail("unexpected guest")})
        val handoff=assertNotNull(selected);assertEquals(25000L,handoff.cents);assertEquals(1,feed.liveReads)
        val r=Rig();try {
            val c=r.service.reviewedTarget(handoff.id,handoff.sellerId)
            assertEquals(owner,c.buyer);assertEquals(seller,c.target.seller);assertEquals(10000,c.target.priceCents);assertEquals(9000L,c.target.minCents);assertEquals(11500L,c.target.maxCents)
            assertTrue(r.writes.isEmpty());assertTrue(r.service.pending().isEmpty())
            val lines=listOf(MarketOfferLine(ownItem,2));val summary=c.assess(lines,1000)
            assertEquals(8000L,summary.itemCents);assertEquals(9000L,summary.totalCents);assertTrue(summary.enabled)
            assertEquals(request,r.service.confirmProposal(c,MarketOffer(request,target,lines,1000)))
            assertEquals(1,r.writes.size);assertContains(r.writes.single(),target);assertContains(r.writes.single(),ownItem);assertContains(r.writes.single(),"\"p_quantities\":[2]");assertContains(r.writes.single(),"\"p_cash_amount_cents\":1000")
            assertFalse("reviewedTerms" in r.writes.single());assertFalse("25000" in r.writes.single())
        }finally{r.close()};Unit
    }
    @Test fun guestRequestsLoginWithoutOpeningOrSending() {
        val feed=Feed(false);val c=ExploreController(feed);c.start();c.openListing(target);var offered=0;var guests=0
        c.requestOffer({offered++},{guests++;assertEquals(target,it.id)});assertEquals(0,offered);assertEquals(1,guests);assertEquals(0,feed.liveReads)
    }
    @Test fun sellerChangedBetweenExploreAndMarketNeverBecomesAnotherProposal()=runBlocking {
        val r=Rig();try {assertFails{r.service.reviewedTarget(target,ownItem)};assertTrue(r.writes.isEmpty())
            r.targetOwner=owner;assertFails{r.service.proposalContext(target)};assertTrue(r.writes.isEmpty())
        }finally{r.close()};Unit
    }
    @Test fun delistedSelectedTargetAndReservedInventoryNeverSubmit()=runBlocking {
        val r=Rig();try {
            val terms=r.service.proposalContext(target);r.gone=true
            assertFails{r.service.confirmProposal(terms,MarketOffer(request,target,emptyList(),10000))};assertTrue(r.writes.isEmpty())
            r.gone=false;val refreshed=r.service.proposalContext(target);r.ownQuantity=1
            assertFails{r.service.confirmProposal(refreshed,MarketOffer(request,target,listOf(MarketOfferLine(ownItem,2)),1500))};assertTrue(r.writes.isEmpty())
            r.wrongInventory=true;assertFails{r.service.proposalContext(target)}
        }finally{r.close()};Unit
    }
    @Test fun changedPriceRequiresFreshExplicitReviewEvenWhenTotalInBothRanges()=runBlocking {
        val r=Rig();try {
            val before=r.service.proposalContext(target);r.targetValue=10100
            assertFails{r.service.confirmProposal(before,MarketOffer(request,target,emptyList(),10000))};assertTrue(r.writes.isEmpty())
            val after=r.service.reviewedTarget(target,seller);assertEquals(10100,after.target.priceCents);assertTrue(r.writes.isEmpty())
            r.service.confirmProposal(after,MarketOffer(request,target,emptyList(),10000));assertEquals(1,r.writes.size)
        }finally{r.close()};Unit
    }
    @Test fun expiredAccountBetweenPreflightAndSubmissionFailsClosed()=runBlocking {
        val r=Rig();try {
            val review=r.service.proposalContext(target);r.afterInventory={r.service.closeProposalSession()}
            assertFails{r.service.confirmProposal(review,MarketOffer(request,target,emptyList(),10000))};assertTrue(r.writes.isEmpty())
        }finally{r.close()};Unit
    }
    @Test fun unavailableInventoryStillAllowsCashButExpiredTokenDoesNot()=runBlocking {
        val r=Rig();try {
            r.inventoryStatus=503;val c=r.service.proposalContext(target);assertFalse(c.inventoryAvailable)
            assertTrue(c.assess(emptyList(),11500).enabled);assertFalse(c.assess(emptyList(),11501).enabled)
            assertFalse(c.assess(listOf(MarketOfferLine(ownItem)),10000).enabled)
            r.revoked=true;assertFailsWith<SignInRequired>{r.service.confirmProposal(c,MarketOffer(request,target,emptyList(),9500))};assertTrue(r.writes.isEmpty())
        }finally{r.close()};Unit
    }
    @Test fun restoringSameTargetAfterCreateRereadsInventoryAndNeverSends()=runBlocking {
        val r=Rig();try {
            r.ownQuantity=0;val entry=r.service.reviewedTarget(target,seller);assertTrue(entry.inventory.isEmpty())
            r.ownQuantity=1 // explicit return from listing form after moderation; these are read responses only
            val restored=r.service.reviewedTarget(entry.target.id,entry.target.seller)
            assertEquals(ownItem,restored.inventory.single().id);assertEquals(owner,restored.buyer);assertTrue(r.writes.isEmpty())
            assertTrue(r.service.pending().isEmpty())
        }finally{r.close()};Unit
    }
    @Test fun moneyRangeUsesIntegerFloorAndLongProducts(){
        val t=MarketTarget(target,seller,"Item",10003,10,15);assertEquals(9002L,t.minCents);assertEquals(11503L,t.maxCents)
        val c=MarketProposalContext(owner,t,listOf(MarketOfferItem(ownItem,"Caro",Int.MAX_VALUE,9999)),true)
        val s=c.assess(listOf(MarketOfferLine(ownItem,9999)),1)
        assertEquals(Int.MAX_VALUE.toLong()*9999L+1,s.totalCents);assertFalse(s.enabled)
    }
}
private class MemoryDisk:MarketJournalStorage,MarketPhotoVault{
    private val rows=mutableMapOf<Pair<String,String>,String>()
    override fun read(owner:String,key:String)=rows[owner to key]
    override fun keys(owner:String)=rows.keys.filter{it.first==owner}.map{it.second}
    override fun replace(owner:String,key:String,expected:String?,next:String?):Boolean{
        if(expected!=read(owner,key))return false;if(next==null)rows.remove(owner to key)else rows[owner to key]=next;return true
    }
    override fun stage(owner:String,id:String,jpeg:ByteArray)=error("No photos in proposal")
    override fun load(owner:String,id:String):ByteArray?=null
    override fun remove(owner:String,id:String){}
}
