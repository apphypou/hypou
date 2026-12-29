package app.hypou.market

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlin.test.*

class OwnedListingVideoPendingItemLaneTest {
    private fun id(n:Int)="00000000-0000-4000-8000-"+n.toString().padStart(12,'0')
    private val scope=ListingVideoScope("https://fixture.example.invalid",id(1),id(2))
    private val listing=MarketListing(scope.item,"Câmera","Descrição","Eletrônicos","used","São Paulo",10000,2,
        listOf(MarketPhoto(id(4),false,12)),true)
    private val draft=ListingVideoDraft(id(5),ListingVideoFormat.MP4,1024,"a".repeat(64),true)
    private class Store:MarketJournalStorage {
        private val records=mutableMapOf<Pair<String,String>,String>()
        override fun read(owner:String,key:String)=records[owner to key]
        override fun keys(owner:String)=error("No enumeration")
        override fun replace(owner:String,key:String,expected:String?,next:String?):Boolean{
            if(records[owner to key]!=expected)return false
            if(next==null)records.remove(owner to key)else records[owner to key]=next
            return true
        }
    }
    private class Sink(private val handler:suspend (Int,MarketRequest)->MarketReply):MarketTransport {
        val calls=mutableListOf<MarketRequest>()
        override suspend fun send(request:MarketRequest):MarketReply {
            calls+=request;return handler(calls.size,request)
        }
    }
    private fun cas()=ListingVideoJournalCas(scope.origin,scope.owner,Store()){true}
    private fun staged(c:ListingVideoJournalCas):ListingVideoJournalV2 {
        val reserved=assertIs<ListingVideoCasResult.Advanced>(c.reserve(listing,draft.uploadId)).record
        return assertIs<ListingVideoCasResult.Advanced>(c.recordStage(reserved,draft)).record
    }
    private fun claim(c:ListingVideoJournalCas)=assertIs<ListingVideoCasResult.Claimed>(c.claimItemWrite(staged(c))).ticket
    private fun intent(c:ListingVideoJournalCas)=assertIs<ListingVideoCasRead.Found>(c.read(scope.item)).record
    private fun lane(sink:Sink,owner:String=scope.owner,origin:String=scope.origin,current:()->Boolean={true})=
        RemoteMarketplace(owner,origin,sink).listingVideoPendingItemLane(current)
    private fun row():Map<String,Any?> = mapOf("id" to scope.item,"user_id" to scope.owner,
        "status" to "pending_moderation","deleted_at" to null,"name" to "Câmera","description" to "Descrição",
        "location" to "São Paulo","category" to "Eletrônicos","condition" to "used",
        "stock_quantity" to 2L,"reserved_quantity" to 0L,"market_value" to 10000L,"margin_up" to 15L,"margin_down" to 10L,
        "item_videos" to emptyList<Any?>())
    private fun read(r:Map<String,Any?> = row())=MarketReply(200,listOf(r),listOf(r))
    private val post=MarketRequest("POST","rest/v1/items",body=mapOf(
        "name" to "Câmera","description" to "Descrição","location" to "São Paulo","category" to "Eletrônicos",
        "condition" to "used","stock_quantity" to 2,"market_value" to 10000,"margin_up" to 15,"margin_down" to 10,
        "id" to scope.item,"user_id" to scope.owner,"status" to "pending_moderation"),
        headers=mapOf("Prefer" to "return=representation"))
    private val get=MarketRequest("GET","rest/v1/items",query=mapOf("id" to "eq."+scope.item,
        "user_id" to "eq."+scope.owner,"deleted_at" to "is.null","status" to "eq.pending_moderation",
        "select" to "id,user_id,status,deleted_at,name,description,location,category,condition,stock_quantity,reserved_quantity,market_value,margin_up,margin_down,item_videos(id,user_id,item_id,video_url,thumbnail_url)"))

    @Test fun freshTicketSingleInsertThenExactReadAndNeverReuse()=runTest {
        val c=cas();val ticket=claim(c)
        val sink=Sink{n,request->when(n){1->{assertEquals(post,request);MarketReply(201)}
            2->{assertEquals(get,request);read()}else->error("No more calls")}}
        val writer=lane(sink)
        val observed=assertIs<PendingListingVideoItemResult.Observed>(writer.create(ticket))
        assertEquals(intent(c).encode(),observed.intent.encode())
        assertNull(observed.admission.rowId)
        val next=assertIs<ListingVideoCasResult.Advanced>(c.observePending(observed.intent,observed.admission)).record
        assertEquals(ListingVideoJournalPhase.PENDING_OBSERVED,next.phase)
        assertEquals(PendingListingVideoItemResult.Held,writer.create(ticket))
        assertEquals(listOf(post,get),sink.calls)
    }

    @Test fun uncertainStatusesUseOnlyOneExactGetAndNoSecondPost()=runTest {
        for(status in listOf(0,409,500,503,204)){
            val c=cas();val ticket=claim(c)
            val sink=Sink{n,_->if(n==1)MarketReply(status)else read()}
            val writer=lane(sink)
            assertIs<PendingListingVideoItemResult.Observed>(writer.create(ticket))
            assertEquals(PendingListingVideoItemResult.Held,writer.create(ticket))
            assertEquals(listOf(post,get),sink.calls)
        }
    }

