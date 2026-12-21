package app.hypou.market

/** Saved quantities and cash, with current catalog unit values as in the legacy detail. Not a payment screen. A missing catalog row is visible, not silently discarded. */
data class MarketContractLine(val name:String,val quantity:Int,val unitCents:Long?,val unavailable:Boolean)
data class MarketTradeDetail(val id:String,val status:String,val mine:List<MarketContractLine>,val theirs:List<MarketContractLine>,
    val myCash:Int,val theirCash:Int,val unassignedCash:Int,val mineConfirmed:Boolean,val otherConfirmed:Boolean,val closure:String?) {
    fun money(cents:Long)="R$ "+(cents/100)+","+(cents%100).toString().padStart(2,'0')
    fun describe(line:MarketContractLine):String = line.quantity.toString()+" × "+line.name+
        (line.unitCents?.let{" · "+money(it)+" por unidade no anúncio"} ?: "")
    fun subtotalText(isMine:Boolean):String {
        val lines=if(isMine)mine else theirs;var value=(if(isMine)myCash else theirCash).toLong()
        for(line in lines){val price=line.unitCents?:return "Subtotal indisponível: item sem valor atual."
            val amount=price*line.quantity;if(amount>Long.MAX_VALUE-value)return "Subtotal indisponível.";value+=amount}
        return "Subtotal identificado: "+money(value)
    }
    val statusText:String get()=when(status){"proposal"->"Proposta";"accepted"->"Negociação aceita";"completed"->"Concluída";"cancelled"->"Cancelada";"rejected"->"Recusada";else->"Estado indisponível"}
    val confirmations:String? get()=if(status !in listOf("accepted","completed"))null else
        "Sua confirmação: "+(if(mineConfirmed)"registrada" else "pendente")+" · Outra pessoa: "+(if(otherConfirmed)"confirmou" else "pendente")
}
interface MarketTradeDetailsSource {
    @Throws(Exception::class) suspend fun tradeDetail(id:String):MarketTradeDetail?
}
internal suspend fun fetchTradeDetail(owner:String,id:String,wire:MarketTransport):MarketTradeDetail? {
    val who=MarketRules.uuid(owner);val match=MarketRules.uuid(id)
    val fields="id,status,user_a_id,user_b_id,confirmed_by_a,confirmed_by_b,cash_amount_cents,cash_payer_user_id,cancelled_by,cancellation_reason,"+
        "item_a:items!matches_item_a_id_fkey(id,name,market_value),item_b:items!matches_item_b_id_fkey(id,name,market_value)"
    val rows=wire.send(MarketRequest("GET","rest/v1/matches",mapOf("select" to fields,"id" to "eq."+match,"or" to "(user_a_id.eq."+who+",user_b_id.eq."+who+")")))
    rows.requireSuccess();if(rows.rows.isEmpty())return null
    val row=rows.rows.single()
    fun uuid(v:Any?)=MarketRules.uuid(v as? String ?: error("Participante inválido."))
    require(uuid(row["id"])==match);val a=uuid(row["user_a_id"]);val b=uuid(row["user_b_id"])
    require(a!=b && who in setOf(a,b)){"A negociação não pertence a esta conta."}
    fun count(value:Any?,range:IntRange):Int {val n=value as? Number ?: error("Valor inválido.");val l=n.toLong()
        require(n.toDouble()==l.toDouble() && l in range.first.toLong()..range.last.toLong());return l.toInt()}
    val raw=wire.send(MarketRequest("GET","rest/v1/match_items",mapOf("select" to "match_id,side,quantity,item:items(id,name,market_value)","match_id" to "eq."+match)));raw.requireSuccess()
    fun line(obj:Any?,qty:Int):MarketContractLine {
        if(obj==null)return MarketContractLine("Item indisponível",qty,null,true)
        val it=obj as? Map<*,*> ?:error("Item inválido.");uuid(it["id"])
        val n=(it["name"] as? String)?.takeIf{it.isNotBlank()} ?:error("Nome de item inválido.")
        val price=it["market_value"]?.let{v->count(v,0..Int.MAX_VALUE).toLong()}
        return MarketContractLine(n,qty,price,false)
    }
    val sides=mapOf("a" to mutableListOf<MarketContractLine>(),"b" to mutableListOf())
    if(raw.rows.isEmpty()){
        for(side in sides.keys){val item=row["item_"+side];if(item!=null)sides.getValue(side).add(line(item,1))}
    }else for(r in raw.rows){
        require(uuid(r["match_id"])==match);val side=r["side"] as? String;require(side=="a" || side=="b")
        sides.getValue(side).add(line(r["item"],r["quantity"]?.let{count(it,1..9999)} ?: 1))
    }
    val amount=row["cash_amount_cents"]?.let{count(it,0..Int.MAX_VALUE)} ?:0
    val payer=(row["cash_payer_user_id"] as? String)?.let{MarketRules.uuid(it)}
    val isA=who==a;val other=if(isA)b else a
    val status=row["status"] as? String ?:error("Negociação sem estado.")
    val close=if(status!="cancelled")null else when(row["cancellation_reason"]){
        "withdrawn_before_delivery"->"Negociação cancelada antes da entrega."
        "withdrawn_proposal"->"Proposta cancelada por quem a enviou."
        else->"Negociação encerrada."
    }
    return MarketTradeDetail(match,status,sides.getValue(if(isA)"a" else "b"),sides.getValue(if(isA)"b" else "a"),
        if(payer==who)amount else 0,if(payer==other)amount else 0,if(payer!=who && payer!=other)amount else 0,
        row[if(isA)"confirmed_by_a" else "confirmed_by_b"]==true,row[if(isA)"confirmed_by_b" else "confirmed_by_a"]==true,close)
}
