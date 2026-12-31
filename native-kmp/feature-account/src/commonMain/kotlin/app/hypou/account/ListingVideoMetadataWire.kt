package app.hypou.account

import io.ktor.client.HttpClient
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.utils.io.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull

/** A separate exact read capability. No generic method/path/body/query input,
 * credential acquisition, provider, media signing or mutations. The caller's
 * local owner/session/epoch/route guard must be independently established;
 * this adapter only enforces the wire request and response bounds.
 *
 * No actual AccountService/host caller exists yet. Do not fall back to generic
 * AccountWire.send if this dedicated capability is unavailable.
 */
interface ListingVideoMetadataWire {
    suspend fun readOwnedListingVideoMetadata(owner:String,item:String,bearer:String):AccountReply?
}

internal const val LISTING_VIDEO_METADATA_MAX_BYTES=65_536
internal const val LISTING_VIDEO_METADATA_TIMEOUT_MILLIS=10_000L

private fun canonicalID(value:String)=userID.matches(value) && value==value.lowercase()

/** Uses the existing AccountHttp client (followRedirects=false, trusted HTTPS
 * origin). A streaming statement skips Ktor response saving; only a fixed
 * cap+1 byte buffer is materialized here. This is not a claim that all engine
 * or network-layer allocations are bounded by the same cap, nor that the
 * underlying engine performs exactly one physical exchange.
 */
internal suspend fun readBoundedListingVideoMetadata(
    http:HttpClient,base:Url,publishableKey:String,owner:String,item:String,bearer:String,
):AccountReply? {
    if(!canonicalID(owner) || !canonicalID(item) || bearer.isBlank() ||
        bearer.any{it.isWhitespace() || it.isISOControl()})return null
    currentCoroutineContext().ensureActive()
    return try {
        // Own strict shorter deadline, without changing generic AccountHttp
        // requests or swallowing cancellation from the caller.
        withTimeoutOrNull(LISTING_VIDEO_METADATA_TIMEOUT_MILLIS) {
            http.prepareRequest {
                method=HttpMethod.Get
                url {
                    takeFrom(base)
                    appendPathSegments("rest","v1","items")
                    parameters.append("id","eq."+item)
                    parameters.append("user_id","eq."+owner)
                    parameters.append("select","id,user_id,status,deleted_at,item_videos(id,user_id,item_id,video_url,thumbnail_url)")
                    parameters.append("deleted_at","is.null")
                    parameters.append("status","neq.deleted")
                }
                header("apikey",publishableKey)
                header(HttpHeaders.CacheControl,"no-store")
                header(HttpHeaders.AcceptEncoding,"identity")
                accept(ContentType.Application.Json)
                bearerAuth(bearer)
            }.execute { response ->
                // Acquire the streaming channel without reading any bytes.
                // Always explicitly close it, including header/status denial.
                val channel=response.bodyAsChannel()
                try {
                    if(response.status.value!=200)return@execute null
                    val enc=response.headers.getAll(HttpHeaders.ContentEncoding)
                    if(enc!=null && (enc.size!=1 || !enc.single().equals("identity",ignoreCase=true)))return@execute null
                    val types=response.headers.getAll(HttpHeaders.ContentType)
                    if(types?.size!=1)return@execute null
                    val type=ContentType.parse(types.single())
                    if(!type.contentType.equals("application",true) || !type.contentSubtype.equals("json",true) ||
                        type.parameters.size>1 || type.parameters.any{!it.name.equals("charset",true) ||
                            !it.value.equals("utf-8",true)})return@execute null
                    val lengths=response.headers.getAll(HttpHeaders.ContentLength)
                    val declared=if(lengths==null)null else {
                        val text=lengths.singleOrNull() ?:return@execute null
                        if(!Regex("[1-9][0-9]{0,4}").matches(text))return@execute null
                        text.toInt().takeIf{it<=LISTING_VIDEO_METADATA_MAX_BYTES} ?:return@execute null
                    }
                    val bytes=ByteArray(LISTING_VIDEO_METADATA_MAX_BYTES+1)
                    var used=0
                    while(used<bytes.size){
                        currentCoroutineContext().ensureActive()
                        val count=channel.readAvailable(bytes,used,bytes.size-used)
                        if(count<0)break
                        if(count==0 || count>bytes.size-used)return@execute null
                        used+=count
                    }
                    currentCoroutineContext().ensureActive()
                    if(used !in 1..LISTING_VIDEO_METADATA_MAX_BYTES || channel.closedCause!=null ||
                        declared!=null && declared!=used)return@execute null
                    val text=bytes.decodeToString(0,used,throwOnInvalidSequence=true)
                    if(text.isBlank())return@execute null
                    AccountReply(200,text)
                } finally {
                    // Stop reading on denial/overflow/cancellation. Streaming
                    // HttpStatement.execute also cleans up the response.
                    channel.cancel()
                }
            }
        }
    } catch(e:CancellationException){throw e}
      catch(_:Exception){null}
}
