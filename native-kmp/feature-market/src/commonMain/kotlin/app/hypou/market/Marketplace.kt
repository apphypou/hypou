package app.hypou.market

data class MarketRequest(val method:String,val path:String,val query:Map<String,String> = emptyMap(),
    val body:Map<String,Any?> = emptyMap(), val headers:Map<String,String> = emptyMap(), val uploadPhotoID:String?=null)
data class MarketReply(val status:Int,val rows:List<Map<String,Any?>> = emptyList(),val value:Any?=null) {
    fun ok() = status in 200..299
    fun requireSuccess() { check(ok()) { "O serviço não confirmou a operação (HTTP $status)." } }
}
fun interface MarketTransport {
    /** Must attach current session to configured origin only. Return HTTP errors as MarketReply.
     * For transport loss (except cancellation) return status=0; supply JPEG bytes by uploadPhotoID. */
    suspend fun send(request:MarketRequest):MarketReply
}
class DefinitiveOfferRejection(status:Int):Exception("A proposta foi recusada pelo serviço (HTTP "+status+").")
data class MarketPriceReview(val warning:String?=null)
data class MarketModeration(val state:String,val reason:String)
interface MarketRepository {
    @Throws(Exception::class) suspend fun listings():List<MarketListing>
    @Throws(Exception::class) suspend fun wishes():List<MarketWish>
    @Throws(Exception::class) suspend fun trades():List<MarketTrade>
    @Throws(Exception::class) suspend fun price(listing:MarketListing):MarketPriceReview
    @Throws(Exception::class) suspend fun save(listing:MarketListing):MarketModeration
    @Throws(Exception::class) suspend fun saveWish(wish:MarketWish)
    @Throws(Exception::class) suspend fun submit(offer:MarketOffer):String
    @Throws(Exception::class) suspend fun act(action:MarketAction,trade:MarketTrade)
}

