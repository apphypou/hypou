package app.hypou.market

import app.hypou.shared.ApiRequest
import app.hypou.shared.ApiTransport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Optional read-only notice candidate. Never an authorization to confirm. */
data class PendingTradeConfirmationNotice internal constructor(
    val owner:String,val match:String,val counterpart:String,val createdAt:String
)

/**
 * Production predicate: accepted match, exactly one current member side,
 * other confirmed=true and own confirmed IS NOT TRUE (false or SQL null).
 * Bounded latest notices only, no total-count claim, no write endpoint.
 * The host supplies its authenticated HostMember.api and active lease.
 */
class PendingTradeConfirmationNoticeReader(owner:String,private val api:ApiTransport,
    private val requireOwner:suspend ()->Unit) {
    private val member=MarketRules.uuid(owner)
    private val limit=20
    // Reader is remembered per actual HostMember, so dismissal follows that
    // signed-in session across safe-root unmount/remount without persistence.
    private val dismissedState=MutableStateFlow<Set<String>>(emptySet())
    internal val dismissed:StateFlow<Set<String>> = dismissedState.asStateFlow()
    internal fun dismiss(notices:List<PendingTradeConfirmationNotice>){
        require(notices.all{it.owner==member})
        dismissedState.update{current->current+notices.map{it.match}}
    }
    suspend fun read(stillCurrent:()->Boolean):List<PendingTradeConfirmationNotice>? {
        verify(stillCurrent)
        val reply=api.execute(ApiRequest("GET",listOf("rest","v1","matches"),mapOf(
            "select" to "id,created_at,status,user_a_id,user_b_id,confirmed_by_a,confirmed_by_b",
            "status" to "eq.accepted",
            "or" to "(and(user_a_id.eq.$member,confirmed_by_a.not.is.true,confirmed_by_b.is.true),and(user_b_id.eq.$member,confirmed_by_b.not.is.true,confirmed_by_a.is.true))",
            "order" to "created_at.desc,id.desc","limit" to limit.toString()),authenticated=true))
        verify(stillCurrent)
        if(reply.status!=200)return null
        val result=runCatching{
            val rows=parseUniqueNoticeRows(reply.body)
            require(rows.size<=limit)
            val notices=rows.map{element->
                val row=element.jsonObject
                require(row.keys==setOf("id","created_at","status","user_a_id","user_b_id","confirmed_by_a","confirmed_by_b"))
                val (id,other)=pendingPair(row)
                val time=row.text("created_at")
                MarketCursor(time,id)
                PendingTradeConfirmationNotice(member,id,other,time)
            }
            require(notices.map{it.match}.distinct().size==notices.size)
            notices
        }.getOrNull()
        verify(stillCurrent)
        return result
    }

    /** Explicit "Ver troca" only. Re-read the real private conversation FK
     * AND accepted bilateral predicate in one response. The returned existing
     * route opens the fresh contract renderer; no confirm/cancel side effect.
     */
    suspend fun open(notice:PendingTradeConfirmationNotice,stillCurrent:()->Boolean):MarketChatTradeRoute? {
        verify(stillCurrent)
        if(notice.owner!=member)return null
        val match=runCatching{MarketRules.uuid(notice.match)}.getOrNull() ?:return null
        if(match!=notice.match)return null
        val reply=api.execute(ApiRequest("GET",listOf("rest","v1","conversations"),mapOf(
            "select" to "id,match_id,matches:match_id(id,status,user_a_id,user_b_id,confirmed_by_a,confirmed_by_b)",
            "match_id" to "eq.$match","limit" to "2"),authenticated=true))
        verify(stillCurrent)
        if(reply.status!=200)return null
        val route=runCatching{
            val row=parseUniqueNoticeRows(reply.body).singleOrNull()?.jsonObject
                ?:return@runCatching null
            require(row.keys==setOf("id","match_id","matches") && row.uuid("match_id")==match)
            val pair=row.getValue("matches").jsonObject
            require(pair.keys==setOf("id","status","user_a_id","user_b_id","confirmed_by_a","confirmed_by_b"))
            val (id,other)=pendingPair(pair)
            require(id==match && other==notice.counterpart)
            MarketChatTradeRoute(member,row.uuid("id"),match)
        }.getOrNull()
        verify(stillCurrent)
        return route
    }

    private suspend fun verify(current:()->Boolean){
        currentCoroutineContext().ensureActive()
        if(!current())throw CancellationException("Trade notice route retired.")
        requireOwner()
        currentCoroutineContext().ensureActive()
        if(!current())throw CancellationException("Trade notice route retired.")
    }
    private fun JsonObject.text(key:String):String=getValue(key).jsonPrimitive.also{require(it.isString)}.content
    private fun JsonObject.uuid(key:String):String=text(key).also{require(it==MarketRules.uuid(it))}
    private fun JsonObject.confirmed(key:String):Boolean? {
        val raw=getValue(key)
        if(raw===JsonNull)return null
        val scalar=raw as? JsonPrimitive ?:error("Confirmação inválida.")
        require(!scalar.isString)
        return when(scalar.content) {
            "true" -> true
            "false" -> false
            else -> error("Confirmação inválida.")
        }
    }
    private fun pendingPair(row:JsonObject):Pair<String,String>{
        val id=row.uuid("id")
        require(row.text("status")=="accepted")
        val a=row.uuid("user_a_id");val b=row.uuid("user_b_id")
        require(a!=b && member in setOf(a,b))
        val sideA=a==member
        val mine=row.confirmed(if(sideA)"confirmed_by_a" else "confirmed_by_b")
        val other=row.confirmed(if(sideA)"confirmed_by_b" else "confirmed_by_a")
        require(mine!=true && other==true)
        return id to (if(sideA)b else a)
    }
}

