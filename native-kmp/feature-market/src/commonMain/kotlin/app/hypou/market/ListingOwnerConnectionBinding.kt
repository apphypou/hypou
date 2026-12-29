package app.hypou.market

/**
 * Dormant, internal connection binding. The actual MarketConnection creates
 * this from its immutable configured origin/owner, exact journal/vault object
 * identities and repository life. No token or network interface is exposed.
 * It is not a substitute for a real authenticated request/receipt.
 */
internal class ListingOwnerConnectionBinding(
    origin:String,owner:String,
    private val journal:MarketJournalStorage,private val vault:MarketPhotoVault,
    private val memberCurrent:()->Boolean
) {
    private val binding=ListingVideoScope(origin,owner,owner)
    fun scope(item:String)=binding.copy(item=item)
    fun ownsStorage(store:MarketJournalStorage,photos:MarketPhotoVault)=
        journal===store && vault===photos
    fun isCurrent(expected:ListingVideoScope):Boolean =
        expected.origin==binding.origin && expected.owner==binding.owner && memberCurrent()
}
