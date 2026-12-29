package app.hypou.market

import app.hypou.shared.AccessTokenProvider
import app.hypou.shared.SignInRequired
import io.ktor.client.HttpClient
import io.ktor.client.plugins.timeout
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.http.content.OutgoingContent
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.ByteWriteChannel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow

/** The Android application-private vault implements this scoped lease. A chunk reader
 * never exposes a file/URI, and cannot outlive the verifiedInput callback. */
internal fun interface ListingVideoChunkReader {
    suspend fun read(buffer:ByteArray,offset:Int,length:Int):Int
}
internal fun interface ListingVideoChunkSource {
    suspend fun readVerified(scope:ListingVideoScope,expected:ListingVideoDraft,
                             consumer:suspend (ListingVideoChunkReader)->Unit)
}

/** Only MarketConnection creates this lane with its configured origin, existing
 * no-redirect Ktor client and member-scoped token provider. No arbitrary storage URL. */
internal class ListingVideoHttpLane(configuredOrigin:String,owner:String,
    private val publicKey:String?,private val tokens:AccessTokenProvider,
    private val client:HttpClient,private val isCurrent:()->Boolean) {
    private val binding=ListingVideoScope(configuredOrigin,owner,owner)
    init {require(publicKey!=null && Regex("sb_publishable_[A-Za-z0-9_-]{8,256}").matches(publicKey))}
    internal suspend fun checkCurrent(plan:ListingVideoPlan.Replace) {
        currentCoroutineContext().ensureActive()
        require(plan.scope.origin==binding.origin && plan.scope.owner==binding.owner)
        if(!isCurrent())throw CancellationException("Sessão de vídeo encerrada.")
    }
    private suspend fun token(plan:ListingVideoPlan.Replace):String {
        checkCurrent(plan)
        val value=tokens.accessToken()?.takeIf{it.isNotBlank()} ?:throw SignInRequired()
        checkCurrent(plan)
        return value
    }
    private fun HttpRequestBuilder.objectUrl(plan:ListingVideoPlan.Replace,read:Boolean){
        val draft=plan.draft
        url {
            takeFrom(binding.origin)
            val prefix=if(read)listOf("storage","v1","object","authenticated","item-videos")
                       else listOf("storage","v1","object","item-videos")
            appendPathSegments(prefix+listOf(binding.owner,plan.scope.item,draft.uploadId+"."+draft.format.extension))
        }
    }
    private fun HttpRequestBuilder.auth(bearer:String){
        bearerAuth(bearer)
        header("apikey",checkNotNull(publicKey))
        header(HttpHeaders.CacheControl,"no-store")
        header(HttpHeaders.AcceptEncoding,"identity")
        timeout {requestTimeoutMillis=120_000;connectTimeoutMillis=12_000;socketTimeoutMillis=30_000}
    }
    /** Exactly one explicit new-object POST. No automatic resend or alternate URL.
     * A network/body exception propagates: the caller may later explicitly readExisting. */
    suspend fun uploadThenRead(plan:ListingVideoPlan.Replace,write:suspend (ByteWriteChannel)->Unit,
        verify:suspend (String,ByteReadChannel)->ListingVideoObjectReceipt?):ListingVideoObjectReceipt? {
        val bearer=token(plan)
        val used=MutableStateFlow(false)
        val payload=object:OutgoingContent.WriteChannelContent(){
            override val contentType=ContentType.parse(plan.draft.format.mime)
            override val contentLength=plan.draft.byteCount
            override suspend fun writeTo(channel:ByteWriteChannel){
                // Ktor 3.2.3 OkHttp's stream is one-shot; also reject a repeated writer.
                check(used.compareAndSet(false,true))
                checkCurrent(plan)
                write(channel)
                checkCurrent(plan)
            }
        }
        val status=client.preparePost {
            objectUrl(plan,false);auth(bearer)
            header("x-upsert","false")
            setBody(payload)
        }.execute {response->response.status.value} // discard response body; no status alone proves bytes.
        checkCurrent(plan)
        if(status !in listOf(200,201,409) && status !in 500..599)return null
        // A conflict/uncertain HTTP result can be reconciled ONLY by the exact byte read.
        return readBound(plan,bearer,verify)
    }
    /** Read only the same immutable object, never a signed/public URL. No write fallback. */
    suspend fun readExisting(plan:ListingVideoPlan.Replace,
        verify:suspend (String,ByteReadChannel)->ListingVideoObjectReceipt?):ListingVideoObjectReceipt? =
        readBound(plan,token(plan),verify)
    private suspend fun readBound(plan:ListingVideoPlan.Replace,bearer:String,
        verify:suspend (String,ByteReadChannel)->ListingVideoObjectReceipt?):ListingVideoObjectReceipt? {
        if(token(plan)!=bearer)return null // never continue a changed token mid-journey.
        return client.prepareGet {objectUrl(plan,true);auth(bearer)}.execute {response->
            checkCurrent(plan)
            if(response.status.value!=200 || response.headers[HttpHeaders.Location]!=null ||
                response.headers[HttpHeaders.ContentRange]!=null)return@execute null
            val mime=response.headers.getAll(HttpHeaders.ContentType)?.singleOrNull() ?:return@execute null
            if(mime!=plan.draft.format.mime)return@execute null
            val encoding=response.headers.getAll(HttpHeaders.ContentEncoding)
            if(encoding!=null && encoding!=listOf("identity"))return@execute null
            val bytes=response.headers.getAll(HttpHeaders.ContentLength)
            if(bytes!=null && bytes!=listOf(plan.draft.byteCount.toString()))return@execute null
            val receipt=verify(mime,response.bodyAsChannel())
            checkCurrent(plan)
            receipt?.takeIf{it.matches(plan) && token(plan)==bearer}
        }
    }
}
