package app.hypou.comms

import android.net.Uri
import android.os.Looper
import androidx.activity.result.ActivityResultCallback
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.contract.ActivityResultContract
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Dormant injection boundary. The synthetic registry never starts an
 * Activity. No caller may select a real registry without a separate host
 * lifetime/credential and external-grant review. */
internal interface ChatCameraLaunchRegistration {
    fun launch(uri:Uri)
    fun unregister()
}
internal fun interface ChatCameraLaunchPort {
    fun register(key:String,callback:(Boolean)->Unit):ChatCameraLaunchRegistration
}
internal class ChatCameraRegistryPort(private val registry:ActivityResultRegistry,
    private val contract:ActivityResultContract<Uri,Boolean> = ChatPhotoTakePicture()):ChatCameraLaunchPort {
    override fun register(key:String,callback:(Boolean)->Unit):ChatCameraLaunchRegistration {
        val launcher=registry.register(key,contract,ActivityResultCallback<Boolean>{callback(it)})
        return object:ChatCameraLaunchRegistration {
            override fun launch(uri:Uri)=launcher.launch(uri)
            override fun unregister()=launcher.unregister()
        }
    }
}

/** The witness is independent of foreground/head renewal. Host construction
 * must bind exact captured route, account, session and credential without
 * exposing the bearer. current is sticky and thread-safe; sameCredential is
 * a local-only exact comparison, NEVER refresh/network, and may suspend. */
internal class ChatCameraCaptureWitness(val current:()->Boolean,val sameCredential:suspend ()->Boolean)
internal class ChatCameraHeadAdmission(val head:Long,val current:()->Boolean,val local:ChatLocalAttachmentPermit) {
    init { require(head>0L) }
}
internal enum class ChatCameraSelectionPhase { IDLE, STARTING, LAUNCHED, RETURNED, PREPARING, FINALIZING, UNAVAILABLE, CLEANUP_HELD, RETIRED }
internal data class ChatCameraSelectionView(val phase:ChatCameraSelectionPhase,val cleanupHeld:Boolean,val retired:Boolean)

private object ChatCameraRegistryKeys {
    val process=UUID.randomUUID().toString()
    val next=AtomicLong()
    fun allocate():String {
        val id=next.incrementAndGet()
        check(id>0L)
        return "hypou-camera-v1-"+process+"-"+id
    }
}

/** Main-only coordinator, except immutable route/head/work predicates which
 * must be thread-safe during preparation. No Activity launch is implicit.
 * The only launch follows explicit begin using an injected port. */
