package app.hypou.market
import app.hypou.shared.*
import kotlinx.coroutines.runBlocking
fun main(args:Array<String>)= runBlocking {
 val owner="00000000-0000-4000-8000-000000000001"; val match="00000000-0000-4000-8000-000000000002"
 val peer="00000000-0000-4000-8000-000000000003";val calls=mutableListOf<ApiRequest>()
 val gate=A1MarketTransport(owner,ApiTransport { r -> calls+=r; ApiResponse(200,"[]") },MarketBinaryGateway{error("no upload")})
 val get=MarketRequest("GET","rest/v1/ratings",mapOf("select" to "match_id,rater_id,rated_id,score,comment","match_id" to "eq."+match,"rater_id" to "eq."+owner))
 val post=MarketRequest("POST","rest/v1/ratings",body=mapOf("match_id" to match,"rater_id" to owner,"rated_id" to peer,"score" to 4,"comment" to "Bom"))
 for(r in listOf(get,post)) { val e=runCatching{gate.send(r)}.exceptionOrNull(); println(r.method+"="+(e?.message?:"ok")); if(args.single()=="old") check(e!=null) else check(e==null) }
 val n=if(args.single()=="old")0 else 2; check(calls.size==n); check(calls.all{it.authenticated})
 println("ROUTE_GATE "+args.single()+" calls="+calls.size)
}
