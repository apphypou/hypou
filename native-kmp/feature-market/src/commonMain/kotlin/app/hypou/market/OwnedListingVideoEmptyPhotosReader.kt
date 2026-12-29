package app.hypou.market

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * Dormant read-only prerequisite for the photo intent bridge. Future
 * MarketConnection must bind its same-origin authenticated MarketTransport
 * and current route lease; no generic UI callback or write endpoint here.
 * An empty owner-visible image relation is not proof of absent storage
 * objects or no previous wire attempt. Actual photo dispatch remains HOLD.
 */
internal class OwnedListingVideoEmptyPhotosReader(
    origin:String,owner:String,private val transport:MarketTransport,private val isCurrent:()->Boolean
) {
    private val binding=ListingVideoScope(origin,owner,owner)
    suspend fun read(record:ListingVideoJournalV2):EmptyPendingVideoPhotos? {
        currentCoroutineContext().ensureActive()
        val scope=record.scope
        if(record.phase!=ListingVideoJournalPhase.PENDING_OBSERVED ||
            scope.origin!=binding.origin || scope.owner!=binding.owner || !isCurrent())return null
        val reply=try{transport.send(MarketRequest("GET","rest/v1/items",query=mapOf(
            "id" to "eq."+scope.item,"user_id" to "eq."+scope.owner,
            "deleted_at" to "is.null","status" to "eq.pending_moderation",
            "select" to "id,user_id,status,deleted_at,name,description,location,category,condition,stock_quantity,reserved_quantity,market_value,margin_up,margin_down,item_videos(id,user_id,item_id,video_url,thumbnail_url),item_images(id,item_id,image_url,position,focal_x,focal_y,focal_scale)"
        )))}
            catch(e:CancellationException){throw e}
            catch(_:Exception){return null}
        currentCoroutineContext().ensureActive()
        if(!isCurrent())return null
        return emptyPendingVideoPhotos(record,reply)
    }
}
