package app.hypou.explore

import app.hypou.shared.ApiResponse
import app.hypou.shared.ApiRequest
import app.hypou.shared.ApiTransport
import app.hypou.shared.SignInRequired
import app.hypou.shared.ApiHttpException
import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** Live read adapter. The application injects A1's same-origin authenticated transport.
 * Use a main/UI scope owned by the current identity, cancel it on logout, then discard the whole controller.
 * Never turns transport failure into absence; no signed URLs, privileged keys or analytics. Only explicit authenticated bookmarks can write.
 */
class ExploreReadPort(private val api:ApiTransport, private val viewerId:String?, private val scope:CoroutineScope,
                      mediaOrigins:List<String> = emptyList(), private val pageSize:Int=30):ExplorePort, ExploreLivePort, ExploreAccessSignal, ExploreSavedPort, ExploreWishMatchesPort, ExploreSellerSafetyPort, ExploreSellerCatalogPort {
    private var deniedListener:(()->Unit)?=null
    override fun onAccessDenied(listener:(()->Unit)?) {deniedListener=listener}
    override val signedIn:Boolean get()=viewerId!=null
    private val sellerSafety=viewerId?.let { ExploreSellerSafety(it,api) }
    override fun supportsSellerSafety(subject:String)=ExploreSellerRules.validTarget(viewerId,subject)
    override fun sellerAction(subject:String,action:SellerSafetyAction,reason:String,description:String,
                               stillCurrent:()->Boolean,done:(SellerSafetyReceipt)->Unit) {
        val safety=sellerSafety ?: return
        scope.launch {
            val result=safety.perform(subject,action,reason,description,stillCurrent)
            if(isActive)done(result)
        }
    }

    private val origins=mediaOrigins.map{it.trimEnd('/')}.toSet()
    private val uuid=Regex("[a-fA-F0-9]{8}-[a-fA-F0-9]{4}-[a-fA-F0-9]{4}-[a-fA-F0-9]{4}-[a-fA-F0-9]{12}")
    init {
        require(viewerId==null || uuid.matches(viewerId)); require(pageSize in 1..100)
        require(origins.all { Regex("""https://[a-zA-Z0-9.-]+(?::[0-9]{1,5})?""").matches(it) })
    }
    private fun <T> dispatch(success:(T)->Unit,failure:()->Unit,budgetMs:Long=8000,work:suspend ()->T) {
        scope.launch {
            val value=try { withTimeout(budgetMs) { work() } }
            catch(e:TimeoutCancellationException) { if(isActive) failure(); return@launch }
            catch(e:CancellationException) { throw e }
            catch(e:Exception) { if(isActive) failure(); return@launch }
            if(isActive) success(value)
        }
    }
    private suspend fun read(path:List<String>,query:Map<String,String>,body:JsonObject?=null):JsonElement {
        return try {
            val r=api.execute(ApiRequest(if(body==null)"GET" else "POST",listOf("rest","v1")+path,query,body?.toString(),viewerId!=null))
            if(r.status !in 200..299) throw ApiHttpException(r.status)
            Json.parseToJsonElement(r.body)
        } catch(e:ApiHttpException) {
            if(viewerId!=null && (e.status==401 || e.status==403) &&
                path.last() in setOf("items","public_profiles","blocked_users","adaptive_feed","favorites","get_wish_matches")) deniedListener?.invoke()
            throw e
        }
    }
    private fun JsonObject.text(key:String):String? = this[key]?.jsonPrimitive?.contentOrNull
    private fun available()=mutableMapOf("select" to "id,user_id,name,description,category,condition,location,market_value,item_images!inner(position,image_url,focal_x,focal_y,focal_scale),item_videos(video_url,thumbnail_url)",
        "status" to "eq.active","available_quantity" to "gt.0")
    private fun decode(row:JsonObject):ExploreAd {
        val pictures=row.getValue("item_images").jsonArray.map{it.jsonObject}
            .sortedBy{it["position"]?.jsonPrimitive?.intOrNull ?: 0}.mapNotNull{image->
                val url=image.text("image_url")?.takeIf{v->origins.any{v.startsWith(it+"/")} && v.none(Char::isISOControl)} ?: return@mapNotNull null
                fun bounded(k:String,min:Double,max:Double,fallback:Double):Double =
                    (image[k] as? JsonPrimitive)?.doubleOrNull?.takeIf(Double::isFinite)?.coerceIn(min,max) ?: fallback
                url to ExplorePhotoFrame(bounded("focal_x",0.0,100.0,50.0),bounded("focal_y",0.0,100.0,50.0),
                    bounded("focal_scale",1.0,4.0,1.0))
            }
        val images=pictures.map{it.first}
        val v=row["item_videos"]?.jsonArray?.firstOrNull()?.jsonObject
        fun media(value:String?):String?=value?.takeIf { url->origins.any { url.startsWith(it+"/") } && url.none{it.isISOControl()} }
        val video=media(v?.text("video_url"))?.let { ExploreVideo(it,media(v?.text("thumbnail_url")) ?: images.lastOrNull()) }
        return ExploreAd(row.getValue("id").jsonPrimitive.content.also{require(uuid.matches(it))},
            row.getValue("user_id").jsonPrimitive.content.also{require(uuid.matches(it))},row.getValue("name").jsonPrimitive.content,
            row.getValue("category").jsonPrimitive.content,row.getValue("market_value").jsonPrimitive.long,
            row.text("description").orEmpty(),row.text("location").orEmpty(),row.text("condition").orEmpty(),images,video,photoFrames=pictures.map{it.second})
    }
    private fun recommendation(rank:JsonObject,ad:ExploreAd):ExploreCompatibility? {
        // Optional metadata from the authenticated RPC; never infer it from public item rows.
        fun field(k:String)=(rank[k] as? JsonPrimitive)?.takeIf{it.isString}?.content
        val own=field("matched_item_id") ?: return null
        if(!uuid.matches(own) || own.equals(ad.id,true) || !ad.sellerId.equals(field("user_id"),true) ||
            ad.sellerId.equals(viewerId,true))return null
        val name=field("matched_item_name")?.trim()?.takeIf{it.isNotEmpty() && it.length<=300 && it.none(Char::isISOControl)} ?: return null
        val count=(rank["matched_items_count"] as? JsonPrimitive)?.intOrNull?.coerceAtLeast(1) ?: 1
        val thumb=field("matched_item_image")?.takeIf{url->origins.any{url.startsWith(it+"/")} && url.none(Char::isISOControl)}
        return ExploreCompatibility(name,count,thumb)
    }
    private fun inIds(values:List<String>):String { require(values.all(uuid::matches)); return values.joinToString(",","(",")") }
    private fun quoted(s:String)=JsonPrimitive(s).toString()
    private suspend fun blocks():Set<String> {
        val viewer=viewerId ?: return emptySet()
        return read(listOf("blocked_users"),mapOf("select" to "blocked_id","blocker_id" to "eq.$viewer"))
            .jsonArray.map { it.jsonObject.getValue("blocked_id").jsonPrimitive.content.also{v->require(uuid.matches(v))} }.toSet()
    }
    override fun page(criteria:ExploreCriteria,after:ExplorePageKey?,success:(ExploreBatch)->Unit,failure:()->Unit) =
        dispatch(success,failure) {
            val c=criteria
            val visible=after?.verifyVisible.orEmpty().distinct()
            val stillVisible = mutableSetOf<String>()
            // Active/stock/image + both directions of blocks are enforced by the canonical RLS. Batch URLs.
            for(chunk in visible.chunked(40)) {
                val fields=available().apply {put("select","id,item_images!inner(id)");put("id","in."+inIds(chunk))}
                read(listOf("items"),fields).jsonArray.forEach { stillVisible+=it.jsonObject.getValue("id").jsonPrimitive.content }
            }
            val absent=visible.toSet()-stillVisible
            if(viewerId!=null && c.term.isBlank() && c.order=="recent" && c.condition.isEmpty()) {
                val previous = after?.seen.orEmpty(); val old=previous.toSet()
                val body=buildJsonObject {
                    put("p_user_id",viewerId); put("p_limit",pageSize); put("p_excluded",JsonArray(previous.map(::JsonPrimitive)))
                    put("p_filters",buildJsonObject {
                        put("categories",JsonArray(c.categories.sorted().map(::JsonPrimitive))); put("min",c.min)
                        put("max",if(c.max<0) JsonNull else JsonPrimitive(c.max)); put("revisit",after?.revisit==true)
                    })
                }
                val feed=read(listOf("rpc","adaptive_feed"),emptyMap(),body).jsonObject
                val ranks=feed.getValue("items").jsonArray.map{it.jsonObject}.distinctBy{it.getValue("id").jsonPrimitive.content}
                    .associateBy{it.getValue("id").jsonPrimitive.content}
                val fresh=ranks.keys.filterNot{it in old}
                val more=feed.getValue("has_more").jsonPrimitive.boolean
                if(fresh.isEmpty()) ExploreBatch(emptyList(),null,absent,true) else {
                    val params=available().apply { put("id","in."+inIds(fresh)) }
                    val byId=read(listOf("items"),params).jsonArray.map { decode(it.jsonObject) }.associateBy{it.id}
                    val seen=previous+fresh
                    ExploreBatch(fresh.mapNotNull{id->byId[id]?.let{ad->ad.copy(compatibility=recommendation(ranks.getValue(id),ad))}},if(more && seen.size<2000) ExplorePageKey(seen=seen,revisit=after?.revisit==true) else null,absent,true)
                }
            } else {
                val params=available()
                if(viewerId!=null) params["user_id"]="not.in."+inIds((blocks()+viewerId).toList())
                if(c.categories.isNotEmpty()) params["category"]="in."+c.categories.sorted().joinToString(",","(",")",transform=::quoted)
                if(c.condition.isNotEmpty()) params["condition"]="eq."+c.condition
                // ApiRequest has one value per key: 'and' preserves both independent inclusive bounds.
                params["and"]=if(c.max>=0) "(market_value.gte.${c.min},market_value.lte.${c.max})" else "(market_value.gte.${c.min})"
                val term=c.term.trim()
                if(term.isNotEmpty()){
                    val pattern=quoted("%"+term.replace("\\","\\\\").replace("%","\\%").replace("_","\\_")+"%")
                    params["or"]=listOf("name","description","location","category").joinToString(",","(",")"){"$it.ilike.$pattern"}
                }
                val order=when(c.order){"price_asc"->"market_value.asc";"price_desc"->"market_value.desc";else->"created_at.desc"}
                val offset=after?.offset?:0; require(offset>=0 && offset<=Int.MAX_VALUE-pageSize)
                params["order"]="$order,id.desc";params["limit"]=pageSize.toString();params["offset"]=offset.toString()
                val rows=read(listOf("items"),params).jsonArray.map{decode(it.jsonObject)}
                ExploreBatch(rows,if(rows.size==pageSize && offset+rows.size<2000) ExplorePageKey(offset+rows.size) else null,absent)
            }
        }
    private suspend fun hasVisibleAdvertiser(id:String):Boolean {
        require(uuid.matches(id))
        if(id in blocks())return false
        val rows=read(listOf("public_profiles"),mapOf("select" to "user_id","user_id" to "eq.$id","limit" to "1")).jsonArray
        return rows.singleOrNull()?.jsonObject?.text("user_id")?.equals(id,ignoreCase=true)==true
    }
    private suspend fun profile(id:String):Advertiser? {
        check(viewerId!=null) { "Entre para ver o perfil do anunciante." }
        require(uuid.matches(id))
        if(id in blocks()) return null
        return read(listOf("public_profiles"),mapOf("select" to "user_id,display_name,location,bio","user_id" to "eq.$id","limit" to "1"))
            .jsonArray.singleOrNull()?.jsonObject?.let { Advertiser(it.getValue("user_id").jsonPrimitive.content,
                it.text("display_name")?:"Anunciante",it.text("location").orEmpty(),it.text("bio").orEmpty()) }
    }
    // Public active item projection, but the seller profile itself is authenticated and block-scoped.
    override fun supportsSellerCatalog(sellerId:String)=viewerId!=null && uuid.matches(sellerId) && !sellerId.equals(viewerId,true)
    @OptIn(ExperimentalTime::class)
    override fun sellerCatalog(sellerId:String,cursor:ExploreSellerCatalogCursor?,success:(ExploreSellerCatalogPage)->Unit,failure:()->Unit)=dispatch(success,failure) {
        val viewer=viewerId ?: error("Entre para ver o perfil do anunciante.")
        require(uuid.matches(sellerId) && !sellerId.equals(viewer,true))
        fun instant(value:String)=Instant.parse(value.replace(' ','T').replace('t','T').replace('z','Z'))
        if(cursor!=null)require(uuid.matches(cursor.id) && cursor.count in SELLER_CATALOG_PAGE_SIZE until 2000 &&
            cursor.count%SELLER_CATALOG_PAGE_SIZE==0 && instant(cursor.createdAt).toString()==cursor.createdAt)
        require(hasVisibleAdvertiser(sellerId))
        val fields=mutableMapOf("select" to "id,user_id,name,category,location,market_value,status,available_quantity,deleted_at,created_at",
            "user_id" to "eq.$sellerId","status" to "eq.active","available_quantity" to "gt.0","deleted_at" to "is.null",
            "order" to "created_at.desc,id.desc","limit" to (SELLER_CATALOG_PAGE_SIZE+1).toString())
        cursor?.let{fields["or"]="(created_at.lt.\""+it.createdAt+"\",and(created_at.eq.\""+it.createdAt+"\",id.lt."+it.id+"))"}
        val rows=read(listOf("items"),fields).jsonArray
        require(rows.size<=SELLER_CATALOG_PAGE_SIZE+1)
        var previous=cursor
        val cards=rows.map{entry->
            val row=entry.jsonObject
            fun field(k:String)=row[k]?.jsonPrimitive?.takeIf{it.isString}?.content ?:error("Anúncio inválido.")
            fun number(k:String)=row[k]?.jsonPrimitive?.takeUnless{it.isString}?.longOrNull ?:error("Anúncio inválido.")
            val id=field("id").lowercase();val owner=field("user_id").lowercase()
            require(uuid.matches(id) && owner==sellerId.lowercase() && field("status")=="active" &&
                row["deleted_at"]==JsonNull && number("available_quantity") in 1L..9999L)
            val name=field("name");val cents=number("market_value");require(name.isNotBlank() && cents>=100)
            val created=instant(field("created_at"));previous?.let{prior->
                val before=instant(prior.createdAt);require(created<before || created==before && id<prior.id)
            }
            val key=ExploreSellerCatalogCursor(created.toString(),id,(cursor?.count?:0)+1)
            previous=key
            ExploreSellerCatalogItem(id,sellerId,name,field("category"),row.text("location").orEmpty(),cents) to key
        }
        require(cards.map{it.first.id}.distinct().size==cards.size && hasVisibleAdvertiser(sellerId))
        val page=cards.take(SELLER_CATALOG_PAGE_SIZE);val total=(cursor?.count?:0)+page.size
        val more=cards.size>page.size
        ExploreSellerCatalogPage(page.map{it.first},if(more && total<2000)page.last().second.copy(count=total) else null,
            truncated=more && total==2000)
    }
    override fun offerCandidate(id:String,success:(ExploreAd?)->Unit,failure:()->Unit) = dispatch(success,failure) {
        val viewer=viewerId ?: error("Sessão necessária")
        require(uuid.matches(id))
        val fields=available().apply {put("id","eq.$id");put("deleted_at","is.null");put("user_id","neq.$viewer");put("limit","1")}
        val item=read(listOf("items"),fields).jsonArray.singleOrNull()?.let { decode(it.jsonObject) }
        if(item!=null && item.id.equals(id,true) && !item.sellerId.equals(viewer,true) && hasVisibleAdvertiser(item.sellerId)) item else null
    }
    override fun availability(id:String,success:(Boolean)->Unit,failure:()->Unit)=dispatch(success,failure) {
        require(uuid.matches(id))
        val fields=available().apply {put("select","id,item_images!inner(id)");put("id","eq.$id");put("limit","1")}
        val rows=read(listOf("items"),fields).jsonArray
        if(rows.isEmpty()) false else { check(rows.size==1 && rows.single().jsonObject.getValue("id").jsonPrimitive.content.equals(id,true));true }
    }
    override fun reputation(sellerId:String,success:(SellerReputation)->Unit,failure:()->Unit)=dispatch(success,failure) {
        check(viewerId!=null) { "Entre para ver as avaliações." }
        require(uuid.matches(sellerId))
        var after:String?=null;var count=0;var sum=0L
        do {
            val fields=mutableMapOf("select" to "id,score","rated_id" to "eq.$sellerId","order" to "id.asc","limit" to "1000")
            after?.let{fields["id"]="gt.$it"}
            val rows=read(listOf("ratings"),fields).jsonArray
            require(rows.size<=1000)
            for(row in rows){
                val obj=row.jsonObject;val id=obj.getValue("id").jsonPrimitive.content.lowercase()
                require(uuid.matches(id) && (after==null || id>after))
                val score=obj.getValue("score").jsonPrimitive.int;require(score in 1..5)
                sum+=score;count++;after=id
            }
        } while(rows.size==1000)
        // Completed trades is an independent optional signal. Never erase a valid rating on a failed trade-count read.
        val completed=try {
            read(listOf("rpc","get_profile_completed_trades"),emptyMap(),buildJsonObject{put("p_user_id",sellerId)}).jsonPrimitive.intOrNull?.takeIf{it>=0}
        } catch(e:CancellationException){throw e} catch(_:Exception){null}
        SellerReputation(count,if(count==0)null else ((sum*20+count)/(count.toLong()*2)).toInt(),completed)
    }

    override val supportsSaved:Boolean get() = viewerId!=null
    private suspend fun savedRead(query:Map<String,String>):JsonArray {
        val owner=requireNotNull(viewerId)
        return read(listOf("favorites"),query+("user_id" to "eq.$owner")).jsonArray
    }
    override fun savedIds(ok:(Set<String>)->Unit,fail:()->Unit)=dispatch(ok,fail){
        check(viewerId!=null)
        val ids=linkedSetOf<String>();var last:String?=null
        do {
            val q=mutableMapOf("select" to "item_id","order" to "item_id.asc","limit" to "500")
            last?.let{q["item_id"]="gt.$it"}
            val page=savedRead(q);require(page.size<=500)
            for(v in page){
                val id=v.jsonObject.getValue("item_id").jsonPrimitive.content.lowercase()
                require(uuid.matches(id) && (last==null || id>last));last=id;ids.add(id)
            }
        }while(page.size==500)
        ids.toSet()
    }
    override fun savedCatalog(ok:(List<ExploreAd>)->Unit,fail:()->Unit)=dispatch(ok,fail){ readSavedCatalog() }
    /** Read-only catalog shared with the member profile, independent of the feed's single UI observer.
     * The owning HostMember fences the call against logout/account changes. */
    @Throws(Exception::class)
    suspend fun readSavedCatalog(expectedOwner:String):List<ExploreAd> {
        require(viewerId!=null && expectedOwner.lowercase()==viewerId.lowercase())
        return withTimeout(8000) { readSavedCatalog() }
    }
    private suspend fun readSavedCatalog():List<ExploreAd>{
        check(viewerId!=null)
        val blocked=blocks();val out=mutableListOf<ExploreAd>()
        val fields=available().getValue("select")
        var cursor:String?=null;val visited=mutableSetOf<String>()
        do {
            val q=mutableMapOf("select" to "id,user_id,created_at,items!inner($fields)",
                "items.status" to "eq.active","items.available_quantity" to "gt.0","items.deleted_at" to "is.null",
                "order" to "created_at.desc,id.desc","limit" to "500")
            cursor?.let{q["or"]=it}
            val page=savedRead(q);require(page.size<=500)
            val ads=page.map{entry->
                val row=entry.jsonObject
                require(row.getValue("user_id").jsonPrimitive.content==viewerId){"Conta inválida."}
                decode(row.getValue("items").jsonObject)
            }.filter{it.sellerId !in blocked}
            val allowed=mutableSetOf<String>()
            for(chunk in ads.map{it.sellerId}.distinct().chunked(100)){
                val r=read(listOf("public_profiles"),mapOf("select" to "user_id","user_id" to "in."+inIds(chunk))).jsonArray
                for(v in r){val id=v.jsonObject.getValue("user_id").jsonPrimitive.content;require(id in chunk);allowed.add(id)}
            }
            out+=ads.filter{it.sellerId in allowed}
            if(page.size==500){
                val end=page.last().jsonObject;val id=end.getValue("id").jsonPrimitive.content
                val time=end.getValue("created_at").jsonPrimitive.content
                require(uuid.matches(id) && visited.add(id) && Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9:.+Z-]{8,32}").matches(time))
                cursor="(created_at.lt.$time,and(created_at.eq.$time,id.lt.$id))"
            }
        }while(page.size==500)
        return out.distinctBy{it.id}
    }
    /** A transport failure gives no receipt. Only retry reads; cancellation and expired sessions are terminal. */
    private suspend fun favoriteResponse(request:ApiRequest):ApiResponse? {
        return try { api.execute(request) }
        catch(e:CancellationException){throw e}
        catch(e:SignInRequired){deniedListener?.invoke();throw e}
        catch(e:ApiHttpException){ApiResponse(e.status,"")}
        catch(_:Exception){null}
    }
    private fun checkFavoriteAccess(status:Int?) {
        if(status==null)return
        if(status==401 || status==403){deniedListener?.invoke(); throw ApiHttpException(status)}
    }
    override fun setSaved(id:String,wanted:Boolean,ok:()->Unit,fail:()->Unit)=dispatch({_:Unit->ok()},fail,13000) {
        val owner=requireNotNull(viewerId);require(uuid.matches(id))
        val scoped=mapOf("user_id" to "eq.$owner","item_id" to "eq.$id")
        val favorites=listOf("rest","v1","favorites")
        val request=if(wanted)ApiRequest("POST",favorites,body=buildJsonObject{put("user_id",owner);put("item_id",id)}.toString(),authenticated=true)
            else ApiRequest("DELETE",favorites,query=scoped,authenticated=true)
        val status=withTimeoutOrNull(8000){favoriteResponse(request)}?.status
        checkFavoriteAccess(status)
        val ambiguous=status==null || status==0 || status in 500..599
        if(status!=null && !ambiguous && status !in 200..299 && !(wanted && status==409)) throw ApiHttpException(status)
        val receipt=ApiRequest("GET",favorites,query=scoped+mapOf("select" to "item_id","limit" to "1"),authenticated=true)
        val delays=if(ambiguous) listOf(0L,400L,800L,1200L) else listOf(0L)
        // The write is never repeated. Match the app's 5s receipt window; a known write still requires one proof.
        withTimeout(5000) {
            for(wait in delays){
                delay(wait)
                val response=favoriteResponse(receipt)
                checkFavoriteAccess(response?.status)
                if(response==null || response.status==0 || response.status in 500..599)continue
                if(response.status !in 200..299)throw ApiHttpException(response.status)
                val proof=Json.parseToJsonElement(response.body).jsonArray
                require(proof.size<=1 && proof.all{it.jsonObject.getValue("item_id").jsonPrimitive.content==id})
                if(proof.isNotEmpty()==wanted)return@withTimeout
            }
            error("Favorito não confirmado.")
        }
    }

    override val supportsWishMatches:Boolean get()=signedIn
    override fun wishMatches(offset:Int,ok:(ExploreWishMatchPage)->Unit,fail:()->Unit)=dispatch(ok,fail){
        check(viewerId!=null);require(offset>=0)
        // HTTP POST is the PostgREST RPC envelope. The existing STABLE SQL function is read-only,
        // binds ownership through auth.uid() and does not accept a viewer id or raw wish contents.
        val rows=read(listOf("rpc","get_wish_matches"),emptyMap(),buildJsonObject{put("p_offset",offset)}).jsonArray
        require(rows.size<=30)
        val total=rows.firstOrNull()?.jsonObject?.getValue("total")?.jsonPrimitive?.long ?: 0L
        require(total>=0)
        val data=rows.map { entry ->
            val r=entry.jsonObject
            require(r.getValue("total").jsonPrimitive.long==total)
            val id=r.getValue("item_id").jsonPrimitive.content.lowercase()
            val name=r.getValue("name").jsonPrimitive.content
            val cents=r.getValue("market_value").jsonPrimitive.long
            require(uuid.matches(id) && name.isNotBlank() && cents>=0)
            val thumb=r.text("image_url")?.takeIf { v->origins.any { v.startsWith(it+"/") } && v.none{it.isISOControl()} }
            ExploreWishMatch(id,name,r.text("location"),cents,thumb)
        }
        ExploreWishMatchPage(data,total)
    }

    override fun listing(id:String,success:(ExploreAd?)->Unit,failure:()->Unit) = dispatch(success,failure) {
        require(uuid.matches(id))
        val cards=read(listOf("items"),available().apply{
            put("id","eq.$id");put("limit","1")
            if(viewerId!=null)put("deleted_at","is.null")
        }).jsonArray
        require(cards.size<=1)
        val item=cards.singleOrNull()?.let{decode(it.jsonObject)}
        if(item!=null) require(item.id.equals(id,true))
        if(item!=null && hasVisibleAdvertiser(item.sellerId)) item else null
    }
    override fun advertiser(id:String,success:(Advertiser?)->Unit,failure:()->Unit)=dispatch(success,failure){profile(id)}
}
