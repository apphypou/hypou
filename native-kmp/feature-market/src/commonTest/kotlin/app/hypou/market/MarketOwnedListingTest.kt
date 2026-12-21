package app.hypou.market
import app.hypou.shared.*
import kotlinx.coroutines.runBlocking
import kotlin.test.*
class MarketOwnedListingTest{
    private val base=MarketTest();private val id=base.item;private val member=base.owner
    private fun row(deleted:Boolean,user:String=member,item:String=id)=mapOf("id" to item,"user_id" to user,"status" to if(deleted)"deleted" else "active","deleted_at" to if(deleted)"2026-12-20T03:00:00Z"else null)
    @Test fun openingAndCancellationNeverWrite()=runBlocking{
        val ops=mutableListOf<MarketRequest>();val api=OwnedListingRemoval(member,MarketTransport{ops+=it;MarketReply(200,listOf(row(false)))})
        assertFails{api.remove(id,false)};assertTrue(ops.isEmpty());assertFalse(api.removed(id));assertEquals(listOf("GET"),ops.map{it.method})
    }
    @Test fun acceptedDeletionIsOneRPCNoHardDelete()=runBlocking{
        val ops=mutableListOf<MarketRequest>();val api=OwnedListingRemoval(member,MarketTransport{q->ops+=q;if(q.method=="GET")MarketReply(200,listOf(row(false)))else MarketReply(204)})
        api.remove(id,true);assertEquals(listOf("GET","POST"),ops.map{it.method});assertEquals("rest/v1/rpc/soft_delete_item",ops.last().path);assertEquals(mapOf("p_item_id" to id),ops.last().body)
    }
    @Test fun failedReceiptReadbackIsExactAndRestartDoesNotResubmit()=runBlocking{
        var gone=false;val ops=mutableListOf<MarketRequest>();val wire=MarketTransport{q->ops+=q;if(q.method=="POST"){gone=true;MarketReply(0)}else{assertEquals("eq."+id,q.query["id"]);assertEquals("eq."+member,q.query["user_id"]);MarketReply(200,listOf(row(gone)))}}
        OwnedListingRemoval(member,wire).remove(id,true);OwnedListingRemoval(member,wire).remove(id,true)
        assertEquals(listOf("GET","POST","GET","GET"),ops.map{it.method})
    }
    @Test fun foreignUnknownAndDefinitiveRefusalNeverPretendSuccess()=runBlocking{
        for(rows in listOf(emptyList(),listOf(row(false,user=base.target)),listOf(row(true,item=base.attempt)),listOf(row(false)+("status" to "deleted")))){
            var writes=0;val api=OwnedListingRemoval(member,MarketTransport{q->if(q.method!="GET")writes++;MarketReply(200,rows)})
            assertFails{api.remove(id,true)};assertEquals(0,writes)
        }
        val ops=mutableListOf<String>();val api=OwnedListingRemoval(member,MarketTransport{q->ops+=q.method;if(q.method=="GET")MarketReply(200,listOf(row(false)))else MarketReply(403)})
        assertFails{api.remove(id,true)};assertEquals(listOf("GET","POST"),ops)
    }
    @Test fun writeUncertainAndStillActiveRequiresFreshConfirmation()=runBlocking{
        val ops=mutableListOf<String>();val api=OwnedListingRemoval(member,MarketTransport{q->ops+=q.method;if(q.method=="POST")MarketReply(503)else MarketReply(200,listOf(row(false)))})
        assertFails{api.remove(id,true)};assertFalse(api.removed(id));assertEquals(listOf("GET","POST","GET","GET"),ops)
    }
    @Test fun presentationUsesOriginalStatusAndDatabaseStockMath(){
        val d=base.listing().copy(editing=true,stock=5);val rev=Revision(d.id,"pending_moderation",2,d.fields().mapValues{it.value.toString()},listOf(base.photo))
        val loaded=d.copy(editContext=rev.token());assertEquals("pending_moderation",loaded.ownerStatus);assertEquals(3,loaded.ownerAvailable);assertEquals(2,loaded.ownerReserved);assertNull(base.listing().ownerStatus)
    }
    @Test fun restoringSoldOutStockRequiresExplicitNewModerationAndConsent(){
        val empty=base.listing().copy(stock=0,editing=true,photos=listOf(MarketPhoto(base.photo,true)))
        val rev=Revision(empty.id,"inactive",0,empty.fields().mapValues{it.value.toString()},listOf(base.photo))
        val prepared=empty.copy(stock=1,editContext=rev.token())
        assertTrue(prepared.restock(rev));assertTrue(prepared.moderates(rev));assertFails{prepared.copy(consent=false).validate()};prepared.validate()
        assertFails{base.listing().copy(stock=0).validate()}
        val held=empty.copy(stock=4);val active=Revision(held.id,"active",2,held.fields().mapValues{it.value.toString()},listOf(base.photo))
        assertFails{held.copy(stock=1,editContext=active.token()).validate()}
    }
    @Test fun transportAcceptsOnlyNarrowAuthenticatedRpcAndNotPhysicalDelete()=runBlocking{
        val calls=mutableListOf<ApiRequest>();val gate=A1MarketTransport(member,object:ApiTransport{override suspend fun execute(request:ApiRequest):ApiResponse{calls+=request;return ApiResponse(204,"")}},MarketBinaryGateway{error("no photos")})
        val q=MarketRequest("POST","rest/v1/rpc/soft_delete_item",body=mapOf("p_item_id" to id));gate.send(q)
        assertFails{gate.send(q.copy(body=q.body+("user_id" to base.target)))};assertFails{gate.send(q.copy(method="DELETE",path="rest/v1/items"))};assertEquals(1,calls.size);assertTrue(calls.single().authenticated)
    }
}
