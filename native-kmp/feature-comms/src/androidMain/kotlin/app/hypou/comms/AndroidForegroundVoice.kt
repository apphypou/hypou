package app.hypou.comms

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Call lifetime owned by a single authenticated Android screen on its UI actor.
 * No ticket, identity token, or media callback is available in presentation state. */
data class ForegroundVoiceState(val phase:CallPhase?=null,val occupied:Boolean=false,val notice:String="",val incoming:Boolean=false)
internal sealed interface VoiceRoomEvent {
    data class Peer(val id:String):VoiceRoomEvent
    data object Reconnecting:VoiceRoomEvent
    data object Disconnected:VoiceRoomEvent
}
internal fun interface ForegroundVoiceMediaFactory {
    fun create(requireCurrent:suspend ()->Unit,onEvent:(VoiceRoomEvent)->Unit):NativeCallMedia
}
class AndroidForegroundVoice internal constructor(
    private val owner:String,private val signaling:CallSignaling,
    private val enabled:Boolean,private val foreground:()->Boolean,
    private val microphoneGranted:()->Boolean,private val now:()->Long,
    private val verifyOwner:suspend ()->Unit,private val factory:ForegroundVoiceMediaFactory
) {
    private var epoch=0L
    private var occupied=false
    private var busy=false
    private var ended=false
    private var flow:NativeCallFlow?=null
    private var room:NativeRoomLease?=null
    private val display=MutableStateFlow(ForegroundVoiceState())
    val state=display.asStateFlow()
    private fun paint(notice:String=""){display.value=ForegroundVoiceState(flow?.phase,occupied,notice,flow?.isCaller==false)}
    private fun current(stamp:Long)=enabled && !ended && occupied && epoch==stamp && foreground()
    private suspend fun requireCurrent(stamp:Long,mic:Boolean=false) {
        if(!current(stamp) || (mic && !microphoneGranted()))throw CancellationException("Chamada indisponível.")
        verifyOwner()
        if(!current(stamp) || (mic && !microphoneGranted()))throw CancellationException("Chamada indisponível.")
    }
    private fun open():Long? {
        if(!enabled || ended || occupied || !foreground())return null
        occupied=true;busy=true;epoch++;paint();return epoch
    }
    /** Opaque single-use capability minted by the explicit UI tap. A delayed OS permission
     * result must never target a different call (or a replacement request while idle). */
    internal class PermissionAttempt internal constructor(
        internal val controller:AndroidForegroundVoice,internal val generation:Long,
        internal val activeFlow:NativeCallFlow?,internal val thread:String,internal val answer:Boolean
    ) {internal var consumed=false}
    internal fun permissionAttempt(thread:String,answer:Boolean):PermissionAttempt? {
        if(!enabled || ended || !foreground() || busy)return null
        val f=flow
        if(answer){
            if(!occupied || f==null || f.isCaller || f.phase!=CallPhase.RINGING ||
                !f.call.conversation.equals(thread,true))return null
        } else if(occupied || f!=null)return null
        return PermissionAttempt(this,epoch,f,thread,answer)
    }
    internal suspend fun resumePermission(attempt:PermissionAttempt) {
        if(attempt.controller!==this || attempt.consumed)return
        attempt.consumed=true
        if(epoch!=attempt.generation || flow!==attempt.activeFlow || !enabled || ended ||
            !foreground() || busy || !microphoneGranted())return
        if(attempt.answer){
            if(occupied && flow?.call?.conversation.equals(attempt.thread,true) &&
                flow?.phase==CallPhase.RINGING && flow?.isCaller==false)accept()
        } else if(!occupied && flow==null)start(attempt.thread)
    }
    /** Caller needs actual runtime mic permission BEFORE requesting remote signaling. */
    suspend fun start(conversation:String) {
        if(!microphoneGranted())return
        val stamp=open() ?: return
        try {
            requireCurrent(stamp,true)
            val ticket=signaling.start(conversation,CallKind.AUDIO)
            requireCurrent(stamp,true)
            val f=NativeCallFlow(owner,NativeCallRow(ticket.call,CallStatus.RINGING),now())
            flow=f;paint();connect(f,ticket,stamp)
        }catch(e:CancellationException){if(epoch==stamp)detach();throw e}
        catch(_:Exception){if(epoch==stamp)detach("Não foi possível iniciar. Confira a conversa antes de tentar de novo.")}
        finally{if(epoch==stamp)busy=false}
    }
    /** Candidate ID must come from a trusted foreground source; fetch authoritative member row.
     * Background pushes, arbitrary notification extras and unverified incoming IDs are not wired. */
    suspend fun inspectIncoming(id:String,expectedThread:String) {
        val stamp=open() ?: return
        try {
            requireCurrent(stamp)
            val row=signaling.fetch(id)
            requireCurrent(stamp)
            if(row.status!=CallStatus.RINGING || row.call.kind!=CallKind.AUDIO || !row.call.conversation.equals(expectedThread,true) || !row.call.callee.equals(owner,true)){
                detach();return
            }
            flow=NativeCallFlow(owner,row,now());paint()
        }catch(e:CancellationException){if(epoch==stamp)detach();throw e}
        catch(_:Exception){if(epoch==stamp)detach("Chamada indisponível.")}
        finally{if(epoch==stamp)busy=false}
    }
    /** Explicit callee action; grant microphone first, then exact accepted receipt, then room ticket. */
    suspend fun accept() {
        val stamp=epoch;val f=flow ?: return
        if(busy || !current(stamp) || !microphoneGranted())return
        val command=f.accept() ?: return
        busy=true
        try {
            requireCurrent(stamp,true)
            val row=signaling.apply(command)
            requireCurrent(stamp,true)
            check(flow===f && f.reconcile(command,row,now()) && row.status==CallStatus.ACCEPTED)
            paint()
            val ticket=signaling.joinAccepted(row)
            requireCurrent(stamp,true)
            connect(f,ticket,stamp)
        }catch(e:CancellationException){if(epoch==stamp)detach();throw e}
        catch(_:Exception){if(epoch==stamp) {
            // Never re-send the ambiguous accept, or request a room on an ambiguous write.
            try {requireCurrent(stamp);val canonical=signaling.fetch(f.call.id);requireCurrent(stamp);check(f.reconcile(command,canonical,now()))}
            catch(e:CancellationException){if(epoch==stamp)detach();throw e}
            catch(_:Exception){}
            if(epoch==stamp)detach("Não foi possível confirmar a chamada.")
        }}finally{if(epoch==stamp)busy=false}
    }
    private suspend fun connect(f:NativeCallFlow,ticket:NativeRoomTicket,stamp:Long) {
        requireCurrent(stamp,true)
        check(flow===f)
        val media=factory.create({requireCurrent(stamp,true);check(flow===f && f.phase !in setOf(CallPhase.FINISHED,CallPhase.DETACHED))}){ event ->
            if(!current(stamp) || flow!==f || !microphoneGranted())return@create
            when(event){
                is VoiceRoomEvent.Peer -> {if(f.peerJoined(f.call.id,event.id))paint()}
                VoiceRoomEvent.Reconnecting -> {f.reconnecting();paint()}
                VoiceRoomEvent.Disconnected -> detach("Conexão de áudio encerrada.")
            }
        }
        val lease=NativeRoomLease(f,media){requireCurrent(stamp,true);check(flow===f)}
        room=lease;lease.connect(ticket)
        requireCurrent(stamp,true)
        // A successful local SDK connect is NOT a connected call. Only verified peer events count.
        paint()
    }
    /** Foreground canonical status refresh; no automatic retry of mutations. */
    suspend fun refresh() {
        val f=flow ?: return;val stamp=epoch
        if(busy || !current(stamp))return
        busy=true
        try {
            requireCurrent(stamp)
            val row=signaling.fetch(f.call.id);requireCurrent(stamp)
            check(flow===f && f.received(row,now()))
            if(row.status.terminal){detach("Chamada encerrada.");return}
            if(room!=null && !microphoneGranted()){detach("Microfone indisponível.");return}
            paint()
            f.timeout(now())?.let { mutateTerminal(f,it,stamp) }
        }catch(e:CancellationException){if(epoch==stamp)detach();throw e}
        catch(_:Exception){if(epoch==stamp)detach("Não foi possível confirmar a chamada.")}
        finally{if(epoch==stamp)busy=false}
    }
    suspend fun hangUp() {
        val f=flow ?: run {if(occupied)detach();return};val stamp=epoch
        if(busy || !current(stamp)){detach();return}
        val command=f.hangUp() ?: run {detach();return}
        busy=true
        // Local mute/disconnect comes first, regardless of mutation outcome.
        room?.close();room=null
        try {mutateTerminal(f,command,stamp)}
        catch(e:CancellationException){if(epoch==stamp)detach();throw e}
        finally{if(epoch==stamp)busy=false}
    }
    private suspend fun mutateTerminal(f:NativeCallFlow,command:CallMutation,stamp:Long) {
        room?.close();room=null
        try {
            requireCurrent(stamp)
            val row=signaling.apply(command);requireCurrent(stamp)
            check(flow===f && f.reconcile(command,row,now()) && row.status.terminal)
            detach("Chamada encerrada.")
        }catch(e:CancellationException){if(epoch==stamp)detach();throw e}
        catch(_:Exception){
            if(epoch==stamp)detach("Encerramento local. Estado remoto ainda não confirmado.")
        }
    }
    /** Synchronous local revocation before cancellation/owner replacement. Never emit a background
     * backend mutation from an implicit lifecycle event. A server timeout remains independent. */
    fun background(){detach()}
    fun close(){ended=true;detach()}
    private fun detach(notice:String=""){
        epoch++;val last=room;room=null;flow?.logout();flow=null;occupied=false;busy=false
        last?.close();paint(notice)
    }
}
