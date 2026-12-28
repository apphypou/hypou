package app.hypou.fixture
import app.hypou.account.*
import app.hypou.shared.*
import app.hypou.market.*
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import java.net.*
import java.nio.file.*
import java.util.UUID
import java.nio.charset.StandardCharsets.UTF_8

private class Vault:AccountVault {
    var value:String?=null
    override fun load()=value
    override fun store(session:String?){value=session}
}
private class Life:AccountLifecycle {
    override fun nowEpochSeconds()=System.currentTimeMillis()/1000L
    override suspend fun clearPrivateData(previousUserId:String?){}
    override suspend fun devicePushToken():String?=null
    override suspend fun forgetDevicePushToken(){}
}
private fun enc(s:String)=URLEncoder.encode(s,"UTF-8")
private fun http(port:Int, method:String, path:String, query:Map<String,String> = emptyMap(), payload:String?=null, token:String?=null, prefer:String?=null):AccountReply{
    check(port in setOf(9999,3000,8025) && Regex("/[A-Za-z0-9_/]+").matches(path))
    val url="http://127.0.0.1:"+port+path+(if(query.isEmpty()) "" else "?"+query.entries.joinToString("&"){enc(it.key)+"="+enc(it.value)})
    val builder=java.net.http.HttpRequest.newBuilder(URI.create(url)).timeout(java.time.Duration.ofSeconds(5)).header("Accept","application/json")
    if(token!=null) builder.header("Authorization","Bearer "+token)
    if(prefer!=null) builder.header("Prefer",prefer)
    if(payload!=null) builder.header("Content-Type","application/json")
    val req=builder.method(method,if(payload!=null) java.net.http.HttpRequest.BodyPublishers.ofString(payload) else java.net.http.HttpRequest.BodyPublishers.noBody()).build()
    val r=client.send(req,java.net.http.HttpResponse.BodyHandlers.ofInputStream())
    val b=r.body().use{it.readNBytes(262145)}
    check(b.size<=262144 && r.statusCode() !in 300..399)
    return AccountReply(r.statusCode(),String(b,UTF_8))
}
private val client=java.net.http.HttpClient.newBuilder().version(java.net.http.HttpClient.Version.HTTP_1_1).followRedirects(java.net.http.HttpClient.Redirect.NEVER).connectTimeout(java.time.Duration.ofSeconds(4)).build()
private class Wire: AccountWire {
    override suspend fun send(request:AccountRequest):AccountReply{
        val p=request.path
        val auth=p in setOf("auth/v1/signup","auth/v1/verify","auth/v1/token","auth/v1/logout","auth/v1/user")
        check(auth || p in setOf("rest/v1/profiles","rest/v1/rpc/replace_user_categories"))
        return http(if(auth) 9999 else 3000,request.method,"/"+p.substringAfter("/v1/"),request.query,request.payload,request.bearer,request.prefer)
    }
}
private fun JsonObject.str(k:String)=getValue(k).jsonPrimitive.content
private fun otp(email:String):String{
    repeat(30){
        val r=http(8025,"GET","/api/v1/messages",mapOf("start" to "0","limit" to "5"));check(r.status==200)
        val matches=Json.parseToJsonElement(r.json).jsonObject.getValue("messages").jsonArray.map{it.jsonObject}.filter{
            val to=it.getValue("To").jsonArray
            to.size==1 && to.single().jsonObject.str("Address")==email
        }
        if(matches.size==1) return Regex("""^HYPOU QA signup ([0-9]{6})$""").matchEntire(matches.single().str("Subject"))!!.groupValues[1]
        check(matches.isEmpty());Thread.sleep(200)
    };error("local-email")
}
private fun cats(v:Vault,uid:String):List<String>{
    // Independent regular-user read of persisted RPC rows, never a mock or an administrative assertion.
    val tok=Json.parseToJsonElement(checkNotNull(v.load())).jsonObject.str("access_token")
    val r=http(3000,"GET","/user_categories",mapOf("select" to "user_id,category","user_id" to "eq."+uid,"order" to "category.asc"),token=tok)
    check(r.status==200)
    return Json.parseToJsonElement(r.json).jsonArray.map{val row=it.jsonObject;check(row.str("user_id")==uid);row.str("category")}.sorted()
}
private suspend fun exercise(){
    val ids=mutableSetOf<String>()
    val cases=listOf(listOf("Esportes","Livros"))
    val vault=Vault();val service=AccountService(Wire(),vault,Life())
    val users=mutableListOf<Triple<String,String,String>>()
    for((i,cs) in cases.withIndex()){
        val email="hypou-qa-"+('a'+i)+"@example.com";val pw="Ab1-"+UUID.randomUUID()
        check(service.signup(email,pw,true)==null)
        val user=checkNotNull(service.verify(email,otp(email),CodePurpose.SIGNUP));check(user.email==email && ids.add(user.userId))
        val uid=user.userId;val p=checkNotNull(service.profile())
        check(p.userId==uid && p.name=="Usuário" && !p.onboarded && p.bio.isEmpty() && p.location.isEmpty())
        fun checkEdited(row:AccountProfile, on:Boolean){check(row.userId==uid && row.name=="QA "+i && row.bio=="Bio "+i && row.location=="Cidade "+i && row.onboarded==on)}
        checkEdited(service.saveProfile(" QA "+i+" ","Bio "+i,"Cidade "+i),false)
        service.onboard(listOf("Outros"));check(cats(vault,uid)==listOf("Outros"))
        service.onboard(cs.reversed()+cs.first());check(cats(vault,uid)==cs.sorted());checkEdited(checkNotNull(service.profile()),true)
        service.logout();check(service.restore()==null);users+=Triple(email,pw,uid)
    }
    for((i,u) in users.withIndex()){
        val svc=AccountService(Wire(),vault,Life());check(svc.login(u.first,u.second).userId==u.third)
        val row=checkNotNull(svc.profile());check(row.userId==u.third && row.name=="QA "+i && row.location=="Cidade "+i && row.bio=="Bio "+i && row.onboarded)
        check(cats(vault,u.third)==cases[i].sorted());listingComponent(u.third,vault);svc.logout()
    }

}
fun main(){
    try{
        val net=Files.readSymbolicLink(Paths.get("/proc/self/ns/net")).toString()
        val host=checkNotNull(System.getenv("HYPOU_HOST_NETNS"));check(host.matches(Regex("""net:\[[0-9]+\]""")) && net!=host && net==System.getenv("HYPOU_FIXTURE_NETNS"))
        check(CollectionsForNet.onlyLoopback());runBlocking{exercise()};println("one-profile-edited-onboarded-reopened")
    }catch(t:Throwable){ System.err.println("profile-flow-failed:"+t.javaClass.simpleName);kotlin.system.exitProcess(1) }
}
private object CollectionsForNet {
    fun onlyLoopback()=java.util.Collections.list(NetworkInterface.getNetworkInterfaces()).all{it.isLoopback}
}

