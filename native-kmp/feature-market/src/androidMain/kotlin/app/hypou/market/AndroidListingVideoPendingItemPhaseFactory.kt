package app.hypou.market

import android.os.Build

/** Dormant actual-connection factory; no caller or provider operation. */
internal fun MarketConnection.createHeldListingVideoPendingItemPhase(
    store:MarketFileStore
):AndroidListingVideoPendingItemPhase {
    require(Build.VERSION.SDK_INT>=27)
    val binding=listingOwnerConnectionBinding()
    require(binding.ownsStorage(store,store))
    val privateRoot=store.listingVideoPrivateRoot()
    return repository.buildHeldListingOwnerOperation{actualWrites->
        AndroidListingVideoPendingItemPhase(binding,store,actualWrites,
            AndroidListingVideoVault(privateRoot),laneFactory={current->
                listingVideoPendingItemLane(current)
            })
    }
}
