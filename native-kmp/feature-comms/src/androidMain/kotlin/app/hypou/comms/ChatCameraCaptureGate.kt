package app.hypou.comms

import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.CancellationException

/** Dormant camera ownership fence. Mutations are Main-thread only; the
 * immutable Work permit can be checked from IO. The caller's current
 * predicate MUST be sticky on route/member retirement and thread safe.
 * Foreground is deliberately distinct: delegated camera causes an expected
 * external stop; all other background/retirement paths discard local data.
 * No grant/resource allocation until explicit begin. */
internal interface ChatCameraResource {
    fun revokeGrant():Boolean
    fun discard():Boolean
    fun hasBoundedOutput():Boolean
}

/** Process-wide (not form/route-local) allocation fence for one exact
 * private output root. A retired gate cannot lose the unresolved resource.
 * Retain its opaque token until revoke + unlink BOTH confirmed. Repeated
 * completion of an already released token must never release a replacement. */
internal class ChatCameraRootFence {
    internal class Token internal constructor(internal val root:String){
        internal var released=false
    }
    private val active=mutableMapOf<String,Token>()
    @Synchronized fun reserve(root:String):Token? {
        if(root in active)return null
        return Token(root).also{active[root]=it}
    }
    @Synchronized fun owns(token:Token):Boolean=active[token.root]===token
    @Synchronized fun complete(token:Token):Boolean{
        if(active[token.root]===token){active.remove(token.root);token.released=true;return true}
        return token.released
    }
}

/** Resource retirement and all actual IO admission share the SAME monitor
 * as process-root allocation. The token must still own its root before
 * touching the URI/file. Already confirmed old discard is a no-IO success;
 * stale revoke/read fail closed. Keep a failed cleanup admitted for exact retry. */
internal class ChatCameraResourceFence(private val guard:Any,
    private val admitted:()->Boolean,private val released:()->Boolean) {
    private var disposed=false
    fun revoke(action:()->Boolean):Boolean=synchronized(guard){
        !disposed && admitted() && action()
    }
    fun bounded(action:()->Boolean):Boolean=synchronized(guard){
        !disposed && admitted() && action()
    }
    fun discard(revoke:()->Boolean,unlink:()->Boolean):Boolean=synchronized(guard){
        if(disposed)return@synchronized true
        if(!admitted())return@synchronized false
        // Unlink even when revocation isn't confirmed; both must be confirmed
        // before releasing. No future allocation can interleave under guard.
        val revoked=revoke()
        val deleted=unlink()
        if(revoked && deleted && released()){disposed=true;true}else false
    }
}