private fun marketToken(v:Vault)=Json.parseToJsonElement(checkNotNull(v.load())).jsonObject.str("access_token")
// Fixture journal is memory only; this lane does not claim durable storage/restart.
private class Journal:MarketJournalStorage {
 private val m=mutableMapOf<Pair<String,String>,String>()
 override fun read(owner:String,key:String)=m[owner to key]
 override fun keys(owner:String)=m.keys.filter{it.first==owner}.map{it.second}
 override fun replace(owner:String,key:String,expected:String?,next:String?):Boolean{val k=owner to key;if(m[k]!=expected)return false;if(next==null)m.remove(k)else m[k]=next;return true}
}
private class PriceEdgeNotAdmitted:IllegalStateException()
private class ModEdgeNotAdmitted:IllegalStateException()
private class ListingPhotos(private val owner:String,private val photo:String):MarketPhotoVault{
 private var staged:ByteArray?=null
 override fun stage(owner:String,id:String,jpeg:ByteArray){check(owner==this.owner && id==photo && (staged==null || staged!!.contentEquals(jpeg)));staged=jpeg.copyOf()}
 override fun load(owner:String,id:String):ByteArray?{check(owner==this.owner && id==photo);return staged?.copyOf()}
 override fun remove(owner:String,id:String){check(owner==this.owner && id==photo);staged=null}
}
private suspend fun listingComponent(uid:String,v:Vault){
 val owner=MarketRules.uuid(uid);val item=UUID.randomUUID().toString();val photo=UUID.randomUUID().toString();val path="$owner/$item/$photo.jpg";val bucket="item-images";val origin="https://hypou-stage.test";val root="http://127.0.0.1:5000"
 val image=java.awt.image.BufferedImage(16,16,java.awt.image.BufferedImage.TYPE_INT_RGB)
 for(y in 0 until 16)for(x in 0 until 16)image.setRGB(x,y,if((x+y)%2==0)0x0C5F62 else 0xF9DA80)
 val out=java.io.ByteArrayOutputStream();check(javax.imageio.ImageIO.write(image,"jpg",out));val jpeg=out.toByteArray();check(jpeg.size in 4..4096 && jpeg[0]==0xff.toByte() && jpeg[1]==0xd8.toByte() && jpeg[jpeg.size-2]==0xff.toByte() && jpeg.last()==0xd9.toByte())
 val photos=ListingPhotos(owner,photo);val journal=Journal();val token=marketToken(v)
 fun request(p:String)=java.net.http.HttpRequest.newBuilder(URI.create(root+p)).timeout(java.time.Duration.ofSeconds(8))
 fun send(req:java.net.http.HttpRequest,max:Int):Pair<java.net.http.HttpResponse<java.io.InputStream>,ByteArray>{val r=client.send(req,java.net.http.HttpResponse.BodyHandlers.ofInputStream());val body=r.body().use{it.readNBytes(max+1)};check(r.statusCode() in 200..299 && body.size<=max);return r to body}
 var priceCalls=0;var modCalls=0;var uploads=0
 val api=ApiTransport{q->
  check(q.authenticated);val p=q.path.joinToString("/")
  when(p){
   "functions/v1/validate-item-price"->{check(++priceCalls==1 && q.method=="POST" && q.body!=null && q.headers.isEmpty() && q.query.isEmpty());val b=Json.parseToJsonElement(q.body!!).jsonObject;check(b.keys==setOf("name","category","condition","value_cents","ai_consent_version")&&b.str("name")=="Livro fixture"&&b.str("category")=="Livros"&&b.str("condition")=="used"&&b.getValue("value_cents").jsonPrimitive.int==2000&&b.str("ai_consent_version")=="2026-09-27");throw PriceEdgeNotAdmitted()}
   "functions/v1/moderate-item"->{check(++modCalls==1 && q.method=="POST" && q.body!=null && q.headers.isEmpty() && q.query.isEmpty());val b=Json.parseToJsonElement(q.body!!).jsonObject;check(b.keys==setOf("item_id","ai_consent_version")&&b.str("item_id")==item && b.str("ai_consent_version")=="2026-09-27");throw ModEdgeNotAdmitted()}
   "rest/v1/items","rest/v1/item_images"->{check(q.method in setOf("GET","POST") && (q.headers.isEmpty() || q.headers==mapOf("Prefer" to "return=representation"))); val r=http(3000,q.method,"/"+p.removePrefix("rest/v1/"),q.query,q.body,token,q.headers["Prefer"]);ApiResponse(r.status,r.json)}
   "storage/v1/object/sign/item-images"->{check(q.method=="POST" && q.body!=null && q.headers.isEmpty() && q.query.isEmpty());val b=Json.parseToJsonElement(q.body!!).jsonObject;check(b.keys==setOf("expiresIn","paths")&&b.getValue("expiresIn").jsonPrimitive.int==600 && b.getValue("paths").jsonArray.single().jsonPrimitive.content==path)
    val (r,bytes)=send(request("/object/sign/item-images").header("Authorization","Bearer $token").header("Content-Type","application/json").POST(java.net.http.HttpRequest.BodyPublishers.ofString(q.body!!)).build(),4096);ApiResponse(r.statusCode(),String(bytes,UTF_8))}
   else->error("route-not-admitted")
  }
 }
 val wire=A1MarketTransport(owner,api,MarketBinaryGateway{r->check(++uploads==1 && r.owner==owner && r.item==item && r.photo==photo);val bytes=checkNotNull(photos.load(owner,photo));check(bytes.contentEquals(jpeg));val (res,body)=send(request("/object/item-images/"+path).header("Authorization","Bearer $token").header("Content-Type","image/jpeg").header("x-upsert","false").POST(java.net.http.HttpRequest.BodyPublishers.ofByteArray(bytes)).build(),4096);val j=Json.parseToJsonElement(String(body,UTF_8)).jsonObject;check(j.str("Key")==bucket+"/"+path);MarketRules.uuid(j.str("Id"));res.statusCode()})
 val remote=RemoteMarketplace(owner,origin,wire);val io=DurableMarketplace(owner,ScopedProposalMarket(owner,remote,wire),remote,journal,photos)
 check(io.listings().isEmpty());io.stagePhoto(photo,jpeg)
 // Explicit synthetic actor form choice: no provider request or consent receipt is created by this fixture.
 val d=MarketListing(item,"Livro fixture","Livro sintético","Livros","used","Cidade teste",2000,2,listOf(MarketPhoto(photo,jpegBytes=jpeg.size)),consent=true)
 try{io.price(d);error("price-edge-not-expected")}catch(_:PriceEdgeNotAdmitted){}
 check(priceCalls==1 && modCalls==0 && uploads==0 && io.listings().isEmpty())
 // Explicit fixture user confirms the same draft after unavailable price review, as current native UI permits.
 // No fabricated HTTP reply, no fake approved/queued result; endpoint never receives these requests.
 try{io.save(d);error("listing-must-not-be-terminal")}catch(_:ModEdgeNotAdmitted){}
 check(modCalls==1 && uploads==1)
 val pending=io.pending().single();check(pending.key=="l-"+item && pending.kind=="listing" && !pending.completed && pending.containsPhotos)
 val row=io.listings().single();check(row.id==item && row.name==d.name && row.stock==2 && row.ownerReserved==0 && row.ownerStatus=="pending_moderation" && row.priceCents==2000 && row.photos.size==1)
 check(row.photos.single().existing)
 val signed=io.previews(item).getValue(row.photos.single().id);val prefix=origin+"/storage/v1/object/sign/item-images/"+path+"?token=";check(signed.startsWith(prefix) && signed.removePrefix(prefix).matches(Regex("[A-Za-z0-9._~-]{20,2048}")))
 val (r,read)=send(request(signed.removePrefix(origin+"/storage/v1")).GET().build(),jpeg.size);check(r.statusCode()==200 && r.headers().firstValue("Content-Type").orElse("").substringBefore(';').trim().lowercase()=="image/jpeg" && read.contentEquals(jpeg))
 val receipt=http(3000,"POST","/rpc/my_item_moderation_receipt",payload=buildJsonObject{put("p_item_id",item)}.toString(),token=token);check(receipt.status==200);val j=Json.parseToJsonElement(receipt.json).jsonArray.single().jsonObject
 check(j.str("status")=="pending_moderation" && !j.getValue("queued").jsonPrimitive.boolean && j["moderation_reason"]==JsonNull && j["moderation_reason_code"]==JsonNull)
 check(io.pending().single()==pending)
 io.closeProposalSession();println("listing-pending-private-photo-byte-match-not-queued")
}
