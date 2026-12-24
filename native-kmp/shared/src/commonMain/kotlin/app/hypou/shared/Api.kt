package app.hypou.shared

import kotlinx.serialization.Serializable

/** No key/token is ever stored in this client contract. */
fun interface AccessTokenProvider { suspend fun accessToken(): String? }
fun interface ApiTransport { suspend fun execute(request: ApiRequest): ApiResponse }

@Serializable
data class ApiRequest(val method: String, val path: List<String>,
    val query: Map<String, String> = emptyMap(), val body: String? = null,
    val authenticated: Boolean = true, val headers: Map<String, String> = emptyMap())
@Serializable
data class ApiResponse(val status: Int, val body: String, val exactCount:Long?=null)
class ApiHttpException(val status: Int) : Exception("HTTP " + status)
class SignInRequired : Exception("Sessão necessária")

internal fun requireValidRequest(r: ApiRequest) {
    require(r.method in setOf("GET","POST","PUT","PATCH","DELETE","HEAD"))
    require(r.path.isNotEmpty() && r.path.all { p -> p.isNotEmpty() && p.length <= 512 &&
        p != "." && p != ".." && p.none { it.isISOControl() || it in "/\\%?#" } })
    require(r.headers.size <= 1 && r.headers.all { (k,v) ->
        k.equals("Prefer", ignoreCase=true) && (v in setOf("return=representation", "return=minimal") ||
            v=="count=exact" && isOwnMatchExactCount(r))
    })
    require(r.body == null || r.method !in setOf("GET","HEAD"))
    if(r.path==listOf("rest","v1","rpc","my_unread_count")) require(r==navigationUnreadCountRequest())
}

// Account statistics and navigation counters share one exact-count parser.
private const val ownerUUID="[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"
internal fun pendingTradeFilter(owner:String):String =
    "(and(status.eq.proposal,user_b_id.eq.$owner,user_a_id.neq.$owner),"+
    "and(status.eq.accepted,user_a_id.eq.$owner,confirmed_by_a.not.is.true,confirmed_by_b.is.true),"+
    "and(status.eq.accepted,user_b_id.eq.$owner,user_a_id.neq.$owner,confirmed_by_b.not.is.true,confirmed_by_a.is.true))"

private fun exactMatchCountOwner(r:ApiRequest):String? {
    if(r.method!="HEAD" || !r.authenticated || r.body!=null || r.path!=listOf("rest","v1","matches") ||
        r.query.keys !in listOf(setOf("select","or"),setOf("select","or","status")) ||
        r.query["select"]!="id" || (r.query.containsKey("status") && r.query["status"]!="eq.completed")) return null
    val predicate=r.query["or"].orEmpty()
    val stats=Regex("""\(user_a_id\.eq\.($ownerUUID),user_b_id\.eq\.($ownerUUID)\)""").matchEntire(predicate)
    if(stats!=null) return stats.groupValues[1].takeIf { it==stats.groupValues[2] }
    val candidate=Regex("""^\(and\(status\.eq\.proposal,user_b_id\.eq\.($ownerUUID),""").find(predicate)?.groupValues?.get(1)
        ?: return null
    return candidate.takeIf { r.query.keys==setOf("select","or") && predicate==pendingTradeFilter(it) }
}
internal fun isOwnMatchExactCount(r:ApiRequest):Boolean=exactMatchCountOwner(r)!=null
/** Bridge enforces member identity even if a different, syntactically valid UUID is supplied. */
fun isExactMatchCountForOwner(r:ApiRequest,owner:String):Boolean=exactMatchCountOwner(r)==owner.lowercase()
fun navigationUnreadCountRequest():ApiRequest=ApiRequest("POST",listOf("rest","v1","rpc","my_unread_count"),body="{}")
internal fun exactContentRange(values:List<String>?):Long? {
    val text=values?.singleOrNull() ?: return null
    val match=Regex("""(\*|[0-9]+-[0-9]+)/([0-9]+)""").matchEntire(text) ?: return null
    val total=match.groupValues[2].toLongOrNull() ?: return null
    val range=match.groupValues[1]
    if(range!="*") {
        val ends=range.split('-').map { it.toLongOrNull() ?: return null }
        if(ends[0]>ends[1] || ends[1]>=total)return null
    }
    return total
}
