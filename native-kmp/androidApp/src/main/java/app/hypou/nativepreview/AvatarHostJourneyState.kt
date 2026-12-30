package app.hypou.nativepreview

import androidx.compose.runtime.mutableStateOf
import app.hypou.bridge.HostMember
import app.hypou.shared.Tab
import java.util.concurrent.atomic.AtomicReference
import kotlin.reflect.KProperty

/** Observe every existing host journey assignment without changing transitions,
 * equality or navigation. Only the atomic read ticket crosses into image IO. */
internal class AvatarHostJourneyState(initial:AndroidHostJourney) {
    private val state=mutableStateOf(initial)
    private class Ticket(val member:HostMember,val route:Long)
    private val profile=AtomicReference<Ticket?>(null)
    private var disposed=false // Main-only; disposal cannot be followed by re-admission.
    init{updateProfile(initial)}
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
    operator fun getValue(receiver:Any?,property:KProperty<*>):AndroidHostJourney=state.value
    operator fun setValue(receiver:Any?,property:KProperty<*>,value:AndroidHostJourney){
        updateProfile(value);state.value=value
    }
    fun capture(member:HostMember,route:Long):(() -> Boolean)?{
        val exact=profile.get()?.takeIf{it.member===member && it.route==route} ?:return null
        return {profile.get()===exact}
    }
    fun retire(){disposed=true;profile.set(null)}
}
