package app.hypou.nativepreview

import android.content.Context
import android.content.ContextWrapper
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import app.hypou.bridge.HostMember
import app.hypou.bridge.InstalledHost
import app.hypou.market.AndroidListingVideoStatusAccess
import app.hypou.market.AndroidMarketSession
import app.hypou.market.ListingVideoLocalCredentialWitness
import java.util.concurrent.atomic.AtomicBoolean

/** Main owns admission and retirement; the exact process-local validity bit may
 * also be checked at a guarded request boundary. Never rearm an old ticket.
 */
internal class ListingVideoRetirementTicket {
    private val live=AtomicBoolean(true)
    private val listeners=mutableMapOf<Any,()->Unit>()
    fun current()=live.get()
    fun observeRetirement(callback:()->Unit):()->Unit {
        if(!current() || listeners.size>=4){callback();return {}}
        val identity=Any();listeners[identity]=callback
        return {listeners.remove(identity)}
    }
    fun retire(){
        if(!live.compareAndSet(true,false))return
        val callbacks=listeners.values.toList();listeners.clear()
        callbacks.forEach{runCatching{it()}}
    }
}
internal class HostListingVideoRouteTicket(val member:HostMember,val route:Long,val kind:String) {
    val lifetime=ListingVideoRetirementTicket()
}
private fun componentActivity(context:Context):ComponentActivity?=when(context){
    is ComponentActivity->context
    is ContextWrapper->if(context.baseContext===context)null else componentActivity(context.baseContext)
    else->null
}
@Composable private fun foregroundListingVideoTicket(activity:ComponentActivity):ListingVideoRetirementTicket? {
    var ticket by remember(activity){mutableStateOf<ListingVideoRetirementTicket?>(null)}
    DisposableEffect(activity){
        fun retire(){ticket?.retire();ticket=null}
        fun reconcile(){
            if(activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
                !activity.isFinishing && !activity.isDestroyed && activity.hasWindowFocus()){
                if(ticket==null)ticket=ListingVideoRetirementTicket()
            }else retire()
        }
        val lifecycle=LifecycleEventObserver{_,event->
            when(event){
                Lifecycle.Event.ON_PAUSE,Lifecycle.Event.ON_STOP,Lifecycle.Event.ON_DESTROY->retire()
                else->reconcile()
            }
        }
        val view=activity.window.decorView
        val observer=view.viewTreeObserver
        val focus=ViewTreeObserver.OnWindowFocusChangeListener{hasFocus->if(hasFocus)reconcile() else retire()}
        activity.lifecycle.addObserver(lifecycle);observer.addOnWindowFocusChangeListener(focus)
        reconcile()
        onDispose{
            retire();activity.lifecycle.removeObserver(lifecycle)
            if(observer.isAlive)observer.removeOnWindowFocusChangeListener(focus)
            else if(view.viewTreeObserver.isAlive)view.viewTreeObserver.removeOnWindowFocusChangeListener(focus)
        }
    }
    return ticket
}

/**
 * Separate, fixture-only read port until a real non-refresh credential capture
 * and exact bound transport are independently proven. The current HostMember
 * API retrieves credentials through AccountService.active(), which may refresh.
 * Do not substitute that API here or create a port merely because staging is on.
 */
internal class ListingVideoHostReadPort(
    val member:HostMember,val route:HostListingVideoRouteTicket,val epoch:Any,
    val api:app.hypou.shared.ApiTransport,
    val credentialWitness:suspend ()->ListingVideoLocalCredentialWitness?,
)

/** Actual AuthenticatedHost passes no read port, so this remains held even when
 * an operator opts in. Only a separately reviewed non-refresh port may eventually
 * wire this route; all current synthetic tests use in-memory read authority.
 */
@Composable internal fun rememberListingVideoHostAccess(
    installation:InstalledHost,member:HostMember,route:HostListingVideoRouteTicket?,market:AndroidMarketSession,
    verifiedLocalReadPort:ListingVideoHostReadPort?=null,
):AndroidListingVideoStatusAccess? {
    if(!BuildConfig.DEBUG || !BuildConfig.HYPOU_STAGING_ENABLED || !BuildConfig.HYPOU_ANDROID_LISTING_VIDEO_STATUS ||
        route==null || route.member!==member)return null
    val port=verifiedLocalReadPort ?:return null
    if(port.member!==member || port.route!==route)return null
    val revisions=installation.androidListingVideoCredentialRevision ?:return null
    val activity=componentActivity(LocalContext.current) ?:return null
    val foreground=foregroundListingVideoTicket(activity)
    val epoch by revisions.collectAsState()
    val access=remember(member,route,foreground,epoch,market,port){
        val witness=epoch
        val screen=foreground
        if(witness==null || port.epoch!==witness || screen==null || !route.lifetime.current() || !screen.current())null
        else {
            fun active()=route.lifetime.current() && screen.current() && revisions.value===witness
            AndroidListingVideoStatusAccess(market.service,member.userID,member.config.origin,port.api,
                isCurrent=::active,credentialWitness=port.credentialWitness,explicitStagingOptIn=true)
        }
    }
    DisposableEffect(access,route,foreground){
        val stopRoute=access?.let{route.lifetime.observeRetirement(it::retire)}
        val stopForeground=access?.let{foreground?.observeRetirement(it::retire)}
        onDispose{stopRoute?.invoke();stopForeground?.invoke();access?.retire()}
    }
    return access
}
