package app.hypou.fixture

import app.hypou.account.*
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets.UTF_8
import java.nio.file.Files
import java.nio.file.Paths
import kotlin.system.exitProcess

private class Pipe {
    private val reader = BufferedInputStream(System.`in`)
    private var count = 0
    fun exchange(request:JsonObject):JsonObject {
        check(++count<=64)
        val b=request.toString().toByteArray(UTF_8)
        check(b.size<=32768)
        System.out.write(b);System.out.write(10);System.out.flush()
        check(!System.out.checkError())
        val out=ByteArrayOutputStream()
        while(true){val c=reader.read();check(c>=0);if(c==10)break;check(c!=13 && out.size()<262144);out.write(c)}
        return Json.parseToJsonElement(out.toString("UTF-8")).jsonObject
    }
}
private class Vault:AccountVault{
    private var saved:String?=null
    override fun load()=saved
    override fun store(session:String?){saved=session}
}
private class Life:AccountLifecycle{
    override fun nowEpochSeconds()=System.currentTimeMillis()/1000L
    override suspend fun clearPrivateData(previousUserId:String?) { }
    override suspend fun devicePushToken():String?=null
    override suspend fun forgetDevicePushToken() { }
}
private class Wire(val pipe:Pipe):AccountWire{
    override suspend fun send(request:AccountRequest):AccountReply{
        check(request.prefer==null)
        check(request.path in setOf("auth/v1/signup","auth/v1/token","auth/v1/verify","auth/v1/recover","auth/v1/user","auth/v1/logout"))
        val r=pipe.exchange(buildJsonObject{
            put("op","auth");put("method",request.method);put("path",request.path)
            put("query",buildJsonObject {request.query.forEach{(k,v)->put(k,v)}})
            put("payload",request.payload?.let{Json.parseToJsonElement(it).jsonObject}?:JsonNull)
            put("bearer",request.bearer?.let{JsonPrimitive(it)}?:JsonNull)
        })
        check(r.keys==setOf("status","body"))
        val status=r.getValue("status").jsonPrimitive.int
        check(status in 100..599)
        return AccountReply(status,r.getValue("body").let{if(it==JsonNull)"" else it.toString()})
    }
}
private fun JsonObject.s(k:String)=getValue(k).jsonPrimitive.also{check(it.isString)}.content
private suspend fun exercise(pipe:Pipe){
    val service=AccountService(Wire(pipe),Vault(),Life())
    val seen=mutableSetOf<String>()
    for(i in 0..1){
        check(service.restore()==null)
        val f=pipe.exchange(buildJsonObject{put("op","fixture");put("i",i)})
        check(f.keys==setOf("email","password","replacement"))
        val email=f.s("email");val password=f.s("password");val replacement=f.s("replacement")
        check(password!=replacement)
        check(service.signup(email,password,true)==null && service.restore()==null)
        fun otp(p:String):String{
            val r=pipe.exchange(buildJsonObject{put("op","otp");put("i",i);put("purpose",p)})
            check(r.keys==setOf("code"));return r.s("code")
        }
        val owner=checkNotNull(service.verify(email,otp("signup"),CodePurpose.SIGNUP))
        check(owner.email==email && seen.add(owner.userId))
        fun same(p:PublicAccount?){check(p!=null && p.userId==owner.userId && p.email==email)}
        same(service.restore());service.logout();check(service.restore()==null)
        same(service.login(email,password));same(service.restore());service.logout()
        check(service.restore()==null);service.sendCode(email,CodePurpose.RECOVERY)
        check(service.verify(email,otp("recovery"),CodePurpose.RECOVERY)==null && service.restore()==null)
        same(service.updatePassword(replacement,true));same(service.restore());service.logout()
        check(service.restore()==null);same(service.login(email,replacement));same(service.restore())
        service.logout();check(service.restore()==null)
    }
    check(seen.size==2)
    val r=pipe.exchange(buildJsonObject{put("op","done");put("owners",2)})
    check(r.keys==setOf("ok") && r.getValue("ok")==JsonPrimitive(true))
}
fun main(args:Array<String>){
    try{
        check(args.isEmpty() && System.console()==null)
        val n=System.getenv("HYPOU_FIXTURE_NETNS")?:error("namespace missing")
        check(n.matches(Regex("[1-9][0-9]{0,19}")))
        fun ns(p:String)=Files.readSymbolicLink(Paths.get(p)).toString()
        val host=System.getenv("HYPOU_FIXTURE_HOST_NETNS")?:error("host namespace missing")
        check(host.matches(Regex("[1-9][0-9]{0,19}")) && host!=n && ns("/proc/self/ns/net")=="net:["+n+"]")
        runBlocking{exercise(Pipe())}
    }catch(_:Throwable){exitProcess(1)}
}
