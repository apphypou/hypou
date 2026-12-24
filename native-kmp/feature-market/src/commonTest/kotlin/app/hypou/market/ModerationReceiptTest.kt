package app.hypou.market
import kotlin.test.*
class ModerationReceiptTest {
    private val b=MarketTest()
    private val prior=object:MarketProgress { override fun phase()="moderation";override fun record(phase:String)=error("Já persistida.") }
    private val queued=mapOf<String,Any?>("status" to "pending_moderation","queued" to true)
    private fun queuedReply()=MarketReply(200,rows=listOf(queued))
    private val receipt="rest/v1/rpc/my_item_moderation_receipt"
    private val moderate="functions/v1/moderate-item"
    private fun validated(r:MarketRequest){assertEquals("POST",r.method);assertEquals(mapOf("p_item_id" to b.item),r.body)}
    private val ok=MarketReply(200,value=mapOf("approved" to true,"reason" to "OK"))
    @Test fun resumedCreateAcceptsExplicitQueueReceiptWithoutReinvoking(){
        val calls=mutableListOf<String>();val s=RemoteMarketplace(b.owner,"https://example.invalid", MarketTransport {r->calls+=r.path;when(r.path){receipt->{validated(r);queuedReply()};moderate->ok;else->error("Unexpected call")}})
        val m=b.sync{s.writeListing(b.listing(),prior,true)}
        assertEquals(listOf(receipt),calls);assertEquals("queued",m.state);assertEquals("Anúncio recebido e aguardando análise",m.reason)
    }
    @Test fun resumedEditAcceptsExplicitQueueReceiptWithoutWritingAgain(){
        val row=mapOf<String,Any?>("id" to b.item,"user_id" to b.owner,"deleted_at" to null,"created_at" to "2026-11-01T00:00:00Z","name" to "Violão","description" to "Acústico","category" to "Instrumentos","condition" to "used","location" to "BH","market_value" to 17000,"stock_quantity" to 3,"reserved_quantity" to 0,"margin_up" to 15,"margin_down" to 10,"status" to "pending_moderation","item_images" to listOf(mapOf("id" to b.photo,"item_id" to b.item,"position" to 0)))
        val calls=mutableListOf<String>();val s=RemoteMarketplace(b.owner,"https://example.invalid",MarketTransport {r->if(r.path=="rest/v1/items" && r.query["order"]=="created_at.desc,id.desc" && r.query.containsKey("or"))return@MarketTransport MarketReply(200);calls+=r.path;when(r.path){
            "rest/v1/items"->{assertEquals("GET",r.method);assertEquals("eq."+b.owner,r.query["user_id"]);MarketReply(200,rows=listOf(row))}
            receipt->{validated(r);MarketReply(200,value=queued)};moderate->ok;else->error("Unexpected edit call")}})
        val d=b.sync{s.listings()}.single().copy(name="Novo nome",consent=true);calls.clear()
        val m=b.sync{s.writeListing(d,prior,true)};assertEquals(listOf("rest/v1/items",receipt),calls);assertEquals("queued",m.state)
    }
    @Test fun ambiguousWriteRecoversActualQueueReceipt(){
        for(code in listOf(0,409,503)){
            val calls=mutableListOf<String>();val s=RemoteMarketplace(b.owner,"https://example.invalid",MarketTransport {r->calls+=r.path;when(r.path){
                receipt->{validated(r);queuedReply()};moderate->MarketReply(code);else->MarketReply(200)}})
            assertEquals("queued",b.sync{s.save(b.listing())}.state);assertEquals(listOf(moderate,receipt),calls.takeLast(2));assertEquals(1,calls.count{it==moderate})
        }
    }
    @Test fun missingOrMalformedQueueIsNotProofOfAcceptance(){
        for(value in listOf(null,false,"true")){
            val calls=mutableListOf<String>();val s=RemoteMarketplace(b.owner,"https://example.invalid",MarketTransport {r->calls+=r.path;if(r.path==receipt)MarketReply(200,value=queued+("queued" to value)) else ok })
            assertEquals("approved",b.sync{s.writeListing(b.listing(),prior,true)}.state);assertEquals(listOf(receipt,moderate),calls)
        }
    }
    @Test fun definitiveForbiddenIsNotSuccessAndDoesNotGetRetried(){
        val calls=mutableListOf<String>();val s=RemoteMarketplace(b.owner,"https://example.invalid",MarketTransport {r->calls+=r.path;if(r.path==moderate)MarketReply(403) else MarketReply(200)})
        assertFails{b.sync{s.save(b.listing())}};assertEquals(0,calls.count{it==receipt});assertEquals(1,calls.count{it==moderate})
    }
    @Test fun terminalStateWithoutQueuePreservesDisposition(){
        for((status,expected) in listOf("active" to "approved","rejected" to "rejected")){
            val s=RemoteMarketplace(b.owner,"https://example.invalid",MarketTransport {r->assertEquals(receipt,r.path);MarketReply(200,value=mapOf("queued" to false,"status" to status,"moderation_reason" to "Recebido"))})
            assertEquals(MarketModeration(expected,"Recebido"),b.sync{s.writeListing(b.listing(),prior,true)})
        }
    }
}
