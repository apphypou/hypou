package app.hypou.comms

import app.hypou.shared.ApiHttpException
import app.hypou.shared.ApiRequest
import app.hypou.shared.ApiTransport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.*

/** Foreground, owner-bound discovery only. No subscription, notification, ringtone,
 * permission, media, room ticket or mutation is admitted by this reader.
 * Canonical confirmation is the existing read-only CallSignaling.fetch seam.
 * Supply only the admitted member's API and exact foreground lease; the current
 * source-only Android proof injects synthetic transport, never a live provider. */
internal sealed interface IncomingDiscoveryResult {
    data object None:IncomingDiscoveryResult
    data object Unavailable:IncomingDiscoveryResult
    class Ringing internal constructor(internal val call:NativeCall):IncomingDiscoveryResult {
        override fun toString()="IncomingDiscoveryResult.Ringing(redacted)"
    }
}

private const val incomingColumns="id,conversation_id,caller_id,callee_id,kind,status"
private val incomingFields=incomingColumns.split(',').toSet()
// JsonTreeReader in kotlinx.serialization 1.9.0 stores object entries in a
// map; duplicate keys otherwise overwrite earlier values. Preflight this
// narrow list wire shape before parsing it and reject duplicate decoded keys.
// Only a flat six-string row or an empty array is admitted; escaped JSON
// strings remain supported by the existing strict decoder below.
private fun exactListShape(body:String):Boolean {
    if(body.length>16384)return false
    val fields=incomingFields
    var i=0
    fun ws(){while(i<body.length && (body[i]==' ' || body[i]=='\t' || body[i]=='\r' || body[i]=='\n'))i++}
    fun take(ch:Char):Boolean {ws();if(i>=body.length || body[i]!=ch)return false;i++;return true}
    fun stringToken():String? {
        ws();if(i>=body.length || body[i]!='"')return null
        val start=i++
        while(i<body.length){
            when(body[i++]){
                '"'->return body.substring(start,i)
                '\\'->{if(i>=body.length)return null;i++}
            }
        }
        return null
    }
    if(!take('['))return false
    if(take(']')){ws();return i==body.length}
    if(!take('{'))return false
    val seen=mutableSetOf<String>()
    repeat(fields.size){index->
        if(index>0 && !take(','))return false
        val raw=stringToken() ?:return false
        val key=(Json.parseToJsonElement(raw) as? JsonPrimitive)?.takeIf{it.isString}?.content ?:return false
        if(key !in fields || !seen.add(key) || !take(':') || stringToken()==null)return false
    }
    if(seen!=fields || !take('}') || !take(']'))return false
    ws();return i==body.length
}

internal class GlobalIncomingCallRead(
    owner:String,
    private val api:ApiTransport,
    private val verifyMember:suspend ()->Unit,
    private val canonical:suspend (String)->NativeCallRow
) {
    private val owner=owner.lowercase().also{require(CALL_UUID.matches(it))}
    private val columns=incomingColumns
    private val fields=incomingFields
    private fun row(value:JsonElement):NativeCall? {
        val j=value as? JsonObject ?:return null
        if(j.keys!=fields)return null
        fun str(k:String):String?=(j[k] as? JsonPrimitive)?.takeIf{it.isString}?.content
        val id=str("id") ?: return null
        val conversation=str("conversation_id") ?: return null
        val caller=str("caller_id") ?: return null
        val callee=str("callee_id") ?: return null
        if(!listOf(id,conversation,caller,callee).all(CALL_UUID::matches) ||
            !callee.equals(owner,true) || caller.equals(owner,true) ||
            str("status")!="ringing" || str("kind")!="audio")return null
        return NativeCall(id.lowercase(),conversation.lowercase(),caller.lowercase(),callee.lowercase(),CallKind.AUDIO)
    }
    suspend fun discover(stillCurrent:()->Boolean):IncomingDiscoveryResult {
        suspend fun permit(){
            currentCoroutineContext().ensureActive()
            if(!stillCurrent())throw CancellationException("Incoming call lease retired.")
            verifyMember()
            currentCoroutineContext().ensureActive()
            if(!stillCurrent())throw CancellationException("Incoming call lease retired.")
        }
        try{
            permit()
            // Global across conversations, but only the signed-in callee and ringing AUDIO.
            // Unlike the current web UI, ambiguous two-row results are held, never choose a call.
            val response=api.execute(ApiRequest("GET",listOf("rest","v1","call_sessions"),query=mapOf(
                "callee_id" to "eq.$owner","kind" to "eq.audio","status" to "eq.ringing",
                "select" to columns,"limit" to "2")))
            permit()
            if(response.status!=200 || response.body.length>16384 || !exactListShape(response.body))return IncomingDiscoveryResult.Unavailable
            val rows=Json.parseToJsonElement(response.body) as? JsonArray ?:return IncomingDiscoveryResult.Unavailable
            if(rows.isEmpty())return IncomingDiscoveryResult.None
            val hint=rows.singleOrNull()?.let(::row) ?:return IncomingDiscoveryResult.Unavailable
            // A list row is only a hint. Do not show an alert until the existing
            // participant-scoped canonical receipt matches the complete immutable call.
            permit()
            val confirmed=canonical(hint.id)
            permit()
            if(confirmed.call!=hint || confirmed.status!=CallStatus.RINGING ||
                confirmed.call.kind!=CallKind.AUDIO || !confirmed.call.callee.equals(owner,true))
                return IncomingDiscoveryResult.Unavailable
            return IncomingDiscoveryResult.Ringing(hint)
        }catch(e:CancellationException){throw e}
        catch(_:Exception){return IncomingDiscoveryResult.Unavailable}
    }
}

