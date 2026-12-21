package app.hypou.market.qa
import app.hypou.market.*
import java.io.File
import kotlin.coroutines.*

private fun <T> immediate(block:suspend()->T):T {
    var result:Result<T>?=null
    block.startCoroutine(object:Continuation<T>{override val context=EmptyCoroutineContext
        override fun resumeWith(value:Result<T>){result=value}})
    return checkNotNull(result).getOrThrow()
}
/** Two separate JVMs with the real Java/Android FileStore. All remote responses below are synthetic. */
fun main(args:Array<String>) {
    require(args.size==2 && args[0] in listOf("before-crash","after-restart"))
    val dir=File(args[1]); val disk=MarketFileStore(dir)
    val owner="11111111-1111-4111-8111-111111111111"; val item="22222222-2222-4222-8222-222222222222"
    val target="33333333-3333-4333-8333-333333333333"; val req="44444444-4444-4444-8444-444444444444"
    val photo="55555555-5555-4555-8555-555555555555"; val source=byteArrayOf(-1,-40,1,-1,-39)
    val first=args[0]=="before-crash";val calls=mutableListOf<MarketRequest>()
    val transport=MarketTransport { r->calls+=r
        when {
            first && r.path.endsWith("create_proposal_with_receipt")-> {println("Disk checkpoint committed. Simulating process death.");System.out.flush();Runtime.getRuntime().halt(86);error("unreachable")}
            first -> MarketReply(503)
            r.path.endsWith("get_proposal_submission_receipt")->MarketReply(200,value=req)
            r.path=="rest/v1/items" && r.method=="GET" ->MarketReply(200)
            r.path=="rest/v1/items" && r.method=="POST" ->MarketReply(201)
            r.path=="rest/v1/item_images" && r.method=="GET"-> MarketReply(200)
            r.path=="rest/v1/item_images" && r.method=="POST"-> MarketReply(201)
            r.method=="HEAD"->MarketReply(404)
            r.uploadPhotoID==photo->{check(disk.load(owner,photo)!!.contentEquals(source));MarketReply(201)}
            r.path.endsWith("/moderate-item")->MarketReply(200,value=mapOf("approved" to true,"reason" to ""))
            else -> error("Unexpected I/O during restart: "+r.path)
        }
    }
    val api=RemoteMarketplace(owner,"https://example.invalid",transport);val out=DurableMarketplace(owner,api,api,disk,disk)
    val draft=MarketListing(item,"Violão","Acústico","Instrumentos","used","Teste",2500,1,listOf(MarketPhoto(photo,false,source.size)),true)
    if(first){
        out.stagePhoto(photo,source);runCatching{immediate{out.save(draft)}}.getOrNull()
        check(out.pending().size==1)
        immediate{out.submit(MarketOffer(req,target,listOf(MarketOfferLine(item)),50))};error("Should have halted.")
    }
    val entries=out.pending();check(entries.size==2 && entries.none{it.completed});check(calls.isEmpty())
    check(disk.keys(target).isEmpty());check(disk.load(target,photo)==null)
    check(runCatching{disk.stage(owner,photo,byteArrayOf(0))}.isFailure)
    check(runCatching{disk.read(owner,"../other")}.isFailure)
    val o=entries.single{it.kind=="offer"};val d=entries.single{it.kind=="listing"}
    check(runCatching{immediate{out.resume(o.key,false)}}.isFailure);check(calls.isEmpty())
    check(immediate{out.resume(o.key,true)}.receipt==req);check(calls.map{it.path}==listOf("rest/v1/rpc/get_proposal_submission_receipt"))
    check(immediate{out.resume(d.key,true)}.state=="approved");check(calls.count{it.uploadPhotoID!=null}==1)
    check(calls.none{it.path.endsWith("create_proposal_with_receipt")})
    immediate{out.acknowledge(d.key);out.acknowledge(o.key)}
    check(out.pending().isEmpty() && disk.load(owner,photo)==null)
    println("PASS: second JVM restored both attempts from disk, no automatic network; recovered one offer receipt, uploaded explicitly once, and removed acknowledged private files.")
}
