package app.hypou.market

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow

/** Fresh local read boundary, not a network receipt. Identity cannot be
 * fabricated outside this file; it is tied to the actual exact raw record
 * read under the current owner lease. Every new phase requires a new witness. */
internal sealed interface ListingVideoCompletionReadWitness {
    val scope:ListingVideoScope
    val photosRaw:String
    val beforeRaw:String
    fun isCurrent():Boolean
    fun issuedBy(identity:Any):Boolean
}
private class ExactCompletionReadWitness(
    override val scope:ListingVideoScope,override val photosRaw:String,override val beforeRaw:String,
    private val issuer:Any,private val tokenCurrent:()->Boolean,private val exact:()->Boolean
):ListingVideoCompletionReadWitness {
    private val retired=MutableStateFlow(false)
    override fun issuedBy(identity:Any)=issuer===identity
    fun stillIssued()=!retired.value && tokenCurrent()
    override fun isCurrent():Boolean {
        if(!stillIssued())return false
        val verified=try{exact()}catch(e:CancellationException){retired.value=true;throw e}
        if(!verified){retired.value=true;return false}
        return stillIssued()
    }
}

internal sealed interface ListingVideoCompletionCasResult {
    data object Conflict:ListingVideoCompletionCasResult
    data object Unconfirmed:ListingVideoCompletionCasResult
    data class Advanced(val record:ListingVideoCompletionV4):ListingVideoCompletionCasResult
    data class Claimed(val ticket:ListingVideoCompletionEffectTicket):ListingVideoCompletionCasResult
}

/** A fresh, local, one-use intent capability, not proof of external success.
 * A future adapter may only take it while its exact owner-operation lease is
 * still held. It must also fence its transport and actual byte read. */
internal sealed interface ListingVideoCompletionEffectTicket {
    val scope:ListingVideoScope
    val phase:ListingVideoCompletionPhase
    fun take():ListingVideoCompletionV4?
}
private class FreshCompletionEffectTicket(private val record:ListingVideoCompletionV4,
    private val current:()->Boolean):ListingVideoCompletionEffectTicket {
    private val used=MutableStateFlow(false)
    override val scope get()=record.scope
    override val phase get()=record.phase
    override fun take():ListingVideoCompletionV4? {
        if(!used.compareAndSet(false,true))return null
        return if(current())record else null
    }
}

/**
 * Dormant same-key local CAS. A caller must hold the same actual
 * DurableMarketplace write mutex AND process owner lease, not create a second
 * mutex. No actual caller until the mixed reader recognizes V4 and competing
 * photo operations are owner-fenced. The local video vault must be rehashed
 * under that lease BEFORE claimObjectWrite, then held by actual object byte
 * transport while dispatching a fresh ticket. This class has no provider /
 * storage mutation, no fallback to ordinary Save, no rollback or cleanup.
 */
