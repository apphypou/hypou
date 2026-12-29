package app.hypou.market

import app.hypou.shared.ApiRequest
import app.hypou.shared.ApiTransport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.json.*

/** Exact private FK read receipt only, not permission to mutate a trade. */
class MarketChatTradeRoute internal constructor(val owner:String,val conversation:String,val match:String)

/** Reverse of the existing MarketTradeChatResolver, same authenticated FK relation and owner lease.
 * UI route callbacks run on the caller's actor, not on a network dispatcher. */
class MarketConversationTradeResolver(owner:String,private val api:ApiTransport,private val requireOwner:suspend ()->Unit) {
    private val member=MarketRules.uuid(owner)
    suspend fun resolve(conversation:String,stillCurrent:()->Boolean):MarketChatTradeRoute? {
        val id=MarketRules.uuid(conversation)
        suspend fun verify(){
            currentCoroutineContext().ensureActive()
            if(!stillCurrent())throw CancellationException("Conversation route retired.")
            requireOwner()
            currentCoroutineContext().ensureActive()
            if(!stillCurrent())throw CancellationException("Conversation route retired.")
        }
        verify()
        val reply=api.execute(ApiRequest("GET",listOf("rest","v1","conversations"),
            mapOf("select" to "id,match_id,matches:match_id(id,user_a_id,user_b_id,status)",
                "id" to "eq.$id","limit" to "2"),authenticated=true))
        verify()
        if(reply.status!=200)return null
        val route=runCatching {
            val row=Json.parseToJsonElement(reply.body).jsonArray.singleOrNull()?.jsonObject ?:return@runCatching null
            require(row.keys==setOf("id","match_id","matches"))
            fun JsonObject.uuid(key:String)=MarketRules.uuid(getValue(key).jsonPrimitive.also{require(it.isString)}.content)
            require(row.uuid("id")==id)
            val match=row.uuid("match_id")
            val pair=row.getValue("matches").jsonObject
            require(pair.keys==setOf("id","user_a_id","user_b_id","status") && pair.uuid("id")==match)
            val a=pair.uuid("user_a_id");val b=pair.uuid("user_b_id")
            require(a!=b && member in setOf(a,b))
            require(pair.getValue("status").jsonPrimitive.let{it.isString && it.content in setOf("accepted","completed","cancelled","rejected")})
            MarketChatTradeRoute(member,id,match)
        }.getOrNull()
        verify()
        return route
    }
}
