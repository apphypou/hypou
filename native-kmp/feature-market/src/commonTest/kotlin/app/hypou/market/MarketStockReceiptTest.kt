package app.hypou.market

import kotlin.test.*

/** Synthetic receipt rows only. Neither a failed nor an uncertain stock readback may publish media. */
class MarketStockReceiptTest {
    private val b=MarketTest()
    private val d=b.listing().copy(stock=3)
    private val row=d.fields()+mapOf("id" to d.id,"status" to "pending_moderation")
    private fun api(readback:Map<String,Any?>,calls:MutableList<MarketRequest>):RemoteMarketplace =
        RemoteMarketplace(b.owner,"https://receipt.invalid",MarketTransport{ r->
            calls+=r
            when {
                r.path=="rest/v1/items" && r.method=="POST" -> MarketReply(503)
                r.path=="rest/v1/items" && r.method=="GET" -> MarketReply(200,listOf(readback))
                r.path.endsWith("moderate-item") -> MarketReply(200,value=mapOf("approved" to false,"queued" to true,"reason" to "Fila"))
                else -> MarketReply(200)
            }
        })
    @Test fun fractionalMissingOrMalformedStockDoesNotAuthorizeUncertainOrRetryWrite() {
        val invalid=listOf(row-"stock_quantity")+ listOf<Any?>(null,3.0,3.9,"3",false,-1,10000,4294967299L,4)
            .map{row+("stock_quantity" to it)}
        for(retry in listOf(false,true))for(bad in invalid){
            val calls=mutableListOf<MarketRequest>()
            val service=api(bad,calls)
            assertFails{b.sync{service.writeListing(d,null,retry)}}
            assertEquals(if(retry)listOf("GET") else listOf("POST","GET"),calls.map{it.method})
            assertTrue(calls.all{it.path=="rest/v1/items"})
            assertEquals("eq."+b.owner,calls.last().query["user_id"])
        }
    }
    @Test fun exactIntegerStockReceiptsPreserveExistingRecoveryBehavior() {
        for(retry in listOf(false,true))for(stock in listOf<Any>(3,3L)){
            val calls=mutableListOf<MarketRequest>()
            val service=api(row+("stock_quantity" to stock),calls)
            assertEquals("queued",b.sync{service.writeListing(d,null,retry)}.state)
            assertEquals(if(retry)0 else 1,calls.count{it.method=="POST" && it.path=="rest/v1/items"})
            assertEquals(1,calls.count{it.path.endsWith("moderate-item")})
        }
    }
}
