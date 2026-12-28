package app.hypou.fixture
import app.hypou.account.*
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
