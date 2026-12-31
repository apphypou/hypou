package app.hypou.market

import androidx.compose.runtime.compositionLocalOf
import app.hypou.shared.ApiTransport

/**
 * Debug/staging only, built by the authenticated Android host with an exact route,
 * foreground and credential-generation lease. No I/O in construction or binding.
 * All transitions and result callbacks occur on the host Main actor.
 * Only the explicit existing-video metadata GET is exposed.
 */
class AndroidListingVideoStatusAccess(
    private val repository:MarketRepository,owner:String,origin:String,
    private val api:ApiTransport,private val isCurrent:()->Boolean,
    private val credentialWitness:suspend ()->ListingVideoLocalCredentialWitness?,
    private val explicitStagingOptIn:Boolean=false,
) {
    private val root=ListingVideoScope(origin,owner,owner)
    private var retired=false
    private var currentIdentity:Any?=null
    private var binding:ListingFormVideoStatusBinding?=null
    private fun active()=explicitStagingOptIn && !retired && isCurrent()
    fun retire(){retireInternal(true)}
    private fun retireInternal(publish:Boolean){
        if(retired)return
        retired=true;currentIdentity=null
        val old=binding;binding=null
        if(publish)old?.retire() else old?.retireForReplacement()
    }

    internal fun bind(service:MarketRepository,listing:MarketListing):ListingFormVideoStatusBinding? {
        if(!active() || repository!==service || !listing.editing){retireInternal(false);return null}
        val owned=try{root.copy(item=listing.id)}catch(_:IllegalArgumentException){return null}
        binding?.retireForReplacement()
        val identity=Any();currentIdentity=identity
        fun current()=active() && currentIdentity===identity
        fun retireExact(){
            if(currentIdentity===identity)retire()
        }
        val transport=listingVideoOwnerReadFence(owned,api,::current,::retireExact,credentialWitness)
        val next=ListingFormVideoStatusBinding(service,listing,owned,transport,::current,true,
            onRetired={
                if(currentIdentity===identity){currentIdentity=null;binding=null}
            })
        binding=next
        return next
    }
}

/** Default OFF for all existing callers and offline fixtures. */
val LocalListingVideoStatusAccess=compositionLocalOf<AndroidListingVideoStatusAccess?>{null}
