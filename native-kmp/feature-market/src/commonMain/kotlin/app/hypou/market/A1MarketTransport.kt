package app.hypou.market

import app.hypou.shared.ApiHttpException
import app.hypou.shared.ApiRequest
import app.hypou.shared.ApiTransport
import app.hypou.shared.SignInRequired
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.*

/** Restrict binary operations to one new JPEG in the current owner's item folder. No caller-supplied URL or authorization headers. */
data class OwnedMarketUpload(val owner:String,val item:String,val photo:String)
fun interface MarketBinaryGateway { suspend fun upload(request:OwnedMarketUpload):Int }

/** Uses A1's authenticated same-origin transport for JSON and HEAD, a separate scoped lane for raw JPEG.
 * A transport loss is uncertain; never swallow task cancellation, schema/programming failures or lack of a session.
 */
class A1MarketTransport(owner:String,private val api:ApiTransport,private val media:MarketBinaryGateway):MarketTransport {
    private val user=MarketRules.uuid(owner)
    private val tables=mapOf("items" to setOf("GET","POST","PATCH"),"item_images" to setOf("GET","POST","DELETE"),
        "wishlist_items" to setOf("GET","POST","PATCH","DELETE"),"ratings" to setOf("GET","POST"),"matches" to setOf("GET"),"match_items" to setOf("GET"),"public_profiles" to setOf("GET"))
    private val rpc=setOf("soft_delete_item","confirm_trade_delivery","cancel_match","accept_match","reject_match","append_item_image","get_proposal_submission_receipt","create_proposal_with_receipt","my_item_moderation_receipt")
    override suspend fun send(request:MarketRequest):MarketReply = sendRequest(request,false)
    /** Internal typed lane only. Generic send() still rejects these two endpoints. */
    internal suspend fun sendOwnedListingVideoRow(plan:ListingVideoPlan,objectReceipt:ListingVideoObjectReceipt?):MarketReply {
        val request=when(plan) {
            is ListingVideoPlan.Replace -> {
                require(plan.scope.owner==user && objectReceipt!=null && objectReceipt.matches(plan))
                MarketRequest("POST","rest/v1/rpc/replace_item_video_if_current",body=plan.rpcBody())
            }
            is ListingVideoPlan.Remove -> {
                require(plan.scope.owner==user && objectReceipt==null)
                MarketRequest("DELETE","rest/v1/item_videos",query=plan.filters()+("select" to "id"),
                    headers=mapOf("Prefer" to "return=representation"))
            }
            ListingVideoPlan.Keep -> error("Keep has no remote operation.")
        }
        return sendRequest(request,true)
    }
    private suspend fun sendRequest(request:MarketRequest,ownedVideoRow:Boolean):MarketReply {
        val p=request.path.split('/');val m=request.method
        if(p==listOf("rest","v1","rpc","soft_delete_item")){
            require(m=="POST" && request.query.isEmpty() && request.body.keys==setOf("p_item_id") && request.headers.isEmpty())
            MarketRules.uuid(request.body.getValue("p_item_id") as String)
        }
        if(p==listOf("rest","v1","public_profiles")){
            require(m=="GET" && request.query.keys==setOf("select","user_id") && request.query["select"]=="user_id,display_name" && request.body.isEmpty() && request.headers.isEmpty())
            val filter=request.query.getValue("user_id");require(filter.startsWith("in.(") && filter.endsWith(")"))
            val ids=filter.removePrefix("in.(").removeSuffix(")").split(',').map(MarketRules::uuid)
            require(ids.size in 1..30 && ids.size==ids.toSet().size && user !in ids)
        }
        if(p==listOf("rest","v1","ratings")){
            if(m=="GET"){require(request.query.keys==setOf("select","match_id","rater_id") && request.query["select"]=="match_id,rater_id,rated_id,score,comment" && request.query["rater_id"]=="eq."+user && request.body.isEmpty())
                MarketRules.uuid(request.query.getValue("match_id").also{require(it.startsWith("eq."))}.drop(3))}
            else{require(m=="POST" && request.query.isEmpty() && request.body.keys==setOf("match_id","rater_id","rated_id","score","comment") && request.body["rater_id"]==user)
                MarketRules.uuid(request.body["match_id"] as String);require(MarketRules.uuid(request.body["rated_id"] as String)!=user)
                require(((request.body["score"] as? Int) ?: 0) in 1..5);val comment=request.body["comment"];require(comment==null || comment is String && comment.length<=300)}
        }
        if(m=="DELETE" && p==listOf("rest","v1","wishlist_items")){
            require(request.query["user_id"]=="eq."+user && request.query["select"]=="id" && request.body.isEmpty())
            val id=request.query["id"]?.takeIf{it.startsWith("eq.")}?.drop(3) ?:error("Desejo obrigatório.")
            val version=request.query["updated_at"]?.takeIf{it.startsWith("eq.")}?.drop(3) ?:error("Versão obrigatória.")
            MarketCursor(version,id)
        }
        val videoSign=p==listOf("storage","v1","object","sign","item-videos")
        if(videoSign){
            val path=(request.body["paths"] as? List<*>)?.singleOrNull() as? String
            require(m=="POST" && request.query.isEmpty() && request.headers.isEmpty() && request.uploadPhotoID==null &&
                request.body.keys==setOf("expiresIn","paths") && request.body["expiresIn"]==600 && path!=null && validVideoPath(user,path))
        }
        val storage=p.size==7 && p.take(4)==listOf("storage","v1","object","item-images") && p[4]==user && p[6].endsWith(".jpg")
        var upload:OwnedMarketUpload?=null
        if(storage) {
            upload=OwnedMarketUpload(user,MarketRules.uuid(p[5]),MarketRules.uuid(p[6].removeSuffix(".jpg")))
            require(request.body.isEmpty() && request.query.isEmpty())
        }
        if(request.uploadPhotoID!=null) {
            require(upload!=null && m=="POST" && MarketRules.uuid(request.uploadPhotoID)==upload.photo && request.headers==mapOf("Content-Type" to "image/jpeg","x-upsert" to "false"))
            return try { MarketReply(media.upload(upload)) } catch(e:CancellationException){throw e}
                catch(e:SignInRequired){throw e} catch(e:ApiHttpException){MarketReply(e.status)}
        }
        require(m in setOf("GET","POST","PATCH","DELETE","HEAD") && (request.headers.isEmpty() || request.headers==mapOf("Prefer" to "return=representation")))
        // The two row routes are unreachable through generic MarketTransport.send().
        val exactVideoRow=ownedVideoRow && (
            p==listOf("rest","v1","rpc","replace_item_video_if_current") && m=="POST" &&
                request.query.isEmpty() && request.headers.isEmpty() && request.uploadPhotoID==null &&
                request.body.keys==setOf("p_item_id","p_expected_video_url","p_video_url","p_thumbnail_url") ||
            p==listOf("rest","v1","item_videos") && m=="DELETE" && request.body.isEmpty() &&
                request.headers==mapOf("Prefer" to "return=representation") && request.uploadPhotoID==null &&
                request.query.keys==setOf("id","item_id","user_id","video_url","select") &&
                request.query["user_id"]=="eq."+user && request.query["select"]=="id"
        )
        require(!ownedVideoRow || exactVideoRow)
        require(exactVideoRow || videoSign || storage && m=="HEAD" || p.size==3 && p.take(2)==listOf("rest","v1") && m in tables[p[2]].orEmpty() ||
            p.size==4 && p.take(3)==listOf("rest","v1","rpc") && p[3] in rpc && m=="POST" ||
            p.size==3 && p.take(2)==listOf("functions","v1") && p[2] in setOf("moderate-item","validate-item-price") && m=="POST" ||
            p==listOf("storage","v1","object","sign","item-images") && m=="POST") { "Rota de mercado inválida." }
        val payload=if(request.body.isEmpty())null else json(request.body).toString()
        val args=ApiRequest(method=m,path=p,query=request.query,body=payload,authenticated=true,headers=request.headers)
        val response=try{ api.execute(args) }catch(e:CancellationException){throw e}
            catch(e:SignInRequired){throw e} catch(e:ApiHttpException){return MarketReply(e.status)}
            catch(e:IllegalArgumentException){throw e} catch(e:IllegalStateException){throw e}
            catch(e:Exception){return MarketReply(0)}
        if(response.status !in 200..299 || m=="HEAD" || response.body.isBlank())return MarketReply(response.status)
        val raw=Json.parseToJsonElement(response.body)
        val data=raw.domainValue()
        val rows=if(raw is JsonArray)raw.map{ entry->require(entry is JsonObject){"Lista de mercado inválida."};entry.mapValues{it.value.domainValue()} } else emptyList()
        return MarketReply(response.status,rows,data)
    }
    private fun json(v:Any?):JsonElement=when(v) {
        null->JsonNull;is String->JsonPrimitive(v);is Int->JsonPrimitive(v);is Long->JsonPrimitive(v);is Boolean->JsonPrimitive(v)
        is List<*>->JsonArray(v.map(::json));is Map<*,*>->JsonObject(v.entries.associate{(k,x)->require(k is String);k to json(x)})
        else->error("Tipo inválido na solicitação de mercado.")
    }
    private fun JsonElement.domainValue():Any?=when(this) {
        JsonNull->null; is JsonObject->mapValues{it.value.domainValue()};is JsonArray->map{it.domainValue()}
        is JsonPrimitive->when{isString->content;booleanOrNull!=null->booleanOrNull;longOrNull!=null->longOrNull;else->doubleOrNull}
    }
}
