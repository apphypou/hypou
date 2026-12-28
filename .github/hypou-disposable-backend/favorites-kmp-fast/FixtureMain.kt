package app.hypou.fixture
import app.hypou.account.*
import app.hypou.shared.*
import app.hypou.market.*
import app.hypou.comms.*
import app.hypou.explore.*
import kotlinx.coroutines.*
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
    val cases=listOf(listOf("Esportes","Livros"),listOf("Moda","Outros"))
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
        check(cats(vault,u.third)==cases[i].sorted());svc.logout()
    }
    println("seed-catalog-ready");System.out.flush();check(readln()=="catalog-seeded")
    val av=Vault();val bv=Vault();val asvc=AccountService(Wire(),av,Life());val bsvc=AccountService(Wire(),bv,Life())
    check(asvc.login(users[0].first,users[0].second).userId==users[0].third)
    check(bsvc.login(users[1].first,users[1].second).userId==users[1].third)
    proposalComponent(Actor(users[0].third,av),Actor(users[1].third,bv))
    asvc.logout();bsvc.logout()
}
fun main(){
    try{
        val net=Files.readSymbolicLink(Paths.get("/proc/self/ns/net")).toString()
        val host=checkNotNull(System.getenv("HYPOU_HOST_NETNS"));check(host.matches(Regex("""net:\[[0-9]+\]""")) && net!=host && net==System.getenv("HYPOU_FIXTURE_NETNS"))
        check(CollectionsForNet.onlyLoopback());runBlocking{exercise()};println("two-profiles-edited-onboarded-reopened")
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
private object NoPhoto:MarketPhotoVault {
 override fun stage(owner:String,id:String,jpeg:ByteArray):Unit=error("media-not-in-component")
 override fun load(owner:String,id:String):ByteArray?=error("media-not-in-component")
 override fun remove(owner:String,id:String):Unit=error("media-not-in-component")
}
private class Actor(val uid:String,val v:Vault){
 private data class KnownTrade(val match:String,val peer:String,val ai:String,val bi:String)
 private var known:KnownTrade?=null
 private val reads=mutableMapOf<String,Int>()
 fun bindTrade(match:String,peer:String,ai:String,bi:String){
  check(known==null&&uid!=peer&&ai!=bi)
  known=KnownTrade(MarketRules.uuid(match),MarketRules.uuid(peer),MarketRules.uuid(ai),MarketRules.uuid(bi))
 }
 private fun admitTradeRead(p:String,q:Map<String,String>):String {
  val k=checkNotNull(known);val member="(user_a_id.eq.$uid,user_b_id.eq.$uid)"
  val listFields="id,created_at,status,user_a_id,user_b_id,confirmed_by_a,confirmed_by_b,cash_amount_cents,cash_payer_user_id,item_a:items!matches_item_a_id_fkey(id,name),item_b:items!matches_item_b_id_fkey(id,name)"
  val detailFields="id,status,user_a_id,user_b_id,confirmed_by_a,confirmed_by_b,cash_amount_cents,cash_payer_user_id,cancelled_by,cancellation_reason,item_a:items!matches_item_a_id_fkey(id,name,market_value),item_b:items!matches_item_b_id_fkey(id,name,market_value)"
  return when {
   p=="rest/v1/matches" && q==mapOf("select" to listFields,"order" to "created_at.desc,id.desc","limit" to "31","or" to member)->"list"
   p=="rest/v1/matches" && q==mapOf("select" to detailFields,"id" to "eq."+k.match,"or" to member)->"detail"
   p=="rest/v1/match_items" && q==mapOf("select" to "match_id,side,quantity,item:item_id(id,name)","match_id" to "in.("+k.match+")")->"list-lines"
   p=="rest/v1/match_items" && q==mapOf("select" to "match_id,side,quantity,item:items(id,name,market_value)","match_id" to "eq."+k.match)->"detail-lines"
   p=="rest/v1/public_profiles" && q==mapOf("select" to "user_id,display_name","user_id" to "in.("+k.peer+")")->"name"
   else->error("trade-read-not-admitted")
  }
 }
 // Check actual response rows and embeddings, then return original untouched HTTP JSON to native transport.
 private fun checkTradeReply(kind:String,r:AccountReply){
  val k=checkNotNull(known);check(r.status==200)
  val rows=Json.parseToJsonElement(r.json).jsonArray.map{it.jsonObject}
  fun item(row:JsonObject,side:String,priced:Boolean){
   check(row.str("id")==if(side=="a")k.ai else k.bi)
   check(row.str("name")==if(side=="a")"Livro A" else "Livro B")
   if(priced)check(row.str("market_value")=="2000")
  }
  when(kind){
   "list","detail"->{
    val row=rows.single();check(row.str("id")==k.match&&setOf(row.str("user_a_id"),row.str("user_b_id"))==setOf(uid,k.peer))
    item(row.getValue("item_a").jsonObject,"a",kind=="detail");item(row.getValue("item_b").jsonObject,"b",kind=="detail")
   }
   "list-lines","detail-lines"->{
    check(rows.size==2)
    for(side in listOf("a","b")){
     val row=rows.single{it.str("side")==side};check(row.str("match_id")==k.match&&row.str("quantity")=="1")
     item(row.getValue("item").jsonObject,side,kind=="detail-lines")
    }
   }
   "name"->{val row=rows.single();check(row.str("user_id")==k.peer&&row.str("display_name") in setOf("QA 0","QA 1"))}
   else->error("trade-read-not-admitted")
  }
  reads[kind]=(reads[kind]?:0)+1
 }
 fun verifiedTradeReadCounts(){check(reads==mapOf("list" to 4,"detail" to 4,"list-lines" to 4,"detail-lines" to 4,"name" to 4))}
 val api=ApiTransport{q->
  check(q.authenticated && q.headers.isEmpty());val p=q.path.joinToString("/")
  val kind=when{
   q.method=="GET" && p=="rest/v1/items" && q.body==null -> null
   q.method=="GET" && q.body==null -> admitTradeRead(p,q.query)
   q.method=="POST" && p in setOf("rest/v1/rpc/create_proposal_with_receipt","rest/v1/rpc/get_proposal_submission_receipt","rest/v1/rpc/accept_match","rest/v1/rpc/confirm_trade_delivery") && q.query.isEmpty() && q.body!=null -> null
   else->error("route-not-admitted")
  }
  val r=http(3000,q.method,"/"+p.removePrefix("rest/v1/"),q.query,q.body,marketToken(v))
  if(kind!=null)checkTradeReply(kind,r)
  ApiResponse(r.status,r.json)
 }
 val wire=A1MarketTransport(uid,api,MarketBinaryGateway{error("media-not-in-component")})
 val remote=RemoteMarketplace(uid,"https://hypou-stage.test",wire)
 val io=DurableMarketplace(uid,ScopedProposalMarket(uid,remote,wire),remote,Journal(),NoPhoto)
 fun read(path:String,q:Map<String,String>):JsonArray{check(path in setOf("/items","/matches","/match_items"));val r=http(3000,"GET",path,q,token=marketToken(v));check(r.status==200);return Json.parseToJsonElement(r.json).jsonArray}
 fun item():String {val r=read("/items",mapOf("user_id" to "eq."+uid,"select" to "id,user_id,status,market_value,available_quantity")).single().jsonObject;check(r.str("user_id")==uid && r.str("status")=="active" && r.str("market_value")=="2000" && r.str("available_quantity")=="2");return MarketRules.uuid(r.str("id"))}
}
private suspend fun proposalComponent(a:Actor,b:Actor){
 check(a.uid!=b.uid);val ai=a.item();val bi=b.item();check(ai!=bi)
 favoriteComponent(a,b,bi)
 val req=UUID.randomUUID().toString();check(a.remote.priorOffer(req)==null)
 val c=a.io.reviewedTarget(bi,b.uid)
 val match=MarketRules.uuid(a.io.confirmProposal(c,MarketOffer(req,bi,listOf(MarketOfferLine(ai,1)),0)))
 check(a.remote.priorOffer(req)==match)
 for (actor in listOf(a,b)){
  val row=actor.read("/matches",mapOf("id" to "eq."+match,"select" to "id,item_a_id,item_b_id,user_a_id,user_b_id,status,cash_amount_cents")).single().jsonObject
  check(row.str("id")==match && row.str("item_a_id")==ai && row.str("item_b_id")==bi && row.str("user_a_id")==a.uid && row.str("user_b_id")==b.uid && row.str("status")=="proposal" && row.str("cash_amount_cents")=="0")
  val lines=actor.read("/match_items",mapOf("match_id" to "eq."+match,"select" to "match_id,user_id,item_id,side,quantity")).map{it.jsonObject}
  check(lines.size==2 && lines.all{it.str("match_id")==match && it.str("quantity")=="1"})
  val x=lines.single{it.str("side")=="a"};val y=lines.single{it.str("side")=="b"};check(x.str("item_id")==ai && x.str("user_id")==a.uid && y.str("item_id")==bi && y.str("user_id")==b.uid)
 }
 check(a.item()==ai && b.item()==bi)
 println("proposal-submitted-receipt-and-lines-read")
 a.bindTrade(match,b.uid,ai,bi);b.bindTrade(match,a.uid,ai,bi)
 completeTrade(a,b,match,ai,bi)
 check(a.remote.priorOffer(req)==match)
 a.io.closeProposalSession();b.io.closeProposalSession()
}

private suspend fun completeTrade(a:Actor,b:Actor,match:String,ai:String,bi:String){
 suspend fun snapshots(status:String,ac:Boolean,bc:Boolean,stock:Int,reserved:Int):Pair<MarketTrade,MarketTrade>{
  fun row(actor:Actor){
   val r=actor.read("/matches",mapOf("id" to "eq."+match,"select" to "id,item_a_id,item_b_id,user_a_id,user_b_id,status,confirmed_by_a,confirmed_by_b,cash_amount_cents")).single().jsonObject
   check(r.str("id")==match && r.str("item_a_id")==ai && r.str("item_b_id")==bi && r.str("user_a_id")==a.uid && r.str("user_b_id")==b.uid && r.str("status")==status && r.str("cash_amount_cents")=="0")
   val flagA=r.getValue("confirmed_by_a").jsonPrimitive.boolean;val flagB=r.getValue("confirmed_by_b").jsonPrimitive.boolean
   check(flagA==ac && flagB==bc)

  }
  fun inventory(actor:Actor,id:String){val t=actor.read("/items",mapOf("user_id" to "eq."+actor.uid,"id" to "eq."+id,"select" to "id,user_id,status,stock_quantity,reserved_quantity,available_quantity")).single().jsonObject
   check(t.str("id")==id && t.str("user_id")==actor.uid && t.str("status")=="active" && t.str("stock_quantity").toInt()==stock && t.str("reserved_quantity").toInt()==reserved && t.str("available_quantity").toInt()==stock-reserved)
  }
  row(a);row(b);inventory(a,ai);inventory(b,bi)
  return nativeTradeModel(a,match,true,status,ac,bc) to nativeTradeModel(b,match,false,status,ac,bc)
 }
 val (_,incoming)=snapshots("proposal",false,false,2,0)
 println("native-trade-proposal-list-detail-both")
 check(MarketAction.ACCEPT in incoming.actions());b.io.act(MarketAction.ACCEPT,incoming)
 val (accepted,_)=snapshots("accepted",false,false,2,1)
 println("native-trade-accepted-list-detail-both")
 val iaSession=CommsSession(a.uid);val ibSession=CommsSession(b.uid)
 val latest=chatComponent(a,b,match,iaSession,ibSession)
 check(MarketAction.CONFIRM in accepted.actions());a.io.act(MarketAction.CONFIRM,accepted)
 val (mine,other)=snapshots("accepted",true,false,2,1)
 println("native-trade-one-confirmation-list-detail-both")
 check(MarketAction.CONFIRM !in mine.actions() && MarketAction.CONFIRM in other.actions());b.io.act(MarketAction.CONFIRM,other)
 val (doneA,doneB)=snapshots("completed",true,true,1,0)
 a.verifiedTradeReadCounts();b.verifiedTradeReadCounts()
 println("native-trade-completed-list-detail-both")
 check(doneA.actions().isEmpty() && doneB.actions().isEmpty())
 checkInboxes(a,b,iaSession,ibSession,match,"completed",latest,0)
 println("inbox-completed-both-read")
 iaSession.logout();ibSession.logout()
 println("trade-accepted-stock-reserved-both-confirmed-stock-consumed")
}

private fun chatRead(actor:Actor,path:String,q:Map<String,String>):JsonArray {
 check(path in setOf("/conversations","/profiles","/messages"));val r=http(3000,"GET",path,q,token=marketToken(actor.v));check(r.status==200);return Json.parseToJsonElement(r.json).jsonArray
}
private fun chatPatch(actor:Actor,path:String,q:Map<String,String>,key:String) {
 check((path=="/profiles"&&key=="chat_terms_accepted_at")||(path=="/messages"&&key=="read_at"));val now=java.time.Instant.now().toString();val r=http(3000,"PATCH",path,q,buildJsonObject{put(key,now)}.toString(),marketToken(actor.v));check(r.status==204)
}
private fun JsonObject.chatOptional(k:String):String?=getValue(k).let{if(it==JsonNull)null else it.jsonPrimitive.content}
private fun decodeChat(row:JsonObject):CommsMessage=CommsMessage(row.str("id"),row.str("conversation_id"),row.str("sender_id"),row.str("created_at"),row.str("content"),row.str("message_type"),row.chatOptional("deleted_at")!=null,row.chatOptional("request_id"),row.chatOptional("media_url"),row.chatOptional("read_at"))
private fun chatTime(s:String?)=java.time.OffsetDateTime.parse(checkNotNull(s))
private fun chatAccess(actor:Actor,match:String):Pair<String,CommsSession>{
 val c=chatRead(actor,"/conversations",mapOf("match_id" to "eq."+match,"select" to "id,match_id","limit" to "2")).single().jsonObject;check(c.str("match_id")==match);val thread=MarketRules.uuid(c.str("id"));val filter=mapOf("user_id" to "eq."+actor.uid)
 fun terms():String?{val r=chatRead(actor,"/profiles",filter+mapOf("select" to "user_id,chat_terms_accepted_at")).single().jsonObject;check(r.str("user_id")==actor.uid);return r.chatOptional("chat_terms_accepted_at")}
 check(terms()==null);chatPatch(actor,"/profiles",filter,"chat_terms_accepted_at");chatTime(terms())
 return thread to CommsSession(actor.uid).also{check(it.open(thread));it.setTerms(true)}
}
private fun chatHistory(actor:Actor,thread:String,session:CommsSession):List<CommsMessage>{
 val q=mapOf("conversation_id" to "eq."+thread,"select" to "id,conversation_id,sender_id,content,message_type,created_at,deleted_at,request_id,media_url,read_at","order" to "created_at.desc,id.desc","limit" to "50")
 val request=checkNotNull(session.messagePage(false))
 val page=chatRead(actor,"/messages",q).map{decodeChat(it.jsonObject)}
 check(page.all{it.thread==thread})
 check(session.messageResult(request,page));return page
}
private fun chatSend(actor:Actor,thread:String,session:CommsSession,text:String):CommsMessage {
 val pending=checkNotNull(session.prepareSend(text,UUID.randomUUID().toString()));check(pending.account==actor.uid&&pending.thread==thread)
 val body=buildJsonObject{put("p_conversation_id",pending.thread);put("p_content",pending.content);put("p_message_type","text");put("p_request_id",pending.request)}.toString()
 val r=http(3000,"POST","/rpc/send_message",payload=body,token=marketToken(actor.v));check(r.status==200)
 val row=decodeChat(Json.parseToJsonElement(r.json).jsonObject);check(!row.deleted&&row.mediaRef==null&&row.readAt==null&&row.text==text&&session.confirm(pending,row));return row
}
private fun chatMark(actor:Actor,thread:String){chatPatch(actor,"/messages",mapOf("conversation_id" to "eq."+thread,"sender_id" to "neq."+actor.uid,"read_at" to "is.null"),"read_at")}
private fun chatComponent(a:Actor,b:Actor,match:String,ia:CommsSession,ib:CommsSession):CommsMessage{
 val (id,sa)=chatAccess(a,match);val (bid,sb)=chatAccess(b,match);check(id==bid&&a.uid!=b.uid)
 check(chatHistory(a,id,sa).isEmpty()&&chatHistory(b,id,sb).isEmpty())
 val ma=chatSend(a,id,sa,"Oi, podemos combinar a entrega?");val br=chatHistory(b,id,sb).single();check(br==ma&&br.sender==a.uid&&br.readAt==null);chatMark(b,id)
 val mb=chatSend(b,id,sb,"Sim, combinado!");check(mb.id!=ma.id)
 val ah=chatHistory(a,id,sa);check(ah.size==2);check(ah.single{it.id==mb.id}==mb&&mb.sender==b.uid);chatTime(ah.single{it.id==ma.id}.readAt);chatMark(a,id)
 val finalA=chatHistory(a,id,sa);val finalB=chatHistory(b,id,sb);check(finalA.size==2&&finalB.size==2&&finalA==finalB)
 for(m in listOf(ma,mb)){val actual=finalA.single{it.id==m.id};chatTime(actual.readAt);check(actual.copy(readAt=null)==m)}
 println("accepted-conversation-text-two-way-read-receipts")
 val latest=storagePreview(a,b,id,sa,sb,finalA,match,ia,ib)
 sa.logout();sb.logout();return latest
}

private fun storagePreview(a:Actor,b:Actor,thread:String,sa:CommsSession,sb:CommsSession,priorText:List<CommsMessage>,match:String,ia:CommsSession,ib:CommsSession):CommsMessage{
 val bucket="chat-media-private";val root="http://127.0.0.1:5000"
 val picture=java.awt.image.BufferedImage(16,16,java.awt.image.BufferedImage.TYPE_INT_RGB)
 for(y in 0 until 16)for(x in 0 until 16)picture.setRGB(x,y,if((x+y)%2==0)0x0C5F62 else 0xF9DA80)
 val out=java.io.ByteArrayOutputStream();check(javax.imageio.ImageIO.write(picture,"jpg",out));val jpeg=out.toByteArray()
 check(jpeg.size in 4..4096 && jpeg[0]==0xff.toByte() && jpeg[1]==0xd8.toByte() && jpeg[jpeg.size-2]==0xff.toByte() && jpeg.last()==0xd9.toByte())
 val owner=MarketRules.uuid(a.uid)
 val rules=ChatMediaRules();val file=checkNotNull(rules.select(thread,owner,UUID.randomUUID().toString(),"image/jpeg",jpeg.size.toLong()))
 check(file.kind=="image"&&!file.usesRpcRequestId);val path=file.path;val common="/object/"+bucket+"/"+path
 val attempt=ChatMediaAttempt(file);check(attempt.startUpload())
 fun request(p:String)=java.net.http.HttpRequest.newBuilder(URI.create(root+p)).timeout(java.time.Duration.ofSeconds(8))
 fun send(req:java.net.http.HttpRequest,max:Int):Pair<java.net.http.HttpResponse<java.io.InputStream>,ByteArray>{
  val r=client.send(req,java.net.http.HttpResponse.BodyHandlers.ofInputStream());val body=r.body().use{it.readNBytes(max+1)}
  check(r.statusCode() in 200..299 && body.size<=max);return r to body
 }
 val token=marketToken(a.v)
 val (_,u)=send(request(common).header("Authorization","Bearer $token").header("Content-Type","image/jpeg").header("x-upsert","false").POST(java.net.http.HttpRequest.BodyPublishers.ofByteArray(jpeg)).build(),4096)
 val uploaded=Json.parseToJsonElement(String(u,UTF_8)).jsonObject;check(uploaded.str("Key")==bucket+"/"+path);MarketRules.uuid(uploaded.str("Id"))
 attempt.uploadConfirmed();check(attempt.stage==MediaStage.READY_TO_SEND)
 val payload=buildJsonObject{put("expiresIn",120);put("paths",buildJsonArray{add(JsonPrimitive(path))})}.toString()
 val (_,signedRaw)=send(request("/object/sign/"+bucket).header("Authorization","Bearer $token").header("Content-Type","application/json").POST(java.net.http.HttpRequest.BodyPublishers.ofString(payload)).build(),4096)
 val signed=Json.parseToJsonElement(String(signedRaw,UTF_8)).jsonArray.single().jsonObject
 check(signed.str("path")==path && signed["error"]==JsonNull)
 val signedUrl=signed.str("signedURL");val prefix="/object/sign/"+bucket+"/"+path+"?token="
 check(signedUrl.startsWith(prefix) && signedUrl.removePrefix(prefix).matches(Regex("[A-Za-z0-9._~-]{20,2048}")))
 val (r,bytes)=send(request(signedUrl).GET().build(),jpeg.size)
 check(r.statusCode()==200 && r.headers().firstValue("Content-Type").orElse("").substringBefore(';').trim().lowercase()=="image/jpeg" && bytes.contentEquals(jpeg))
 println("private-storage-owner-upload-sign-byte-match")
 check(attempt.beginWrite());check(attempt.stage==MediaStage.AWAITING_RECEIPT)
 val msgBody=buildJsonObject{put("p_conversation_id",file.thread);put("p_content","📷 Imagem");put("p_message_type",file.kind);put("p_media_url",file.reference)}.toString()
 val result=http(3000,"POST","/rpc/send_message",payload=msgBody,token=marketToken(a.v));check(result.status==200)
 val img=decodeChat(Json.parseToJsonElement(result.json).jsonObject)
 check(img.thread==thread&&img.sender==owner&&img.kind=="image"&&img.text=="📷 Imagem"&&img.mediaRef==file.reference&&img.request==null&&img.readAt==null&&!img.deleted)
 check(attempt.confirm(img)&&attempt.stage==MediaStage.DELIVERED)
 val received=chatHistory(b,thread,sb);check(received.size==3&&priorText.all{it in received});val image=received.single{it.id==img.id};check(image==img)
 val visiblePath=checkNotNull(rules.ownedObject(image.mediaRef,image.thread,image.sender));check(visiblePath==path)
 val oneSign=buildJsonObject{put("expiresIn",600)}.toString()
 val (_,signedOne)=send(request("/object/sign/"+bucket+"/"+visiblePath).header("Authorization","Bearer "+marketToken(b.v)).header("Content-Type","application/json").POST(java.net.http.HttpRequest.BodyPublishers.ofString(oneSign)).build(),4096)
 val receivedURL=Json.parseToJsonElement(String(signedOne,UTF_8)).jsonObject.str("signedURL")
 val exactPrefix="/object/sign/"+bucket+"/"+visiblePath+"?token="
 check(receivedURL.startsWith(exactPrefix)&&receivedURL.removePrefix(exactPrefix).matches(Regex("[A-Za-z0-9._~-]{20,2048}")))
 val (resp,receivedBytes)=send(request(receivedURL).GET().build(),jpeg.size)
 check(resp.statusCode()==200&&resp.headers().firstValue("Content-Type").orElse("").substringBefore(';').trim().lowercase()=="image/jpeg"&&receivedBytes.contentEquals(jpeg))
 checkInboxes(a,b,ia,ib,match,"accepted",img,1)
 println("inbox-accepted-sender-zero-recipient-one")
 chatMark(b,thread)
 val aa=chatHistory(a,thread,sa);val bb=chatHistory(b,thread,sb)
 check(aa.size==3&&aa==bb&&priorText.all{it in aa});val read=aa.single{it.id==img.id};chatTime(read.readAt);check(read.copy(readAt=null)==img)
 println("private-chat-image-published-recipient-byte-match-read")
 checkInboxes(a,b,ia,ib,match,"accepted",read,0)
 println("inbox-accepted-both-read")
 return read
}

private fun checkInbox(actor:Actor,peer:Actor,session:CommsSession,match:String,status:String,otherName:String,mineName:String,theirsName:String,expected:CommsMessage,unread:Int){
 check(session.account==actor.uid && !session.archived)
 val req=checkNotNull(session.inboxPage(false));check(req.thread==null && req.cursor==null && !req.older)
 val body=buildJsonObject{put("p_limit",30);put("p_mode","main")}.toString()
 val reply=http(3000,"POST","/rpc/conversation_page",payload=body,token=marketToken(actor.v));check(reply.status==200)
 val row=Json.parseToJsonElement(reply.json).jsonArray.single().jsonObject
 check(row.str("id")==expected.thread&&row.str("match_id")==match&&row.str("match_status")==status&&row.str("cash_amount_cents")=="0"&&!row.getValue("cash_only").jsonPrimitive.boolean)
 val other=row.getValue("other_user").jsonObject;check(other.str("user_id")==peer.uid&&other.str("display_name")==otherName&&other["avatar_url"]==JsonNull)
 val mine=row.getValue("my_item").jsonObject;val theirs=row.getValue("other_item").jsonObject;check(mine.str("name")==mineName&&theirs.str("name")==theirsName&&theirs.str("market_value")=="2000"&&theirs["image_url"]==JsonNull)
 check(row["hype_opened_at"]==JsonNull&&row.str("unread_count").toInt()==unread)
 val last=decodeChat(row.getValue("last_message").jsonObject);check(last==expected&&row.str("last_message_at")==last.stamp&&last.caption()=="Foto")
 val item=CommsThread(expected.thread,otherName,last.stamp,unread)
 check(session.inboxResult(req,listOf(item))&&session.snapshot().threads==listOf(item)&&!session.snapshot().mayLoadThreads)
}
private fun checkInboxes(a:Actor,b:Actor,ia:CommsSession,ib:CommsSession,match:String,status:String,expected:CommsMessage,unreadB:Int){
 checkInbox(a,b,ia,match,status,"QA 1","Livro A","Livro B",expected,0)
 checkInbox(b,a,ib,match,status,"QA 0","Livro B","Livro A",expected,unreadB)
}

private suspend fun nativeTradeModel(actor:Actor,match:String,sideA:Boolean,status:String,ac:Boolean,bc:Boolean):MarketTrade {
 val result=actor.io.trades().single()
 check(result.id==match&&result.title=="Livro A ↔ Livro B"&&result.status==status&&result.sideA==sideA&&result.confirmedA==ac&&result.confirmedB==bc&&result.otherDisplayName==(if(sideA)"QA 1" else "QA 0"))
 val mineConfirmed=if(sideA)ac else bc;val otherConfirmed=if(sideA)bc else ac
 val expectedActions=when(status){
  "proposal"->if(sideA)listOf(MarketAction.CANCEL)else listOf(MarketAction.ACCEPT,MarketAction.REJECT)
  "accepted"->if(mineConfirmed)listOf(MarketAction.CANCEL)else listOf(MarketAction.CONFIRM,MarketAction.CANCEL)
  "completed"->emptyList()
  else->error("unexpected-state")
 }
 val expectedLabel=when(status){
  "proposal"->if(sideA)"Proposta enviada" else "Proposta recebida"
  "accepted"->if(mineConfirmed)"Aguardando a outra pessoa" else if(otherConfirmed)"Falta sua confirmação" else "Aguardando entrega"
  "completed"->"Concluída"
  else->error("unexpected-state")
 }
 check(result.mineConfirmed==mineConfirmed&&result.otherConfirmed==otherConfirmed&&result.actions()==expectedActions&&result.statusLabel()==expectedLabel)
 val detail=checkNotNull(actor.io.tradeDetail(match));val mine=if(sideA)"Livro A" else "Livro B";val theirs=if(sideA)"Livro B" else "Livro A"
 check(detail.id==match&&detail.status==status&&detail.mine.single()==MarketContractLine(mine,1,2000L,false)&&detail.theirs.single()==MarketContractLine(theirs,1,2000L,false))
 check(detail.myCash==0&&detail.theirCash==0&&detail.unassignedCash==0&&detail.mineConfirmed==mineConfirmed&&detail.otherConfirmed==otherConfirmed&&detail.closure==null)
 check(detail.subtotalText(true)=="Subtotal identificado: R$ 20,00"&&detail.subtotalText(false)=="Subtotal identificado: R$ 20,00")
 check(detail.describe(detail.mine.single())=="1 × $mine · R$ 20,00 por unidade no anúncio"&&detail.describe(detail.theirs.single())=="1 × $theirs · R$ 20,00 por unidade no anúncio")
 val detailStatus=when(status){"proposal"->"Proposta";"accepted"->"Negociação aceita";"completed"->"Concluída";else->error("unexpected-state")}
 val confirms=if(status=="proposal")null else "Sua confirmação: "+(if(mineConfirmed)"registrada" else "pendente")+" · Outra pessoa: "+(if(otherConfirmed)"confirmou" else "pendente")
 check(detail.statusText==detailStatus&&detail.confirmations==confirms)
 return result
}

private suspend fun favoriteComponent(a:Actor,b:Actor,bi:String)=coroutineScope {
 check(a.uid!=b.uid)
 val scoped=mapOf("user_id" to "eq."+a.uid,"item_id" to "eq."+bi)
 var writes=0;var receipts=0;var lists=0
 val wire=ApiTransport{q->
  check(q.authenticated && q.headers.isEmpty() && q.path==listOf("rest","v1","favorites"))
  val kind=when(q.method){
   "POST"->{check(q.query.isEmpty()&&Json.parseToJsonElement(checkNotNull(q.body)).jsonObject==buildJsonObject{put("user_id",a.uid);put("item_id",bi)});writes++;"add"}
   "DELETE"->{check(q.query==scoped&&q.body==null);writes++;"remove"}
   "GET"->{check(q.body==null);if(q.query==scoped+mapOf("select" to "item_id","limit" to "1")){receipts++;"receipt"}else{
    check(q.query==mapOf("user_id" to "eq."+a.uid,"select" to "item_id","order" to "item_id.asc","limit" to "500"));lists++;"list"}}
   else->error("favorite-route-not-admitted")
  }
  val r=http(3000,q.method,"/favorites",q.query,q.body,marketToken(a.v))
  check(r.status==when(kind){"add"->201;"remove"->204;else->200})
  ApiResponse(r.status,r.json)
 }
 fun port()=ExploreReadPort(wire,a.uid,this)
 suspend fun ids(p:ExploreReadPort):Set<String>{
  val result=CompletableDeferred<Set<String>>()
  p.savedIds({result.complete(it)},{result.completeExceptionally(IllegalStateException("favorite-list"))})
  return withTimeout(9000){result.await()}
 }
 suspend fun saved(p:ExploreReadPort,wanted:Boolean){
  val done=CompletableDeferred<Unit>()
  p.setSaved(bi,wanted,{done.complete(Unit)},{done.completeExceptionally(IllegalStateException("favorite-write"))})
  withTimeout(14000){done.await()}
 }
 val p=port();check(p.supportsSaved&&ids(p).isEmpty())
 saved(p,true);check(ids(port())==setOf(bi))
 println("favorite-membership-added-fresh-port-read")
 saved(port(),false);check(ids(port()).isEmpty())
 check(writes==2&&receipts==2&&lists==3)
 println("favorite-membership-removed-fresh-port-read")
}