internal class ListingVideoCompletionV4Cas(private val scope:ListingVideoScope,
    private val store:MarketJournalStorage,private val current:()->Boolean) {
    private val key="l-"+scope.item
    private val identity=Any()
    // A single admission gate spans each read issuance or full transition.
    // Reentrant callbacks from current()/store I/O cannot mint or advance a
    // second witness mid-CAS. Any rejected reentry tombstones authority, so
    // post-write ambiguity cannot mint an effect ticket.
    private val admissionBusy=MutableStateFlow(false)
    private val activeRead=MutableStateFlow<Any?>(null)
    private val activeEffect=MutableStateFlow<Any?>(null)
    private fun invalidate(){activeRead.value=null;activeEffect.value=null}
    private fun issue(photosRaw:String,raw:String):ListingVideoCompletionReadWitness? {
        if(!admissionBusy.compareAndSet(false,true)){invalidate();return null}
        try {
            // New observation attempts supersede old same-raw witnesses and
            // any unconsumed fresh intent ticket (restoration is read-only).
            activeEffect.value=null
            val token=Any()
            activeRead.value=token
            fun tokenCurrent()=activeRead.value===token
            fun currentWitness()=tokenCurrent() && exact(raw) && tokenCurrent()
            val verified=try{currentWitness()}catch(e:CancellationException){
                activeRead.compareAndSet(token,null);throw e
            }
            if(!verified){activeRead.compareAndSet(token,null);return null}
            return ExactCompletionReadWitness(scope,photosRaw,raw,identity,::tokenCurrent,::currentWitness)
        } finally {admissionBusy.value=false}
    }
    private fun owns(snapshot:ListingVideoCompletionSnapshot)=
        snapshot.witness is ExactCompletionReadWitness && snapshot.witness.issuedBy(identity)
    private fun transition(snapshot:ListingVideoCompletionSnapshot,
        block:()->ListingVideoCompletionCasResult):ListingVideoCompletionCasResult {
        if(!admissionBusy.compareAndSet(false,true)){invalidate();return ListingVideoCompletionCasResult.Unconfirmed}
        try {
            activeEffect.value=null
            require(owns(snapshot))
            return block()
        } finally {
            activeRead.value=null
            admissionBusy.value=false
        }
    }
    private val retired=MutableStateFlow(false)
    private fun active():Boolean {
        if(retired.value)return false
        val live=try{current()}catch(e:CancellationException){throw e}catch(_:Exception){false}
        if(!live)retired.value=true
        return live && !retired.value
    }
    private fun bound(record:ListingVideoCompletionV4)=record.scope==scope && record.key==key
    private fun exact(raw:String):Boolean {
        if(!active())return false
        val saved=try{store.read(scope.owner,key)}
            catch(e:CancellationException){throw e}
            catch(_:Exception){return false}
        return active() && saved==raw
    }
    fun readForBegin(photos:ListingVideoPhotoPhaseV3):ListingVideoCompletionReadWitness? {
        require(photos.scope==scope && photos.key==key && photos.phase==ListingVideoPhotoPhase.PHOTOS_READY)
        val raw=photos.encode()
        return issue(raw,raw)
    }
    fun readForTransition(before:ListingVideoCompletionV4):ListingVideoCompletionReadWitness? {
        require(bound(before))
        val raw=before.encode()
        return issue(before.photos.encode(),raw)
    }
    private fun commit(expected:String,next:ListingVideoCompletionV4,dispatch:Boolean,
        snapshot:ListingVideoCompletionSnapshot):ListingVideoCompletionCasResult {
        require(bound(next) && dispatch==(next.phase in setOf(ListingVideoCompletionPhase.OBJECT_INTENT,
            ListingVideoCompletionPhase.ROW_INTENT,ListingVideoCompletionPhase.MODERATION_INTENT)))
        val witness=snapshot.witness as? ExactCompletionReadWitness ?:error("Unbound witness")
        require(witness.issuedBy(identity) && witness.beforeRaw==expected)
        if(!active() || !witness.isCurrent() || !witness.stillIssued())return ListingVideoCompletionCasResult.Unconfirmed
        val raw=next.encode()
        val changed=try{store.replace(scope.owner,key,expected,raw)}
            catch(e:CancellationException){throw e}
            catch(_:Exception){return ListingVideoCompletionCasResult.Unconfirmed}
        if(!active() || !witness.stillIssued())return ListingVideoCompletionCasResult.Unconfirmed
        if(!changed)return ListingVideoCompletionCasResult.Conflict
        // A lost/altered readback cannot grant a fresh dispatch capability.
        if(!exact(raw) || !witness.stillIssued())return ListingVideoCompletionCasResult.Unconfirmed
        return if(dispatch){
            val token=Any();activeEffect.value=token
            ListingVideoCompletionCasResult.Claimed(FreshCompletionEffectTicket(next){
                activeEffect.value===token && exact(raw) && activeEffect.value===token
            })
        }else ListingVideoCompletionCasResult.Advanced(next)
    }
    fun begin(photos:ListingVideoPhotoPhaseV3,snapshot:ListingVideoCompletionSnapshot,userConfirmed:Boolean):ListingVideoCompletionCasResult = transition(snapshot) {
        require(userConfirmed && photos.scope==scope && photos.key==key && owns(snapshot))
        commit(photos.encode(),ListingVideoCompletionV4.begin(photos,snapshot),false,snapshot)
    }
    fun claimObjectWrite(before:ListingVideoCompletionV4,snapshot:ListingVideoCompletionSnapshot,userConfirmed:Boolean):ListingVideoCompletionCasResult = transition(snapshot) {
        require(userConfirmed && bound(before) && owns(snapshot))
        commit(before.encode(),before.claimObjectWrite(snapshot),true,snapshot)
    }
    fun observeObject(before:ListingVideoCompletionV4,snapshot:ListingVideoCompletionSnapshot,proof:ListingVideoCompletionObjectReceipt):ListingVideoCompletionCasResult = transition(snapshot) {
        require(bound(before) && owns(snapshot))
        commit(before.encode(),before.observeObject(snapshot,proof),false,snapshot)
    }
    fun claimRowWrite(before:ListingVideoCompletionV4,snapshot:ListingVideoCompletionSnapshot,proof:ListingVideoCompletionObjectReceipt,
        userConfirmed:Boolean):ListingVideoCompletionCasResult = transition(snapshot) {
        require(userConfirmed && bound(before) && owns(snapshot))
        commit(before.encode(),before.claimRowWrite(snapshot,proof),true,snapshot)
    }
    fun observeRow(before:ListingVideoCompletionV4,snapshot:ListingVideoCompletionSnapshot,proof:ListingVideoCompletionObjectReceipt):ListingVideoCompletionCasResult = transition(snapshot) {
        require(bound(before) && owns(snapshot))
        commit(before.encode(),before.observeRow(snapshot,proof),false,snapshot)
    }
    fun claimModeration(before:ListingVideoCompletionV4,snapshot:ListingVideoCompletionSnapshot,proof:ListingVideoCompletionObjectReceipt,
        userConfirmed:Boolean):ListingVideoCompletionCasResult = transition(snapshot) {
        require(userConfirmed && bound(before) && owns(snapshot))
        commit(before.encode(),before.claimModeration(snapshot,proof),true,snapshot)
    }
    fun observeModeration(before:ListingVideoCompletionV4,receipt:ListingVideoCompletionModerationReceipt,
        snapshot:ListingVideoCompletionSnapshot,proof:ListingVideoCompletionObjectReceipt):ListingVideoCompletionCasResult = transition(snapshot) {
        require(bound(before) && owns(snapshot))
        commit(before.encode(),before.observeModeration(receipt,snapshot,proof),false,snapshot)
    }
}
