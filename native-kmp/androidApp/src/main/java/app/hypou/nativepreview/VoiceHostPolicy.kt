package app.hypou.nativepreview

import app.hypou.shared.ApiRequest
import app.hypou.shared.ApiResponse
import kotlinx.serialization.json.*

/** Developer configuration only. The shared HostMember independently validates the configured
 * WSS origin before CallSignaling can request a ticket. No host, room or token from the UI. */
internal object VoiceHostPolicy {
    private val label=Regex("[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?")
    private val uuid=Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")
    fun enabled(debug:Boolean,staging:Boolean,sdk:Boolean,optIn:Boolean,mediaHost:String,backendOrigin:String):Boolean =
        debug && staging && sdk && optIn && mediaHost.length in 3..253 && mediaHost==mediaHost.lowercase() &&
            '.' in mediaHost && mediaHost.split('.').all(label::matches) &&
            mediaHost.substringAfterLast('.').any { it in 'a'..'z' } && "https://$mediaHost" != backendOrigin.removeSuffix("/")

    // An incoming row is only an untrusted ID hint. The live member lease and canonical
    // CallSignaling.fetch revalidate the participant, conversation, kind and ringing state.
    private val columns="id,conversation_id,caller_id,callee_id,kind,status"
    fun incomingRequest(owner:String,thread:String):ApiRequest {
        require(uuid.matches(owner) && uuid.matches(thread))
        return ApiRequest("GET",listOf("rest","v1","call_sessions"),query=mapOf(
            "callee_id" to "eq.${owner.lowercase()}",
            "conversation_id" to "eq.${thread.lowercase()}",
            "kind" to "eq.audio","status" to "eq.ringing","select" to columns,"limit" to "2"))
    }
    fun incomingID(owner:String,thread:String,response:ApiResponse):String? {
        require(uuid.matches(owner) && uuid.matches(thread))
        if(response.status!=200)return null
        return runCatching {
            val rows=Json.parseToJsonElement(response.body) as? JsonArray ?:return null
            val row=rows.singleOrNull() as? JsonObject ?:return null // empty/ambiguous: never choose a row
            if(row.keys!=columns.split(',').toSet())return null
            fun text(field:String):String?=(row[field] as? JsonPrimitive)?.takeIf { it.isString }?.content
            val id=text("id") ?:return null
            val caller=text("caller_id") ?:return null
            if(!uuid.matches(id) || !uuid.matches(caller) || caller.equals(owner,true))return null
            val callee=text("callee_id") ?:return null
            val conversation=text("conversation_id") ?:return null
            if(!callee.equals(owner,true) || !conversation.equals(thread,true) ||
                text("kind")!="audio" || text("status")!="ringing")return null
            id.lowercase()
        }.getOrNull()
    }
}
