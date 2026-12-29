package app.hypou.market

import kotlin.test.*
import kotlinx.coroutines.runBlocking

class MarketPortfolioReadTest {
    private val b=MarketTest();private val owner=b.owner;private val stamp="2026-11-01T12:20:30.123456+00:00"
    private fun id(i:Int)="00000000-0000-4000-8000-"+i.toString().padStart(12,'0')
    private fun row(i:Int,created:String=stamp)=mapOf<String,Any?>("id" to id(i),"user_id" to owner,"status" to "active","deleted_at" to null,"created_at" to created,
        "name" to "Item de teste $i","description" to "Descrição sintética","category" to "Outros","condition" to "used","location" to "Teste","market_value" to 1000,
        "stock_quantity" to 3,"reserved_quantity" to 1,"margin_up" to 15,"margin_down" to 10,"item_images" to listOf(mapOf("id" to b.photo,"item_id" to id(i),"position" to 0)))
    private fun api(wire:MarketTransport)=RemoteMarketplace(owner,"https://portfolio.invalid",wire)
    private fun assertRead(r:MarketRequest){assertEquals("GET",r.method);assertEquals("rest/v1/items",r.path);assertTrue(r.body.isEmpty());assertEquals("eq.$owner",r.query["user_id"]);assertEquals("is.null",r.query["deleted_at"]);assertEquals("neq.deleted",r.query["status"])}
    private fun invalidInventory(base:Map<String,Any?>):List<Map<String,Any?>> {
        val invalid=listOf<Any?>(null,true,"3",1.0,2.5,-1,10000,4294967296L)
        return listOf("stock_quantity","reserved_quantity").flatMap{field->
            listOf(base-field)+invalid.map{base+(field to it)}
        }+listOf(base+("reserved_quantity" to 4))
    }
    @Test fun malformedInventoryOnLaterPageRejectsEntirePortfolio()=runBlocking {
        for(bad in invalidInventory(row(2))){
            var calls=0
            val service=api(MarketTransport{r->assertRead(r);when(++calls){1->MarketReply(200,listOf(row(3)));2->MarketReply(200,listOf(bad));else->error("unexpected page")}})
            val error=assertFailsWith<IllegalStateException>{service.listings()}
            assertEquals("Não foi possível conferir o estoque do anúncio.",error.message);assertEquals(2,calls)
        }
    }
    @Test fun confirmedInventoryPreservesSoldOutFullyReservedAndUpperBounds()=runBlocking {
        val rows=listOf(row(3)+mapOf("stock_quantity" to 0L,"reserved_quantity" to 0L,"status" to "inactive"),
            row(2)+mapOf("stock_quantity" to 3,"reserved_quantity" to 3L),row(1)+mapOf("stock_quantity" to 9999L,"reserved_quantity" to 1))
        var calls=0;val service=api(MarketTransport{r->assertRead(r);if(++calls==1)MarketReply(200,rows) else MarketReply(200)})
        val listings=service.listings();assertEquals(2,calls);assertTrue(listings.all{it.editing && it.editContext!=null})
        assertEquals(listOf(0,3,9999),listings.map{it.stock});assertEquals(listOf(0,3,1),listings.map{it.ownerReserved})
        assertEquals(listOf(0,0,9998),listings.map{it.ownerAvailable});assertEquals("inactive",listings.first().ownerStatus)
    }
    @Test fun stockEditRejectsMalformedLiveInventoryBeforeAnyWrite()=runBlocking {
        for(bad in invalidInventory(row(2))){
            val calls=mutableListOf<MarketRequest>()
            val service=api(MarketTransport{r->calls+=r;when(calls.size){1->MarketReply(200,listOf(row(2)));2->MarketReply(200);3->MarketReply(200,listOf(bad));else->error("unexpected write")}})
            val edit=service.listings().single().copy(stock=2)
            val error=assertFailsWith<IllegalStateException>{service.save(edit)}
            assertEquals("Não foi possível conferir o estoque do anúncio.",error.message);assertEquals(listOf("GET","GET","GET"),calls.map{it.method})
            assertTrue(calls.last().query.getValue("select").contains("reserved_quantity"));assertEquals("eq.$owner",calls.last().query["user_id"])
        }
    }
    @Test fun multiplePagesPreserveExactTieBoundaryAndStopOnlyOnEmpty()=runBlocking {
        val calls=mutableListOf<MarketRequest>();val service=api(MarketTransport{r->assertRead(r);assertEquals("100",r.query["limit"]);assertEquals("created_at.desc,id.desc",r.query["order"]);calls+=r
            when(calls.size){1->{assertFalse(r.query.containsKey("or"));MarketReply(200,(205 downTo 106).map{row(it)})};2->{assertEquals("(created_at.lt.\"$stamp\",and(created_at.eq.\"$stamp\",id.lt.${id(106)}))",r.query["or"]);MarketReply(200,(105 downTo 6).map{row(it)})};3->{assertTrue(r.query["or"]!!.endsWith("id.lt.${id(6)}))"));MarketReply(200,(5 downTo 1).map{row(it)})};4->{assertTrue(r.query["or"]!!.endsWith("id.lt.${id(1)}))"));MarketReply(200)};else->error("unexpected page")}
        });val result=service.listings();assertEquals((205 downTo 1).map(::id),result.map{it.id});assertEquals(4,calls.size)
        assertTrue(calls.all{it.query.getValue("select").contains("user_id,deleted_at,created_at")});assertEquals(2,result.first().ownerAvailable);assertEquals(1,result.first().ownerReserved)
    }
    @Test fun shortServerPagesAndDifferentIsoOffsetsRemainExact()=runBlocking {
        val calls=mutableListOf<MarketRequest>();val service=api(MarketTransport{r->assertRead(r);calls+=r
            when(calls.size){1->MarketReply(200,listOf(row(3,"2026-11-01T15:20:30.123456+03:00"),row(2,"2026-11-01T12:20:30.123456Z")));2->{assertContains(r.query.getValue("or"),"2026-11-01T12:20:30.123456Z");MarketReply(200,listOf(row(8,"2026-11-01T12:20:30.123455Z")))};3->MarketReply(200);else->error("unexpected page")}
        });assertEquals(listOf(id(3),id(2),id(8)),service.listings().map{it.id});assertEquals(3,calls.size)
    }
    @Test fun ownerDeletedAndNestedItemIdentityMustMatchBeforeAnythingIsReturned()=runBlocking {
        val valid=row(2);val wrongPhoto=listOf(mapOf("id" to b.photo,"item_id" to id(100),"position" to 0));val repeatedPhoto=listOf(mapOf("id" to b.photo,"item_id" to id(2),"position" to 0),mapOf("id" to b.photo,"item_id" to id(2),"position" to 1))
        val invalid=listOf(valid+("user_id" to b.target),valid-"user_id",valid+("deleted_at" to stamp),valid-"deleted_at",valid+("status" to "deleted"),valid+("item_images" to wrongPhoto),valid+("item_images" to repeatedPhoto))
        for(bad in invalid){var calls=0;val service=api(MarketTransport{r->calls++;assertRead(r);MarketReply(200,listOf(bad))});assertFails{service.listings()};assertEquals(1,calls)}
    }
    @Test fun laterPageCannotReturnPartialWalletOrRepeatListing()=runBlocking {
        for(second in listOf(MarketReply(403),MarketReply(200,listOf(row(3))),MarketReply(200,listOf(row(3,"2026-11-01T11:00:00Z"))),MarketReply(200,listOf(row(4))),MarketReply(200,listOf(row(2,"2026-11-01T13:00:00Z"))),MarketReply(200,listOf(row(2)+("user_id" to b.target))))) {
            var n=0;val service=api(MarketTransport{r->assertRead(r);if(++n==1)MarketReply(200,listOf(row(3)))else if(n==2)second else error("unexpected")})
            assertFails{service.listings()};assertEquals(2,n)
        }
    }
    @Test fun invalidTimesAndOversizedPagesFailClosed()=runBlocking {
        for(rows in listOf(listOf(row(1,"2026-02-30T12:00:00Z")),listOf(row(1,"2026-11-01),id.neq.x")),listOf(row(2),row(3)),(101 downTo 1).map{row(it)})){
            var n=0;val service=api(MarketTransport{r->assertRead(r);n++;MarketReply(200,rows)});assertFails{service.listings()};assertEquals(1,n)
        }
    }
    @Test fun previewMustVerifyOwnerItemAndPhotoRelationshipBeforeSigning()=runBlocking {
        val signedLooking="https://portfolio.invalid/functions/v1/item-media/item-images/$owner/${id(2)}/p.jpg"
        fun payload(item:String=id(2))=listOf(mapOf("id" to b.photo,"item_id" to item,"image_url" to signedLooking))
        val good=row(2)+("item_images" to payload())
        for(rows in listOf(listOf(good+("user_id" to b.target)),listOf(good-"user_id"),listOf(good+("id" to id(3))),listOf(good+("deleted_at" to stamp)),listOf(good+("item_images" to payload(id(3)))),listOf(good,good))){
            var n=0;val service=api(MarketTransport{r->n++;assertRead(r);MarketReply(200,rows)});assertFails{service.previews(id(2))};assertEquals(1,n)
        }
    }
    @Test fun pageBudgetRequiresAnActualEmptyPageOrReturnsNoPortfolio()=runBlocking {
        for(emptyAtBudget in listOf(true,false)){
            var reads=0;val service=api(MarketTransport{r->assertRead(r);reads++
                assertTrue(reads<=256,"No 257th request")
                if(emptyAtBudget && reads==256)MarketReply(200)else MarketReply(200,listOf(row(1000-reads)))})
            if(emptyAtBudget)assertEquals(255,service.listings().size)
            else assertContains(assertFailsWith<IllegalStateException>{service.listings()}.message.orEmpty(),"Não foi possível conferir toda a lista")
            assertEquals(256,reads)
        }
    }
    @Test fun hostileTimestampCannotBecomeAThirdQueryParameter()=runBlocking {
        val injected=listOf("2026-11-01T12:20:30Z\",id.neq.x", "2026-11-01T12:20:30Z),or(user_id.eq.other)", "2026-11-01T12:20:30Z,id.lt.x", "2026-11-01T12:20:30Z%22")
        for(value in injected){
            assertFailsWith<IllegalArgumentException>{MarketCursor(value,id(2))}
            var reads=0;val service=api(MarketTransport{r->assertRead(r);reads++
                when(reads){1->MarketReply(200,listOf(row(3)));2->{assertContains(r.query.getValue("or"),stamp);MarketReply(200,listOf(row(2,value)))};else->error("No third query")}})
            assertFailsWith<IllegalArgumentException>{service.listings()};assertEquals(2,reads)
        }
    }
    @Test fun emptyPortfolioReturnsNoAdditionalRequests()=runBlocking {
        var n=0;val service=api(MarketTransport{r->n++;assertRead(r);MarketReply(200)});assertTrue(service.listings().isEmpty());assertEquals(1,n)
    }
}
