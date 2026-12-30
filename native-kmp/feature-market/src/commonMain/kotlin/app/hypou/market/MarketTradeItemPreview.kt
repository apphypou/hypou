package app.hypou.market

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Current catalog metadata only. Not an editable listing, payment, URL, or navigation receipt. */
internal data class MarketTradeItemPreview(
    val item:String, val mine:Boolean, val quantity:Int, val name:String,
    val unitCents:Long?, val category:String?, val condition:String?,
    val location:String?, val description:String?, val unavailable:Boolean
)

/** Only the exact already-open private match is accepted, never a free item ID.
 * The existing authenticated market transport remains authoritative for RLS.
 * Match participant, contract line, FK and item owner must all agree.
 */
internal suspend fun fetchTradeItemPreviews(
    owner:String, rawMatch:String, wire:MarketTransport, current:()->Boolean
):List<MarketTradeItemPreview>? {
    val who=MarketRules.uuid(owner);val match=MarketRules.uuid(rawMatch)
    suspend fun alive(){
        currentCoroutineContext().ensureActive()
        if(!current())throw CancellationException("Negociação encerrada.")
    }
    suspend fun get(table:String,q:Map<String,String>):List<Map<String,Any?>> {
        alive()
        val reply=wire.send(MarketRequest("GET","rest/v1/"+table,q))
        alive();reply.requireSuccess();return reply.rows
    }
    fun uuid(value:Any?)=MarketRules.uuid(value as? String ?:error("Identidade indisponível."))
    fun optionalUuid(row:Map<String,Any?>,field:String):String? {
        check(row.containsKey(field))
        return row[field]?.let(::uuid)
    }
    fun integer(value:Any?,min:Long,max:Long):Long {
        val n=when(value){is Int->value.toLong();is Long->value;else->error("Valor indisponível.")}
        check(n in min..max);return n
    }
    val columns="id,user_id,name,market_value,category,condition,location,description"
    val headFields="id,user_a_id,user_b_id,status,item_a_id,item_b_id,"+
        "item_a:items!matches_item_a_id_fkey("+columns+"),item_b:items!matches_item_b_id_fkey("+columns+")"
    val headQuery=mapOf("select" to headFields,"id" to "eq."+match,
        "or" to "(user_a_id.eq."+who+",user_b_id.eq."+who+")","limit" to "2")
    val headRows=get("matches",headQuery)
    if(headRows.isEmpty())return null
    val head=headRows.single()
    check(uuid(head["id"])==match)
    val a=uuid(head["user_a_id"]);val b=uuid(head["user_b_id"])
    check(a!=b && who in setOf(a,b))
    val status=head["status"] as? String ?:error("Estado indisponível.")
    check(status in setOf("proposal","accepted","completed","cancelled","rejected"))
    val aId=optionalUuid(head,"item_a_id");val bId=optionalUuid(head,"item_b_id")
    check(aId==null || aId!=bId)
    fun field(row:Map<*,*>,key:String,max:Int,multiline:Boolean=false):String? {
        check(row.containsKey(key))
        val value=row[key] ?:return null
        check(value is String && value.length<=max &&
            value.none{it.isISOControl() && (!multiline || it!='\n' && it!='\r' && it!='\t')})
        return value.takeIf{it.isNotBlank()}
    }
    fun decode(id:String,person:String,quantity:Int,nested:Any?):MarketTradeItemPreview {
        if(nested==null)return MarketTradeItemPreview(id,person==who,quantity,"Item indisponível",null,null,null,null,null,true)
        val row=nested as? Map<*,*> ?:error("Item indisponível.")
        check(uuid(row["id"])==id && uuid(row["user_id"])==person)
        val name=field(row,"name",120) ?:error("Nome indisponível.")
        check(row.containsKey("market_value"))
        val cents=row["market_value"]?.let{integer(it,0,Int.MAX_VALUE.toLong())}
        return MarketTradeItemPreview(id,person==who,quantity,name,cents,
            field(row,"category",120),field(row,"condition",40),field(row,"location",240),
            field(row,"description",5000,true),false)
    }
    val raw=get("match_items",mapOf("select" to "match_id,user_id,item_id,side,quantity,item:items("+columns+")",
        "match_id" to "eq."+match,"limit" to "5"))
    check(raw.size<=4)
    val previews=if(raw.isEmpty()){
        // Old one-unit or cash-only contract: use only its exact FK; no synthetic item.
        fun legacy(side:String,id:String?,person:String):MarketTradeItemPreview? {
            val key="item_"+side;check(head.containsKey(key))
            if(id==null){check(head[key]==null);return null}
            return decode(id,person,1,head[key])
        }
        listOfNotNull(legacy("a",aId,a),legacy("b",bId,b))
    } else {
        val ids=mutableSetOf<String>();val seenA=mutableSetOf<String>();val seenB=mutableSetOf<String>()
        val result=raw.map { line->
            check(uuid(line["match_id"])==match)
            val side=line["side"];check(side=="a" || side=="b")
            val person=if(side=="a")a else b
            check(uuid(line["user_id"])==person)
            val id=uuid(line["item_id"]);check(ids.add(id))
            val quantity=integer(line["quantity"],1,9999).toInt()
            if(side=="a"){check(seenA.add(id))}
            else{check(seenB.add(id) && quantity==1)}
            check(line.containsKey("item"))
            decode(id,person,quantity,line["item"])
        }
        check(seenA.size<=3 && seenB.size==1)
        check(aId!=null && aId in seenA || aId==null && seenA.isEmpty())
        check(bId!=null && seenB==setOf(bId))
        result
    }
    // An owner/contract replacement while metadata loaded must never publish it.
    val again=get("matches",headQuery+("select" to "id,user_a_id,user_b_id,status,item_a_id,item_b_id")).singleOrNull() ?:return null
    check(uuid(again["id"])==match && uuid(again["user_a_id"])==a && uuid(again["user_b_id"])==b &&
        again["status"]==status && optionalUuid(again,"item_a_id")==aId && optionalUuid(again,"item_b_id")==bId)
    alive()
    return previews.sortedWith(compareByDescending<MarketTradeItemPreview>{it.mine}.thenBy{it.item})
}