/** This receipt uses only arrays/objects, strings and nullable Booleans.
 * Check the bounded raw grammar before JsonObject conversion can collapse
 * duplicate keys. Compare decoded keys (including Unicode escape aliases).
 * Not a general JSON parser; numeric values are never valid for these reads.
 */
private fun parseUniqueNoticeRows(raw:String)=NoticeJsonShape(raw).rows()

private class NoticeJsonShape(private val raw:String) {
    private var at=0
    fun rows():kotlinx.serialization.json.JsonArray{
        require(raw.length<=32_768)
        space()
        require(at<raw.length && raw[at]=='[')
        value(0)
        space();require(at==raw.length)
        return Json.parseToJsonElement(raw).jsonArray
    }
    private fun space(){
        while(at<raw.length && raw[at] in " \t\r\n")at++
    }
    private fun take(c:Char):Boolean{
        space()
        if(at>=raw.length || raw[at]!=c)return false
        at++;return true
    }
    private fun value(depth:Int){
        require(depth<=4)
        space();require(at<raw.length)
        when(raw[at]){
            '[' -> {
                at++
                if(!take(']')){
                    do{value(depth+1)}while(take(','))
                    require(take(']'))
                }
            }
            '{' -> {
                at++
                val keys=mutableSetOf<String>()
                if(!take('}')){
                    do{
                        space()
                        val start=at
                        stringToken()
                        val key=Json.parseToJsonElement(raw.substring(start,at)).jsonPrimitive.content
                        require(keys.add(key))
                        require(take(':'))
                        value(depth+1)
                    }while(take(','))
                    require(take('}'))
                }
            }
            '"' -> stringToken()
            't' -> literal("true")
            'f' -> literal("false")
            'n' -> literal("null")
            else -> error("Invalid notice JSON value.")
        }
    }
    private fun literal(expected:String){
        require(raw.startsWith(expected,at));at+=expected.length
    }
    private fun stringToken(){
        require(at<raw.length && raw[at++]=='"')
        while(at<raw.length){
            val c=raw[at++]
            if(c=='"')return
            require(c>='\u0020')
            if(c=='\\'){
                require(at<raw.length)
                val escaped=raw[at++]
                if(escaped=='u'){
                    repeat(4){
                        require(at<raw.length && raw[at] in "0123456789abcdefABCDEF")
                        at++
                    }
                }else require(escaped in "\"\\/bfnrt")
            }
        }
        error("Unterminated notice JSON string.")
    }
}
