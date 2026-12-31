package app.hypou.market

import app.hypou.shared.ApiRequest
import app.hypou.shared.ApiResponse
import app.hypou.shared.ApiTransport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * Dedicated already-bound local Account/host capability. No token, URL,
 * arbitrary path/query or generic ApiTransport is supplied by the form.
 * The live predicate includes this exact form generation and must be checked
 * by the bound Account/host at capture, dispatch and receipt boundaries.
 */
fun interface ListingVideoBoundReadPort {
    suspend fun read(item:String,stillCurrent:()->Boolean):ApiResponse?
}

/** Only the owner's exact explicit metadata request may invoke this capability.
 * A null/denied/invalid receipt remains unknown; it cannot assert absence.
 */
internal fun listingVideoBoundOwnerReadFence(
    owned:ListingVideoScope,port:ListingVideoBoundReadPort,isCurrent:()->Boolean,retireExact:()->Unit,
):MarketTransport {
    val expected=ApiRequest("GET",listOf("rest","v1","items"),mapOf(
        "id" to "eq."+owned.item,"user_id" to "eq."+owned.owner,
        "select" to "id,user_id,status,deleted_at,item_videos(id,user_id,item_id,video_url,thumbnail_url)",
        "deleted_at" to "is.null","status" to "neq.deleted"),authenticated=true)
    // Local sticky bit ensures a retired fence cannot rearm even if a fixture
    // incorrectly reuses a mutable lifetime predicate.
    var observedRetired=false
    var notified=false
    // Read-only host callback except for this private sticky bit. Never notify
    // Compose or acquire a mutex while AccountService checks the predicate.
    fun live():Boolean {
        if(observedRetired)return false
        if(!isCurrent()){observedRetired=true;return false}
        return true
    }
    fun retire(){
        observedRetired=true
        if(!notified){notified=true;retireExact()}
    }
    suspend fun requireCurrent(){
        currentCoroutineContext().ensureActive()
        if(!live()){retire();throw CancellationException("Listing metadata route retired.")}
    }
    val exact=ApiTransport { request ->
        require(request==expected)
        requireCurrent()
        val result=try{port.read(owned.item,::live)}
        catch(e:CancellationException){throw e}
        catch(e:Exception){requireCurrent();throw e}
        requireCurrent()
        if(result?.status!=200 || result.body.length !in 1..65536 || result.body.isBlank())error("Listing metadata unavailable.")
        result
    }
    // These adapters never receive any upload/signing/binary authorization.
    return A1MarketTransport(owned.owner,exact,MarketBinaryGateway{error("Listing metadata does not upload.")})
}
