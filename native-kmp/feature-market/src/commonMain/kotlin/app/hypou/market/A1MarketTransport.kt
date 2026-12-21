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
        "wishlist_items" to setOf("GET","POST","PATCH"),"matches" to setOf("GET"),"match_items" to setOf("GET"))
    private val rpc=setOf("confirm_trade_delivery","cancel_match","accept_match","reject_match","append_item_image","get_proposal_submission_receipt","create_proposal_with_receipt","my_item_moderation_receipt")
    override suspend fun send(request:MarketRequest):MarketReply {
        val p=request.path.split('/');val m=request.method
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
        require(storage && m=="HEAD" || p.size==3 && p.take(2)==listOf("rest","v1") && m in tables[p[2]].orEmpty() ||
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
