package app.hypou.account

import io.ktor.client.*
import io.ktor.client.engine.*
import io.ktor.client.request.*
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.timeout
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.utils.io.*

/** Supply A1's Darwin/Android engine. Owns its client; never follows 30x with credentials. */
interface AccountAuthorizationURL { fun authorizationURL(provider:SocialProvider,challenge:String):String }
class AccountHttp(engine: HttpClientEngine, origin: String, private val publishableKey: String): AccountWire, AccountAuthorizationURL, AvatarPort, ListingVideoMetadataWire, AndroidAvatarUploadWire {
    private val base=Url(origin)
    init {
        require(base.protocol==URLProtocol.HTTPS && base.host.isNotBlank() && base.user==null && base.password==null &&
            base.encodedPath in listOf("","/") && base.parameters.isEmpty() && base.fragment.isEmpty())
        require(publishableKey.isNotBlank() && !publishableKey.startsWith("sb_secret_"))
    }
    private val http=HttpClient(engine) { followRedirects=false; expectSuccess=false; install(HttpTimeout){ requestTimeoutMillis=45_000; connectTimeoutMillis=12_000 } }
    override suspend fun send(request:AccountRequest): AccountReply {
        val segments=request.path.split('/')
        require(segments.isNotEmpty() && segments.all { Regex("[A-Za-z0-9_-]+").matches(it) })
        val response=http.request {
            method=HttpMethod.parse(request.method)
            url { takeFrom(base);appendPathSegments(segments);request.query.forEach { (key,value)->parameters.append(key,value) } }
            header("apikey",publishableKey);header(HttpHeaders.CacheControl,"no-store")
            request.bearer?.let { bearerAuth(it) };request.prefer?.let { header("Prefer",it) }
            request.payload?.let { contentType(ContentType.Application.Json);setBody(it) }
        }
        return AccountReply(response.status.value,response.bodyAsText())
    }
    /** Dedicated held owner-video capability. Existing send() is untouched;
     * no AccountService or host caller is wired to this capability yet. */
    override suspend fun readOwnedListingVideoMetadata(owner:String,item:String,bearer:String):AccountReply? =
        readBoundedListingVideoMetadata(http,base,publishableKey,owner,item,bearer)
    /** Android-only revoke boundary. Never infer local fallback from an HTTP
     * status observed by this adapter, malformed no-content response,
     * cancellation or post-observation I/O. No claim that the server did not
     * receive the request if the adapter never observed a response.
     * Generic send() and all legacy callers remain unchanged.
     */
    internal suspend fun revokeAndroidLogout(bearer:String,retryableNetwork:(Exception)->Boolean):AndroidLogoutRemote {
        if(bearer.isBlank() || bearer.any{it.isWhitespace() || it.isISOControl()})return AndroidLogoutRemote.UNCONFIRMED
        currentCoroutineContext().ensureActive()
        var responseObserved=false
        return try {
            val result=http.prepareRequest {
                method=HttpMethod.Post
                url {takeFrom(base);appendPathSegments("auth","v1","logout");parameters.append("scope","global")}
                header("apikey",publishableKey);header(HttpHeaders.CacheControl,"no-store");bearerAuth(bearer)
                timeout { requestTimeoutMillis=10_000 }
            }.execute { response ->
                responseObserved=true
                val channel=response.bodyAsChannel()
                try {
                    if(response.status.value!=204)return@execute AndroidLogoutRemote.UNCONFIRMED
                    val length=response.headers.getAll(HttpHeaders.ContentLength)
                    if(length!=null && length!=listOf("0"))return@execute AndroidLogoutRemote.UNCONFIRMED
                    if(response.headers.getAll(HttpHeaders.TransferEncoding)!=null)return@execute AndroidLogoutRemote.UNCONFIRMED
                    val count=channel.readAvailable(ByteArray(1),0,1)
                    if(count==-1 && channel.closedCause==null)AndroidLogoutRemote.GLOBAL_CONFIRMED
                    else AndroidLogoutRemote.UNCONFIRMED
                }finally{channel.cancel()}
            }
            currentCoroutineContext().ensureActive();result
        }catch(e:CancellationException){throw e}
         catch(e:Exception){
            currentCoroutineContext().ensureActive()
            if(!responseObserved && retryableNetwork(e))AndroidLogoutRemote.RETRYABLE_TRANSPORT_BEFORE_RESPONSE_OBSERVED
            else AndroidLogoutRemote.UNCONFIRMED
         }
    }
    override fun authorizationURL(provider:SocialProvider,challenge:String):String=URLBuilder(base).apply {
        appendPathSegments("auth","v1","authorize");parameters.append("provider",provider.wire)
        parameters.append("redirect_to",NativePreviewRedirect.url("explorar"));parameters.append("code_challenge_method","s256");parameters.append("code_challenge",challenge)
    }.buildString()
    override fun expectedAndroidAvatarUrl(owner:String,id:String):String {
        require(userID.matches(owner) && owner==owner.lowercase() && userID.matches(id) && id==id.lowercase())
        return URLBuilder(base).apply{appendPathSegments("storage","v1","object","public","avatars",owner,"avatar-"+id+".jpg")}.buildString()
    }
    /** Exact new Android avatar object only, no upsert, no blind retry or
     * inferred success after an unknown response. Storage v1.112.34's
     * createObject contract returns Key (and optional Id/version). */
    override suspend fun uploadAndroidAvatar(owner:String,id:String,jpeg:ByteArray,bearer:String):String {
        val url=expectedAndroidAvatarUrl(owner,id)
        require(jpeg.size in 16..3*1024*1024 && bearer.isNotBlank() && bearer.none{it.isWhitespace() || it.isISOControl()})
        val filename="avatar-"+id+".jpg"
        currentCoroutineContext().ensureActive()
        val receipt=http.prepareRequest {
            method=HttpMethod.Post
            url{takeFrom(base);appendPathSegments("storage","v1","object","avatars",owner,filename)}
            header("apikey",publishableKey);header(HttpHeaders.CacheControl,"no-store")
            header(HttpHeaders.AcceptEncoding,"identity");header("x-upsert","false")
            bearerAuth(bearer);contentType(ContentType.Image.JPEG);setBody(jpeg)
            timeout{requestTimeoutMillis=30_000}
        }.execute{response->
            val channel=response.bodyAsChannel()
            val bytes=ByteArray(8193)
            try{
                if(response.status.value !in setOf(200,201))return@execute false
                val enc=response.headers.getAll(HttpHeaders.ContentEncoding)
                if(enc!=null && (enc.size!=1 || !enc.single().equals("identity",true)))return@execute false
                val types=response.headers.getAll(HttpHeaders.ContentType)
                if(types?.size!=1)return@execute false
                val media=ContentType.parse(types.single())
                if(!media.contentType.equals("application",true) || !media.contentSubtype.equals("json",true) ||
                    media.parameters.size>1 || media.parameters.any{!it.name.equals("charset",true) || !it.value.equals("utf-8",true)})return@execute false
                val lengths=response.headers.getAll(HttpHeaders.ContentLength)
                val declared=if(lengths==null)null else lengths.singleOrNull()?.takeIf{Regex("[1-9][0-9]{0,3}").matches(it)}
                    ?.toIntOrNull()?.takeIf{it in 1..8192} ?:return@execute false
                var used=0
                while(used<bytes.size){
                    currentCoroutineContext().ensureActive()
                    val count=channel.readAvailable(bytes,used,bytes.size-used)
                    if(count<0)break
                    if(count==0 || count>bytes.size-used)return@execute false
                    used+=count
                }
                if(used !in 1..8192 || channel.closedCause!=null || (declared!=null && declared!=used))return@execute false
                val raw=bytes.decodeToString(0,used,throwOnInvalidSequence=true)
                val row=uniqueBoundedRegionJson(raw) as? kotlinx.serialization.json.JsonObject ?:return@execute false
                row.keys.all{it in setOf("Key","Id","version")} &&
                    row["Key"]==kotlinx.serialization.json.JsonPrimitive("avatars/$owner/$filename") &&
                    listOf("Id","version").all{k->row[k]?.let{it is kotlinx.serialization.json.JsonPrimitive && it.isString &&
                        it.content.isNotBlank() && it.content.length<=128 && it.content.none{c->c.isISOControl()}} ?:true}
            }finally{bytes.fill(0);channel.cancel()}
        }
        currentCoroutineContext().ensureActive()
        if(!receipt)fail(AccountIssue.UNCONFIRMED_WRITE)
        return url
    }
    override suspend fun upload(owner:String,id:String,jpeg:ByteArray,token:String):String {
        require(userID.matches(owner) && userID.matches(id));val filename="avatar-"+id+".jpg"
        val target=URLBuilder(base).apply{appendPathSegments("storage","v1","object","avatars",owner,filename)}.build()
        // A network failure doesn't establish whether storage committed. Verify existence only
        // for this owner-scoped, newly generated object key; never retry or overwrite the blob.
        val status=try {http.post(target){header("apikey",publishableKey);bearerAuth(token);header("x-upsert","false");contentType(ContentType.Image.JPEG);setBody(jpeg)}.status.value}
          catch(e:CancellationException){throw e}catch(e:Exception){0}
        if(status !in 200..299) {
            if(status!=0 && status<500)fail(AccountIssue.UNCONFIRMED_WRITE)
            val receipt=http.head(target){header("apikey",publishableKey);bearerAuth(token)}
            if(receipt.status.value !in 200..299)fail(AccountIssue.UNCONFIRMED_WRITE)
        }
        return URLBuilder(base).apply{appendPathSegments("storage","v1","object","public","avatars",owner,filename)}.buildString()
    }
    fun close()=http.close()
}
