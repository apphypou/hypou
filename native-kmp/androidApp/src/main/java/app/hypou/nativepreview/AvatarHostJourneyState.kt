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
    private var directPublicProfile:PublicProfilePlan.MemberRoute?=null
    private var publicProfileSequence=0L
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
    operator fun setValue(receiver:Any?,property:KProperty<*>,value:AndroidHostJourney){publish(value)}
    private fun retirePublicProfile(exact:PublicProfilePlan.MemberRoute){
        if(directPublicProfile===exact){
            directPublicProfile=null
            exact.retire()
        }
    }
    /** All journey assignments retire the exact old direct read before another route is visible. */
    private fun publish(next:AndroidHostJourney):Boolean{
        if(disposed)return false
        val before=state.value
        directPublicProfile?.takeIf{!it.belongs(next)}?.let(::retirePublicProfile)
        // Do not overwrite a newer route if retiring an observer reentered the host.
        if(disposed || state.value!==before)return false
        updateProfile(next);updateListingVideo(next);state.value=next
        return true
    }
    /** Explicit internal tap only: canonical public identity, no URL intent or pending replay. */
    fun openInternalPublicProfile(origin:HostMember?,route:Long,subject:String):PublicProfilePlan{
        val before=state.value
        if(disposed || route!=before.routeGeneration || origin!==before.member ||
            publicProfileSequence==Long.MAX_VALUE)return PublicProfilePlan.Rejected
        val delivery=PublicProfileLink.delivery("https://app.hypou.app/usuario/"+subject,++publicProfileSequence)
            ?:return PublicProfilePlan.Rejected
        val plan=before.planPublicProfile(origin,route,delivery)
        if(plan !is PublicProfilePlan.MemberRoute)return plan
        if(!publish(plan.journey) || disposed || state.value!==plan.journey)return PublicProfilePlan.Rejected
        if(!plan.own)directPublicProfile=plan
        fun admitted()=!disposed && plan.belongs(state.value) &&
            (plan.own || directPublicProfile===plan)
        var accepted=false
        try{
            val opened=plan.open(::admitted){state.value}
            accepted=opened && admitted()
            return if(accepted)plan else PublicProfilePlan.Rejected
        }finally{
            // A read may have completed synchronously after a reentrant retirement.
            // Release this exact plan even if its holder slot has already been replaced.
            if(!accepted){
                if(directPublicProfile===plan)directPublicProfile=null
                plan.retire()
                if(!disposed && !plan.own && state.value===plan.journey)
                    publish(plan.journey.copy(routeGeneration=plan.journey.routeGeneration+1))
            }
        }
    }
    fun closeInternalPublicProfile(origin:HostMember,route:Long):Boolean{
        val current=state.value
        val exact=directPublicProfile ?:return false
        if(disposed || current.member!==origin || current.routeGeneration!=route || !exact.belongs(current))return false
        return publish(current.copy(routeGeneration=current.routeGeneration+1))
    }
    fun capture(member:HostMember,route:Long):(() -> Boolean)?{
        val exact=profile.get()?.takeIf{it.member===member && it.route==route} ?:return null
        return {profile.get()===exact}
    }
    fun retire(){disposed=true;directPublicProfile?.let(::retirePublicProfile);profile.set(null);listingVideo.getAndSet(null)?.lifetime?.retire()}
}
