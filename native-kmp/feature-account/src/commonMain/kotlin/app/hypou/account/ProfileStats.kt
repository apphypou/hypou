package app.hypou.account

import app.hypou.shared.ApiRequest
import app.hypou.shared.ApiTransport
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.*

/** Production MeuPerfil uses all visible participant matches, completed subset, and received rating scores.
 * Zero is a verified value. An absent or malformed count, partial scan or foreign row is unavailable.
 * A reader is created only on a verified member's guarded API; does not issue writes or retain data. */
data class ProfileStats(val totalTrades:Long,val totalProposals:Long,val ratingCount:Long,val ratingTenths:Int)
class ProfileStatsReader(owner:String,private val api:ApiTransport) {
    private val owner=owner.lowercase().also {require(userID.matches(it))}
    private suspend fun exact(completed:Boolean):Long {
        val q=mutableMapOf("select" to "id","or" to "(user_a_id.eq.$owner,user_b_id.eq.$owner)")
        if(completed)q["status"]="eq.completed"
        val r=api.execute(ApiRequest("HEAD",listOf("rest","v1","matches"),q,headers=mapOf("Prefer" to "count=exact")))
        check(r.status in 200..299)
        return r.exactCount?.takeIf{it>=0} ?: error("Contagem indisponível.")
    }
    @Throws(Exception::class)
    suspend fun load(expectedOwner:String):ProfileStats = withTimeout(8_000) {
        require(expectedOwner.lowercase()==owner){"Conta inválida."}
        val proposals=exact(false);val trades=exact(true)
        check(trades<=proposals){"Contagens incompatíveis."}
        var after:String?=null;var count=0L;var sum=0L
        repeat(128) {
            val q=mutableMapOf("select" to "id,rated_id,score","rated_id" to "eq.$owner","order" to "id.asc","limit" to "1000")
            after?.let{q["id"]="gt.$it"}
            val r=api.execute(ApiRequest("GET",listOf("rest","v1","ratings"),q))
            check(r.status in 200..299)
            val page=Json.parseToJsonElement(r.body).jsonArray
            check(page.size<=1000){"Página inválida."}
            // Keep paging until the next page is empty, not merely below the requested limit.
            if(page.isEmpty())return@withTimeout ProfileStats(trades,proposals,count,
                if(count==0L)0 else ((sum*10+count/2)/count).toInt())
            for(entry in page){
                val row=entry.jsonObject
                val id=row.getValue("id").jsonPrimitive.content
                val subject=row.getValue("rated_id").jsonPrimitive.content
                val raw=row.getValue("score").jsonPrimitive
                val score=raw.intOrNull
                check(userID.matches(id)&&id==id.lowercase()&&subject==owner&&after?.let{id>it}!=false&&
                      !raw.isString&&score!=null&&score in 1..5){"Avaliação indisponível."}
                sum+=score;count++;after=id
            }
        }
        error("Lista de avaliações incompleta.")
    }
}
