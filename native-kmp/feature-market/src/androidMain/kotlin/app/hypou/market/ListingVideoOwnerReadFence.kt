package app.hypou.market

import app.hypou.shared.ApiRequest
import app.hypou.shared.ApiTransport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** An app-owned exact local credential witness. Its implementation checks the
 * admitted member's already-installed bearer; construction only on explicit read.
 * No token, digest, transport, URL or credential is exposed to presentation.
 */
class ListingVideoLocalCredentialWitness(private val matches:suspend ()->Boolean) {
    internal suspend fun current():Boolean=matches()
}

/** Exact owner/item metadata read adapter. Inert at construction. No binary port,
 * no mutations/signing or alternate request query; verify same admitted local credential
 * immediately before and after receipt, including a denied/exceptional response.
 * A retired route cannot publish a late read; an already dispatched GET is not reversible.
 */
internal fun listingVideoOwnerReadFence(
    owned:ListingVideoScope,api:ApiTransport,isCurrent:()->Boolean,retireExact:()->Unit,
    credentialWitness:suspend ()->ListingVideoLocalCredentialWitness?,
):MarketTransport{
    val expected=ApiRequest("GET",listOf("rest","v1","items"),mapOf(
        "id" to "eq."+owned.item,"user_id" to "eq."+owned.owner,
        "select" to "id,user_id,status,deleted_at,item_videos(id,user_id,item_id,video_url,thumbnail_url)",
        "deleted_at" to "is.null","status" to "neq.deleted"),authenticated=true)
    suspend fun requireCurrent(){
        currentCoroutineContext().ensureActive()
        if(!isCurrent()){retireExact();throw CancellationException("Listing metadata route retired.")}
    }
    suspend fun requireWitness(witness:ListingVideoLocalCredentialWitness?){
        requireCurrent()
        val verified=try{witness?.current()==true}
            catch(e:CancellationException){throw e}
            catch(_:Exception){false}
        if(!verified){retireExact();throw CancellationException("Listing metadata credential retired.")}
        requireCurrent()
    }
    val exact=ApiTransport{request->
        require(request==expected)
        requireCurrent()
        // Capture only for this explicitly issued GET; never retain after return.
        val witness=try{credentialWitness()}
            catch(e:CancellationException){throw e}
            catch(_:Exception){retireExact();throw CancellationException("Listing metadata credential retired.")}
        requireWitness(witness)
        val result=try{api.execute(request)}
        catch(e:CancellationException){throw e}
        catch(e:Exception){
            requireWitness(witness);throw e
        }
        requireWitness(witness)
        // Existing owner reader decodes only metadata. Reject excessive payload
        // before JSON materialization; transport already returned its response string. No binary port here.
        if(result.body.length>65536)error("Listing metadata unavailable.")
        result
    }
    return A1MarketTransport(owned.owner,exact,MarketBinaryGateway{error("Listing metadata does not upload.")})
}

