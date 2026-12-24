package app.hypou.market

import kotlin.test.*

class MarketRestartTest {
    private val base=MarketTest()
    private val owner=base.owner;private val item=base.item;private val target=base.target;private val attempt=base.attempt
    private val stamp="2026-11-05T12:20:30.123456+00:00"
    private fun uuid(i:Int)="00000000-0000-4000-8000-"+i.toString().padStart(12,'0')
    private fun row(i:Int)=mapOf<String,Any?>("id" to uuid(i),"created_at" to stamp,"status" to "proposal","user_a_id" to owner,"user_b_id" to target)
    @Test fun exactlyThirtyDoesNotRequestAnotherPage() {
        var reads=0;val s=RemoteMarketplace(owner,"https://example.invalid",MarketTransport {r ->
            if(r.path.endsWith("/match_items") || r.path.endsWith("/public_profiles"))return@MarketTransport MarketReply(200);reads++;assertEquals("31",r.query["limit"]);assertEquals("created_at.desc,id.desc",r.query["order"])
            MarketReply(200,rows=(30 downTo 1).map(::row))
        })
        assertEquals(30,base.sync{s.trades()}.size);assertEquals(1,reads)
    }
    @Test fun thirtyOneWithEqualTimestampsUsesThirtiethRowAsCursor() {
        val calls=mutableListOf<MarketRequest>()
        val s=RemoteMarketplace(owner,"https://example.invalid",MarketTransport {r->if(r.path.endsWith("/match_items") || r.path.endsWith("/public_profiles"))return@MarketTransport MarketReply(200);calls+=r
            MarketReply(200,rows=if(calls.size==1) (31 downTo 1).map(::row) else listOf(row(1)))})
        val trades=base.sync{s.trades()};assertEquals((31 downTo 1).map(::uuid),trades.map{it.id});assertEquals(2,calls.size)
        val q=calls[1].query;val filter=q.getValue("and");assertContains(filter,"user_a_id.eq."+owner);assertContains(filter,"user_b_id.eq."+owner)
        assertContains(filter,"id.lt."+uuid(2));assertContains(filter,"created_at.lt.\""+stamp+"\"")
        assertFalse(q.containsKey("offset"));assertFalse(q.containsKey("or"))
    }
    @Test fun scopedPaginationAndCursorCannotOverrideMembership() {
        val seen=mutableListOf<MarketRequest>();val s=RemoteMarketplace(owner,"https://example.invalid",MarketTransport {r->seen+=r;MarketReply(200)})
        base.sync{s.tradePage(MarketCursor(stamp,uuid(4)),MarketScope.RECEIVED)}
        assertEquals("eq."+owner,seen.single().query["user_b_id"]);assertEquals("not.in.(rejected,completed,cancelled)",seen.single().query["status"])
        assertFails{MarketCursor("2026-01-01),id.neq.x",uuid(4))};assertFails{MarketCursor(stamp,"not-a-uuid")}
    }
    @Test fun stalledCursorIsNotAnInfiniteLoop() {
        var n=0;val s=RemoteMarketplace(owner,"https://example.invalid",MarketTransport{r->if(r.path.endsWith("/match_items") || r.path.endsWith("/public_profiles"))return@MarketTransport MarketReply(200);n++;MarketReply(200,rows=(31 downTo 1).map(::row))})
        assertFails{base.sync{s.trades()}};assertEquals(2,n)
    }
    @Test fun receiptSurvivesRestartAndNewComposerID() {
        val disk=TestDisk();var first=true;val requests=mutableListOf<MarketRequest>()
        fun launch():DurableMarketplace {
            val backend=RemoteMarketplace(owner,"https://example.invalid",MarketTransport {r->requests+=r
                if(r.path.endsWith("create_proposal_with_receipt"))MarketReply(0)
                else if(first)MarketReply(503) else MarketReply(200,value=item)
            });return DurableMarketplace(owner,backend,backend,disk,disk)
        }
        val o=MarketOffer(attempt,target,listOf(MarketOfferLine(item,2)),500)
        assertFails{base.sync{launch().submit(o)}};first=false;val count=requests.size
        val cold=launch();val pending=cold.pending().single();assertEquals(count,requests.size)
        assertFails{base.sync{cold.resume(pending.key,false)}};assertEquals(count,requests.size)
        assertEquals(item,base.sync{cold.submit(o.copy(requestId=uuid(9)))})
        assertEquals(attempt,requests.last().body["p_request_id"]);assertEquals(1,requests.count{it.path.endsWith("create_proposal_with_receipt")})
        val confirmed=requests.size;assertEquals(item,base.sync{launch().submit(o)});assertEquals(confirmed,requests.size)
        val other=RemoteMarketplace(target,"https://example.invalid",MarketTransport{fail("Unexpected network")})
        assertTrue(DurableMarketplace(target,other,other,disk,disk).pending().isEmpty())
        base.sync{cold.acknowledge(pending.key)};assertTrue(launch().pending().isEmpty())
    }
    @Test fun restartAfterStoredUploadAndLostModerationDoesNotRepeatWrites() {
        val disk=TestDisk();val calls=mutableListOf<MarketRequest>();var registered=false;var failedFirst=false;var moderationSent=false;var receiptReady=false
        fun launch():DurableMarketplace {
            val api=RemoteMarketplace(owner,"https://example.invalid",MarketTransport{r->calls+=r
                when {
                    r.path=="rest/v1/items" -> MarketReply(201)
                    r.path=="rest/v1/item_images" && r.method=="GET" -> MarketReply(200,rows=if(registered)listOf(mapOf("id" to base.photo)) else emptyList())
                    r.uploadPhotoID!=null -> MarketReply(201)
                    r.method=="HEAD" -> MarketReply(200)
                    r.path=="rest/v1/item_images" && r.method=="POST" -> if(!failedFirst){failedFirst=true;MarketReply(503)}else{registered=true;MarketReply(201)}
                    r.path.endsWith("moderate-item")->{moderationSent=true;MarketReply(0)}
                    r.path.endsWith("my_item_moderation_receipt")->if(receiptReady)MarketReply(200,value=mapOf("status" to "active"))else MarketReply(503)
                    else->fail("Unexpected endpoint "+r.path)
                }
            });return DurableMarketplace(owner,api,api,disk,disk)
        }
        val first=launch();first.stagePhoto(base.photo,ByteArray(100){9});assertTrue(calls.isEmpty())
        assertFails{base.sync{first.save(base.listing())}};assertFalse(moderationSent)
        val reopened=launch();val key=reopened.pending().single().key;val before=calls.size
        assertFails{base.sync{reopened.acknowledge(key)}};assertEquals(before,calls.size)
        assertFails{base.sync{reopened.resume(key,true)}};assertTrue(moderationSent);receiptReady=true
        val resumed=launch();assertEquals("approved",base.sync{resumed.resume(key,true)}.state)
        assertEquals(1,calls.count{it.uploadPhotoID!=null});assertEquals(1,calls.count{it.path=="rest/v1/items" && it.method=="POST"})
        assertEquals(1,calls.count{it.path.endsWith("moderate-item")});assertEquals(1,calls.count{it.method=="HEAD"})
        base.sync{resumed.acknowledge(key)};assertNull(disk.load(owner,base.photo));assertTrue(resumed.pending().isEmpty())
    }
    @Test fun terminalReceiptDoesNotPreventALaterStockEdit() {
        val disk=TestDisk();var stock=3;var writes=0
        val api=RemoteMarketplace(owner,"https://example.invalid",MarketTransport {r->
            if(r.path=="rest/v1/items" && r.query["order"]=="created_at.desc,id.desc" && r.query.containsKey("or"))return@MarketTransport MarketReply(200)
            if(r.method=="PATCH"){writes++;stock=r.body.getValue("stock_quantity") as Int}
            MarketReply(200,rows=listOf(mapOf("id" to item,"user_id" to owner,"deleted_at" to null,"created_at" to "2026-11-01T00:00:00Z","status" to "active","name" to "Violão","category" to "Instrumentos","condition" to "used","description" to "Acústico",
                "location" to "BH","market_value" to 17000,"stock_quantity" to stock,"reserved_quantity" to 0,"item_images" to listOf(mapOf("id" to base.photo,"item_id" to item,"position" to 0)))))
        })
        val service=DurableMarketplace(owner,api,api,disk,disk)
        assertEquals("saved",base.sync{service.save(service.listings().single().copy(stock=2))}.state)
        assertEquals("saved",base.sync{service.save(service.listings().single().copy(stock=1))}.state)
        assertEquals(2,writes);assertEquals(1,stock)
    }
    @Test fun definitiveRejectionDoesNotLeaveUnretryableOffer() {
        val disk=TestDisk();val calls=mutableListOf<MarketRequest>()
        val api=RemoteMarketplace(owner,"https://example.invalid",MarketTransport {r->calls+=r;MarketReply(422)})
        val out=DurableMarketplace(owner,api,api,disk,disk)
        assertFailsWith<DefinitiveOfferRejection>{base.sync{out.submit(MarketOffer(attempt,target,emptyList(),2))}}
        assertTrue(out.pending().isEmpty());assertEquals(1,calls.size)
    }
    @Test fun missingMediaOrJournalFailsClosed() {
        val disk=TestDisk();val api=RemoteMarketplace(owner,"https://example.invalid",MarketTransport{fail("Network must stay idle")})
        val out=DurableMarketplace(owner,api,api,disk,disk)
        assertFails{base.sync{out.save(base.listing())}}
        out.stagePhoto(base.photo,ByteArray(100));disk.rejectChanges=true
        assertFails{base.sync{out.save(base.listing())}};assertTrue(out.pending().isEmpty())
    }
    @Test fun cannotReplayEditedPayloadOverPendingListing() {
        val disk=TestDisk();var writes=0
        val api=RemoteMarketplace(owner,"https://example.invalid",MarketTransport {writes++;MarketReply(503)})
        val out=DurableMarketplace(owner,api,api,disk,disk);out.stagePhoto(base.photo,ByteArray(100))
        assertFails{base.sync{out.save(base.listing())}};val n=writes
        assertFails{base.sync{out.save(base.listing().copy(name="Outro anúncio"))}};assertEquals(n,writes)
    }
}
private class TestDisk:MarketJournalStorage,MarketPhotoVault {
    private val rows=mutableMapOf<Pair<String,String>,String>();private val photos=mutableMapOf<Pair<String,String>,ByteArray>();var rejectChanges=false
    override fun keys(owner:String)=rows.keys.filter{it.first==owner}.map{it.second}
    override fun read(owner:String,key:String)=rows[owner to key]
    override fun replace(owner:String,key:String,expected:String?,next:String?):Boolean {
        if(rejectChanges || read(owner,key)!=expected)return false
        if(next==null)rows.remove(owner to key) else rows[owner to key]=next;return true
    }
    override fun stage(owner:String,id:String,jpeg:ByteArray){photos[owner to id]=jpeg.copyOf()}
    override fun load(owner:String,id:String)=photos[owner to id]?.copyOf()
    override fun remove(owner:String,id:String){photos.remove(owner to id)}
}
