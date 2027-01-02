package app.hypou.nativepreview

import app.hypou.account.GuestAuthContinuation
import app.hypou.account.PendingPublicItemAuth
import app.hypou.account.ProfileCommerceDestination
import app.hypou.account.AndroidOnboardingChoice
import app.hypou.bridge.HostMember
import app.hypou.market.MarketConversationRoute
import app.hypou.market.MarketChatTradeRoute
import app.hypou.market.MarketOfferLifecycle
import app.hypou.market.MarketProposalContext
import app.hypou.bridge.ProposalTarget
import app.hypou.explore.ExploreAd
import app.hypou.explore.ExploreSurface
import app.hypou.explore.ProfileSavedListingReceipt
import app.hypou.shared.Tab

/**
 * Renderer-independent Android host state. Only a verified HostGraph result may install a member.
 * A callback's captured member is an object-identity fence, not merely an account ID.
 * All transitions are Main-thread confined. Nothing here is saved in the Activity Bundle.
 */
internal data class PendingProposalReminder(val target:ProposalTarget,val attempted:Boolean=false)

internal data class AndroidHostJourney(
    val member:HostMember?=null,
    val generation:Long=0L,
    val routeGeneration:Long=0L,
    // Separate account surface epoch: ordinary anonymous restore/onboarding invalidations
    // don't retire its callback, but switching to guest/member/new account surface does.
    val accountEntryGeneration:Long=0L,
    val trail:String=TabTrail.initial(Tab.PROFILE),
    val browseGuest:Boolean=false,
    val guestDelivery:PublicItemDelivery?=null,
    val offer:ProposalTarget?=null,
    val chatConversation:String?=null,
    val chatTrade:MarketChatTradeRoute?=null,
    val onboardingFirstListing:Boolean=false,
    val profileCommerce:ProfileCommerceDestination?=null,
    val profileSavedDetail:String?=null,
    val pendingReminder:PendingProposalReminder?=null,
    val error:String?=null,
    private val incomingCallRouteGeneration:Long?=null
) {
    val tab:Tab get()=TabTrail.selected(trail)
    val incomingCallRouteSignal:Long? get()=incomingCallRouteGeneration?.takeIf{it==routeGeneration && tab==Tab.CHAT && chatConversation!=null}

    fun clear(error:String?=null):AndroidHostJourney {
        member?.close()
        return AndroidHostJourney(generation=generation+1,routeGeneration=routeGeneration+1,
            accountEntryGeneration=accountEntryGeneration+if(member!=null || browseGuest)1 else 0,error=error)
    }
    /** Guest has its own anonymous reader, no member lease. A late canceled auth install
     * can invalidate the graph without undoing the user's guest navigation or public link. */
    fun graphInvalidated():AndroidHostJourney =
        if(member==null && browseGuest)this else clear()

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
        return AndroidHostJourney(member=next,generation=generation,routeGeneration=routeGeneration+1,
            accountEntryGeneration=accountEntryGeneration+if(next!=null || browseGuest)1 else 0,
            trail=TabTrail.initial(if(next==null)Tab.PROFILE else Tab.EXPLORE))
    }
    fun failRefresh(ticket:Long):AndroidHostJourney =
        if(ticket==generation)clear("Não foi possível restaurar a sessão.") else this

    fun select(destination:Tab):AndroidHostJourney {
        if(member==null || destination==tab)return this
        // A Chat-origin contract returns to its exact prior thread; an Explore-origin
        // notice has no Chat return target, so direct tab selection opens the inbox.
        if(tab==Tab.TRADES && chatTrade!=null && destination==Tab.CHAT &&
            TabTrail.previous(trail)?.let{TabTrail.selected(it)}==Tab.CHAT)return back()
        return copy(routeGeneration=routeGeneration+1,trail=TabTrail.go(trail,destination),
            offer=offer.takeIf{destination==Tab.TRADES},chatConversation=null,chatTrade=null,profileCommerce=null,profileSavedDetail=null,onboardingFirstListing=false)
    }
    fun back():AndroidHostJourney {
        if(onboardingFirstListing)return copy(routeGeneration=routeGeneration+1,onboardingFirstListing=false)
        if(profileCommerce!=null)return copy(routeGeneration=routeGeneration+1,profileCommerce=null)
        if(profileSavedDetail!=null && member!=null && tab==Tab.EXPLORE)
            return closeProfileSavedDetail(member,routeGeneration)
        return TabTrail.previous(trail)?.let { previous->
            val returnThread=chatTrade?.conversation?.takeIf{tab==Tab.TRADES && TabTrail.selected(previous)==Tab.CHAT}
            copy(routeGeneration=routeGeneration+1,trail=previous,offer=null,chatConversation=returnThread,chatTrade=null)
        } ?: this
    }
    /** An explicit onboarding choice is navigation only. A matching freshly
     * admitted HostMember, verification ticket and anonymous entry epoch
     * are required; a receipt never installs identity or creates an item. */
    fun openOnboardingFirstListing(origin:HostMember,ticket:Long,entry:Long,route:Long,owner:String,
        choice:AndroidOnboardingChoice):AndroidHostJourney {
        if(member!==origin || browseGuest || generation!=ticket || accountEntryGeneration!=entry+1 || route!=routeGeneration ||
            tab!=Tab.EXPLORE || owner!=origin.userID || choice!=AndroidOnboardingChoice.FIRST_LISTING ||
            onboardingFirstListing || profileCommerce!=null || profileSavedDetail!=null ||
            offer!=null || chatConversation!=null || chatTrade!=null)return this
        return copy(routeGeneration=routeGeneration+1,onboardingFirstListing=true)
    }
    fun closeOnboardingFirstListing(origin:HostMember,route:Long):AndroidHostJourney =
        if(member===origin && tab==Tab.EXPLORE && route==routeGeneration && onboardingFirstListing)back() else this
    /** Profile opens the same admitted member's Market session, without selecting
     * Trades or creating a new owner/session. Nothing is restored after logout. */
    fun openProfileCommerce(origin:HostMember,route:Long,owner:String,destination:ProfileCommerceDestination):AndroidHostJourney {
        if(member!==origin || browseGuest || tab!=Tab.PROFILE || route!=routeGeneration ||
            owner!=origin.userID || profileCommerce!=null || profileSavedDetail!=null ||
            offer!=null || chatConversation!=null || chatTrade!=null)return this
        return copy(routeGeneration=routeGeneration+1,profileCommerce=destination)
    }
    fun closeProfileCommerce(origin:HostMember,route:Long):AndroidHostJourney =
        if(member===origin && tab==Tab.PROFILE && route==routeGeneration && profileCommerce!=null)back() else this
    /** The Profile reader issues a receipt only for an explicit tap on its
     * exact current owner/route catalog. The ordinary Explore detail performs
     * a new authorized item read (this route does not assert freshness of the ad). */
    fun openProfileSavedItem(origin:HostMember,route:Long,receipt:ProfileSavedListingReceipt):AndroidHostJourney {
        if(member!==origin || browseGuest || tab!=Tab.PROFILE || route!=routeGeneration ||
            profileCommerce!=ProfileCommerceDestination.SAVED || profileSavedDetail!=null ||
            receipt.owner!=origin.userID || receipt.route!=route || !uuid.matches(receipt.itemID) ||
            offer!=null || chatConversation!=null || chatTrade!=null)return this
        if(!origin.explore.openSharedListing(receipt.itemID))return this
        return copy(routeGeneration=routeGeneration+1,profileCommerce=null,profileSavedDetail=receipt.itemID,
            trail=TabTrail.go(trail,Tab.EXPLORE))
    }
    /** Seller Back remains the ordinary seller→detail transition. From the
     * originating detail (including loading/missing/error) the explicit Back
     * returns the saved Profile catalog, not the general discovery feed. */
    fun closeProfileSavedDetail(origin:HostMember,route:Long):AndroidHostJourney {
        if(member!==origin || tab!=Tab.EXPLORE || route!=routeGeneration || profileSavedDetail==null ||
            origin.explore.state.surface==ExploreSurface.SELLER)return this
        val previous=TabTrail.previous(trail)?.takeIf{TabTrail.selected(it)==Tab.PROFILE} ?:return this
        if(origin.explore.state.surface==ExploreSurface.DETAIL)origin.explore.back()
        return copy(routeGeneration=routeGeneration+1,trail=previous,profileSavedDetail=null,
            profileCommerce=ProfileCommerceDestination.SAVED)
    }
    /** The feature's scoped offer read is necessary but not sufficient: still the same member
     * and the exact originating route generation when the async callback reaches the host. */
    fun chooseOffer(origin:HostMember,route:Long,ad:ExploreAd):AndroidHostJourney {
        if(member!==origin || tab!=Tab.EXPLORE || route!=routeGeneration || onboardingFirstListing)return this
        val target=origin.proposalFor(ad) ?:return this
        return copy(routeGeneration=routeGeneration+1,offer=target,chatConversation=null,chatTrade=null,
            profileSavedDetail=null,pendingReminder=PendingProposalReminder(target),trail=TabTrail.go(trail,Tab.TRADES))
    }
    fun restoreReminder(origin:HostMember,draft:PendingProposalReminder?):AndroidHostJourney =
        if(member===origin && pendingReminder==null && draft!=null)copy(pendingReminder=draft) else this
    fun offerLifecycle(origin:HostMember,route:Long,targetID:String,event:MarketOfferLifecycle):AndroidHostJourney {
        val draft=pendingReminder ?: return this
        if(member!==origin || tab!=Tab.TRADES || route!=routeGeneration || offer!==draft.target ||
            draft.target.listingID!=targetID)return this
        return when(event){
            MarketOfferLifecycle.DISPATCHED->copy(pendingReminder=draft.copy(attempted=true))
            MarketOfferLifecycle.CONFIRMED,MarketOfferLifecycle.CLOSED->copy(pendingReminder=null)
        }
    }
    fun discardReminder(origin:HostMember,route:Long,draft:PendingProposalReminder):AndroidHostJourney =
        if(member===origin && tab==Tab.EXPLORE && route==routeGeneration && pendingReminder===draft)copy(pendingReminder=null) else this
    /** Explicit preference off retires the target even before returning to Explore. */
    fun clearReminder(origin:HostMember):AndroidHostJourney =
        if(member===origin)copy(pendingReminder=null) else this
    fun resumeReminder(origin:HostMember,route:Long,draft:PendingProposalReminder,fresh:MarketProposalContext):AndroidHostJourney {
        if(member!==origin || tab!=Tab.EXPLORE || route!=routeGeneration || pendingReminder!==draft || draft.attempted ||
            fresh.buyer!=origin.userID || fresh.target.id!=draft.target.listingID || fresh.target.seller!=draft.target.sellerID)return this
        return copy(routeGeneration=routeGeneration+1,offer=draft.target,chatConversation=null,chatTrade=null,profileSavedDetail=null,
            trail=TabTrail.go(trail,Tab.TRADES))
    }
    /** A receipt comes from Market's current owner-scoped accepted trade lookup. The owner and
     * original route generation remain mandatory after the suspended resolver returns. */
    fun openMarketChat(origin:HostMember,route:Long,receipt:MarketConversationRoute):AndroidHostJourney {
        if(member!==origin || tab!=Tab.TRADES || route!=routeGeneration || receipt.owner!=origin.userID)return this
        val id=receipt.conversation.takeIf { uuid.matches(it) } ?:return this
        if(!uuid.matches(receipt.match))return this
        if(chatTrade!=null){
            if(chatTrade.match!=receipt.match || chatTrade.conversation!=id)return this
            // Back is a Chat return only for a contract entered from Chat. An Explore
            // notice instead has Explore as its prior destination: the explicit forward
            // CTA must go to the verified conversation, not invoke ordinary Back.
            if(TabTrail.previous(trail)?.let{TabTrail.selected(it)}==Tab.CHAT)return back()
        }
        return copy(routeGeneration=routeGeneration+1,offer=null,chatConversation=id,chatTrade=null,trail=TabTrail.go(trail,Tab.CHAT))
    }

    /** Only an explicit current incoming-alert inspect can request this hint. Comms
     * independently verifies membership/head before opening; no call is accepted. */
    fun openIncomingCallConversation(origin:HostMember,ownerGeneration:Long,route:Long,thread:String):AndroidHostJourney {
        if(member!==origin || browseGuest || generation!=ownerGeneration || routeGeneration!=route ||
            onboardingFirstListing || profileCommerce!=null || profileSavedDetail!=null || offer!=null || chatTrade!=null ||
            !uuid.matches(thread))return this
        val nextRoute=routeGeneration+1
        return copy(routeGeneration=nextRoute,incomingCallRouteGeneration=nextRoute,chatConversation=thread,trail=TabTrail.go(trail,Tab.CHAT))
    }

    /** Chat supplies only a current, verified conversation->match read receipt; no action is performed by navigation. */
    fun openChatTrade(origin:HostMember,route:Long,receipt:MarketChatTradeRoute):AndroidHostJourney {
        if(member!==origin || tab!=Tab.CHAT || route!=routeGeneration || receipt.owner!=origin.userID)return this
        if(!uuid.matches(receipt.match) || !uuid.matches(receipt.conversation))return this
        // The Chat screen has its own inbox selection; chatConversation is only an incoming route hint.
        return copy(routeGeneration=routeGeneration+1,offer=null,chatConversation=null,chatTrade=receipt,
            trail=TabTrail.go(trail,Tab.TRADES))
    }
    /** Explicit Explore root notice only. Receipt is the fresh private FK
     * plus bilateral confirmation-needed read; never a trade action.
     * Renderer independently fences nested overlays before delivery.
     */
    fun openPendingTradeNotice(origin:HostMember,route:Long,receipt:MarketChatTradeRoute):AndroidHostJourney {
        if(member!==origin || browseGuest || tab!=Tab.EXPLORE || route!=routeGeneration ||
            receipt.owner!=origin.userID || pendingReminder!=null || profileSavedDetail!=null || onboardingFirstListing ||
            offer!=null || chatConversation!=null || chatTrade!=null)return this
        if(!uuid.matches(receipt.match) || !uuid.matches(receipt.conversation))return this
        return copy(routeGeneration=routeGeneration+1,offer=null,chatConversation=null,chatTrade=receipt,
            trail=TabTrail.go(trail,Tab.TRADES))
    }
    fun closeChatTrade(origin:HostMember,route:Long):AndroidHostJourney =
        if(member===origin && tab==Tab.TRADES && route==routeGeneration && chatTrade!=null)back() else this

    /** The captured guest-auth request must have been bound to the independently admitted
     * owner. Caller removes the slot synchronously before requesting the fresh listing. */
    fun pendingGuestItem(slot:GuestAuthContinuation?,expected:PendingPublicItemAuth?,ticket:Long,origin:HostMember?):String? {
        if(member==null || member!==origin || generation!=ticket || tab!=Tab.EXPLORE || onboardingFirstListing || expected==null)return null
        return slot?.resolve(expected,member.userID)
    }
    fun resumeGuestItem(origin:HostMember,id:String):AndroidHostJourney {
        if(member!==origin || tab!=Tab.EXPLORE || onboardingFirstListing || !uuid.matches(id))return this
        if(!origin.explore.openSharedListing(id))return this
        return copy(routeGeneration=routeGeneration+1,offer=null,chatConversation=null,chatTrade=null,trail=TabTrail.go(trail,Tab.EXPLORE))
    }

    fun acceptsAnonymousAccount(entry:Long)=member==null && !browseGuest && accountEntryGeneration==entry
    /** Cancel/guest navigation fences any in-flight verification result, not just UI callbacks. */
    fun enterGuest()=if(member!=null)this else copy(generation=generation+1,routeGeneration=routeGeneration+1,
        accountEntryGeneration=accountEntryGeneration+1,browseGuest=true,guestDelivery=null)
    fun leaveGuest()=if(!browseGuest)this else copy(generation=generation+1,routeGeneration=routeGeneration+1,
        accountEntryGeneration=accountEntryGeneration+1,browseGuest=false,guestDelivery=null)
    fun consumeGuest(delivery:PublicItemDelivery)=if(member==null && browseGuest && guestDelivery==delivery)copy(guestDelivery=null) else this
    fun receive(delivery:PublicItemDelivery):AndroidHostJourney {
        val current=member
        return if(current!=null) {
            current.explore.openSharedListing(delivery.id)
            copy(routeGeneration=routeGeneration+1,offer=null,chatConversation=null,chatTrade=null,profileCommerce=null,profileSavedDetail=null,onboardingFirstListing=false,trail=TabTrail.go(trail,Tab.EXPLORE))
        } else copy(generation=generation+1,routeGeneration=routeGeneration+1,
            accountEntryGeneration=accountEntryGeneration+1,browseGuest=true,guestDelivery=delivery)
    }
}


private val uuid=Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
