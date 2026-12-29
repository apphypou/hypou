package app.hypou.market
import app.hypou.shared.*
import kotlinx.coroutines.runBlocking
import kotlin.test.*
class MarketWishesTest{
    private val b=MarketTest();private val owner=b.owner;private val a=b.item;private val another=b.target
    private val time="2026-12-01T10:00:00Z";private val t2="2026-12-02T10:00:00Z"
    private fun id(i:Int)="00000000-0000-4000-8000-"+i.toString().padStart(12,'0')
    private fun row(i:String,active:Boolean=true,v:String=time,user:String=owner)=mapOf("id" to i,"user_id" to user,"name" to "Violão","details" to null,"is_active" to active,"updated_at" to v,"created_at" to time)
    @Test fun keyset500and501TiedAndOwnerScoped()=runBlocking{
        var n=0;val api=OwnedWishes(owner,MarketTransport{q->assertEquals("eq."+owner,q.query["user_id"]);assertEquals("500",q.query["limit"])
            if(n++==0)MarketReply(200,(501 downTo 2).map{row(id(it))})else{assertContains(q.query.getValue("or"),"id.lt."+id(2));MarketReply(200,listOf(row(id(1))))}})
        val first=api.page(null);val next=api.page(first.next);assertEquals(500,first.rows.size);assertEquals(id(1),next.rows.single().id);assertNull(next.next)
    }
    @Test fun staleDeletionKeepsOtherDeviceChange()=runBlocking{val calls=mutableListOf<MarketRequest>();val api=OwnedWishes(owner,MarketTransport{q->calls+=q;if(q.method=="DELETE")MarketReply(200)else MarketReply(200,listOf(row(a,v=t2)))})
        assertFails{api.change(a,time,null)};assertEquals(listOf("DELETE","GET"),calls.map{it.method});assertEquals("eq."+time,calls.first().query["updated_at"]);assertEquals("eq."+owner,calls.first().query["user_id"])}
    @Test fun lostDeleteChecksAbsenceWithoutSecondMutation()=runBlocking{val ops=mutableListOf<String>();val api=OwnedWishes(owner,MarketTransport{q->ops+=q.method;if(q.method=="DELETE")MarketReply(0)else MarketReply(200)});api.change(a,time,null);assertEquals(listOf("DELETE","GET"),ops)}
    @Test fun pauseMustMatchOwnReadback()=runBlocking{
        var other=true;val ops=mutableListOf<String>();val api=OwnedWishes(owner,MarketTransport{q->ops+=q.method
            if(q.method=="PATCH"){assertEquals(mapOf("is_active" to false),q.body);MarketReply(503)}else MarketReply(200,listOf(row(a,active=false,user=if(other)another else owner)))})
        assertFails{api.change(a,time,false)};other=false;api.change(a,time,false);assertEquals(listOf("PATCH","GET","PATCH","GET"),ops)}
    private class Journal:MarketJournalStorage{val data=mutableMapOf<Pair<String,String>,String>()
        override fun keys(owner:String)=data.keys.filter{it.first==owner}.map{it.second}
        override fun read(owner:String,key:String)=data[owner to key]
        override fun replace(owner:String,key:String,expected:String?,next:String?):Boolean{if(read(owner,key)!=expected)return false
            if(next==null)data.remove(owner to key)else data[owner to key]=next;return true}}
    @Test fun reopeningRecoversOriginalWishIDAndNeverReusesAcrossMembers(){val d=Journal();val entry=MarketWish(a," Violão ","Em bom estado")
        val one=WishAttempts(owner,d).begin(entry);val later=WishAttempts(owner,d).begin(entry.copy(id=b.attempt,name="Violão"));assertEquals(one,later)
        assertEquals(b.attempt,WishAttempts(another,d).begin(entry.copy(id=b.attempt)))
        assertEquals(2,d.data.size);WishAttempts(owner,d).acknowledge(one);assertEquals(1,d.data.size)}
    @Test fun closedAndReopenedAuthenticatedFactoryUsesStableWishIdentity()=runBlocking{
        val journal=Journal();val keys=mutableListOf<String>();var readFails=true;val ops=mutableListOf<String>()
        val wire=MarketTransport{q->ops+=q.method;when(q.method){
            "POST"->{keys+=q.body["id"] as String;MarketReply(0)}
            "GET"->{assertEquals("eq."+owner,q.query["user_id"]);assertEquals("eq."+a,q.query["id"])
                if(keys.isEmpty())MarketReply(200,value=emptyList<Any>())
                else if(readFails)MarketReply(503)
                else listOf(row(a)).let{MarketReply(200,it,it)}}
            else->error("unexpected write")}}
        val vault=object:MarketPhotoVault{override fun stage(owner:String,id:String,jpeg:ByteArray)=error("no photos");override fun load(owner:String,id:String):ByteArray?=null;override fun remove(owner:String,id:String){}}
        fun member():DurableMarketplace{val api=RemoteMarketplace(owner,"https://fixture.invalid",wire);val scoped=ScopedProposalMarket(owner,api,wire)
            return DurableMarketplace(owner,scoped,scoped,journal,vault)}
        val first=member();val wish=MarketWish(a,"Violão")
        assertFails{first.saveManagedWish(wish)};assertTrue(first.pending().isEmpty());first.closeProposalSession()
        assertFails{first.saveManagedWish(wish)};assertEquals(1,keys.size)
        readFails=false;val next=member();assertTrue(next.pending().isEmpty());next.saveManagedWish(wish.copy(id=b.attempt))
        assertEquals(listOf(a),keys);assertEquals(listOf("GET","POST","GET","GET"),ops);assertTrue(journal.data.isEmpty())
    }
    @Test fun authenticatedTransportAllowsOnlyParticipantRatings()=runBlocking{
        val calls=mutableListOf<ApiRequest>();val bridge=A1MarketTransport(owner,object:ApiTransport{override suspend fun execute(request:ApiRequest):ApiResponse{
            calls+=request;return ApiResponse(200,"[]")}},MarketBinaryGateway{error("no uploads")})
        val query=mapOf("select" to "match_id,rater_id,rated_id,score,comment","rater_id" to "eq."+owner,"match_id" to "eq."+a)
        val get=MarketRequest("GET","rest/v1/ratings",query)
        bridge.send(get);val body=mapOf("match_id" to a,"rater_id" to owner,"rated_id" to another,"score" to 5,"comment" to null)
        bridge.send(MarketRequest("POST","rest/v1/ratings",body=body));assertFails{bridge.send(get.copy(query=query+("rater_id" to "eq."+another)))}
        assertFails{bridge.send(MarketRequest("POST","rest/v1/ratings",body=body+("rated_id" to owner)))};assertEquals(2,calls.size);assertTrue(calls.all{it.authenticated})
    }
    @Test fun bridgeRejectsDeleteWithoutVersionBeforeItReachesTransport()=runBlocking{
        var count=0;val gate=A1MarketTransport(owner,object:ApiTransport{override suspend fun execute(request:ApiRequest):ApiResponse{count++;return ApiResponse(200,"[]")}},MarketBinaryGateway{error("no uploads")})
        val q=mapOf("id" to "eq."+a,"user_id" to "eq."+owner,"select" to "id","updated_at" to "eq."+time);gate.send(MarketRequest("DELETE","rest/v1/wishlist_items",q));assertFails{gate.send(MarketRequest("DELETE","rest/v1/wishlist_items",q-"updated_at"))};assertEquals(1,count)}
}
