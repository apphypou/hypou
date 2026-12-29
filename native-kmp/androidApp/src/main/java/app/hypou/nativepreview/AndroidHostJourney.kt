package app.hypou.nativepreview

import app.hypou.bridge.HostMember
import app.hypou.bridge.ProposalTarget
import app.hypou.explore.ExploreAd
import app.hypou.shared.Tab

/**
 * Renderer-independent Android host state. Only a verified HostGraph result may install a member.
 * A callback's captured member is an object-identity fence, not merely an account ID.
 * All transitions are Main-thread confined. Nothing here is saved in the Activity Bundle.
 */
internal data class AndroidHostJourney(
    val member:HostMember?=null,
    val generation:Long=0L,
    val routeGeneration:Long=0L,
    val trail:String=TabTrail.initial(Tab.PROFILE),
    val browseGuest:Boolean=false,
    val guestDelivery:PublicItemDelivery?=null,
    val offer:ProposalTarget?=null,
    val error:String?=null
) {
    val tab:Tab get()=TabTrail.selected(trail)

    fun clear(error:String?=null):AndroidHostJourney {
        member?.close()
        return AndroidHostJourney(generation=generation+1,routeGeneration=routeGeneration+1,error=error)
    }
    /** Explicit logout or replacement hint closes private views immediately.
     * A hint does not itself prove the identity or grant member content. */
    fun beginRefresh(hint:String?):AndroidHostJourney {
        val currentMember=member
        val reset=if(currentMember!=null && !currentMember.userID.equals(hint,true)) clear() else this
        return reset.copy(generation=reset.generation+1)
    }
    fun finishRefresh(ticket:Long,next:HostMember?):AndroidHostJourney {
        if(ticket!=generation) {
            // The candidate belongs to an obsolete verification; never retire the current object.
            if(next!==member)next?.close()
            return this
        }
        val old=member
        if(old!=null && next!=null && old.userID==next.userID) {
            if(next!==old)next.close()
            return this
        }
        old?.close()
        return AndroidHostJourney(member=next,generation=generation,routeGeneration=routeGeneration+1,trail=TabTrail.initial(if(next==null)Tab.PROFILE else Tab.EXPLORE))
    }
    fun failRefresh(ticket:Long):AndroidHostJourney =
        if(ticket==generation)clear("Não foi possível restaurar a sessão.") else this

    fun select(destination:Tab)=if(member==null || destination==tab)this else copy(
        routeGeneration=routeGeneration+1,trail=TabTrail.go(trail,destination),offer=offer.takeIf { destination==Tab.TRADES })
    fun back():AndroidHostJourney=TabTrail.previous(trail)?.let { copy(routeGeneration=routeGeneration+1,trail=it,offer=null) } ?: this
    /** The feature's scoped offer read is necessary but not sufficient: still the same member
     * and the exact originating route generation when the async callback reaches the host. */
    fun chooseOffer(origin:HostMember,route:Long,ad:ExploreAd):AndroidHostJourney {
        if(member!==origin || tab!=Tab.EXPLORE || route!=routeGeneration)return this
        val target=origin.proposalFor(ad) ?:return this
        return copy(routeGeneration=routeGeneration+1,offer=target,trail=TabTrail.go(trail,Tab.TRADES))
    }
    fun enterGuest()=if(member==null)copy(routeGeneration=routeGeneration+1,browseGuest=true) else this
    fun leaveGuest()=copy(routeGeneration=routeGeneration+1,browseGuest=false,guestDelivery=null)
    fun consumeGuest(delivery:PublicItemDelivery)=if(member==null && browseGuest && guestDelivery==delivery)copy(guestDelivery=null) else this
    fun receive(delivery:PublicItemDelivery):AndroidHostJourney {
        val current=member
        return if(current!=null) {
            current.explore.openSharedListing(delivery.id)
            copy(routeGeneration=routeGeneration+1,offer=null,trail=TabTrail.go(trail,Tab.EXPLORE))
        } else copy(routeGeneration=routeGeneration+1,browseGuest=true,guestDelivery=delivery)
    }
}
