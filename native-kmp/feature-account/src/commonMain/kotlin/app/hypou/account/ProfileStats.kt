package app.hypou.account

import app.hypou.shared.ApiRequest
import app.hypou.shared.ApiTransport
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.*

/** Production MeuPerfil uses all visible participant matches, completed subset, and received rating scores.
 * Zero is a verified value. An absent or malformed count, partial scan or foreign row is unavailable.
 * A reader is created only on a verified member's guarded API; does not issue writes or retain data. */
data class ProfileStats(val totalTrades:Long,val totalProposals:Long,val ratingCount:Long,val ratingTenths:Int)
/** Same received-rating record and keyset pagination used by MeuPerfil's production sheet.
 * Only display fields are exported to Swift, and the owner is verified before returning any rows. */
data class ProfileRating(val id:String,val raterName:String?,val score:Int,val comment:String?,val itemName:String?)
private val ratingTimestamp=Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}[Tt ][0-9]{2}:[0-9]{2}:[0-9]{2}(\\.[0-9]{1,9})?([Zz]|[+-][0-9]{2}:[0-9]{2})")
data class ProfileRatingCursor(val timestamp:String,val id:String) {
    init { require(ratingTimestamp.matches(timestamp)&&userID.matches(id)&&id==id.lowercase()) }
}
data class ProfileRatingsPage(val rows:List<ProfileRating>,val next:ProfileRatingCursor?)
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
    suspend fun receivedRatings(expectedOwner:String,before:ProfileRatingCursor?):ProfileRatingsPage = withTimeout(8_000) {
        require(expectedOwner.lowercase()==owner){"Conta inválida."}
        val query=mutableMapOf(
            "select" to "id,rated_id,score,comment,created_at,rater_display_name,rater_item_name",
            "order" to "created_at.desc,id.desc","limit" to "51")
        before?.let { cursor ->
            val timestamp=JsonPrimitive(cursor.timestamp).toString()
            query["or"]="(created_at.lt.$timestamp,and(created_at.eq.$timestamp,id.lt.${cursor.id}))"
        }
        val body=buildJsonObject { put("_user_id",owner) }.toString()
        val response=api.execute(ApiRequest("POST",listOf("rest","v1","rpc","get_user_ratings_with_items"),query,body))
        check(response.status in 200..299)
        val page=Json.parseToJsonElement(response.body).jsonArray
        check(page.size<=51)
        val seen=mutableSetOf<String>()
        var previous=before
        val checked=page.map { entry ->
            val row=entry.jsonObject
            val id=row.getValue("id").jsonPrimitive.content
            val subject=row.getValue("rated_id").jsonPrimitive.content
            val raw=row.getValue("score").jsonPrimitive
            val score=raw.intOrNull
            val timestamp=row.getValue("created_at").jsonPrimitive.content
            check(userID.matches(id)&&id==id.lowercase()&&subject==owner&&seen.add(id)&&
                !raw.isString&&score!=null&&score in 1..5&&ratingTimestamp.matches(timestamp)){"Avaliação indisponível."}
            check(previous?.let { it.id!=id && (it.timestamp!=timestamp || id<it.id) }!=false){"Página inválida."}
            val cursor=ProfileRatingCursor(timestamp,id)
            previous=cursor
            fun string(key:String):String? {
                val value=row.getValue(key)
                if(value is JsonNull)return null
                check(value is JsonPrimitive && value.isString)
                return value.content
            }
            ProfileRating(id,string("rater_display_name"),score,string("comment"),string("rater_item_name")) to cursor
        }
        val result=checked.take(50)
        ProfileRatingsPage(result.map{it.first},if(checked.size>50)result.last().second else null)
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
