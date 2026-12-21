package app.hypou.market
import kotlinx.coroutines.runBlocking
import kotlin.test.*

/** Runs only with the extra throwaway iOS host fixture, outside production commonTest. */
class MarketIOSJourneyProbe {
 @Test fun realHostFixtureTakesPhotoReplacementThroughExplicitOfferAndReceipt()=runBlocking{
    val f=MarketIOSJourneyFixture();val old="66666666-6666-4666-8666-666666666666";val next="77777777-7777-4777-8777-777777777777"
    f.seedOrReplacePhoto(old,633);f.seedOrReplacePhoto(next,634)
    val d=f.listings().single();assertEquals(listOf(next),d.photos.map{it.id});assertNotNull(d.editContext)
    val c=f.reviewedTarget(f.target,f.seller);val id="88888888-8888-4888-8888-888888888888"
    val o=MarketOffer(id,f.target,listOf(MarketOfferLine(d.id,2)),2000)
    assertEquals(10000L,c.assess(o.lines,o.cash).totalCents);assertEquals(0,f.offerWrites)
    assertEquals(id,f.confirmProposal(c,o));assertEquals(1,f.offerWrites);assertEquals(id,f.confirmProposal(c,o));assertEquals(1,f.offerWrites)
    val detail=f.tradeDetail(id)!!;assertEquals(2,detail.mine.single().quantity);assertEquals(2000,detail.myCash);assertEquals("Controle de teste",detail.theirs.single().name)
    assertFails{f.ratingContext(id)};val rate=f.ratingContext(f.complete);assertNull(rate.previous)
    assertEquals(MarketRating(5,null),f.sendRating(rate,5,""));assertEquals(5,f.ratingContext(f.complete).previous!!.score)
 }
}
