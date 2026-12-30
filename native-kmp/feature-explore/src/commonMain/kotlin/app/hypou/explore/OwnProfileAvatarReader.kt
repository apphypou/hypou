package app.hypou.explore

import app.hypou.shared.ApiRequest
import app.hypou.shared.ApiTransport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout

/** Read-only, exact own-avatar admission. No shared Profile model change, no
 * token/URL cache, upload or new media origin. Only the verified member host's
 * configured origin and guarded transport may construct this internal reader. */
internal class OwnProfileAvatarReader(private val owner:String, private val origin:String,
    private val api:ApiTransport) {
    private val uuid="[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"
    init {
        require(Regex(uuid).matches(owner))
        // Same canonical origin syntax as StagingConfig; no default host, port,
        // userinfo, path, query, fragment or row-derived origin.
        require(origin.matches(Regex("https://[a-z0-9]([a-z0-9.-]*[a-z0-9])?")) &&
            origin.substringAfter("://").split(".").all{it.isNotEmpty() && it.length<=63 &&
                !it.startsWith("-") && !it.endsWith("-")})
    }
    private val ws="[ \\t\\r\\n]*"
    // PostgREST emits these two literal ASCII keys and an ordinary JSON string
    // or null. Exact forms in either key order avoid duplicate decoded keys,
    // extra rows/fields, escaped aliases and permissive JSON object collapse.
    private val token="""(null|"[^"\\]*")"""
    private val ownerFirst=Regex("""${ws}\[${ws}\{${ws}"user_id"${ws}:${ws}"($uuid)"${ws},${ws}"avatar_url"${ws}:${ws}$token${ws}\}${ws}\]${ws}""")
    private val avatarFirst=Regex("""${ws}\[${ws}\{${ws}"avatar_url"${ws}:${ws}$token${ws},${ws}"user_id"${ws}:${ws}"($uuid)"${ws}\}${ws}\]${ws}""")
    private val canonicalUrl=Regex(Regex.escape(origin)+"/storage/v1/object/public/avatars/"+
        owner+"/avatar-"+uuid+"\\.(?:jpg|png|webp)")
    private fun receipt(raw:String):String?{
        if(raw.length>8192)return null
        val a=ownerFirst.matchEntire(raw)
        val b=if(a==null)avatarFirst.matchEntire(raw) else null
        val id=a?.groupValues?.get(1) ?: b?.groupValues?.get(2) ?:return null
        if(id!=owner)return null
        val value=a?.groupValues?.get(2) ?: b?.groupValues?.get(1) ?:return null
        if(value=="null")return null
        // No escaping/decoding/rewrite, and no arbitrary profile URL. The
        // object path is the production upload contract plus known Native jpg.
        return value.substring(1,value.length-1).takeIf(canonicalUrl::matches)
    }
    /** The supplied image loader receives only a canonical public owner object.
     * The Android renderer uses the existing anonymous, bounded Explore decoder.
     * Never forward the API credential to the public image endpoint. */
    suspend fun <T:Any> read(expectedOwner:String,stillCurrent:()->Boolean,
        load:suspend (String)->T?):T?{
        if(expectedOwner!=owner || !stillCurrent())return null
        return try{
            withTimeout(8_000){
                currentCoroutineContext().ensureActive()
                if(!stillCurrent())return@withTimeout null
                val response=api.execute(ApiRequest("GET",listOf("rest","v1","profiles"),
                    mapOf("select" to "user_id,avatar_url","user_id" to "eq."+owner,
                        "onboarding_completed" to "eq.true","limit" to "2")))
                currentCoroutineContext().ensureActive()
                if(response.status!=200 || !stillCurrent())return@withTimeout null
                val url=receipt(response.body) ?:return@withTimeout null
                if(!stillCurrent())return@withTimeout null
                val value=load(url)
                currentCoroutineContext().ensureActive()
                if(stillCurrent())value else null
            }
        }catch(_:TimeoutCancellationException){currentCoroutineContext().ensureActive();null}
        catch(e:CancellationException){throw e}
        catch(_:Exception){null}
    }
}
