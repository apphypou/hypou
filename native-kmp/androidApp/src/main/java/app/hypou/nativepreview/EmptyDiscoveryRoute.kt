package app.hypou.nativepreview

import android.content.Context
import android.content.ContextWrapper
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import app.hypou.bridge.HostMember
import app.hypou.shared.Tab

/** The host provides a CTA only on the same route that permits this navigation.
 * A retained proposal hint is not retired by a local form's Close. Keep the CTA
 * absent on that route until ordinary navigation retires the hint; the root nav
 * remains available. A chat incoming hint may remain after its local Back. */
internal fun AndroidHostJourney.exposesEmptyDiscovery(origin:HostMember,route:Long,source:Tab):Boolean =
    member===origin && routeGeneration==route && tab==source && source in setOf(Tab.CHAT,Tab.TRADES) &&
        !browseGuest && !onboardingFirstListing && profileCommerce==null && profileSavedDetail==null &&
        offer==null && chatTrade==null

/** Navigation-only boundary for the current verified-empty feature. No request,
 * profile, guest continuation, local draft or message mutation happens here. */
internal fun AndroidHostJourney.openConfirmedEmptyDiscovery(origin:HostMember,route:Long,source:Tab,
    memberCurrent:()->Boolean):AndroidHostJourney {
    if(!exposesEmptyDiscovery(origin,route,source) || !memberCurrent())return this
    return select(Tab.EXPLORE)
}

/** A stale tap cannot navigate while the actual Activity is no longer resumed.
 * Unwrap only the known bounded ContextWrapper chain; never guess visibility. */
internal fun emptyDiscoveryForeground(context:Context):Boolean {
    var cursor=context
    repeat(12){
        val owner=cursor as? LifecycleOwner
        if(owner!=null)return owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        val wrapper=cursor as? ContextWrapper ?:return false
        val next=wrapper.baseContext ?:return false
        if(next===cursor)return false
        cursor=next
    }
    return false
}
