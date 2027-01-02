package app.hypou.nativepreview

import android.content.Context
import android.content.ContextWrapper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import app.hypou.bridge.HostGraph
import app.hypou.bridge.HostMember
import app.hypou.bridge.InactiveSession
import app.hypou.comms.GlobalIncomingCallAlert
import app.hypou.comms.createGlobalIncomingCallAlertController
import app.hypou.shared.Tab

/** Optional injected read capability; the real Android entry does not construct one.
 * Only the source-proved synthetic host may inject it for now. No provider, socket,
 * background delivery, polling or call acceptance is configured by this marker. */
internal class HostGlobalIncomingReadCapability(initiallyEnabled:Boolean=false,val refreshSignal:State<Long>){
    var ticket by mutableStateOf<Any?>(if(initiallyEnabled)Any() else null)
        private set
    /** Explicit revoke before removing/replacing this capability. A coalesced
     * disable/enable creates a fresh lease, never rearming old callbacks. */
    fun setEnabled(enabled:Boolean){if(enabled){if(ticket==null)ticket=Any()}else ticket=null}
    fun current(exact:Any):Boolean=ticket===exact
}

private fun incomingActivity(context:Context):ComponentActivity? = when(context){
    is ComponentActivity->context
    is ContextWrapper->if(context.baseContext===context)null else incomingActivity(context.baseContext)
    else->null
}

/** UI actor; a resumed generation cannot rearm after pause or disposal. */
private class IncomingForegroundLease(resumed:Boolean){
    private var closed=false
    var ticket by mutableStateOf<Any?>(if(resumed)Any() else null)
        private set
    fun resume(){if(!closed && ticket==null)ticket=Any()}
    fun pause(){ticket=null}
    fun close(){closed=true;pause()}
    fun current(exact:Any):Boolean=!closed && ticket===exact
}

/** Exact expected member/generation/foreground identity lives inside the lease,
 * while callbacks read a live host snapshot. Stable-equal Compose capture reuse
 * cannot turn an earlier owner or foreground generation into a fresh one. */
private class HostIncomingAlertLease(
    private val graph:HostGraph,private val member:HostMember,private val generation:Long,
    private val activity:ComponentActivity,private val foregroundLease:IncomingForegroundLease,
    private val foregroundTicket:Any,private val capability:HostGlobalIncomingReadCapability,private val capabilityTicket:Any,
    private val currentCapability:()->HostGlobalIncomingReadCapability?,
    private val currentJourney:()->AndroidHostJourney,private val routeEligible:()->Boolean
) {
    private val owner=member.userID
    fun ownerCurrent():Boolean {
        val now=currentJourney()
        return now.member===member && now.generation==generation &&
            graph.isCurrentCallReadMember(member,owner)
    }
    fun foreground():Boolean=foregroundLease.current(foregroundTicket) &&
        activity.lifecycle.currentState==Lifecycle.State.RESUMED && !activity.isFinishing && !activity.isDestroyed
    fun enabled():Boolean=currentCapability()===capability && capability.current(capabilityTicket) && routeEligible()
    fun admitted():Boolean=enabled() && ownerCurrent() && foreground() && enabled()
    suspend fun verify(){
        if(!admitted())throw InactiveSession()
        member.requireCallMember(owner)
        if(!admitted())throw InactiveSession()
    }
    fun routeCurrent(route:Long,tab:Tab):Boolean {
        if(!admitted())return false
        val now=currentJourney()
        return now.routeGeneration==route && now.tab==tab
    }
    fun inspect(thread:String,route:Long,tab:Tab):Pair<AndroidHostJourney,AndroidHostJourney>? {
        if(!routeCurrent(route,tab))return null
        val before=currentJourney()
        val next=before.openIncomingCallConversation(member,generation,route,thread)
        if(next===before || !routeCurrent(route,tab) || currentJourney()!==before)return null
        return before to next
    }
}

/** Regular four-tab host surface only. Default null returns the exact existing
 * content directly, without creating a controller, lifecycle observer or layout.
 * Explicit inspect routes a canonical conversation hint; Comms independently
 * authorizes the existing thread. There is no accept/decline or media action. */
@Composable internal fun HostGlobalIncomingCallRoot(
    graph:HostGraph,member:HostMember?,capability:HostGlobalIncomingReadCapability?,
    currentJourney:()->AndroidHostJourney,routeEligible:()->Boolean,
    onJourney:(AndroidHostJourney,AndroidHostJourney)->Unit,
    content:@Composable ()->Unit
) {
    if(capability==null || member==null){content();return}
    val context=LocalContext.current
    val activity=remember(context){incomingActivity(context)}
    if(activity==null){content();return}
    // Only live suppliers are refreshed; expected identity in old leases is immutable.
    val latestJourney by rememberUpdatedState(currentJourney)
    val latestCapability by rememberUpdatedState(capability)
    val latestEligible by rememberUpdatedState(routeEligible)
    val latestCommit by rememberUpdatedState(onJourney)
    val foregroundLease=remember(activity,member,capability){
        IncomingForegroundLease(activity.lifecycle.currentState==Lifecycle.State.RESUMED)
    }
    DisposableEffect(activity,foregroundLease){
        val observer=LifecycleEventObserver{_,event->
            when(event){
                Lifecycle.Event.ON_RESUME->foregroundLease.resume()
                Lifecycle.Event.ON_PAUSE,Lifecycle.Event.ON_STOP->foregroundLease.pause()
                Lifecycle.Event.ON_DESTROY->foregroundLease.close()
                else->Unit
            }
        }
        activity.lifecycle.addObserver(observer)
        if(activity.lifecycle.currentState==Lifecycle.State.RESUMED)foregroundLease.resume() else foregroundLease.pause()
        onDispose{foregroundLease.close();activity.lifecycle.removeObserver(observer)}
    }
    val ticket=foregroundLease.ticket
    val enabledTicket=capability.ticket
    val generation=latestJourney().generation
    Column(Modifier.fillMaxSize()){
        if(ticket!=null && enabledTicket!=null){
            val exact=remember(graph,member,generation,activity,foregroundLease,ticket,capability,enabledTicket){
                HostIncomingAlertLease(graph,member,generation,activity,foregroundLease,ticket,capability,enabledTicket,
                    {latestCapability},{latestJourney()},{latestEligible()})
            }
            val controller=remember(exact){
                createGlobalIncomingCallAlertController(member.userID,member.api,exact::verify,
                    exact::ownerCurrent,exact::foreground,exact::enabled)
            }
            DisposableEffect(controller){onDispose{controller.close()}}
            val rendered=latestJourney()
            val route=rendered.routeGeneration;val tab=rendered.tab
            key(controller){GlobalIncomingCallAlert(controller,enabled=exact.admitted(),foreground=exact.foreground(),
                refreshSignal=capability.refreshSignal.value,onInspectConversation={thread->
                    exact.inspect(thread,route,tab)?.let{(before,next)->
                        if(exact.routeCurrent(route,tab) && latestJourney()===before)latestCommit(before,next)
                    }
                },presentationRoute=route,gestureCurrent={exact.routeCurrent(route,tab)})}
        }
        Box(Modifier.weight(1f).fillMaxWidth()){content()}
    }
}
