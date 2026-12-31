package app.hypou.nativepreview

import androidx.compose.runtime.mutableStateOf
import app.hypou.bridge.HostMember
import app.hypou.account.ProfileCommerceDestination
import app.hypou.shared.Tab
import java.util.concurrent.atomic.AtomicReference
import kotlin.reflect.KProperty

/** Observe every existing host journey assignment without changing transitions,
 * equality or navigation. Only the atomic read ticket crosses into image IO. */
internal class AvatarHostJourneyState(initial:AndroidHostJourney,private val listingVideoEnabled:Boolean=false) {
    private val state=mutableStateOf(initial)
    private class Ticket(val member:HostMember,val route:Long)
    private val profile=AtomicReference<Ticket?>(null)
    private val listingVideo=AtomicReference<HostListingVideoRouteTicket?>(null)
    private var disposed=false // Main-only; disposal cannot be followed by re-admission.
    init{updateProfile(initial);updateListingVideo(initial)}
    private fun updateProfile(next:AndroidHostJourney){
        val member=next.member
        val eligible=!disposed && member!=null && next.tab==Tab.PROFILE && !next.browseGuest &&
            next.profileCommerce==null && next.profileSavedDetail==null && !next.onboardingFirstListing &&
            next.offer==null && next.chatConversation==null && next.chatTrade==null
        val old=profile.get()
        val ticket=if(!eligible)null
            else if(old?.member===member && old?.route==next.routeGeneration)old
            else Ticket(checkNotNull(member),next.routeGeneration)
        // Retire the previous read ticket synchronously before publishing the UI state.
        profile.set(ticket)
    }
    private fun updateListingVideo(next:AndroidHostJourney){
        val member=next.member
        val common=listingVideoEnabled && !disposed && member!=null && !next.browseGuest && !next.onboardingFirstListing &&
            next.profileSavedDetail==null && next.offer==null && next.chatConversation==null && next.chatTrade==null
        val kind=when{
            common && next.tab==Tab.TRADES && next.profileCommerce==null->"TRADES"
            common && next.tab==Tab.PROFILE && next.profileCommerce==ProfileCommerceDestination.ITEMS->"PROFILE_ITEMS"
            else->null
        }
        val old=listingVideo.get()
        val ticket=if(kind==null)null
            else if(old!=null && old.member===member && old.route==next.routeGeneration && old.kind==kind)old
            else HostListingVideoRouteTicket(checkNotNull(member),next.routeGeneration,kind)
        if(old!==ticket){old?.lifetime?.retire();listingVideo.set(ticket)}
    }
    fun captureListingVideo(member:HostMember,route:Long):HostListingVideoRouteTicket? =
        listingVideo.get()?.takeIf{it.member===member && it.route==route && it.lifetime.current()}
    operator fun getValue(receiver:Any?,property:KProperty<*>):AndroidHostJourney=state.value
    operator fun setValue(receiver:Any?,property:KProperty<*>,value:AndroidHostJourney){
        updateProfile(value);updateListingVideo(value);state.value=value
    }
    fun capture(member:HostMember,route:Long):(() -> Boolean)?{
        val exact=profile.get()?.takeIf{it.member===member && it.route==route} ?:return null
        return {profile.get()===exact}
    }
    fun retire(){disposed=true;profile.set(null);listingVideo.getAndSet(null)?.lifetime?.retire()}
}
