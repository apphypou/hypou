package app.hypou.market

import kotlin.coroutines.*
import kotlin.test.*

class MarketTest {
    val owner="11111111-1111-4111-8111-111111111111";val item="22222222-2222-4222-8222-222222222222";val target="33333333-3333-4333-8333-333333333333"
    val attempt="44444444-4444-4444-8444-444444444444";val photo="55555555-5555-4555-8555-555555555555"
    fun listing()=MarketListing(item,"Violão","Acústico","Instrumentos","used","Itamarandiba",200,1,listOf(MarketPhoto(photo,false,100)),true)
    /** Fake transport completes synchronously; fail if a future test silently suspends. */
    fun <T> sync(f:suspend()->T):T {
        var result:Result<T>?=null
        f.startCoroutine(object:Continuation<T> {override val context=EmptyCoroutineContext;override fun resumeWith(value:Result<T>){result=value}})
        return checkNotNull(result){"Unexpected asynchronous test transport"}.getOrThrow()
    }
    @Test fun centsAreExactAndBounded() {
        assertEquals(2147483647,MarketRules.cents("21474836,47"));assertEquals(null,MarketRules.cents("21474836,48"));assertEquals(10,MarketRules.cents("0,1"));assertEquals(100,MarketRules.cents("1"))
        listOf("1.000,00","1,234","−1","1e8","","1.",".2","999999999999999999999999").forEach{assertNull(MarketRules.cents(it))}
    }
    @Test fun publicationGuardsDoNotWrite() {
        val s=RemoteMarketplace(owner,"https://example.invalid",MarketTransport {fail("Transport must not be called.")})
        for(d in listOf(listing().copy(consent=false),listing().copy(stock=0),listing().copy(stock=10000),listing().copy(priceCents=99),listing().copy(photos=emptyList()),listing().copy(marginUp=51))) {
            assertFails {sync {s.save(d)}};assertFails {sync {s.price(d)}}
        }
    }
    @Test fun offersDeDupAndPermitCashOnly() {
        val base=MarketOffer(attempt,target,listOf(MarketOfferLine(item,2)),0);base.validate();base.copy(lines=emptyList(),cash=1).validate()
        listOf(base.copy(lines=emptyList()),base.copy(lines=listOf(MarketOfferLine(target))),base.copy(lines=listOf(MarketOfferLine(item),MarketOfferLine(item.uppercase()))),base.copy(cash=-1),
               base.copy(lines=listOf(MarketOfferLine(item,10000)))).forEach{assertFails{it.validate()}}
    }
    @Test fun lostOffersReadReceiptAndReuseSameID() {
        val calls=mutableListOf<MarketRequest>()
        val s=RemoteMarketplace(owner,"https://example.invalid",MarketTransport { r->calls+=r;if(r.path.endsWith("create_proposal_with_receipt"))MarketReply(0) else MarketReply(200,value=item) })
        assertEquals(item,sync{s.submit(MarketOffer(attempt,target,listOf(MarketOfferLine(item,2)),990))})
        assertEquals(listOf("rest/v1/rpc/create_proposal_with_receipt","rest/v1/rpc/get_proposal_submission_receipt"),calls.map{it.path})
        assertEquals(listOf(2),calls.first().body["p_quantities"]);assertEquals(attempt,calls.last().body["p_request_id"])
    }
    @Test fun mediaRetryRequiresStoredObjectAndStableKey() {
        val seen=mutableListOf<MarketRequest>();val url="https://example.invalid"
        val s=RemoteMarketplace(owner,url,MarketTransport { r->seen+=r
            when {r.uploadPhotoID!=null -> MarketReply(409);r.path.endsWith("moderate-item")->MarketReply(200,value=mapOf("approved" to false,"queued" to true,"reason" to "Fila"))
                  else->MarketReply(200)}
        })
        assertEquals("queued",sync{s.save(listing())}.state)
        val key="storage/v1/object/item-images/$owner/$item/$photo.jpg"
        assertEquals(key,seen.first{it.uploadPhotoID==photo}.path);assertTrue(seen.any{it.method=="HEAD" && it.path==key})
        assertEquals("$url/functions/v1/item-media/item-images/$owner/$item/$photo.jpg",seen.first{it.path.endsWith("item_images") && it.method=="POST"}.body["image_url"])
    }
    @Test fun registeredUploadsAreNeverReuploaded() {
        val seen=mutableListOf<MarketRequest>()
        val s=RemoteMarketplace(owner,"https://example.invalid",MarketTransport { r->seen+=r
            when {r.path.endsWith("item_images")->MarketReply(200,rows=listOf(mapOf("id" to photo)));r.path.endsWith("moderate-item")->MarketReply(200,value=mapOf("approved" to true,"reason" to ""));else->MarketReply(201)}
        })
        assertEquals("approved",sync{s.save(listing())}.state);assertFalse(seen.any{it.uploadPhotoID!=null})
    }
    @Test fun missingPhotoDoesNotPublish() {
        val seen=mutableListOf<String>()
        val s=RemoteMarketplace(owner,"https://example.invalid",MarketTransport{r->seen+=r.path
            when {r.uploadPhotoID!=null->MarketReply(409);r.method=="HEAD"->MarketReply(404);else->MarketReply(200)}})
        assertFails{sync{s.save(listing())}};assertFalse(seen.any{it.endsWith("moderate-item")})
    }
    @Test fun tradeSidesAndConfirmedDelivery() {
        val t=MarketTrade(item,"Violão","accepted",false,confirmedA=true)
        assertTrue(MarketAction.CONFIRM in t.actions());assertEquals("Falta sua confirmação",t.statusLabel())
        assertFalse(MarketAction.CONFIRM in t.copy(confirmedB=true).actions());assertTrue(t.copy(status="completed").actions().isEmpty())
        assertEquals(listOf(MarketAction.CANCEL),t.copy(sideA=true,status="proposal").actions())
    }
    @Test fun staleWishesReportConflict() {
        val s=MarketFixture();val w=MarketWish(item,"Bicicleta");sync{s.saveWish(w)}
        val loaded=sync{s.wishes()}.single();sync{s.saveWish(loaded.copy(details="Vermelha"))};assertFails{sync{s.saveWish(loaded)}}
    }
    @Test fun priceFailureRequiresExplicitConfirmation() {
        val s=RemoteMarketplace(owner,"https://example.invalid",MarketTransport {MarketReply(503)})
        assertNotNull(sync{s.price(listing())}.warning)
    }
}
