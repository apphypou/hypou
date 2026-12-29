package app.hypou.market
import app.hypou.shared.*
import kotlinx.coroutines.runBlocking
import kotlin.test.*
class MarketWishCreationTest {
 private val a="11111111-1111-4111-8111-111111111111"
 private val b="22222222-2222-4222-8222-222222222222"
 private val id="33333333-3333-4333-8333-333333333333"
 private val alt="44444444-4444-4444-8444-444444444444"
 private val stamp="2026-12-29T09:00:00Z"
 private val wish=MarketWish(id," Violão "," Capa ")
 private fun row(owner:String=a,key:String=id,name:String="Violão",active:Boolean=true,version:String=stamp)="""{"id":"$key","user_id":"$owner","name":"$name","details":"Capa","is_active":$active,"created_at":"$stamp","updated_at":"$version"}"""
 private class Disk:MarketJournalStorage,MarketPhotoVault {
  val records=mutableMapOf<Pair<String,String>,String>()
  override fun keys(owner:String)=records.keys.filter{it.first==owner}.map{it.second}
  override fun read(owner:String,key:String)=records[owner to key]
  override fun replace(owner:String,key:String,expected:String?,next:String?):Boolean{if(read(owner,key)!=expected)return false;if(next==null)records.remove(owner to key)else records[owner to key]=next;return true}
  override fun stage(owner:String,id:String,jpeg:ByteArray)=error("no photos")
  override fun load(owner:String,id:String):ByteArray?=null
  override fun remove(owner:String,id:String)=Unit
 }
 private fun member(d:Disk,owner:String=a,wire:ApiTransport):DurableMarketplace{val gate=A1MarketTransport(owner,wire,MarketBinaryGateway{error("no media")});val api=RemoteMarketplace(owner,"https://fixture.invalid",gate);val scoped=ScopedProposalMarket(owner,api,gate);return DurableMarketplace(owner,scoped,scoped,d,d)}
 private fun checkRequest(q:ApiRequest){assertTrue(q.authenticated);assertEquals(listOf("rest","v1","wishlist_items"),q.path);if(q.method=="GET"){assertEquals(mapOf("user_id" to "eq."+a,"id" to "eq."+id,"select" to "id,user_id,name,details,is_active,created_at,updated_at"),q.query);assertNull(q.body)}else{assertEquals("POST",q.method);assertTrue(q.query.isEmpty());assertEquals(mapOf("Prefer" to "return=representation"),q.headers);val obj=kotlinx.serialization.json.Json.parseToJsonElement(requireNotNull(q.body)) as kotlinx.serialization.json.JsonObject;assertEquals(setOf("id","user_id","name","details"),obj.keys);for((k,v)in mapOf("id" to id,"user_id" to a,"name" to "Violão","details" to "Capa"))assertEquals(kotlinx.serialization.json.JsonPrimitive(v),obj[k])}}
 @Test fun explicitReviewAndPersistedReceipt()=runBlocking{val d=Disk();val ops=mutableListOf<String>();var saved=false;val m=member(d){q->checkRequest(q);ops+=q.method;if(q.method=="POST"){saved=true;ApiResponse(201,"["+row()+"]")}else ApiResponse(200,if(saved)"["+row()+"]" else "[]")};assertFails{m.createReviewedWish(wish,false)};assertTrue(ops.isEmpty()&&d.records.isEmpty());assertNull(m.checkWishCreation(wish));assertEquals(MarketWishRow(id,"Violão","Capa",true,stamp),m.createReviewedWish(wish,true));assertEquals(listOf("GET","POST","GET"),ops);assertTrue(d.records.isEmpty())}
 @Test fun noWriteOnMalformedOrForeignPreflight()=runBlocking{for(r in listOf(ApiResponse(202,"[]"),ApiResponse(200,""),ApiResponse(200,"null"),ApiResponse(200,"{}"),ApiResponse(200,"["+row(owner=b)+"]"),ApiResponse(200,"["+row(key=alt)+"]"),ApiResponse(200,"["+row(name="Outro")+"]"),ApiResponse(200,"["+row(active=false)+"]"),ApiResponse(200,"["+row(version="bad")+"]"),ApiResponse(200,"["+row()+","+row()+"]"))){val d=Disk();val ops=mutableListOf<String>();val m=member(d){q->checkRequest(q);ops+=q.method;r};assertFails{m.createReviewedWish(wish,true)};assertEquals(listOf("GET"),ops);assertEquals(id,m.pendingWishCreations().single().id)}}
 @Test fun ambiguousStatusAndReopenManualReadWithoutSecondPost()=runBlocking{
 val d=Disk();val ops=mutableListOf<String>();var posted=false;var committed=false
 fun open():DurableMarketplace { return member(d){q->checkRequest(q);ops+=q.method;if(q.method=="POST"){posted=true;ApiResponse(202,"")}else if(committed)ApiResponse(200,"["+row()+"]") else if(posted)ApiResponse(200,"") else ApiResponse(200,"[]")} }
 val first=open();assertFails{first.createReviewedWish(wish,true)};assertEquals(listOf("GET","POST","GET"),ops);assertEquals(id,first.pendingWishCreations().single().id);first.closeProposalSession();committed=true;val rec=open().checkWishCreation(wish.copy(id=alt));assertEquals(id,rec?.id);assertEquals(stamp,rec?.version);assertEquals(listOf("GET","POST","GET","GET"),ops);assertTrue(d.records.isEmpty())}
 @Test fun conflictAndDefinitiveErrorReadback()=runBlocking{for(status in listOf(409,503,201)){val d=Disk();val ops=mutableListOf<String>();var posted=false;val m=member(d){q->checkRequest(q);ops+=q.method;if(q.method=="POST"){posted=true;ApiResponse(status,"")}else ApiResponse(200,if(posted)"["+row()+"]" else "[]")};assertEquals(id,m.createReviewedWish(wish,true).id);assertEquals(listOf("GET","POST","GET"),ops);assertTrue(d.records.isEmpty())};for(status in listOf(400,401,403,429)){val d=Disk();val ops=mutableListOf<String>();val m=member(d){q->checkRequest(q);ops+=q.method;ApiResponse(if(q.method=="POST")status else 200,"[]")};assertFails{m.createReviewedWish(wish,true)};assertEquals(listOf("GET","POST"),ops);assertEquals(id,m.pendingWishCreations().single().id)}}
 @Test fun explicitRetrySameIdAndOtherOwnerCannotReadJournal()=runBlocking{
 val d=Disk();val ops=mutableListOf<String>();var count=0
 fun open():DurableMarketplace { return member(d){q->checkRequest(q);ops+=q.method;if(q.method=="POST"){count++;ApiResponse(if(count==1)503 else 201,"")} else ApiResponse(200,if(count==2)"["+row()+"]" else "[]")} }
 val first=open();assertFails{first.createReviewedWish(wish,true)};first.closeProposalSession();val other=member(d,b){error("foreign journal")};assertTrue(other.pendingWishCreations().isEmpty());assertNull(other.checkWishCreation(wish));val next=open();assertNull(next.checkWishCreation(wish.copy(id=alt)));assertEquals(id,next.createReviewedWish(wish.copy(id=alt),true).id);assertEquals(listOf("GET","POST","GET","GET","GET","POST","GET"),ops);assertEquals(2,count);assertTrue(d.records.isEmpty())}
 @Test fun closeDuringPreflightStopsPost()=runBlocking{val d=Disk();lateinit var m:DurableMarketplace;val ops=mutableListOf<String>();m=member(d){q->checkRequest(q);ops+=q.method;m.closeProposalSession();ApiResponse(200,"[]")};assertFails{m.createReviewedWish(wish,true)};assertEquals(listOf("GET"),ops);assertTrue(d.records.isNotEmpty())}
}
