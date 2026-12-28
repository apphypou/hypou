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
 val api=ApiTransport{q->
  check(q.authenticated && q.headers.isEmpty());val p=q.path.joinToString("/")
  check((q.method=="GET" && p=="rest/v1/items" && q.body==null) || (q.method=="POST" && p in setOf("rest/v1/rpc/create_proposal_with_receipt","rest/v1/rpc/get_proposal_submission_receipt","rest/v1/rpc/accept_match","rest/v1/rpc/confirm_trade_delivery") && q.query.isEmpty() && q.body!=null))
  val r=http(3000,q.method,"/"+p.removePrefix("rest/v1/"),q.query,q.body,marketToken(v));ApiResponse(r.status,r.json)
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
 completeTrade(a,b,match,ai,bi)
 check(a.remote.priorOffer(req)==match)
 a.io.closeProposalSession();b.io.closeProposalSession()
}

private suspend fun completeTrade(a:Actor,b:Actor,match:String,ai:String,bi:String){
 fun snapshots(status:String,ac:Boolean,bc:Boolean,stock:Int,reserved:Int):Pair<MarketTrade,MarketTrade>{
  fun row(actor:Actor):MarketTrade{
   val r=actor.read("/matches",mapOf("id" to "eq."+match,"select" to "id,item_a_id,item_b_id,user_a_id,user_b_id,status,confirmed_by_a,confirmed_by_b,cash_amount_cents")).single().jsonObject
   check(r.str("id")==match && r.str("item_a_id")==ai && r.str("item_b_id")==bi && r.str("user_a_id")==a.uid && r.str("user_b_id")==b.uid && r.str("status")==status && r.str("cash_amount_cents")=="0")
   val flagA=r.getValue("confirmed_by_a").jsonPrimitive.boolean;val flagB=r.getValue("confirmed_by_b").jsonPrimitive.boolean
   check(flagA==ac && flagB==bc)
   return MarketTrade(match,"Livro A ↔ Livro B",status,actor.uid==a.uid,flagA,flagB)
  }
  fun inventory(actor:Actor,id:String){val t=actor.read("/items",mapOf("user_id" to "eq."+actor.uid,"id" to "eq."+id,"select" to "id,user_id,status,stock_quantity,reserved_quantity,available_quantity")).single().jsonObject
   check(t.str("id")==id && t.str("user_id")==actor.uid && t.str("status")=="active" && t.str("stock_quantity").toInt()==stock && t.str("reserved_quantity").toInt()==reserved && t.str("available_quantity").toInt()==stock-reserved)
  }
  val states=row(a) to row(b);inventory(a,ai);inventory(b,bi);return states
 }
 val (_,incoming)=snapshots("proposal",false,false,2,0)
 check(MarketAction.ACCEPT in incoming.actions());b.io.act(MarketAction.ACCEPT,incoming)
 val (accepted,_)=snapshots("accepted",false,false,2,1)
 check(MarketAction.CONFIRM in accepted.actions());a.io.act(MarketAction.CONFIRM,accepted)
 val (mine,other)=snapshots("accepted",true,false,2,1)
 check(MarketAction.CONFIRM !in mine.actions() && MarketAction.CONFIRM in other.actions());b.io.act(MarketAction.CONFIRM,other)
 val (doneA,doneB)=snapshots("completed",true,true,1,0)
 check(doneA.actions().isEmpty() && doneB.actions().isEmpty())
 println("trade-accepted-stock-reserved-both-confirmed-stock-consumed")
}
