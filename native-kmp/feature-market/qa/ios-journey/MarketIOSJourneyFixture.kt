package app.hypou.market

/** QA-only source: include in a throwaway framework's feature-market sourceSet.
 * No networking permitted: every URL is symbolic and every operation terminates in RAM. */
class MarketIOSJourneyFixture private constructor(private val listingsFixture:MarketFixture):MarketRepository by listingsFixture,MarketProposals,MarketTradeDetailsSource,MarketRatingSource {
    constructor():this(MarketFixture())
    val owner="11111111-1111-4111-8111-111111111111";val seller="22222222-2222-4222-8222-222222222222"
    val target="33333333-3333-4333-8333-333333333333";val complete="44444444-4444-4444-8444-444444444444"
    private val stockID="55555555-5555-4555-8555-555555555555"
    private val staged=mutableMapOf<String,Int>();private var receipt:String?=null;private var receiptLines=listOf<Pair<MarketOfferLine,MarketListing>>();private var receiptCash=0;private var savedRating:Map<String,Any?>?=null
    var offerWrites:Int=0;private set
    /** This deliberate QA-only callback records length, never sends or retains actual JPEG bytes. */
    @Throws(Exception::class) fun recordPhoto(id:String,byteCount:Int){require(byteCount in 4..10485760);staged[MarketRules.uuid(id)]=byteCount}
    @Throws(Exception::class) suspend fun seedOrReplacePhoto(photoID:String,byteCount:Int) {
        recordPhoto(photoID,byteCount);val p=MarketPhoto(photoID,false,byteCount)
        val old=listings().firstOrNull{it.id==stockID}
        val draft=old?.copy(photos=listOf(p),consent=true) ?: MarketListing(stockID,"Jogo azul","Cópia de teste","Videogames","used","Itamarandiba",4000,3,listOf(p),true)
        save(draft)
    }
    override suspend fun listings()=listingsFixture.listings().map { d->d.copy(editContext=Revision(d.id,"active",0,d.fields().mapValues{it.value.toString()},d.photos.map{it.id}).token()) }
    override suspend fun save(listing:MarketListing):MarketModeration{
        listing.photos.filter{!it.existing}.forEach{check(staged[it.id]==it.jpegBytes){"Foto não preparada no teste."}}
        return listingsFixture.save(listing)
    }
    private val records=mutableMapOf<Pair<String,String>,String>()
    private val disk=object:MarketJournalStorage,MarketPhotoVault{
        override fun read(owner:String,key:String)=records[owner to key];override fun keys(owner:String)=records.keys.filter{it.first==owner}.map{it.second}
        override fun replace(owner:String,key:String,expected:String?,next:String?):Boolean{val k=owner to key;if(records[k]!=expected)return false;if(next==null)records.remove(k)else records[k]=next;return true}
        override fun load(owner:String,id:String):ByteArray?=null;override fun stage(owner:String,id:String,jpeg:ByteArray)=error("Use o adaptador de fotos de teste.");override fun remove(owner:String,id:String)=Unit
    }
    private fun item(id:String,who:String,name:String,cents:Int,stock:Int)=mapOf<String,Any?>("id" to id,"user_id" to who,"name" to name,"status" to "active","deleted_at" to null,"market_value" to cents,"available_quantity" to stock,"margin_down" to 10,"margin_up" to 15)
    private fun their()=item(target,seller,"Controle de teste",10000,1)
    private fun mine(d:MarketListing)=item(d.id,owner,d.name,d.priceCents,d.stock)
    private suspend fun respond(q:MarketRequest):MarketReply=when(q.path){
        "rest/v1/items"->MarketReply(200,if(q.query["id"]=="eq."+target)listOf(their()) else listings().map(::mine))
        "rest/v1/rpc/create_proposal_with_receipt"->{
            val req=MarketRules.uuid(q.body["p_request_id"] as String);check(receipt==null || receipt==req){"Reinicie a demonstração para uma nova proposta."}
            if(receipt==null){val ids=q.body["p_my_item_ids"] as List<*>;val qs=q.body["p_quantities"] as List<*>;val stock=listings().associateBy{it.id}
                receiptLines=ids.mapIndexed{i,k->val d=stock.getValue(k as String);MarketOfferLine(d.id,qs[i] as Int) to d};receiptCash=q.body["p_cash_amount_cents"] as Int;receipt=req;offerWrites++}
            MarketReply(200,value=req)
        }
        "rest/v1/rpc/get_proposal_submission_receipt"->MarketReply(200,value=receipt?.takeIf{it==q.body["p_request_id"]})
        "rest/v1/matches"->{val id=q.query["id"]?.removePrefix("eq.");if(id!=complete && id!=receipt)MarketReply(200) else MarketReply(200,listOf(mapOf("id" to id,"status" to (if(id==complete)"completed" else "proposal"),"user_a_id" to owner,"user_b_id" to seller,"confirmed_by_a" to (id==complete),"confirmed_by_b" to (id==complete),"cash_payer_user_id" to owner,"cash_amount_cents" to (if(id==complete)10000 else receiptCash))))}
        "rest/v1/match_items"->{val id=q.query["match_id"]?.removePrefix("eq.");val ours=if(id==receipt)receiptLines.map{(l,d)->mapOf("match_id" to id,"side" to "a","quantity" to l.quantity,"item" to mine(d))}else emptyList()
            MarketReply(200,ours+mapOf("match_id" to id,"side" to "b","quantity" to 1,"item" to their()))}
        "rest/v1/ratings"->if(q.method=="GET")MarketReply(200,listOfNotNull(savedRating))else{check(q.body["match_id"]==complete);savedRating=q.body;MarketReply(201)}
        else->error("Sem rota na fixture: "+q.path)
    }
    private val wire=MarketTransport{respond(it)};private val remote=RemoteMarketplace(owner,"https://fixture.invalid",wire)
    private val guarded=ScopedProposalMarket(owner,remote,wire);private val member=DurableMarketplace(owner,guarded,guarded,disk,disk)
    override suspend fun proposalContext(target:String)=member.proposalContext(target)
    override suspend fun confirmProposal(context:MarketProposalContext,offer:MarketOffer)=member.confirmProposal(context,offer)
    override suspend fun tradeDetail(id:String)=member.tradeDetail(id)
    override suspend fun ratingContext(id:String)=member.ratingContext(id)
    override suspend fun sendRating(review:MarketRatingContext,score:Int,comment:String)=member.sendRating(review,score,comment)
    override suspend fun trades():List<MarketTrade> = listOfNotNull(receipt?.let{MarketTrade(it,"Proposta ao controle de teste","proposal",true)},MarketTrade(complete,"Negociação concluída de teste","completed",true,true,true))
}
