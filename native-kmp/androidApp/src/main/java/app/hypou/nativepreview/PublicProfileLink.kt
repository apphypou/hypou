package app.hypou.nativepreview

import app.hypou.bridge.HostMember
import app.hypou.explore.AndroidPublicProfileRead
import app.hypou.shared.Tab
import kotlinx.coroutines.CancellationException

/** Canonical public profile metadata only. No Intent filter, network, OAuth, or provider wiring.
 * Production /usuario is authenticated/onboarded; never reinterpret this as a public item. */
internal object PublicProfileLink {
    private const val prefix="https://app.hypou.app/usuario/"
    private val uuid=Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")
    fun id(raw:String?):String?=raw?.takeIf{it.startsWith(prefix)}?.substring(prefix.length)?.takeIf(uuid::matches)?.lowercase()
    fun delivery(raw:String?,sequence:Long):PublicProfileDelivery? =
        id(raw)?.takeIf{sequence>0}?.let{PublicProfileDelivery(sequence,it)}
}
internal data class PublicProfileDelivery(val sequence:Long,val id:String)
/** Guest is only a prompt to explicitly sign in; no stored pending profile, replay, or read. */
internal sealed interface PublicProfilePlan {
    data object Rejected:PublicProfilePlan
    data class SignInRequired(val delivery:PublicProfileDelivery):PublicProfilePlan
    class MemberRoute internal constructor(val journey:AndroidHostJourney,private val member:HostMember,
        private val route:Long,val subject:String,val own:Boolean):PublicProfilePlan {
        // Controller admission is one-use and Main-thread confined. Retry belongs to its existing reader.
        private var started=false
        private var read:AndroidPublicProfileRead?=null
        internal fun belongs(live:AndroidHostJourney):Boolean=live.member===member &&
            live.routeGeneration==route && !live.browseGuest && !live.onboardingFirstListing &&
            live.tab==if(own)Tab.PROFILE else Tab.EXPLORE
        fun open(holderCurrent:()->Boolean={true},liveJourney:()->AndroidHostJourney):Boolean {
            // First install this exact planned route. The holder lease also fences reentrant
            // disposal while the controller is synchronously publishing LOADING.
            val installed=try{liveJourney()}catch(e:CancellationException){throw e}catch(_:Exception){return false}
            if(started || installed!==journey || !belongs(installed) || !holderCurrent())return false
            started=true
            if(own)return holderCurrent()
            fun current()=holderCurrent() && belongs(liveJourney()) && holderCurrent()
            val admitted=member.explore.openAndroidPublicProfile(subject,::current)
            read=admitted
            if(admitted==null)return false
            fun retireAndRethrow(e:CancellationException):Nothing{
                try{retire()}finally{throw e}
            }
            val stillCurrent:Boolean=try{current()}
            catch(e:CancellationException){retireAndRethrow(e)}
            catch(_:Exception){false}
            if(!stillCurrent){retire();return false}
            return true
        }
        fun retire(){
            val exact=read;read=null
            exact?.let(member.explore::retireAndroidPublicProfile)
        }
    }
}
/** Renderer must call on its current journey after explicit profile admission, then explicitly
 * install result.journey before opening. No new member is granted by URI content. */
internal fun AndroidHostJourney.planPublicProfile(origin:HostMember?,route:Long,delivery:PublicProfileDelivery):PublicProfilePlan {
    val canonical=PublicProfileLink.id("https://app.hypou.app/usuario/"+delivery.id)
    if(delivery.sequence<=0 || canonical!=delivery.id || route!=routeGeneration || member!==origin)
        return PublicProfilePlan.Rejected
    if(member==null)return PublicProfilePlan.SignInRequired(delivery)
    val exact=member
    if(browseGuest || onboardingFirstListing)return PublicProfilePlan.Rejected
    val own=exact.userID==delivery.id
    val dest=if(own)Tab.PROFILE else Tab.EXPLORE
    val next=copy(routeGeneration=routeGeneration+1,trail=TabTrail.go(trail,dest),
        offer=null,chatConversation=null,chatTrade=null,profileCommerce=null,profileSavedDetail=null,
        onboardingFirstListing=false)
    return PublicProfilePlan.MemberRoute(next,exact,next.routeGeneration,delivery.id,own)
}
