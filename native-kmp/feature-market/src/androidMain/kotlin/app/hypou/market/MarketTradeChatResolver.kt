package app.hypou.market

import app.hypou.shared.ApiRequest
import app.hypou.shared.ApiTransport
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.json.*

/** Read receipt, not authorization to send. The receiving host still checks its current member
 * and originating route. The conversation is returned by the RLS-protected FK, never synthesized. */
class MarketConversationRoute internal constructor(val owner:String,val match:String,val conversation:String)

/** Host injects the actual HostMember.api + lease check. No guest service or fallback data. */
class MarketTradeChatResolver(owner:String,private val api:ApiTransport,private val requireOwner:suspend ()->Unit) {
    private val member=MarketRules.uuid(owner)
    private suspend fun verify(){
        currentCoroutineContext().ensureActive()
        requireOwner()
        currentCoroutineContext().ensureActive()
    }
    @Throws(Exception::class)
    suspend fun resolve(match:String):MarketConversationRoute? {
        val id=MarketRules.uuid(match)
        verify()
        // conversations.match_id is unique and foreign-keyed to matches. The shared application
        // contract uses this same embedding for conversation membership (ChatTradeReadRoute).
        val reply=api.execute(ApiRequest("GET",listOf("rest","v1","conversations"),
            mapOf("select" to "id,match_id,matches:match_id(id,user_a_id,user_b_id,status)",
                "match_id" to "eq."+id,"limit" to "2")))
        verify()
        if(reply.status!=200)return null
        val result=runCatching {
            val rows=Json.parseToJsonElement(reply.body).jsonArray
            val row=rows.singleOrNull()?.jsonObject ?:return@runCatching null
            require(row.keys==setOf("id","match_id","matches"))
            fun JsonObject.uuid(key:String):String = MarketRules.uuid(
                getValue(key).jsonPrimitive.also{require(it.isString)}.content)
            val thread=row.uuid("id")
            require(row.uuid("match_id")==id)
            val pair=row.getValue("matches").jsonObject
            require(pair.keys==setOf("id","user_a_id","user_b_id","status"))
            require(pair.uuid("id")==id && pair.getValue("status").jsonPrimitive.let{it.isString && it.content=="accepted"})
            val a=pair.uuid("user_a_id");val b=pair.uuid("user_b_id")
            require(a!=b && member in setOf(a,b))
            MarketConversationRoute(member,id,thread)
        }.getOrNull()
        verify()
        return result
    }
}