    @Test fun definitiveRejectionAndThrownAcknowledgementRemainHeldUntilExplicitRead()=runTest {
        for(status in listOf(400,401,403,422)){
            val c=cas();val ticket=claim(c)
            val sink=Sink{n,_->if(n==1)MarketReply(status)else read()}
            val writer=lane(sink)
            assertEquals(PendingListingVideoItemResult.Held,writer.create(ticket))
            assertEquals(listOf(post),sink.calls)
            assertIs<PendingListingVideoItemResult.Observed>(writer.verifyOnly(intent(c)))
            assertEquals(listOf(post,get),sink.calls)
        }
        val c=cas();val ticket=claim(c)
        val sink=Sink{n,_->if(n==1)error("Lost acknowledgement")else read()}
        val writer=lane(sink)
        assertEquals(PendingListingVideoItemResult.Held,writer.create(ticket))
        assertIs<PendingListingVideoItemResult.Observed>(writer.verifyOnly(intent(c)))
        assertEquals(listOf(post,get),sink.calls)
    }

    @Test fun successfulPostWithoutExactPendingOwnerReceiptIsNeverSuccess()=runTest {
        val invalid=listOf(MarketReply(200,emptyList(),emptyList<Any?>()),
            MarketReply(200,listOf(row()),row()),read(row()+("id" to id(9))),
            read(row()+("user_id" to id(9))),read(row()+("status" to "active")),
            read(row()+("stock_quantity" to 2.9)),read(row()+("market_value" to 10000.1)),
            read(row()-"reserved_quantity"),read(row()+("reserved_quantity" to null)),
            read(row()+("reserved_quantity" to 1L)),read(row()+("reserved_quantity" to 0.0)),
            read(row()+("reserved_quantity" to "0")),
            read(row()+("name" to "Modified")),read(row()-"item_videos"),
            read(row()+("item_videos" to listOf(mapOf("video_url" to "unexpected")))))
        for(bad in invalid){
            val c=cas();val ticket=claim(c)
            val sink=Sink{n,_->if(n==1)read()else bad}
            val writer=lane(sink)
            // Even POST body matching exact pending row cannot stand in for GET.
            assertEquals(PendingListingVideoItemResult.Held,writer.create(ticket))
            assertEquals(PendingListingVideoItemResult.Held,writer.verifyOnly(intent(c)))
            assertEquals(listOf(post,get,get),sink.calls)
            assertEquals(ListingVideoJournalPhase.ITEM_INTENT,intent(c).phase)
        }
    }

    @Test fun foreignOriginOwnerWrongPhaseOrClosedLeaseCannotDispatch()=runTest {
        val c=cas();val ticket=claim(c)
        val blocked=Sink{_,_->error("No calls")}
        assertEquals(PendingListingVideoItemResult.Held,lane(blocked,owner=id(9)).create(ticket))
        assertEquals(PendingListingVideoItemResult.Held,lane(blocked,origin="https://other.invalid").create(ticket))
        assertEquals(PendingListingVideoItemResult.Held,lane(blocked,current={false}).create(ticket))
        assertEquals(PendingListingVideoItemResult.Held,lane(blocked).verifyOnly(staged(cas())))
        assertTrue(blocked.calls.isEmpty())
        val valid=Sink{n,_->if(n==1)MarketReply(201)else read()}
        assertIs<PendingListingVideoItemResult.Observed>(lane(valid).create(ticket))
        assertEquals(listOf(post,get),valid.calls)
    }

    @Test fun leaseChangeAfterPostNoReadAndExplicitReopenOnlyReads()=runTest {
        val c=cas();val ticket=claim(c);var live=true
        val sink=Sink{n,_->if(n==1){live=false;MarketReply(201)}else read()}
        val writer=lane(sink,current={live})
        assertEquals(PendingListingVideoItemResult.Held,writer.create(ticket))
        assertEquals(listOf(post),sink.calls)
        assertEquals(PendingListingVideoItemResult.Held,writer.verifyOnly(intent(c)))
        assertEquals(listOf(post),sink.calls)
        val reopened=lane(sink,current={true})
        assertIs<PendingListingVideoItemResult.Observed>(reopened.verifyOnly(intent(c)))
        assertEquals(listOf(post,get),sink.calls)
    }

    @Test fun staleTicketAfterReadReconciliationCannotDispatchAndCancellationPropagates()=runTest {
        val c=cas();val ticket=claim(c)
        val admission=assertNotNull(pendingListingVideoAdmission(scope,listing,read()))
        assertIs<ListingVideoCasResult.Advanced>(c.observePending(intent(c),admission))
        val sink=Sink{_,_->error("No stale dispatch")}
        assertEquals(PendingListingVideoItemResult.Held,lane(sink).create(ticket))
        assertTrue(sink.calls.isEmpty())
        val d=cas();val fresh=claim(d)
        val cancelled=Sink{_,_->throw CancellationException("Cancelled")}
        assertFailsWith<CancellationException>{lane(cancelled).create(fresh)}
        assertEquals(listOf(post),cancelled.calls)
    }
}
