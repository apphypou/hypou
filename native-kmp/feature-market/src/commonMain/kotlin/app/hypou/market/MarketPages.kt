package app.hypou.market

/** Opaque keyset cursor, never a device timestamp. The UUID breaks ties at equal created_at. */
data class MarketCursor(val timestamp:String,val id:String) {
    init {
        require(Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}[Tt ][0-9]{2}:[0-9]{2}:[0-9]{2}(\\.[0-9]{1,9})?([Zz]|[+-][0-9]{2}:[0-9]{2})").matches(timestamp)) { "Cursor temporal inválido." }
        MarketRules.uuid(id)
    }
}
enum class MarketScope { ALL, RECEIVED, SENT, CANCELLED, COMPLETED }
data class MarketTradePage(val trades:List<MarketTrade>,val next:MarketCursor?)
interface MarketPages {
    @Throws(Exception::class) suspend fun tradePage(before:MarketCursor?,scope:MarketScope):MarketTradePage
}
