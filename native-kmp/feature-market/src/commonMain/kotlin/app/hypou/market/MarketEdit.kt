package app.hypou.market
internal val editKeys=listOf("name","description","category","condition","location","market_value","stock_quantity","margin_up","margin_down")
internal fun MarketListing.fields():Map<String,Any> = mapOf("name" to name.trim(),"description" to detailsText.trim(),"category" to category,"condition" to condition,"location" to location.trim(),"market_value" to priceCents,"stock_quantity" to stock,"margin_up" to marginUp,"margin_down" to marginDown)
internal data class Revision(val item:String,val status:String,val reserved:Int,val original:Map<String,String>,val media:List<String>) {
    fun token()=packed(listOf("edit1",item,status,reserved.toString())+editKeys.map{original.getValue(it)}+media)
    companion object {
        fun parse(value:String):Revision {
            val f=unpacked(value); require(f.size in 13..23 && f[0]=="edit1")
            val ids=f.drop(13).map(MarketRules::uuid); require(ids.size==ids.distinct().size)
            return Revision(MarketRules.uuid(f[1]),f[2],f[3].toInt().also{require(it>=0)},editKeys.zip(f.subList(4,13)).toMap(),ids)
        }
    }
}
internal fun MarketListing.revision():Revision? = editContext?.let(Revision::parse)?.also{
    require(editing && it.item==MarketRules.uuid(id) && photos.filter{p->p.existing}.all{p->MarketRules.uuid(p.id) in it.media}) {"Edição inválida. Recarregue o anúncio."}
}
internal fun MarketListing.changes(rev:Revision) = fields().filter{(k,v)->v.toString()!=rev.original[k]}
internal fun MarketListing.removed(rev:Revision) = rev.media - photos.filter{it.existing}.map{MarketRules.uuid(it.id)}.toSet()
internal fun MarketListing.restock(rev:Revision) = "stock_quantity" in changes(rev) && rev.original["stock_quantity"]=="0" && rev.status=="inactive"
internal fun MarketListing.moderates(rev:Revision):Boolean {
    val content=changes(rev).keys.any{it!="stock_quantity"} || photos.any{!it.existing} || removed(rev).isNotEmpty()
    return restock(rev) || ((content || rev.status!="active") && rev.status in setOf("active","rejected","pending_moderation"))
}
internal fun MarketListing.needsPrice(rev:Revision):Boolean {
    val content=changes(rev).keys.any{it!="stock_quantity"} || photos.any{!it.existing} || removed(rev).isNotEmpty()
    return content || !(rev.status=="active" || (rev.status=="pending_moderation" && changes(rev).isEmpty()))
}
interface MarketPreviewSource { @Throws(Exception::class) suspend fun previews(itemId:String):Map<String,String> }
