package app.hypou.bridge

import app.hypou.comms.CallSignaling
import app.hypou.shared.*
import kotlinx.serialization.json.*
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** Independent, explicit DNS origin (HTTPS Supabase is not a media origin). No URL from an invitation
 * or remote receipt is authorized as a configuration value. Default TLS port only for the pilot. */
internal fun voiceOrigin(host:String):String {
    require(host.length in 3..253 && host==host.lowercase() && '.' in host)
    require(host.split('.').all{it.matches(Regex("[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?"))})
    require(host.substringAfterLast('.').any{it in 'a'..'z'})
    return "wss://$host"
}
@OptIn(ExperimentalTime::class)
internal suspend fun verifiedCallTerms(owner:String, api:ApiTransport):Boolean {
    val r=api.execute(ApiRequest("GET",listOf("rest","v1","profiles"),
        mapOf("user_id" to "eq.$owner","select" to "user_id,chat_terms_accepted_at")))
    if(r.status !in 200..299)throw ApiHttpException(r.status)
    val row=Json.parseToJsonElement(r.body).jsonArray.singleOrNull()?.jsonObject ?: return false
    if((row["user_id"] as? JsonPrimitive)?.content?.lowercase()!=owner.lowercase())return false
    val timestamp=row["chat_terms_accepted_at"] as? JsonPrimitive ?: return false
    if(timestamp is JsonNull || !timestamp.isString)return false
    return runCatching{Instant.parse(timestamp.content)}.isSuccess
}
