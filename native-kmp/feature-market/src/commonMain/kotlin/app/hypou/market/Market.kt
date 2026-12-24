package app.hypou.market

/** Portable contract, pinned to Hypou's items, wishlist_items and matches schema.
 * Platform code supplies owner UUID, image conversion, storage and authenticated IO.
 * No account, production URL, token, or offline fixture is implicitly configured.
 */
object MarketRules {
    val categories = listOf("Celulares","Carros & Motos","Moda","Itens de Casa","Imóveis","Videogames","Eletrônicos","Esportes","Livros","Instrumentos","Ferramentas","Outros")
    val conditions = listOf("new","like_new","used","worn")
    private val uuidRE = Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")
    fun uuid(id: String): String { require(uuidRE.matches(id)) { "ID inválido." }; return id.lowercase() }
    /** Accept decimal reais, without grouping separators. Never use floats for money. */
    fun cents(text: String): Int? {
        val s=text.trim().replace(',','.')
        if (!Regex("[0-9]+(\\.[0-9]{1,2})?").matches(s)) return null
        val whole=s.substringBefore('.').toLongOrNull() ?: return null
        if (whole > Int.MAX_VALUE / 100L) return null
        val cents=whole*100+s.substringAfter('.', "").padEnd(2,'0').toInt()
        return if (cents <= Int.MAX_VALUE) cents.toInt() else null
    }
    fun stock(q: Int) = q in 1..9999
}
data class MarketPhoto(val id: String, val existing: Boolean = false, val jpegBytes: Int = 0) {
    init { MarketRules.uuid(id); require(existing || jpegBytes in 1..(10*1024*1024)) { "Foto inválida ou maior que 10 MB." } }
}
data class MarketListing(
    val id:String, val name:String, val detailsText:String, val category:String, val condition:String,
    val location:String, val priceCents:Int, val stock:Int, val photos:List<MarketPhoto>,
    val consent:Boolean, val marginDown:Int=10, val marginUp:Int=15, val editing:Boolean=false, val editContext:String?=null
) {
    val ownerStatus:String? get()=runCatching{revision()?.status}.getOrNull()
    val ownerReserved:Int? get()=runCatching{revision()?.reserved}.getOrNull()
    val ownerAvailable:Int? get()=ownerReserved?.let{(stock-it).coerceAtLeast(0)}
    fun validate() {
        MarketRules.uuid(id)
        require(name.trim().length in 1..120 && detailsText.trim().length in 1..5000) { "Informe nome e descrição válidos." }
        require(category in MarketRules.categories && condition in MarketRules.conditions && location.isNotBlank()) { "Confira categoria, condição e localização." }
        require(priceCents >= 100 && MarketRules.stock(stock)) { "Confira valor e estoque." }
        require(marginDown in 0..50 && marginUp in 0..50) { "Faixa de troca inválida." }
        require(photos.size in 1..10 && photos.map { MarketRules.uuid(it.id) }.distinct().size == photos.size) { "Adicione de 1 a 10 fotos distintas." }
        require(editing || photos.none { it.existing }) { "Um novo anúncio precisa de fotos locais." }
        val original=revision();if(original!=null && "stock_quantity" in changes(original))require(stock>=original.reserved){"Estoque abaixo da quantidade reservada."}
        require(consent || original!=null && !moderates(original) && !needsPrice(original)) { "Autorize a análise do anúncio por IA." }
    }
}
data class MarketWish(val id:String,val name:String,val details:String="",val version:String?=null) {
    fun validate() {
        MarketRules.uuid(id); require(name.trim().length in 2..120 && details.length<=500) { "Informe um nome de 2 a 120 caracteres e detalhes de até 500 caracteres." }
    }
}
data class MarketOfferLine(val id:String,val quantity:Int=1)
data class MarketOffer(val requestId:String,val target:String,val lines:List<MarketOfferLine>,val cash:Int,val reviewedTerms:String?=null) {
    fun validate() {
        MarketRules.uuid(requestId); val canonicalTarget=MarketRules.uuid(target)
        val ids=lines.map { MarketRules.uuid(it.id) }
        require(cash>=0 && (cash>0 || lines.isNotEmpty()) && lines.size<=3 && ids.distinct().size==ids.size && canonicalTarget !in ids && lines.all { MarketRules.stock(it.quantity) }) { "Selecione até três itens diferentes com quantidade válida ou informe dinheiro." }
    }
}
enum class MarketAction(val rpc:String,val label:String) {
    ACCEPT("accept_match","Aceitar proposta"), REJECT("reject_match","Recusar proposta"), CANCEL("cancel_match","Cancelar negociação"), CONFIRM("confirm_trade_delivery","Confirmar entrega")
}
data class MarketTrade(val id:String,val title:String,val status:String,val sideA:Boolean,val confirmedA:Boolean=false,val confirmedB:Boolean=false,val otherDisplayName:String?=null) {
    val mineConfirmed get() = if (sideA) confirmedA else confirmedB
    val otherConfirmed get() = if (sideA) confirmedB else confirmedA
    fun actions():List<MarketAction> = when(status) {
        "proposal" -> if(sideA) listOf(MarketAction.CANCEL) else listOf(MarketAction.ACCEPT,MarketAction.REJECT)
        "accepted" -> if(mineConfirmed) listOf(MarketAction.CANCEL) else listOf(MarketAction.CONFIRM,MarketAction.CANCEL)
        else -> emptyList()
    }
    fun statusLabel() = when(status) {
        "proposal" -> if(sideA) "Proposta enviada" else "Proposta recebida"
        "accepted" -> if(mineConfirmed) "Aguardando a outra pessoa" else if(otherConfirmed) "Falta sua confirmação" else "Aguardando entrega"
        "completed" -> "Concluída"; "cancelled" -> "Cancelada"; "rejected" -> "Recusada"; else -> status
    }
}
