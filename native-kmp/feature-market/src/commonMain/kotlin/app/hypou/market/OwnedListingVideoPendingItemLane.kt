package app.hypou.market

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * Dormant single pending-item lane. Uses the same REST items contract as
 * RemoteMarketplace's v1 create, but a fresh one-use local CAS intent ticket
 * is required before the only possible POST. Never uses upsert, retry, media,
 * moderation, or a POST response as a receipt. No actual caller.
 */
internal sealed interface PendingListingVideoItemResult {
    data object Held:PendingListingVideoItemResult
    data class Observed(val intent:ListingVideoJournalV2,
        val admission:PendingListingVideoAdmission):PendingListingVideoItemResult
}

internal class OwnedListingVideoPendingItemLane(
    configuredOrigin:String,owner:String,private val transport:MarketTransport,
    private val isCurrent:()->Boolean
) {
    private val binding=ListingVideoScope(configuredOrigin,owner,owner)
    private fun bound(scope:ListingVideoScope)=scope.origin==binding.origin && scope.owner==binding.owner
    private fun valid(record:ListingVideoJournalV2)=bound(record.scope) &&
        record.phase==ListingVideoJournalPhase.ITEM_INTENT &&
        record.staged!=null && record.staged.uploadId==record.uploadId
    private fun current()=isCurrent()

    /** First explicit create only. Current caller must hold the real owner
     * operation gate across ticket consumption, POST, readback and next CAS.
     * A persisted ITEM_INTENT alone is not a dispatch ticket.
     */
    suspend fun create(ticket:ListingVideoDispatchTicket):PendingListingVideoItemResult {
        currentCoroutineContext().ensureActive()
        if(!current() || !bound(ticket.scope) || ticket.phase!=ListingVideoJournalPhase.ITEM_INTENT)
            return PendingListingVideoItemResult.Held
        val intent=ticket.take() ?:return PendingListingVideoItemResult.Held
        if(!valid(intent) || intent.scope!=ticket.scope)return PendingListingVideoItemResult.Held
        currentCoroutineContext().ensureActive()
        if(!current())return PendingListingVideoItemResult.Held
        val listing=intent.listing
        listing.validate()
        // Exact v1 create fields, no on_conflict query or merge/upsert header.
        val request=MarketRequest("POST","rest/v1/items",body=listing.fields()+mapOf(
            "id" to intent.scope.item,"user_id" to intent.scope.owner,
            "status" to "pending_moderation"),headers=mapOf("Prefer" to "return=representation"))
        val posted=try{transport.send(request)}
            catch(e:CancellationException){throw e}
            catch(_:Exception){return PendingListingVideoItemResult.Held}
        currentCoroutineContext().ensureActive()
        if(!current())return PendingListingVideoItemResult.Held
        // Ambiguous/lost response can be checked once by GET only. A definitive
        // rejection or malformed transport is held; explicit inspection may
        // later verify the row. No condition here permits another POST.
        if(posted.status !in setOf(0,200,201,204,409) && posted.status !in 500..599)
            return PendingListingVideoItemResult.Held
        return verifyOnly(intent)
    }

    /** Explicit read-only recovery of an outstanding ITEM_INTENT. Empty or
     * foreign/modified rows never imply receipt or authorize a new create.
     */
    suspend fun verifyOnly(intent:ListingVideoJournalV2):PendingListingVideoItemResult {
        currentCoroutineContext().ensureActive()
        if(!current() || !valid(intent))return PendingListingVideoItemResult.Held
        val scope=intent.scope
        val request=MarketRequest("GET","rest/v1/items",query=mapOf(
            "id" to "eq."+scope.item,"user_id" to "eq."+scope.owner,
            "deleted_at" to "is.null","status" to "eq.pending_moderation",
            "select" to "id,user_id,status,deleted_at,name,description,location,category,condition,stock_quantity,reserved_quantity,market_value,margin_up,margin_down,item_videos(id,user_id,item_id,video_url,thumbnail_url)"
        ))
        val read=try{transport.send(request)}
            catch(e:CancellationException){throw e}
            catch(_:Exception){return PendingListingVideoItemResult.Held}
        currentCoroutineContext().ensureActive()
        if(!current())return PendingListingVideoItemResult.Held
        val admission=pendingListingVideoAdmission(scope,intent.listing,read)
            ?:return PendingListingVideoItemResult.Held
        return PendingListingVideoItemResult.Observed(intent,admission)
    }
}
