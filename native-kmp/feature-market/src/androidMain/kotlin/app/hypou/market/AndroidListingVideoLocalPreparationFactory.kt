package app.hypou.market

import android.os.Build

/**
 * Dormant Android construction seam only. No call is installed; future host
 * must explicitly wire all v1 listing operations to the owner fence before
 * allowing real reservations or shares. Actual repository mutex is obtained
 * from its internal factory, not supplied by UI or allocated here.
 */
internal fun MarketConnection.createHeldListingVideoLocalPreparation(
    store:MarketFileStore
):AndroidListingVideoLocalPreparation {
    require(Build.VERSION.SDK_INT>=27)
    val binding=listingOwnerConnectionBinding()
    require(binding.ownsStorage(store,store))
    val privateRoot=store.listingVideoPrivateRoot()
    return repository.buildHeldListingOwnerOperation{actualWrites->
        AndroidListingVideoLocalPreparation(binding,store,actualWrites,
            AndroidListingVideoVault(privateRoot),AndroidListingVideoFrameVerifier(privateRoot))
    }
}
