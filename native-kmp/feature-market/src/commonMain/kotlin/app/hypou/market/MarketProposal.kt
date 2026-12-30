package app.hypou.market
import kotlinx.coroutines.flow.MutableStateFlow

/** Values come from the active listing and this member's own available inventory, never navigation metadata. */
data class MarketOfferItem(val id:String,val name:String,val unitCents:Int,val available:Int)
data class MarketTarget(val id:String,val seller:String,val name:String,val priceCents:Int,val marginDown:Int,val marginUp:Int) {
    val minCents:Long get()=priceCents.toLong()*(100-marginDown)/100L
    val maxCents:Long get()=priceCents.toLong()*(100+marginUp)/100L
}
data class MarketOfferSummary(val itemCents:Long,val totalCents:Long,val enabled:Boolean,val notice:String)
data class MarketProposalContext(val buyer:String,val target:MarketTarget,val inventory:List<MarketOfferItem>,val inventoryAvailable:Boolean) {
    /** Deliberately does not send or persist anything. Up to 3 different items, quantity and cash as in SelectItemDialog. */
    fun assess(lines:List<MarketOfferLine>,cashCents:Int):MarketOfferSummary {
        if(cashCents<0 || lines.size>3 || lines.map{it.id}.distinct().size!=lines.size)return MarketOfferSummary(0,0,false,"Confira os itens e o valor.")
        if(lines.isNotEmpty() && !inventoryAvailable)return MarketOfferSummary(0,0,false,"Não foi possível conferir o estoque.")
        var sum=0L
        for(line in lines) {
            val found=inventory.singleOrNull{it.id==line.id} ?:return MarketOfferSummary(sum,sum,false,"Um item não está mais disponível.")
            if(line.quantity !in 1..found.available)return MarketOfferSummary(sum,sum,false,"A quantidade supera o estoque disponível.")
            sum+=found.unitCents.toLong()*line.quantity
        }
        val total=sum+cashCents
        return when {
            total==0L->MarketOfferSummary(0,0,false,"Selecione um item ou informe um valor em dinheiro.")
            total<target.minCents->MarketOfferSummary(sum,total,false,"Abaixo do mínimo da troca.")
            total>target.maxCents->MarketOfferSummary(sum,total,false,"Acima do máximo da troca.")
            else->MarketOfferSummary(sum,total,true,"Dentro da faixa de troca.")
        }
    }
    internal fun terms(o:MarketOffer):String {
        require(o.target==target.id && assess(o.lines,o.cash).enabled){"Revise o valor e a quantidade antes de enviar."}
        return packed(listOf("proposal1",buyer,target.id,target.seller,target.priceCents.toString(),target.marginDown.toString(),target.marginUp.toString())+
            o.lines.sortedBy{it.id}.flatMap{line->listOf(line.id,inventory.single{it.id==line.id}.unitCents.toString())})
    }
}
interface MarketProposals {
    @Throws(Exception::class) suspend fun proposalContext(target:String):MarketProposalContext
    @Throws(Exception::class) suspend fun reviewedTarget(target:String,expectedSeller:String?):MarketProposalContext {
        val snapshot=proposalContext(target)
        check(expectedSeller==null || snapshot.target.seller==MarketRules.uuid(expectedSeller)){"O vendedor do anúncio mudou. Volte ao Explorar."};return snapshot
    }
    @Throws(Exception::class) suspend fun confirmProposal(context:MarketProposalContext,offer:MarketOffer):String
}
/** The member session owns this boundary. Its underlying RPC remains the authority on races after preflight. */
class ScopedProposalMarket(owner:String,private val remote:RemoteMarketplace,private val wire:MarketTransport)
    :MarketRepository by remote, MarketPreviewSource by remote, MarketReplay by remote, MarketPages by remote, MarketTradeDetailsSource by remote, MarketRatingSource by remote, MarketWishManagement by remote, MarketOwnedListingActions by remote, MarketVideoPreviewSource by remote {
    private val member=MarketRules.uuid(owner);private val active=MutableStateFlow(true)
    fun invalidate(){active.value=false}
    internal fun checkMember(){check(active.value){"Sua sessão mudou. Abra o anúncio novamente."}}
    internal fun requireTradePreviewOwner(expectedOwner:String){
        checkMember();check(member==MarketRules.uuid(expectedOwner));remote.requireTradePreviewOwner(member)
    }
    internal suspend fun tradeItemPreviews(id:String,current:()->Boolean):List<MarketTradeItemPreview>? {
        requireTradePreviewOwner(member)
        return remote.tradeItemPreviews(id){active.value && current()}
    }
    internal suspend fun createVerifiedWish(wish:MarketWish,guard:()->Unit):MarketWishRow =
        remote.createVerifiedWish(wish){checkMember();guard()}
    internal suspend fun checkVerifiedWish(wish:MarketWish,guard:()->Unit):MarketWishRow? =
        remote.checkVerifiedWish(wish){checkMember();guard()}
    private suspend fun get(q:Map<String,String>):MarketReply {
        checkMember();val r=wire.send(MarketRequest("GET","rest/v1/items",q));checkMember();return r
    }
    private fun integer(row:Map<String,Any?>,key:String,range:IntRange):Int {
        val v=row[key] as? Number ?:error("Anúncio inválido.")
        val n=v.toLong();require(n in range.first.toLong()..range.last.toLong() && n.toDouble()==v.toDouble()){"Anúncio inválido."};return n.toInt()
    }
    suspend fun open(target:String):MarketProposalContext {
        val id=MarketRules.uuid(target)
        val filters=mapOf("deleted_at" to "is.null","status" to "eq.active","available_quantity" to "gt.0")
        val select="id,user_id,name,status,deleted_at,market_value,available_quantity"
        val result=get(filters+mapOf("id" to "eq."+id,"select" to select+",margin_down,margin_up"));result.requireSuccess()
        val row=result.rows.singleOrNull() ?:error("Este anúncio não está mais disponível para propostas.")
        fun verify(r:Map<String,Any?>):Boolean = r["status"]=="active" && r.containsKey("deleted_at") && r["deleted_at"]==null && integer(r,"available_quantity",0..9999)>0
        check(row["id"]==id && verify(row)){"Este anúncio não está mais disponível para propostas."}
        val seller=MarketRules.uuid(row["user_id"] as? String ?:error("Dono de anúncio inválido."));require(seller!=member){"Você não pode fazer uma proposta ao seu próprio anúncio."}
        val targetData=MarketTarget(id,seller,row["name"] as? String ?:error("Anúncio sem nome."),integer(row,"market_value",100..Int.MAX_VALUE),integer(row,"margin_down",0..50),integer(row,"margin_up",0..50))
        val stocks=get(filters+mapOf("user_id" to "eq."+member,"select" to select,"order" to "created_at.desc"))
        if(stocks.status==0 || stocks.status==429 || stocks.status>=500)return MarketProposalContext(member,targetData,emptyList(),false)
        stocks.requireSuccess()
        val inventory=stocks.rows.map{r->
            val own=MarketRules.uuid(r["user_id"] as? String ?:error("Item sem proprietário."));check(own==member && verify(r)){"Não foi possível validar seu estoque."}
            val stockID=MarketRules.uuid(r["id"] as? String ?:error("Item inválido."));check(stockID!=id)
            MarketOfferItem(stockID,r["name"] as? String ?:error("Nome inválido."),integer(r,"market_value",100..Int.MAX_VALUE),integer(r,"available_quantity",1..9999))
        };check(inventory.distinctBy{it.id}.size==inventory.size)
        return MarketProposalContext(member,targetData,inventory,true)
    }
    override suspend fun submit(offer:MarketOffer):String {
        offer.validate();checkMember();val previous=offer.reviewedTerms ?: error("Reabra o anúncio e confira a proposta antes de enviar.")
        val current=open(offer.target)
        check(current.terms(offer)==previous){"O valor ou o proprietário mudou. Confira novamente o anúncio antes de enviar."}
        checkMember();return remote.submit(offer)
    }
    override suspend fun priorOffer(requestId:String):String? {checkMember();val id=remote.priorOffer(requestId);checkMember();return id}
}
