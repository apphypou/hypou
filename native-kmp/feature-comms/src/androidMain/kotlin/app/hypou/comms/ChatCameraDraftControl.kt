package app.hypou.comms

import android.content.Context
import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.os.Looper
import java.util.concurrent.atomic.AtomicBoolean
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Null by default at FilePicker. The only configured tests inject a synthetic
 * registry and direct lifecycle fixture. No actual Activity, camera, microphone
 * or external permission is launched by configuring a pane. A future platform
 * host must supply a reviewed exact-Activity lifecycle binding. */
internal class ChatCameraUiInput(
    val port: ChatCameraLaunchPort,
    val lifecycle: ChatCameraUiLifecycle,
    val witness: ChatCameraCaptureWitness?,
    val head: ChatCameraHeadAdmission?,
    val terminallyClosed: Boolean = false
)
internal interface ChatCameraUiLifecycle {
    fun bind(onStop:()->Unit,onDestroy:()->Unit): ()->Unit
}

/** Future exact-Activity lifecycle binding. Constructing this object does not
 * register callbacks, request permission or launch an Activity. On disposal
 * its listener becomes inert even if platform unregistration throws. The
 * current isolated caller injects a fake lifecycle instead. */
internal class AndroidChatCaptureLifecycle(private val activity:Activity):ChatCameraUiLifecycle {
    override fun bind(onStop:()->Unit,onDestroy:()->Unit):()->Unit {
        check(Looper.myLooper()===Looper.getMainLooper())
        check(!activity.isDestroyed && !activity.isFinishing)
        val active=AtomicBoolean(true)
        val observer=object:Application.ActivityLifecycleCallbacks{
            override fun onActivityStopped(a:Activity){if(a===activity && active.get())onStop()}
            override fun onActivityDestroyed(a:Activity){if(a===activity && active.compareAndSet(true,false))onDestroy()}
            override fun onActivityCreated(a:Activity,b:Bundle?){}
            override fun onActivityStarted(a:Activity){}
            override fun onActivityResumed(a:Activity){}
            override fun onActivityPaused(a:Activity){}
            override fun onActivitySaveInstanceState(a:Activity,b:Bundle){}
        }
        try {activity.application.registerActivityLifecycleCallbacks(observer)}
        catch(e:Exception){active.set(false);throw e}
        return {
            active.set(false)
            activity.application.unregisterActivityLifecycleCallbacks(observer)
        }
    }
}

/** A single arbiter, not one per replacement form. All configured panes use
 * the exact same exclusion domain. Actual voice registration is intentionally
 * held until its cleanup adapter can participate in this domain. */
internal object ChatConfiguredLocalCapture {
    val arbiter=ChatCaptureArbiter()
}

/** Main-only exact form coordinator; a new explicit attempt gets a new
 * coordinator and registry key. Cleanup of an old permit cannot touch any
 * replacement. A held cleanup retains the process arbiter's exact closure. */
internal class ChatCameraDraftControl(
    private val context: Context,
    private val port: ChatCameraLaunchPort,
    private val arbiter: ChatCaptureArbiter,
    private val form: ChatCaptureArbiter.Scope,
    private val formCurrent:()->Boolean,
    private val visible:()->Boolean,
    private val elapsed:()->Long={SystemClock.elapsedRealtime()}
) {
    internal class Attempt(val camera:ChatCameraSelectionCoordinator,val permit:ChatCaptureArbiter.Permit)
    var attempt by mutableStateOf<Attempt?>(null)
        private set
    val occupied get()=attempt!=null

    /** Install exact cleanup before allocation. Never claim by a mutable global
     * current recorder or URI. */
    suspend fun begin(eligible:Boolean,witness:ChatCameraCaptureWitness,head:ChatCameraHeadAdmission):Boolean {
        if(!eligible || occupied || !formCurrent() || !visible())return false
        val camera=ChatCameraSelectionCoordinator(
            ChatCameraCaptureGate(formCurrent,elapsed,ChatCameraOutputStore(context)::allocate),port,formCurrent,visible,elapsed)
        val p=arbiter.claim(form,ChatCaptureArbiter.Kind.CAMERA){
            camera.close() || camera.retryCleanup()
        } ?: return false
        val a=Attempt(camera,p)
        attempt=a
        var launched=false
        try{
            if(!arbiter.isCurrent(p) || !formCurrent())return false
            launched=camera.begin(eligible,witness,head)
            return launched
        }finally{if(!launched)release(a)}
    }
    private fun release(a:Attempt):Boolean {
        val done=arbiter.finish(a.permit) || !arbiter.retains(a.permit)
        if(done && attempt===a)attempt=null
        return done
    }
    private fun closeIfFinished(a:Attempt) {
        val phase=a.camera.view.value.phase
        if(phase==ChatCameraSelectionPhase.IDLE || phase==ChatCameraSelectionPhase.UNAVAILABLE ||
            phase==ChatCameraSelectionPhase.RETIRED || phase==ChatCameraSelectionPhase.CLEANUP_HELD)release(a)
    }
    suspend fun prepare(head:ChatCameraHeadAdmission,publish:(ByteArray)->Boolean):Boolean {
        val a=attempt ?: return false
        if(!arbiter.isCurrent(a.permit) || !formCurrent())return false
        try {
            return a.camera.prepareAndPublish(head,
                {uri,current,local->prepareChatAttachmentFromUri(context,uri,current,local)}){bytes->
                    // The coordinator has just proved grant/raw deletion and
                    // exact capture credential in its main-thread final gate.
                    // Complete only this claim, then recheck the same form/head.
                    if(attempt!==a || !arbiter.isCurrent(a.permit) || !formCurrent() ||
                        !head.current() || !visible())false
                    else release(a) && formCurrent() && head.current() && visible() && publish(bytes)
                }
        }finally{closeIfFinished(a)}
    }
    fun background(){attempt?.let{it.camera.background();closeIfFinished(it)}}
    fun tick(){attempt?.let{it.camera.tick();closeIfFinished(it)}}
    fun cancel():Boolean=attempt?.let(::release) ?: true
}
