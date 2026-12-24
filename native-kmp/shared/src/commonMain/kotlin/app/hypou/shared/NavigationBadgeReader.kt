package app.hypou.shared

import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.*

/** Immutable response to a successful exact read. An exception denotes unavailable, never zero. */
data class NavigationBadgeTotal(val count:Long)

/** Created only for a verified member, backed by HostMember.api guarded by original MemberLease.
 * Does not retain private counts, perform writes, or accept alternate table/filter parameters. */
class NavigationBadgeReader(owner:String,private val api:ApiTransport) {
    private val owner=owner.lowercase().also {require(Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}").matches(it))}
    private fun checkOwner(expectedOwner:String){require(expectedOwner.lowercase()==owner){"Conta inválida."}}
    @Throws(Exception::class)
    suspend fun unreadMessages(expectedOwner:String):NavigationBadgeTotal=withTimeout(8_000) {
        checkOwner(expectedOwner)
        val response=api.execute(navigationUnreadCountRequest())
        check(response.status==200)
        val number=Json.parseToJsonElement(response.body).jsonPrimitive
        val raw=number.content
        check(!number.isString&&Regex("0|[1-9][0-9]*").matches(raw)){"Contagem indisponível."}
        NavigationBadgeTotal(raw.toLongOrNull() ?: error("Contagem indisponível."))
    }
    @Throws(Exception::class)
    suspend fun pendingTrades(expectedOwner:String):NavigationBadgeTotal=withTimeout(8_000) {
        checkOwner(expectedOwner)
        val response=api.execute(ApiRequest("HEAD",listOf("rest","v1","matches"),mapOf(
            "select" to "id","or" to pendingTradeFilter(owner)),headers=mapOf("Prefer" to "count=exact")))
        check(response.status in setOf(200,206) && response.body.isEmpty())
        NavigationBadgeTotal(response.exactCount?.takeIf{it>=0} ?: error("Contagem indisponível."))
    }
}