internal class ChatCameraCaptureGate<T:ChatCameraResource>(
    private val current:()->Boolean,
    private val elapsed:()->Long,
    private val allocate:()->T,
    private val timeoutMillis:Long=120_000L
) {
    init{require(timeoutMillis in 1L..120_000L)}
    internal class Ticket internal constructor(val generation:Long)
    internal class Work<T:ChatCameraResource> internal constructor(val target:T,private val admitted:()->Boolean){
        private val open=AtomicBoolean(true)
        fun current()=open.get() && admitted() && open.get()
        internal fun retire(){open.set(false)}
    }
    private enum class Phase { ALLOCATED, LAUNCHED, RETURNED, PREPARING }
    private class Entry<T:ChatCameraResource>(val ticket:Ticket,val target:T,val deadline:Long){
        var phase=Phase.ALLOCATED
        var work:Work<T>?=null
        var externalStopSeen=false
    }
    private var sequence=0L
    private var entry:Entry<T>?=null
    private var residual:T?=null
    private var retired=false
    val pending get()=entry!=null
    val cleanupHeld get()=residual!=null
    private fun clean(e:Entry<T>):Boolean {
        e.work?.retire()
        if(entry===e)entry=null
        val ok=try{e.target.discard()}catch(cancel:CancellationException){residual=e.target;throw cancel}catch(_:Exception){false}
        if(!ok)residual=e.target
        return ok
    }
    /** Do not create another capture while disposal is unconfirmed. */
    fun retryCleanup():Boolean {
        val target=residual ?:return true
        val ok=try{target.discard()}catch(cancel:CancellationException){throw cancel}catch(_:Exception){false}
        if(ok){residual=null;return true}
        return false
    }
    private fun expireOrRetire(){
        if(!current())retired=true
        val e=entry
        if(e!=null && (retired || elapsed()>=e.deadline))clean(e)
    }
    fun tick(){expireOrRetire()}
    fun millisUntilExpiry(ticket:Ticket):Long? {
        expireOrRetire()
        val e=entry?.takeIf{it.ticket===ticket} ?:return null
        return (e.deadline-elapsed()).coerceAtLeast(0L)
    }
    fun begin(eligible:Boolean):Ticket? {
        expireOrRetire()
        if(!eligible || retired || entry!=null || residual!=null)return null
        val now=elapsed()
        check(now>=0L && now<=Long.MAX_VALUE-timeoutMillis && sequence<Long.MAX_VALUE)
        val target=allocate()
        val ticket=Ticket(++sequence)
        val e=Entry(ticket,target,now+timeoutMillis)
        entry=e
        expireOrRetire()
        return if(entry===e)ticket else null
    }
    /** The caller registers a distinct launcher for this exact ticket before
     * claiming it; a second launch, stale result and restored result cannot
     * refer to the next resource. */
    fun claimLaunch(ticket:Ticket,eligible:Boolean):T? {
        expireOrRetire()
        val e=entry?.takeIf{it.ticket===ticket && it.phase==Phase.ALLOCATED} ?:return null
        if(!eligible){clean(e);return null}
        e.phase=Phase.LAUNCHED
        return e.target
    }
    fun launchFailed(ticket:Ticket){
        val e=entry?.takeIf{it.ticket===ticket && it.phase in setOf(Phase.ALLOCATED,Phase.LAUNCHED)} ?:return
        clean(e)
    }
    /** ActivityResult success is just a signal to check the exact output.
     * Revoke the camera grant on every result before any local decoding. */
    fun receive(ticket:Ticket,ok:Boolean):Boolean {
        expireOrRetire()
        val e=entry?.takeIf{it.ticket===ticket && it.phase==Phase.LAUNCHED} ?:return false
        val verified=try{e.target.revokeGrant() && ok && e.target.hasBoundedOutput()}
            catch(cancel:CancellationException){clean(e);throw cancel}catch(_:Exception){false}
        if(!verified){clean(e);return false}
        e.phase=Phase.RETURNED
        expireOrRetire()
        return entry===e
    }
    /** May be deferred until foreground/local owner authority is re-admitted. */
    fun prepare(ticket:Ticket,eligible:Boolean):Work<T>? {
        expireOrRetire()
        val e=entry?.takeIf{it.ticket===ticket && it.phase==Phase.RETURNED} ?:return null
        if(!eligible)return null
        val work=Work(e.target){current() && elapsed()<e.deadline}
        e.work=work;e.phase=Phase.PREPARING
        return work
    }
    /** Release and prove deletion before caller may publish a prepared draft.
     * Caller must still check the current route/foreground before publishing. */
    fun finish(work:Work<T>):Boolean {
        expireOrRetire()
        val e=entry?.takeIf{it.work===work && it.phase==Phase.PREPARING} ?:return false
        val ready=work.current()
        val deleted=clean(e)
        return ready && deleted && !retired && current() && elapsed()<e.deadline
    }
    /** Only a currently dispatched camera may remain across the expected
     * Activity stop. Timeout, route/owner retirement or a later stop during
     * returned/preparing work always invalidates and discards. */
    fun background(){
        expireOrRetire()
        val e=entry ?:return
        if(e.phase==Phase.LAUNCHED && !e.externalStopSeen)e.externalStopSeen=true else clean(e)
    }
    fun cancel(ticket:Ticket){
        entry?.takeIf{it.ticket===ticket}?.let(::clean)
    }
    fun close():Boolean {
        retired=true
        entry?.let(::clean)
        return retryCleanup()
    }
}
