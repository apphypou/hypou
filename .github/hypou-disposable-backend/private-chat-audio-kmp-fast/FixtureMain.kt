package app.hypou.fixture
import app.hypou.account.*
import app.hypou.shared.*
import app.hypou.market.*
import app.hypou.comms.*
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
 val image=storagePreview(a,b,id,sa,sb,finalA,match,ia,ib)
 val prior=chatHistory(a,id,sa);check(prior.size==3&&image in prior&&prior==chatHistory(b,id,sb))
 val latest=audioNoteComponent(a,b,id,sa,sb,prior)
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
 val last=decodeChat(row.getValue("last_message").jsonObject);check(last==expected&&row.str("last_message_at")==last.stamp&&last.caption()==when(expected.kind){"image"->"Foto";"audio"->"Mensagem de áudio";else->error("unsupported-inbox-note-kind")})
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

private fun audioNoteComponent(a:Actor,b:Actor,thread:String,sa:CommsSession,sb:CommsSession,prior:List<CommsMessage>):CommsMessage {
 val audio=java.util.Base64.getDecoder().decode(QA_AUDIO_M4A)
 val sha=java.security.MessageDigest.getInstance("SHA-256").digest(audio).joinToString(""){ "%02x".format(it.toInt() and 255) }
 check(audio.size==9392&&sha=="e610164d4307ffb6f9edc0870ca48d52fb7b32d7d226e2aaeaa8465895313127"&&audio.copyOfRange(4,8).contentEquals("ftyp".toByteArray(UTF_8)))
 check(prior.size==3&&prior.count{it.kind=="text"}==2&&prior.count{it.kind=="image"}==1&&prior.all{it.readAt!=null})
 val owner=MarketRules.uuid(a.uid);val bucket="chat-media-private";val root="http://127.0.0.1:5000"
 val rules=ChatMediaRules();val file=checkNotNull(rules.select(thread,owner,UUID.randomUUID().toString(),"audio/mp4",audio.size.toLong()))
 check(file.kind=="audio"&&file.extension=="m4a"&&file.usesRpcRequestId)
 val path=file.path;val attempt=ChatMediaAttempt(file);check(attempt.startUpload())
 fun request(p:String)=java.net.http.HttpRequest.newBuilder(URI.create(root+p)).timeout(java.time.Duration.ofSeconds(8))
 fun send(req:java.net.http.HttpRequest,max:Int):Pair<java.net.http.HttpResponse<java.io.InputStream>,ByteArray>{
  val r=client.send(req,java.net.http.HttpResponse.BodyHandlers.ofInputStream());val body=r.body().use{it.readNBytes(max+1)}
  check(r.statusCode() in 200..299&&body.size<=max);return r to body
 }
 val (_,upload)=send(request("/object/"+bucket+"/"+path).header("Authorization","Bearer "+marketToken(a.v)).header("Content-Type","audio/mp4").header("x-upsert","false").POST(java.net.http.HttpRequest.BodyPublishers.ofByteArray(audio)).build(),4096)
 val ack=Json.parseToJsonElement(String(upload,UTF_8)).jsonObject;check(ack.str("Key")==bucket+"/"+path);MarketRules.uuid(ack.str("Id"))
 attempt.uploadConfirmed();check(attempt.stage==MediaStage.READY_TO_SEND)
 check(attempt.beginWrite()&&attempt.stage==MediaStage.AWAITING_RECEIPT)
 val msgBody=buildJsonObject{put("p_conversation_id",file.thread);put("p_content","🎤 Áudio");put("p_message_type","audio");put("p_media_url",file.reference);put("p_request_id",file.id)}.toString()
 val sent=http(3000,"POST","/rpc/send_message",payload=msgBody,token=marketToken(a.v));check(sent.status==200)
 val note=decodeChat(Json.parseToJsonElement(sent.json).jsonObject)
 check(note.thread==thread&&note.sender==owner&&note.kind=="audio"&&note.text=="🎤 Áudio"&&note.mediaRef==file.reference&&note.request==file.id&&note.readAt==null&&!note.deleted)
 check(attempt.confirm(note)&&attempt.stage==MediaStage.DELIVERED)
 val received=chatHistory(b,thread,sb);check(received.size==4&&prior.all{it in received});val visible=received.single{it.id==note.id};check(visible==note)
 val visiblePath=checkNotNull(rules.ownedObject(visible.mediaRef,visible.thread,visible.sender));check(visiblePath==path)
 val body=buildJsonObject{put("expiresIn",600)}.toString()
 val (_,signed)=send(request("/object/sign/"+bucket+"/"+visiblePath).header("Authorization","Bearer "+marketToken(b.v)).header("Content-Type","application/json").POST(java.net.http.HttpRequest.BodyPublishers.ofString(body)).build(),4096)
 val url=Json.parseToJsonElement(String(signed,UTF_8)).jsonObject.str("signedURL");val prefix="/object/sign/"+bucket+"/"+visiblePath+"?token="
 check(url.startsWith(prefix)&&url.removePrefix(prefix).matches(Regex("[A-Za-z0-9._~-]{20,2048}")))
 val (response,receivedBytes)=send(request(url).GET().build(),audio.size)
 check(response.statusCode()==200&&response.headers().firstValue("Content-Type").orElse("").substringBefore(';').trim().lowercase()=="audio/mp4"&&receivedBytes.contentEquals(audio))
 chatMark(b,thread)
 val aa=chatHistory(a,thread,sa);val bb=chatHistory(b,thread,sb)
 check(aa.size==4&&aa==bb&&prior.all{it in aa});val read=aa.single{it.id==note.id};chatTime(read.readAt);check(read.copy(readAt=null)==note)
 println("private-chat-audio-published-recipient-byte-match-read")
 return read
}

// One-second synthetic AAC-LC test signal; verified actual file, not a recording or music.
private const val QA_AUDIO_M4A = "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"
