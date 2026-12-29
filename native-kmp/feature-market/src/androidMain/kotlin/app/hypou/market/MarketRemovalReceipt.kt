package app.hypou.market

/** Preserve records and related trades: only use the typed soft-removal RPC and verify its
 * owner-scoped tombstone. In particular, nominal HTTP 202 without a tombstone is not success. */
internal suspend fun MarketOwnedListingActions.removeAndVerify(id:String,userConfirmed:Boolean){
    require(userConfirmed){"Confirme a remoção deste anúncio."}
    val key=MarketRules.uuid(id)
    removeOwnedListing(key,true)
    check(isOwnedListingRemoved(key).removed){"Remoção não confirmada."}
}
