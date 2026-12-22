package app.hypou.comms

/** Pure client state. No room secret, socket, or permission state lives here. Each flow belongs to a
 * single signed-in member and immutable call. Events/timers are delivered on the host UI actor. */
enum class CallKind { AUDIO, VIDEO }
enum class CallStatus { RINGING, ACCEPTED, DECLINED, MISSED, ENDED;
    val terminal get()=this==DECLINED || this==MISSED || this==ENDED
}
enum class CallPhase { RINGING, ACCEPTED, CONNECTED, RECONNECTING, FINISHED, DETACHED }
data class NativeCall(val id:String,val conversation:String,val caller:String,val callee:String,val kind:CallKind) {
    init { require(listOf(id,conversation,caller,callee).all { CALL_UUID.matches(it) } && !caller.equals(callee,true)) }
    fun participant(user:String)=caller.equals(user,true)||callee.equals(user,true)
}
internal val CALL_UUID=Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")
data class NativeCallRow(val call:NativeCall,val status:CallStatus)
class CallMutation internal constructor(val call:NativeCall,val desired:CallStatus,internal val sequence:Long)
class NativeCallFlow(val owner:String,initial:NativeCallRow,nowMs:Long) {
    val call=initial.call
    val isCaller=call.caller.equals(owner,true)
    private var seq=0L
    private var waiting:CallMutation?=null
    private var deadline:Long?=null
    var phase=CallPhase.RINGING; private set
    var finalStatus:CallStatus?=null; private set
    val confirmationPending get()=waiting!=null
    init {require(call.participant(owner));if(isCaller)deadline=nowMs+45000;received(initial,nowMs)}
    private fun emit(desired:CallStatus):CallMutation?{
        if(waiting!=null||phase in setOf(CallPhase.FINISHED,CallPhase.DETACHED))return null
        return CallMutation(call,desired,++seq).also{waiting=it}
    }
    /** Tapping Accept does not join a room until accepted is confirmed by the backend. */
    fun accept():CallMutation?=if(!isCaller && phase==CallPhase.RINGING)emit(CallStatus.ACCEPTED) else null
    fun decline():CallMutation?=if(!isCaller && phase==CallPhase.RINGING)emit(CallStatus.DECLINED) else null
    /** Queued native SDK callbacks must not implicitly select a replacement room, even if
     * the account and call IDs match after detach/re-entry. */
    fun hangUpFor(source:NativeCallFlow):CallMutation? = if(this===source)hangUp() else null
    fun ownsPending(command:CallMutation):Boolean = waiting===command && phase!=CallPhase.DETACHED && phase!=CallPhase.FINISHED
    fun hangUp():CallMutation?=when {
        phase==CallPhase.RINGING -> if(isCaller) emit(CallStatus.MISSED) else decline()
        phase in setOf(CallPhase.ACCEPTED,CallPhase.CONNECTED,CallPhase.RECONNECTING) -> emit(CallStatus.ENDED)
        else -> null
    }
    /** Timestamp supplied from monotonic clock. A paused app recomputes elapsed time on foreground. */
    fun timeout(nowMs:Long):CallMutation? {
        if(!isCaller || deadline?.let { nowMs>=it } != true)return null
        return when(phase){CallPhase.RINGING->emit(CallStatus.MISSED);CallPhase.ACCEPTED->emit(CallStatus.ENDED);else->null}
    }
    /** Ambiguous mutation: synchronize canonical row; only explicit retry after a successful lookup. */
    fun reconcile(command:CallMutation,row:NativeCallRow,nowMs:Long):Boolean {
        if(waiting!==command || row.call!=call || phase==CallPhase.DETACHED)return false
        waiting=null;return received(row,nowMs)
    }
    fun received(row:NativeCallRow,nowMs:Long):Boolean {
        if(row.call!=call || phase==CallPhase.DETACHED || phase==CallPhase.FINISHED)return false
        val s=row.status
        if(s.terminal){phase=CallPhase.FINISHED;finalStatus=s;deadline=null;waiting=null;return true}
        if(s==CallStatus.ACCEPTED){
            if(waiting?.desired==s)waiting=null
            if(phase==CallPhase.RINGING){phase=CallPhase.ACCEPTED;deadline=if(isCaller)nowMs+30000 else null}
        }
        return true
    }
    /** Local SDK connected is not evidence of a peer. Only the expected remote participant counts. */
    fun peerJoined(session:String,peer:String):Boolean {
        if(!call.id.equals(session,true)||!(if(isCaller)call.callee else call.caller).equals(peer,true))return false
        if(phase !in setOf(CallPhase.ACCEPTED,CallPhase.RECONNECTING) && !(isCaller && phase==CallPhase.RINGING))return false
        phase=CallPhase.CONNECTED;deadline=null
        return true
    }
    fun reconnecting(){if(phase==CallPhase.CONNECTED)phase=CallPhase.RECONNECTING}
    /** Host must close signal subscription + SDK room and discard tickets when this is called. */
    fun logout(){phase=CallPhase.DETACHED;deadline=null;waiting=null;seq++}
}

