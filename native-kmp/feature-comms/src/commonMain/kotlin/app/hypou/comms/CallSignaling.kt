package app.hypou.comms

import app.hypou.shared.*
import kotlinx.serialization.json.*

/** Ephemeral and never serialized. Only a native SDK adapter should handle the ticket; do not place
 * it in navigation, notifications, persistence, analytics or savedState. */
class NativeRoomTicket internal constructor(val call:NativeCall, val roomName:String, val endpoint:String, val token:String) {
    override fun toString()="NativeRoomTicket(redacted)"
}
interface NativeCallMedia {
    /** Must not publish mic/camera before explicit user permission. A local connection is not a peer. */
    @Throws(Exception::class) suspend fun connect(ticket:NativeRoomTicket)
    fun disconnect()
}
class CallUnavailable:Exception("Chamada indisponível.")
class CallReconcileRequired:Exception("Confirme o estado da chamada.")
private fun JsonObject.string(k:String)=getValue(k).jsonPrimitive.also{require(it.isString)}.content
private fun JsonObject.call(idField:String)=NativeCall(string(idField).lowercase(),string("conversation_id").lowercase(),
    string("caller_id").lowercase(),string("callee_id").lowercase(),CallKind.valueOf(string("kind").uppercase()))
private fun decodeRow(j:JsonObject)=NativeCallRow(j.call("id"),CallStatus.valueOf(j.string("status").uppercase()))
private val callColumns="id,conversation_id,caller_id,callee_id,kind,status"
private val callRoute=listOf("rest","v1","call_sessions")
private fun callScope(owner:String,id:String)=mapOf("id" to "eq.$id","or" to "(caller_id.eq.$owner,callee_id.eq.$owner)","select" to callColumns)

/** Existing participant-scoped canonical GET, shared by signaling and the detached
 * read-only alert. No room origin/terms/ticket is required for this operation. */
internal suspend fun fetchCanonicalCallRow(owner:String,id:String,exec:suspend (ApiRequest)->String):NativeCallRow {
    require(CALL_UUID.matches(id))
    val row=Json.parseToJsonElement(exec(ApiRequest("GET",callRoute,callScope(owner,id)))).jsonArray.singleOrNull()?.jsonObject ?: throw CallUnavailable()
    return decodeRow(row).also {check(it.call.id.equals(id,true) && it.call.participant(owner))}
}

/** Construct with A1's member-bound API + member lease check, accepted-terms reader and explicitly
 * configured LiveKit origin. No strings received from push or deep links become room credentials. */
class CallSignaling(
    private val owner:String, private val api:ApiTransport, private val roomOrigin:String,
    private val checkMember:suspend ()->Unit, private val accepted:suspend ()->Boolean
) {
    init {require(CALL_UUID.matches(owner));require(roomOrigin.matches(Regex("wss://[A-Za-z0-9.-]+(:[0-9]{1,5})?")))}
    private suspend fun exec(r:ApiRequest):String {
        checkMember();val result=api.execute(r);checkMember()
        if(result.status !in 200..299)throw ApiHttpException(result.status)
        return result.body
    }
    private suspend fun ticket(body:JsonObject):NativeRoomTicket{
        checkMember();check(accepted());val j=try {
            Json.parseToJsonElement(exec(ApiRequest("POST",listOf("functions","v1","livekit-token"),body=body.toString()))).jsonObject
        } catch(e:ApiHttpException){if(e.status==409 || e.status==410)throw CallUnavailable();throw e}
        val info=j.call("call_session_id");check(info.participant(owner))
        val endpoint=j.string("url").removeSuffix("/");check(endpoint==roomOrigin)
        return NativeRoomTicket(info,j.string("room_name").also{require(it.isNotBlank())},endpoint,j.string("token").also{require(it.isNotBlank())})
    }
    /** Legacy start has no client idempotency key: never automatically repeat after a lost receipt. */
    @Throws(Exception::class) suspend fun start(conversation:String,kind:CallKind):NativeRoomTicket {
        require(CALL_UUID.matches(conversation))
        val t=ticket(buildJsonObject{put("action","start");put("conversation_id",conversation);put("kind",kind.name.lowercase())})
        check(t.call.conversation.equals(conversation,true)&&t.call.caller.equals(owner,true)&&t.call.kind==kind);return t
    }
    @Throws(Exception::class) suspend fun joinAccepted(row:NativeCallRow):NativeRoomTicket{
        check(row.status==CallStatus.ACCEPTED && row.call.participant(owner))
        val t=ticket(buildJsonObject{put("action","join");put("call_session_id",row.call.id)})
        check(t.call==row.call);return t
    }
    /** Canonically verify an incoming call ID (including push) before showing caller info or media. */
    @Throws(Exception::class) suspend fun fetch(id:String):NativeCallRow=fetchCanonicalCallRow(owner,id,::exec)
    /** Return the canonical state if the write won a race. If empty/ambiguous, caller reads fetch()
     * before retrying: a callee who answered at the deadline must never be overwritten as missed. */
    @Throws(Exception::class) suspend fun apply(command:CallMutation):NativeCallRow {
        val c=command.call;check(c.participant(owner));val s=command.desired
        if(s in setOf(CallStatus.ACCEPTED,CallStatus.DECLINED))check(c.callee.equals(owner,true))
        if(s==CallStatus.ACCEPTED){checkMember();check(accepted())}
        if(s==CallStatus.MISSED)check(c.caller.equals(owner,true))
        require(s!=CallStatus.RINGING)
        val q=callScope(owner,c.id)+("status" to if(s==CallStatus.ENDED)"in.(ringing,accepted)" else "eq.ringing")
        val rows=Json.parseToJsonElement(exec(ApiRequest("PATCH",callRoute,q,buildJsonObject{put("status",s.name.lowercase())}.toString(),
            headers=mapOf("Prefer" to "return=representation")))).jsonArray
        val row=rows.singleOrNull()?.jsonObject?.let(::decodeRow) ?: throw CallReconcileRequired()
        if(row.call!=c || row.status!=s)throw CallReconcileRequired()
        return row
    }
}

/** A native room instance belongs to one call and is never shared by another member. Invoke on
 * the platform UI actor, including close(). A delayed platform join cannot survive logout.
 * Implementations of NativeCallMedia.disconnect must be idempotent, even during a suspended connect. */
class NativeRoomLease(private val flow:NativeCallFlow, private val media:NativeCallMedia,
                      private val checkMember:suspend ()->Unit) {
    private var closed=false
    private var started=false
    private fun allowed(ticket:NativeRoomTicket):Boolean = !closed && ticket.call==flow.call &&
        (flow.phase==CallPhase.ACCEPTED || (flow.isCaller && flow.phase==CallPhase.RINGING))
    @Throws(Exception::class) suspend fun connect(ticket:NativeRoomTicket) {
        check(!started && allowed(ticket));started=true
        try{
            checkMember();check(allowed(ticket))
            media.connect(ticket)
            checkMember()
            check(!closed && flow.phase !in setOf(CallPhase.FINISHED,CallPhase.DETACHED))
        }catch(e:Throwable){close();throw e}
    }
    fun close(){closed=true;media.disconnect()}
}
