package app.hypou.market

/** Explicitly local smoke data. Construct RemoteMarketplace for signed-in routes. */
class MarketFixture:MarketRepository {
    private val stock=mutableMapOf<String,MarketListing>()
    private val desired=mutableMapOf<String,MarketWish>()
    private val negotiations=mutableMapOf("8accf634-9664-443e-8567-2670a44d0001" to MarketTrade("8accf634-9664-443e-8567-2670a44d0001","Violão ↔ Bicicleta","proposal",false))
    private val submitted=mutableMapOf<String,String>()
    private var version=0
    override suspend fun listings()=stock.values.toList()
    override suspend fun wishes()=desired.values.toList()
    override suspend fun trades()=negotiations.values.toList()
    override suspend fun price(listing:MarketListing):MarketPriceReview { listing.validate();return MarketPriceReview() }
    override suspend fun save(listing:MarketListing):MarketModeration {
        listing.validate();stock[listing.id]=listing.copy(editing=true,consent=false,photos=listing.photos.map { it.copy(existing=true,jpegBytes=0) })
        return MarketModeration("queued","Anúncio enviado para análise.")
    }
    override suspend fun saveWish(wish:MarketWish) {
        wish.validate();val previous=desired[wish.id]
        check(previous==null || previous.version==wish.version) { "Este desejo mudou. Recarregue." }
        desired[wish.id]=wish.copy(version=(++version).toString())
    }
    override suspend fun submit(offer:MarketOffer):String {
        offer.validate()
        submitted[offer.requestId]?.let { return it }
        val id=offer.requestId;negotiations[id]=MarketTrade(id,"Oferta de demonstração","proposal",true);submitted[offer.requestId]=id;return id
    }
    override suspend fun act(action:MarketAction,trade:MarketTrade) {
        val old=negotiations[trade.id] ?: error("Negociação indisponível.");require(action in old.actions())
        negotiations[trade.id]=when(action){
            MarketAction.ACCEPT->old.copy(status="accepted");MarketAction.REJECT->old.copy(status="rejected");MarketAction.CANCEL->old.copy(status="cancelled")
            MarketAction.CONFIRM->{val next=if(old.sideA) old.copy(confirmedA=true) else old.copy(confirmedB=true);if(next.confirmedA && next.confirmedB) next.copy(status="completed") else next}
        }
    }
}
