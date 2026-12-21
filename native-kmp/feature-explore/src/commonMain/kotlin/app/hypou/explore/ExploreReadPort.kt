package app.hypou.explore

import app.hypou.shared.ApiRequest
import app.hypou.shared.ApiTransport
import app.hypou.shared.ApiHttpException
import kotlinx.coroutines.*
import kotlinx.serialization.json.*

/** Live read adapter. The application injects A1's same-origin authenticated transport.
 * Use a main/UI scope owned by the current identity, cancel it on logout, then discard the whole controller.
 * Never turns transport failure into absence; no signed URLs, privileged keys, analytics or writes are generated.
 */
class ExploreReadPort(private val api:ApiTransport, private val viewerId:String?, private val scope:CoroutineScope,
                      mediaOrigins:List<String> = emptyList(), private val pageSize:Int=30):ExplorePort, ExploreLivePort, ExploreAccessSignal {
    private var deniedListener:(()->Unit)?=null
    override fun onAccessDenied(listener:(()->Unit)?) {deniedListener=listener}
    override val signedIn:Boolean get()=viewerId!=null
    private val origins=mediaOrigins.map{it.trimEnd('/')}.toSet()
    private val uuid=Regex("[a-fA-F0-9]{8}-[a-fA-F0-9]{4}-[a-fA-F0-9]{4}-[a-fA-F0-9]{4}-[a-fA-F0-9]{12}")
    init {
        require(viewerId==null || uuid.matches(viewerId)); require(pageSize in 1..100)
        require(origins.all { Regex("""https://[a-zA-Z0-9.-]+(?::[0-9]{1,5})?""").matches(it) })
    }
    private fun <T> dispatch(success:(T)->Unit,failure:()->Unit,work:suspend ()->T) {
        scope.launch {
            val value=try { withTimeout(8000) { work() } }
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
                path.last() in setOf("items","public_profiles","blocked_users","adaptive_feed")) deniedListener?.invoke()
            throw e
        }
    }
    private fun JsonObject.text(key:String):String? = this[key]?.jsonPrimitive?.contentOrNull
    private fun available()=mutableMapOf("select" to "id,user_id,name,description,category,condition,location,market_value,item_images!inner(position,image_url),item_videos(video_url,thumbnail_url)",
        "status" to "eq.active","available_quantity" to "gt.0")
    private fun decode(row:JsonObject):ExploreAd {
        val images=row.getValue("item_images").jsonArray.map{it.jsonObject}.sortedBy{it["position"]?.jsonPrimitive?.intOrNull ?: 0}
            .mapNotNull{it.text("image_url")}.filter{url->origins.any { url.startsWith(it+"/") } && url.none{it.isISOControl()} }
        val v=row["item_videos"]?.jsonArray?.firstOrNull()?.jsonObject
        fun media(value:String?):String?=value?.takeIf { url->origins.any { url.startsWith(it+"/") } && url.none{it.isISOControl()} }
        val video=media(v?.text("video_url"))?.let { ExploreVideo(it,media(v?.text("thumbnail_url")) ?: images.lastOrNull()) }
        return ExploreAd(row.getValue("id").jsonPrimitive.content.also{require(uuid.matches(it))},
            row.getValue("user_id").jsonPrimitive.content.also{require(uuid.matches(it))},row.getValue("name").jsonPrimitive.content,
            row.getValue("category").jsonPrimitive.content,row.getValue("market_value").jsonPrimitive.long,
            row.text("description").orEmpty(),row.text("location").orEmpty(),row.text("condition").orEmpty(),images,video)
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
                val fresh=feed.getValue("items").jsonArray.map{it.jsonObject.getValue("id").jsonPrimitive.content}.distinct().filterNot{it in old}
                val more=feed.getValue("has_more").jsonPrimitive.boolean
                if(fresh.isEmpty()) ExploreBatch(emptyList(),null,absent,true) else {
                    val params=available().apply { put("id","in."+inIds(fresh)) }
                    val byId=read(listOf("items"),params).jsonArray.map { decode(it.jsonObject) }.associateBy{it.id}
                    val seen=previous+fresh
                    ExploreBatch(fresh.mapNotNull(byId::get),if(more && seen.size<2000) ExplorePageKey(seen=seen,revisit=after?.revisit==true) else null,absent,true)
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
    override fun listing(id:String,success:(ExploreAd?)->Unit,failure:()->Unit) = dispatch(success,failure) {
        require(uuid.matches(id))
        val item=read(listOf("items"),available().apply{put("id","eq.$id");put("limit","1")}).jsonArray.singleOrNull()?.let {decode(it.jsonObject)}
        if(item!=null && hasVisibleAdvertiser(item.sellerId)) item else null
    }
    override fun advertiser(id:String,success:(Advertiser?)->Unit,failure:()->Unit)=dispatch(success,failure){profile(id)}
}