internal class ChatCameraSelectionCoordinator(
    private val gate:ChatCameraCaptureGate<ChatCameraOutput>,
    private val port:ChatCameraLaunchPort,
    private val routeCurrent:()->Boolean,
    private val visible:()->Boolean,
    private val elapsed:()->Long
) {
    private class Entry(val ticket:ChatCameraCaptureGate.Ticket,
        val witness:ChatCameraCaptureWitness,val launchHead:ChatCameraHeadAdmission,val deadline:Long) {
        var registration:ChatCameraLaunchRegistration?=null
        var phase=ChatCameraSelectionPhase.STARTING
        var newerHeadRequired=false
    }
    private var active:Entry?=null
    private var starting:Any?=null
    private var residualRegistration:ChatCameraLaunchRegistration?=null
    private var retired=false
    private val mutable=MutableStateFlow(ChatCameraSelectionView(ChatCameraSelectionPhase.IDLE,false,false))
    val view:StateFlow<ChatCameraSelectionView> get()=mutable
    private fun main(){check(Looper.myLooper()===Looper.getMainLooper())}
    private fun held()=gate.cleanupHeld || residualRegistration!=null
    private fun update(fallback:ChatCameraSelectionPhase=ChatCameraSelectionPhase.IDLE) {
        mutable.value=ChatCameraSelectionView(
            if(held())ChatCameraSelectionPhase.CLEANUP_HELD else if(retired)ChatCameraSelectionPhase.RETIRED
            else active?.phase ?: if(starting!=null)ChatCameraSelectionPhase.STARTING else fallback,held(),retired)
    }
    private fun current(e:Entry)=routeCurrent() && e.witness.current() && elapsed()<e.deadline
    private fun headAllowed(e:Entry,head:ChatCameraHeadAdmission)=
        current(e) && visible() && head.current() &&
            (!e.newerHeadRequired || (head.head>e.launchHead.head && head.local!==e.launchHead.local))
    private suspend fun admitted(w:ChatCameraCaptureWitness,head:ChatCameraHeadAdmission):Boolean =
        routeCurrent() && visible() && w.current() && head.current() &&
            w.sameCredential() && head.local.valid() && w.sameCredential() &&
            routeCurrent() && visible() && w.current() && head.current()

    private fun release(r:ChatCameraLaunchRegistration):Boolean {
        return try{r.unregister();true}
        catch(e:CancellationException){residualRegistration=r;throw e}
        catch(_:Exception){residualRegistration=r;false}
    }
    private fun unregister(e:Entry):Boolean {
        val r=e.registration ?:return true
        e.registration=null
        return release(r)
    }
    private fun remove(e:Entry,discard:Boolean,failed:Boolean=false) {
        if(active!==e)return
        active=null
        try { if(discard)gate.cancel(e.ticket) }
        finally { try{unregister(e)}finally{update(if(failed)ChatCameraSelectionPhase.UNAVAILABLE else ChatCameraSelectionPhase.IDLE)} }
    }

    /** May suspend for an exact local credential check before allocation.
     * The starting identity prevents two concurrent presses from launching. */
    suspend fun begin(eligible:Boolean,witness:ChatCameraCaptureWitness,head:ChatCameraHeadAdmission):Boolean {
        main();tick()
        if(!eligible || retired || held() || active!=null || starting!=null)return false
        val launchRequest=Any();starting=launchRequest;update()
        var entry:Entry?=null
        var unboundTicket:ChatCameraCaptureGate.Ticket?=null
        var launched=false
        var failed=false
        var allocationAttempted=false
        try {
            if(!admitted(witness,head) || starting!==launchRequest || retired || held())return false
            main()
            allocationAttempted=true
            val ticket=gate.begin(eligible=routeCurrent() && visible() && witness.current() && head.current()) ?:return false
            unboundTicket=ticket
            // Bind deadline and exact result owner before registering. If the
            // registry delivers a result during registration, fail closed.
            val now=elapsed()
            val remaining=gate.millisUntilExpiry(ticket)
            if(remaining==null || now<0 || now>Long.MAX_VALUE-remaining)return false
            val e=Entry(ticket,witness,head,now+remaining)
            entry=e;active=e;unboundTicket=null;starting=null;update()
            val r=port.register(ChatCameraRegistryKeys.allocate()){ok->result(e,ok)}
            if(active!==e){release(r);update();return false}
            e.registration=r
            val target=gate.claimLaunch(ticket,eligible=headAllowed(e,head))
            if(target==null){remove(e,discard=true);return false}
            e.phase=ChatCameraSelectionPhase.LAUNCHED;update()
            r.launch(target.uri)
            // A fake or immediate registry result may already have advanced
            // or closed this entry. Never overwrite its observed phase.
            launched=true
            return true
        }catch(e:CancellationException){failed=true;throw e}
        catch(_:Exception){failed=true;return false}
        finally{
            main()
            if(starting===launchRequest)starting=null
            try{
                if(!launched){
                    unboundTicket?.let(gate::cancel)
                    entry?.let{remove(it,discard=true,failed=true)}
                    // If allocation itself threw after an internal entry became
                    // visible, only closing the exact gate can retire it.
                    if(allocationAttempted && entry==null && unboundTicket==null && gate.pending){retired=true;gate.close()}
                }
            }finally{update(if(failed || (!launched && entry!=null))ChatCameraSelectionPhase.UNAVAILABLE else ChatCameraSelectionPhase.IDLE)}
        }
    }
    private fun result(e:Entry,ok:Boolean) {
        main()
        if(active!==e)return // exact old key/closure can never target replacement
        if(e.phase!=ChatCameraSelectionPhase.LAUNCHED || !current(e)){
            remove(e,discard=true,failed=true);return
        }
        val accepted=try{gate.receive(e.ticket,ok)}
        catch(c:CancellationException){remove(e,discard=true,failed=true);throw c}
        catch(_:Exception){remove(e,discard=true,failed=true);return}
        finally{if(!unregister(e)){remove(e,discard=true,failed=true)}}
        if(active!==e)return
        if(!accepted){remove(e,discard=true);return}
        e.phase=ChatCameraSelectionPhase.RETURNED;update()
    }

    /** Direct Activity lifecycle, not debounced Compose visibility. Only the
     * first dispatched external stop is expected. A new head AND fresh local
     * permit are mandatory on return after that stop. */
    fun background(){
        main();starting=null
        val e=active
        if(e!=null)e.newerHeadRequired=true
        gate.background()
        if(e!=null && !gate.pending)remove(e,discard=true)
        update()
    }
    fun tick() {
        main()
        if(retired){update();return}
        if(!routeCurrent()){close();return}
        val e=active
        if(e!=null && !e.witness.current()){close();return}
        gate.tick()
        if(e!=null && (!current(e) || (e.phase!=ChatCameraSelectionPhase.FINALIZING && !gate.pending)))remove(e,discard=true)
        update()
    }
    fun millisUntilExpiry():Long? {
        main();tick()
        val e=active ?:return null
        return (e.deadline-elapsed()).coerceAtLeast(0L)
    }
    fun cancel(){
        main();starting=null;active?.let{remove(it,discard=true)};update()
    }
    fun retryCleanup():Boolean {
        main()
        val r=residualRegistration
        if(r!=null){residualRegistration=null;release(r)}
        val cleaned=gate.retryCleanup() && residualRegistration==null
        update();return cleaned
    }
    fun close():Boolean {
        main()
        if(retired)return !held()
        retired=true;starting=null
        return try{active?.let{remove(it,discard=true)};gate.close() && residualRegistration==null}
        finally{update()}
    }

    /** Actual tested preparation port takes the exact created URI, immutable
     * work/head/route checks, and a wrapped local permit rechecking the
     * capture credential before AND after every original provider boundary.
     * publish is synchronous on Main, with explicit arbiter/attempt vacancy;
     * true transfers ownership of sanitized bytes. No send or media upload.
     */
    suspend fun prepareAndPublish(head:ChatCameraHeadAdmission,
        prepare:suspend (Uri,()->Boolean,ChatLocalAttachmentPermit)->Pair<String,ByteArray>,
        publish:(ByteArray)->Boolean):Boolean {
        main();tick()
        val e=active ?:return false
        if(e.phase!=ChatCameraSelectionPhase.RETURNED || !headAllowed(e,head))return false
        // Claim preparation before the first suspension to exclude concurrent
        // calls. Failure before IO retires the unknown returned output.
        val work=gate.prepare(e.ticket,eligible=true) ?:return false
        e.phase=ChatCameraSelectionPhase.PREPARING;update()
        var bytes:ByteArray?=null
        var transferred=false
        val permit={work.current() && current(e) && head.current()}
        val local=ChatLocalAttachmentPermit {
            permit() && e.witness.sameCredential() && permit() &&
                head.local.valid() && permit() && e.witness.sameCredential() && permit()
        }
        try{
            if(!headAllowed(e,head) || !local.valid() || active!==e)return false
            val prepared=prepare(work.target.uri,permit,local)
            bytes=prepared.second
            if(prepared.first!="image/jpeg" || prepared.second.size !in 1..ChatAttachmentLocalRead.JPEG_CAP)return false
            if(!headAllowed(e,head) || !local.valid() || active!==e)return false
            main()
            e.phase=ChatCameraSelectionPhase.FINALIZING;update()
            // finish retires Work and proves grant call + raw unlink.
            if(!gate.finish(work))return false
            // Work is now intentionally invalid. Final admission is independent
            // head/session/credential/visible/arbiter, not a stale Work permit.
            if(!headAllowed(e,head) || !admitted(e.witness,head) || active!==e || !headAllowed(e,head))return false
            main()
            if(!publish(prepared.second))return false
            transferred=true
            return true
        }catch(e:CancellationException){throw e}
        catch(_:Exception){return false}
        finally{
            main()
            if(!transferred)bytes?.fill(0)
            remove(e,discard=true);update()
        }
    }
}
