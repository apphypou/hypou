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
import app.hypou.bridge.readBoundListingVideoMetadata
import app.hypou.market.AndroidListingVideoStatusAccess
import app.hypou.market.AndroidMarketSession
import app.hypou.market.MarketRepository
import app.hypou.market.ListingVideoBoundReadPort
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
 * Dormant typed host port. Binds one actual InstalledHost, member object,
 * exact route ticket and observed epoch. The private account method owns all
 * credential capture; this port never uses generic member requests or receives
 * bearer material. Construction is local and does not dispatch.
 */
internal class ListingVideoHostReadPort private constructor(
    val installation:InstalledHost,val member:HostMember,val route:HostListingVideoRouteTicket,val epoch:Any,
) {
    suspend fun read(item:String,stillCurrent:()->Boolean)=installation.readBoundListingVideoMetadata(
        member,item,epoch){route.lifetime.current() && stillCurrent()}
    companion object {
        fun bind(installation:InstalledHost,member:HostMember,route:HostListingVideoRouteTicket):ListingVideoHostReadPort? {
            if(route.member!==member || !route.lifetime.current() ||
                member.config!==installation.graph.config ||
                !installation.graph.isCurrentAvatarReadMember(member,member.userID))return null
            val revisions=installation.androidListingVideoCredentialRevision ?:return null
            val epoch=revisions.value ?:return null
            if(!route.lifetime.current() || revisions.value!==epoch ||
                !installation.graph.isCurrentAvatarReadMember(member,member.userID))return null
            return ListingVideoHostReadPort(installation,member,route,epoch)
        }
    }
}

/** Actual AuthenticatedHost passes no read port, so this remains held even when
 * an operator opts in. The typed bridge binding is available for later isolated
 * proof; no real caller or activation is configured here.
 */
@Composable internal fun rememberListingVideoHostAccess(
    installation:InstalledHost,member:HostMember,route:HostListingVideoRouteTicket?,market:AndroidMarketSession,
    verifiedLocalReadPort:ListingVideoHostReadPort?=null,
):AndroidListingVideoStatusAccess? {
    if(!BuildConfig.DEBUG || !BuildConfig.HYPOU_STAGING_ENABLED || !BuildConfig.HYPOU_ANDROID_LISTING_VIDEO_STATUS ||
        route==null || route.member!==member)return null
    val port=verifiedLocalReadPort ?:return null
    return rememberListingVideoBoundAccess(installation,member,route,market.service,port)
}

/** Exact typed rendering shared by the compile-time guarded wrapper above and
 * Android instrumentation's synthetic-only fixture. No new production caller.
 * The production entry point remains default-null and checks all BuildConfig
 * flags before reaching this helper.
 */
@Composable internal fun rememberListingVideoBoundAccess(
    installation:InstalledHost,member:HostMember,route:HostListingVideoRouteTicket,
    repository:MarketRepository,port:ListingVideoHostReadPort,
):AndroidListingVideoStatusAccess? {
    if(!BuildConfig.DEBUG)return null
    if(port.installation!==installation || port.member!==member || port.route!==route)return null
    val revisions=installation.androidListingVideoCredentialRevision ?:return null
    val activity=componentActivity(LocalContext.current) ?:return null
    val foreground=foregroundListingVideoTicket(activity)
    val epoch by revisions.collectAsState()
    val access=remember(member,route,foreground,epoch,repository,port){
        val witness=epoch
        val screen=foreground
        if(witness==null || port.epoch!==witness || screen==null || !route.lifetime.current() || !screen.current())null
        else {
            fun active()=route.lifetime.current() && screen.current() && revisions.value===witness &&
                installation.graph.isCurrentAvatarReadMember(member,member.userID)
            AndroidListingVideoStatusAccess.bounded(repository,member.userID,member.config.origin,
                ListingVideoBoundReadPort(port::read),isCurrent=::active,explicitStagingOptIn=true)
        }
    }
    DisposableEffect(access,route,foreground){
        val stopRoute=access?.let{route.lifetime.observeRetirement(it::retire)}
        val stopForeground=access?.let{foreground?.observeRetirement(it::retire)}
        onDispose{stopRoute?.invoke();stopForeground?.invoke();access?.retire()}
    }
    return access
}