/** Notice identity is opaque and referential. Never expose IDs in UI, toString or
 * logs. Only the still-current explicit inspect gesture releases a conversation
 * hint to the caller; the real call UI must independently revalidate it. */
class ForegroundIncomingCallNotice internal constructor(internal val call:NativeCall) {
    override fun toString()="ForegroundIncomingCallNotice(redacted)"
}
sealed interface GlobalIncomingAlertState {
    data object Idle:GlobalIncomingAlertState
    data object Checking:GlobalIncomingAlertState
    data object Unavailable:GlobalIncomingAlertState
    class Ringing internal constructor(val notice:ForegroundIncomingCallNotice):GlobalIncomingAlertState {
        override fun toString()="GlobalIncomingAlertState.Ringing(redacted)"
    }
}

/** UI-actor controller. The owner-level lease must be referential and independent
 * of the selected conversation/tab. All predicates, including enabled, must
 * read the live scoped lease, never captured composition-time snapshots.
 * Re-entry requires a new exact instance.
 * An unavailable/ambiguous read clears the notice instead of showing stale calls. */
class GlobalIncomingCallAlertController internal constructor(
    private val read:GlobalIncomingCallRead,
    private val currentOwner:()->Boolean,
    private val foreground:()->Boolean,
    private val enabled:()->Boolean
) {
    private var slot:Any?=null
    private var closed=false
    private val display=MutableStateFlow<GlobalIncomingAlertState>(GlobalIncomingAlertState.Idle)
    val state=display.asStateFlow()
    private fun admitted():Boolean=try{!closed && enabled() && currentOwner() && foreground() && enabled() && !closed}
        catch(e:CancellationException){throw e}catch(_:Exception){false}
    private fun exact(ticket:Any):Boolean {
        if(slot!==ticket)return false
        val allowed=admitted()
        return allowed && slot===ticket
    }
    private fun retireExact(ticket:Any) {
        if(slot===ticket){slot=null;display.value=GlobalIncomingAlertState.Idle}
    }
    fun retire(){slot=null;display.value=GlobalIncomingAlertState.Idle}
    fun close(){closed=true;retire()}
    suspend fun refresh() {
        if(closed)return
        val ticket=Any();slot=ticket
        display.value=GlobalIncomingAlertState.Checking
        try{
            if(!exact(ticket)){retireExact(ticket);return}
            val result=read.discover{exact(ticket)}
            if(!exact(ticket)){retireExact(ticket);return}
            display.value=when(result){
                IncomingDiscoveryResult.None->GlobalIncomingAlertState.Idle
                IncomingDiscoveryResult.Unavailable->GlobalIncomingAlertState.Unavailable
                is IncomingDiscoveryResult.Ringing->GlobalIncomingAlertState.Ringing(ForegroundIncomingCallNotice(result.call))
            }
        }catch(e:CancellationException){retireExact(ticket);throw e}
    }
    private fun consume(notice:ForegroundIncomingCallNotice):NativeCall? {
        val ticket=slot ?:return null
        val before=display.value as? GlobalIncomingAlertState.Ringing ?:return null
        if(before.notice!==notice)return null
        var cleanup=ticket
        try{
            if(!exact(ticket) || display.value!==before){
                if(slot===ticket && display.value===before)retireExact(ticket)
                return null
            }
            val consumed=Any();cleanup=consumed;slot=consumed
            display.value=GlobalIncomingAlertState.Idle
            // A synchronous observer/currentness callback may retire or install another lease.
            // Never return the old hint after replacement, even if new state is idle.
            if(slot!==consumed || !admitted() || slot!==consumed){
                retireExact(consumed);return null
            }
            slot=null
            return notice.call
        }catch(_:CancellationException){
            // Synchronous UI gestures must not throw into event dispatch. Retire
            // only the exact lease this operation owns; refresh still propagates cancellation.
            retireExact(cleanup);return null
        }
    }
    /** Explicit local inspect. This is not acceptance/join or direct external navigation. */
    fun inspect(notice:ForegroundIncomingCallNotice):String?=consume(notice)?.conversation
    /** Dismisses this local presentation only, never declines or writes a backend row. */
    fun dismiss(notice:ForegroundIncomingCallNotice):Boolean=consume(notice)!=null
}

/** Read-only host entry. The exact admitted caller supplies a guarded owner transport
 * and live owner/foreground/enable leases. No room origin, media, mutation or
 * polling is constructed. The same canonical participant GET is used by signaling. */
fun createGlobalIncomingCallAlertController(
    owner:String,api:ApiTransport,verifyMember:suspend ()->Unit,
    currentOwner:()->Boolean,foreground:()->Boolean,enabled:()->Boolean
):GlobalIncomingCallAlertController {
    val canonicalOwner=owner.lowercase()
    val read=GlobalIncomingCallRead(canonicalOwner,api,verifyMember){id->
        fetchCanonicalCallRow(canonicalOwner,id){request->
            verifyMember()
            val reply=api.execute(request)
            verifyMember()
            if(reply.status != 200)throw ApiHttpException(reply.status)
            // Global-only confirmation shares the strict bounded wire shape with
            // discovery. The existing signaling fetch/apply decoder remains unchanged.
            if(!exactListShape(reply.body))throw CallUnavailable()
            reply.body
        }
    }
    return GlobalIncomingCallAlertController(read,currentOwner,foreground,enabled)
}
