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
class AccountHttp(engine: HttpClientEngine, origin: String, private val publishableKey: String): AccountWire, AccountAuthorizationURL, AvatarPort, ListingVideoMetadataWire {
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