/** Readback uses both stable IDs and owner filters. Session/RLS remains authoritative. */
class RemoteMarketplace(owner:String, private val origin:String, private val transport:MarketTransport):MarketRepository, MarketPages, MarketReplay, MarketPreviewSource, MarketTradeDetailsSource, MarketRatingSource, MarketWishManagement, MarketOwnedListingActions {
    private val owner=MarketRules.uuid(owner)
    init { require(Regex("https://[A-Za-z0-9.-]+(:[0-9]+)?").matches(origin)) }
    private val repr=mapOf("Prefer" to "return=representation")
    private val items="rest/v1/items"; private val images="rest/v1/item_images"; private val matches="rest/v1/matches"
    private val wants="rest/v1/wishlist_items"
    private fun ownerFilter(id:String)=mapOf("id" to "eq."+MarketRules.uuid(id),"user_id" to "eq."+owner)
    private suspend fun send(method:String,path:String,q:Map<String,String> = emptyMap(),body:Map<String,Any?> = emptyMap(),h:Map<String,String> = emptyMap()) =
        transport.send(MarketRequest(method,path,q,body,h))
    private fun eqUUID(raw:Any?,id:String)=raw is String && raw.equals(id,ignoreCase=true)
    private fun Map<String,Any?>.text(key:String)=this[key] as? String ?: error("Campo ausente: "+key)
    private fun Map<String,Any?>.int(key:String,default:Int?=null)=(this[key] as? Number)?.toInt() ?: default ?: error("Campo ausente: "+key)
    private fun uncertain(status:Int) = status==0 || status>=500
    private val listingRemoval=OwnedListingRemoval(owner,transport)
    override suspend fun removeOwnedListing(id:String,userConfirmed:Boolean)=listingRemoval.remove(id,userConfirmed)
    override suspend fun isOwnedListingRemoved(id:String)=MarketRemovalState(listingRemoval.removed(id))
    private val wishManagement=OwnedWishes(owner,transport)
    override suspend fun wishPage(before:MarketCursor?)=wishManagement.page(before)
    override suspend fun saveManagedWish(wish:MarketWish)=saveWish(wish)
    override suspend fun setWishActive(id:String,version:String,active:Boolean)=wishManagement.change(id,version,active)
    override suspend fun deleteWish(id:String,version:String)=wishManagement.change(id,version,null)
    private val rating=MarketRatings(owner,transport)
    override suspend fun ratingContext(id:String)=rating.context(id)
    override suspend fun sendRating(review:MarketRatingContext,score:Int,comment:String)=rating.send(review,score,comment)
    override suspend fun tradeDetail(id:String)=fetchTradeDetail(owner,id,transport)
    override suspend fun listings():List<MarketListing> {
        val r=send("GET",items,mapOf("select" to "id,status,name,description,location,category,condition,stock_quantity,reserved_quantity,market_value,margin_up,margin_down,item_images(id,position)",
            "user_id" to "eq."+owner,"deleted_at" to "is.null","status" to "neq.deleted","order" to "created_at.desc"))
        r.requireSuccess()
        return r.rows.map { row ->
            val photos=(row["item_images"] as? List<*>)?.map { it as? Map<*,*> ?: error("Foto inválida.") }
                ?.sortedBy { (it["position"] as? Number)?.toInt() ?: 0 }?.map { MarketPhoto(it["id"] as String,true) } ?: emptyList()
            val draft=MarketListing(row.text("id"),row.text("name"),row["description"] as? String ?: "",row.text("category"),row["condition"] as? String ?: "used",row["location"] as? String ?: "",
                row.int("market_value"),row.int("stock_quantity",1),photos,false,row.int("margin_down",10),row.int("margin_up",15),true)
            draft.copy(editContext=Revision(MarketRules.uuid(draft.id),row.text("status"),row.int("reserved_quantity",0),draft.fields().mapValues{it.value.toString()},photos.map{MarketRules.uuid(it.id)}).token())
        }
    }
    override suspend fun wishes():List<MarketWish> {
        val r=send("GET",wants,mapOf("select" to "id,name,details,updated_at","user_id" to "eq."+owner,"order" to "created_at.desc,id.desc")); r.requireSuccess()
        return r.rows.map { MarketWish(it.text("id"),it.text("name"),it["details"] as? String ?: "",it.text("updated_at")) }
    }
    private fun trade(row:Map<String,Any?>):MarketTrade {
        val sideA=eqUUID(row["user_a_id"],owner); check(sideA || eqUUID(row["user_b_id"],owner))
        fun title(key:String)=(row[key] as? Map<*,*>)?.get("name") as? String ?: "Dinheiro"
        return MarketTrade(row.text("id"),title("item_a")+" ↔ "+title("item_b"),row.text("status"),sideA,row["confirmed_by_a"]==true,row["confirmed_by_b"]==true)
    }
    private val tradeSelect="id,created_at,status,user_a_id,user_b_id,confirmed_by_a,confirmed_by_b,cash_amount_cents,cash_payer_user_id,item_a:items!matches_item_a_id_fkey(id,name),item_b:items!matches_item_b_id_fkey(id,name)"
    override suspend fun tradePage(before:MarketCursor?,scope:MarketScope):MarketTradePage {
        val member="or(user_a_id.eq."+owner+",user_b_id.eq."+owner+")"
        val q=mutableMapOf("select" to tradeSelect,"order" to "created_at.desc,id.desc","limit" to "31")
        if(before==null) q["or"]="(user_a_id.eq."+owner+",user_b_id.eq."+owner+")"
        else {
            val time="\""+before.timestamp+"\""
            // Combining predicates under one and() avoids overwriting membership with a second 'or' key.
            q["and"]="("+member+",or(created_at.lt."+time+",and(created_at.eq."+time+",id.lt."+MarketRules.uuid(before.id)+")))"
        }
        when(scope) {
            MarketScope.SENT,MarketScope.RECEIVED -> {
                q[if(scope==MarketScope.SENT) "user_a_id" else "user_b_id"]="eq."+owner
                q["status"]="not.in.(rejected,completed,cancelled)"
            }
            MarketScope.CANCELLED -> q["status"]="in.(rejected,cancelled)"
            MarketScope.COMPLETED -> q["status"]="eq.completed"
            MarketScope.ALL -> Unit
        }
        val r=send("GET",matches,q);r.requireSuccess();check(r.rows.size<=31){"Página excedeu o tamanho solicitado."}
        val visible=r.rows.take(30); val last=visible.lastOrNull()
        val next=if(r.rows.size==31 && last!=null) MarketCursor(last.text("created_at"), MarketRules.uuid(last.text("id"))) else null
        if(visible.isEmpty())return MarketTradePage(emptyList(),null)
        val ids=visible.map{MarketRules.uuid(it.text("id"))}
        val details=send("GET","rest/v1/match_items",mapOf("select" to "match_id,side,quantity,item:item_id(id,name)","match_id" to "in.("+ids.joinToString(",")+")"));details.requireSuccess()
        val grouped=details.rows.groupBy{MarketRules.uuid(it.text("match_id"))};check(grouped.keys.all{it in ids})
        return MarketTradePage(visible.map{row->
            val trade=trade(row);val entries=grouped[MarketRules.uuid(trade.id)].orEmpty()
            val amount=row.int("cash_amount_cents",0);require(amount>=0)
            fun label(side:String):String {
                val lines=entries.filter{it["side"]==side}.mapNotNull { line->
                    val name=(line["item"] as? Map<*,*>)?.get("name") as? String ?:return@mapNotNull null
                    val n=line.int("quantity",1);require(MarketRules.stock(n));if(n>1)n.toString()+" × "+name else name
                }.toMutableList()
                if(lines.isEmpty())((row["item_"+side] as? Map<*,*>)?.get("name") as? String)?.let(lines::add)
                if(amount>0 && row["cash_payer_user_id"]==row["user_"+side+"_id"])lines+= "R$ "+(amount/100)+","+(amount%100).toString().padStart(2,'0')
                return lines.joinToString(" + ").ifBlank{"—"}
            }
            trade.copy(title=label("a")+" ↔ "+label("b"))
        },next)
    }
    override suspend fun trades():List<MarketTrade> {
        val seen=mutableSetOf<MarketCursor>();val trades=linkedMapOf<String,MarketTrade>();var cursor:MarketCursor?=null
        do {
            val page=tradePage(cursor,MarketScope.ALL)
            page.trades.forEach { trades.getOrPut(MarketRules.uuid(it.id)) {it} }
            cursor=page.next
            check(cursor==null || seen.add(cursor)){"Paginação sem progresso. Atualize para tentar novamente."}
        } while(cursor!=null)
        return trades.values.toList()
    }
    override suspend fun price(listing:MarketListing):MarketPriceReview {
        listing.validate()
        if(listing.revision()?.let{!listing.needsPrice(it)}==true)return MarketPriceReview()
        val r=send("POST","functions/v1/validate-item-price",body=mapOf("name" to listing.name.trim(),"category" to listing.category,"condition" to listing.condition,
            "value_cents" to listing.priceCents,"ai_consent_version" to "2026-09-27"))
        val obj=r.value as? Map<*,*>
        return when {
            !r.ok() || obj?.get("unavailable")==true || obj?.get("valid") !is Boolean -> MarketPriceReview("Não conseguimos validar o preço. Confirme o valor antes de continuar.")
            obj["valid"]==false -> MarketPriceReview(obj["reason"] as? String ?: "Confirme o preço antes de continuar.")
            else -> MarketPriceReview()
        }
    }
    override suspend fun save(listing:MarketListing) = writeListing(listing,null,false)
    override suspend fun writeListing(listing:MarketListing,journal:MarketProgress?,retry:Boolean):MarketModeration {
        listing.validate(); val id=MarketRules.uuid(listing.id)
        val q=ownerFilter(id)+mapOf("deleted_at" to "is.null","status" to "neq.deleted")
        val revision=listing.revision();if(revision!=null)return writeEdited(listing,revision,journal,retry,q)
        val record=mapOf("name" to listing.name.trim(),"description" to listing.detailsText.trim(),"location" to listing.location.trim(),"category" to listing.category,
            "condition" to listing.condition,"stock_quantity" to listing.stock,"market_value" to listing.priceCents,"margin_up" to listing.marginUp,"margin_down" to listing.marginDown,"status" to "pending_moderation")
        if(retry && journal?.phase()=="moderation") {
            val check=send("POST","rest/v1/rpc/my_item_moderation_receipt",body=mapOf("p_item_id" to id))
            check.requireSuccess()
            val row=(check.value as? Map<*,*>) ?: check.rows.singleOrNull()
            if(row?.get("status") in listOf("active","rejected")) return MarketModeration(if(row?.get("status")=="active") "approved" else "rejected",row?.get("moderation_reason") as? String ?: "")
        }
        val priorPhase=journal?.phase()
        var known=priorPhase=="media" || priorPhase=="moderation"
        if(retry && !known) {
            val read=send("GET",items,q+("select" to "id,name,description,location,category,condition,stock_quantity,market_value,margin_up,margin_down"))
            read.requireSuccess();val row=read.rows.singleOrNull()
            if(row!=null) {
                val same=eqUUID(row["id"],id) && record.filterKeys{it!="status"}.all{(k,v)->row[k]==v || row[k] is Number && v is Number && (row[k] as Number).toLong()==v.toLong()}
                if(!listing.editing && !same) error("O anúncio mudou. Recarregue antes de continuar.")
                known=same
            }
        }
        if(!known) {
        if (listing.editing) {
            val r=send("PATCH",items,q,record,repr); r.requireSuccess(); check(r.rows.size==1) { "Anúncio indisponível." }
        } else {
            val r=send("POST",items,body=record+mapOf("id" to id,"user_id" to owner),h=repr)
            if(!r.ok()) {
                if(!uncertain(r.status) && r.status!=409) r.requireSuccess()
                val read=send("GET",items,q+("select" to "id,name,description,location,category,condition,stock_quantity,market_value,margin_up,margin_down"))
                read.requireSuccess(); val row=read.rows.singleOrNull()
                check(row!=null && eqUUID(row["id"],id) && record.filterKeys { it!="status" }.all { (k,v)->row[k]==v || row[k] is Number && v is Number && (row[k] as Number).toLong()==v.toLong() }) { "Não foi possível confirmar este anúncio; não o reenviamos." }
            }
        }
        }
        if(priorPhase!="moderation") {
            journal?.record("media")
            listing.photos.forEachIndexed { pos, photo -> if (!photo.existing) upload(id,photo,pos,listing.editing,retry) }
            journal?.record("moderation")
        }
        return moderate(id)
    }
    private suspend fun moderate(id:String):MarketModeration {
        val r=send("POST","functions/v1/moderate-item",body=mapOf("item_id" to id,"ai_consent_version" to "2026-09-27"))
        if(!r.ok() && (uncertain(r.status) || r.status==409)) {
            val check=send("POST","rest/v1/rpc/my_item_moderation_receipt",body=mapOf("p_item_id" to id))
            if(check.ok()) {
                val row=(check.value as? Map<*,*>) ?: check.rows.singleOrNull()
                if(row?.get("status") in listOf("active","rejected")) return MarketModeration(if(row?.get("status")=="active") "approved" else "rejected",row?.get("moderation_reason") as? String ?: "")
            }
        }
        r.requireSuccess(); val value=r.value as? Map<*,*> ?: error("Retorno de moderação inválido.")
        val approved=value["approved"] as? Boolean ?: error("Retorno de moderação inválido.")
        return MarketModeration(if(value["queued"]==true) "queued" else if(approved) "approved" else "rejected",value["reason"] as? String ?: error("Motivo ausente."))
    }
    private suspend fun writeEdited(d:MarketListing,rev:Revision,journal:MarketProgress?,retry:Boolean,q:Map<String,String>):MarketModeration {
        val id=rev.item
        val changes=d.changes(rev)
        // Owner and item scoping are mandatory for every write/readback. RLS remains authoritative.
        val selection="id,status,reserved_quantity,"+editKeys.joinToString(",")+",item_images(id)"
        suspend fun live():Map<String,Any?> {
            val read=send("GET",items,q+("select" to selection));read.requireSuccess()
            return read.rows.singleOrNull()?.takeIf{eqUUID(it["id"],id)} ?: error("Anúncio indisponível.")
        }
        fun photographs(row:Map<String,Any?>)= (row["item_images"] as? List<*> ?: error("Fotos indisponíveis.")).map{
            MarketRules.uuid((it as? Map<*,*>)?.get("id") as? String ?: error("Foto inválida."))
        }.toSet()
        val saved=live();val phase=journal?.phase()
        if(retry && phase=="moderation") {
            val r=send("POST","rest/v1/rpc/my_item_moderation_receipt",body=mapOf("p_item_id" to id));r.requireSuccess()
            val receipt=(r.value as? Map<*,*>) ?: r.rows.singleOrNull()
            if(receipt?.get("status") in listOf("active","rejected"))return MarketModeration(if(receipt?.get("status")=="active")"approved" else "rejected",receipt?.get("moderation_reason") as? String ?: "")
        }
        if (phase!="media" && phase!="moderation") {
            check("stock_quantity" !in changes || d.stock >= saved.int("reserved_quantity",0)){"O estoque reservado mudou. Recarregue o anúncio."}
            val patch:MutableMap<String,Any?> = changes.filter{(k,v)->
                val current=saved[k]?.toString() ?: ""
                check(current==rev.original[k] || current==v.toString()){"O anúncio foi alterado em outro dispositivo. Recarregue antes de salvar."}
                current!=v.toString()
            }.toMutableMap()
            if("location" in patch){patch["latitude"]=null;patch["longitude"]=null}
            if(d.restock(rev))patch["status"]="pending_moderation"
            if(patch.isNotEmpty()){val r=send("PATCH",items,q,patch,repr);r.requireSuccess();check(r.rows.size==1){"Anúncio indisponível."}}
        }
        if(phase!="moderation") {
            journal?.record("media")
            d.photos.forEachIndexed{index,p->if(!p.existing)upload(id,p,index,true,retry)}
            val removals=d.removed(rev)
            if(removals.isNotEmpty()) {
                val actual=photographs(live())
                check((actual-removals.toSet()).isNotEmpty()){"A última foto não pode ser removida. Adicione uma substituta."}
                for(photo in removals.filter{it in actual}) {
                    val r=send("DELETE",images,mapOf("id" to "eq."+photo,"item_id" to "eq."+id))
                    if(!r.ok() && !(uncertain(r.status) && photo !in photographs(live())))r.requireSuccess()
                }
            }
            if(!d.moderates(rev))return MarketModeration("saved","Alterações salvas.")
            if(saved["status"]!="pending_moderation"){
                val pending=send("PATCH",items,q,mapOf("status" to "pending_moderation"),repr);pending.requireSuccess();check(pending.rows.size==1)
            }
            journal?.record("moderation")
        }
        return moderate(id)
    }
    override suspend fun previews(itemId:String):Map<String,String> {
        val id=MarketRules.uuid(itemId);val r=send("GET",items,ownerFilter(id)+mapOf("select" to "id,item_images(id,image_url)","deleted_at" to "is.null","status" to "neq.deleted"));r.requireSuccess()
        val row=r.rows.singleOrNull() ?: return emptyMap();check(eqUUID(row["id"],id))
        val prefixes=listOf(origin+"/functions/v1/item-media/item-images/",origin+"/storage/v1/object/public/item-images/")
        val resolved=mutableMapOf<String,String>()
        for(entry in (row["item_images"] as? List<*>).orEmpty().take(10)) {
            val image=entry as? Map<*,*> ?:continue;val key=MarketRules.uuid(image["id"] as? String ?:continue)
            val raw=image["image_url"] as? String ?:continue;val prefix=prefixes.firstOrNull{raw.startsWith(it)} ?:continue
            val path=raw.removePrefix(prefix)
            if(!path.startsWith(owner+"/"+id+"/") || !Regex("[A-Za-z0-9_-]+\\.[A-Za-z0-9]+").matches(path.substringAfterLast('/')) || path.count{it=='/'}!=2)continue
            resolved[path]=key
        }
        if(resolved.isEmpty())return emptyMap()
        val result=send("POST","storage/v1/object/sign/item-images",body=mapOf("expiresIn" to 600,"paths" to resolved.keys.toList()));result.requireSuccess()
        return buildMap { for(signed in result.rows) {
            val path=signed["path"] as? String ?:continue;val key=resolved[path] ?:continue
            val value=signed["signedURL"] as? String ?:continue
            val expected="/object/sign/item-images/"+path+"?token="
            if(value.startsWith(expected) && value.removePrefix(expected).matches(Regex("[A-Za-z0-9._~%-]+")))
                put(key,origin+"/storage/v1"+value)
        }}
    }
    private suspend fun upload(id:String,photo:MarketPhoto,pos:Int,editing:Boolean,retry:Boolean) {
        val key="item-images/"+owner+"/"+id+"/"+MarketRules.uuid(photo.id)+".jpg"
        val url=origin+"/functions/v1/item-media/"+key
        suspend fun registered():Boolean { val r=send("GET",images,mapOf("item_id" to "eq."+id,"image_url" to "eq."+url,"select" to "id"));r.requireSuccess();return r.rows.isNotEmpty() }
        if(registered()) return
        val alreadyStored=if(retry) {
            val probe=send("HEAD","storage/v1/object/"+key)
            if(!probe.ok() && probe.status!=404) probe.requireSuccess()
            probe.ok()
        } else false
        if(!alreadyStored) {
        val write=transport.send(MarketRequest("POST","storage/v1/object/"+key,headers=mapOf("x-upsert" to "false","Content-Type" to "image/jpeg"),uploadPhotoID=photo.id))
        if(!write.ok()) {
            if(!uncertain(write.status) && write.status!=409 && write.status!=400) write.requireSuccess()
            send("HEAD","storage/v1/object/"+key).requireSuccess()
        }
        }
        val registration=if(editing) send("POST","rest/v1/rpc/append_item_image",body=mapOf("p_item_id" to id,"p_image_url" to url,"p_focal_x" to 50,"p_focal_y" to 50,"p_focal_scale" to 1))
            else send("POST",images,body=mapOf("item_id" to id,"position" to pos,"image_url" to url,"focal_x" to 50,"focal_y" to 50,"focal_scale" to 1))
        if(!registration.ok() && !(uncertain(registration.status) && registered())) registration.requireSuccess()
    }
    override suspend fun saveWish(wish:MarketWish) {
        wish.validate(); val payload=mapOf("name" to wish.name.trim(),"details" to wish.details.trim().ifEmpty { null })
        val r=if(wish.version==null) send("POST",wants,body=payload+mapOf("id" to MarketRules.uuid(wish.id),"user_id" to owner),h=repr)
            else send("PATCH",wants,ownerFilter(wish.id)+("updated_at" to "eq."+wish.version),payload,repr)
        if((!r.ok() && (uncertain(r.status) || r.status==409)) || (r.ok() && r.rows.isEmpty())) {
            val latest=send("GET",wants,ownerFilter(wish.id)+("select" to "name,details")); latest.requireSuccess()
            check(latest.rows.singleOrNull()?.let { row -> payload.all { (k,v)->row[k]==v } }==true) { "Este desejo mudou. Recarregue antes de editar." }
        } else r.requireSuccess()
    }
    override suspend fun priorOffer(requestId:String):String? {
        val r=send("POST","rest/v1/rpc/get_proposal_submission_receipt",body=mapOf("p_request_id" to MarketRules.uuid(requestId)));r.requireSuccess()
        if(r.value==null) return null
        return MarketRules.uuid(r.value as? String ?: error("Comprovante de proposta inválido."))
    }
    override suspend fun submit(offer:MarketOffer):String {
        offer.validate(); val req=MarketRules.uuid(offer.requestId)
        var r=send("POST","rest/v1/rpc/create_proposal_with_receipt",body=mapOf("p_request_id" to req,"p_my_item_ids" to offer.lines.map { MarketRules.uuid(it.id) },
            "p_their_item_id" to MarketRules.uuid(offer.target),"p_cash_amount_cents" to offer.cash,"p_quantities" to offer.lines.map { it.quantity }))
        if(!r.ok() && !uncertain(r.status))throw DefinitiveOfferRejection(r.status)
        if(uncertain(r.status)) r=send("POST","rest/v1/rpc/get_proposal_submission_receipt",body=mapOf("p_request_id" to req))
        r.requireSuccess(); return MarketRules.uuid(r.value as? String ?: error("Sem comprovante da proposta."))
    }
    override suspend fun act(action:MarketAction,trade:MarketTrade) {
        require(action in trade.actions()); val id=MarketRules.uuid(trade.id)
        val r=send("POST","rest/v1/rpc/"+action.rpc,body=mapOf("p_match_id" to id))
        if(uncertain(r.status)) {
            val read=send("GET",matches,mapOf("select" to tradeSelect+",cancelled_by","id" to "eq."+id,"or" to "(user_a_id.eq."+owner+",user_b_id.eq."+owner+")")); read.requireSuccess()
            val receipt=read.rows.singleOrNull()?.takeIf{eqUUID(it["id"],id)};val current=receipt?.let(::trade)
            if(current!=null && when(action) {
                    MarketAction.ACCEPT -> current.status in listOf("accepted","completed"); MarketAction.REJECT -> current.status=="rejected"
                    MarketAction.CANCEL -> current.status=="cancelled" && eqUUID(receipt["cancelled_by"],owner); MarketAction.CONFIRM -> current.status in listOf("accepted","completed") && current.mineConfirmed
                }) return
        }
        r.requireSuccess(); check(r.value!=false && r.value!=null) { "Alteração não confirmada." }
    }
}
