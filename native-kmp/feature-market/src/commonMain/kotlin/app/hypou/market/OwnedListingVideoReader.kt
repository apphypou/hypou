package app.hypou.market

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * Internal, opt-in ordinary owner read. A future authenticated host must construct
 * it with exactly its configured origin, current owner, and same-origin MarketTransport.
 * The lifetime callback must be scoped to that member/route, not a preview/demo.
 * No public API wiring, writes, signing, media fetch or automatic retries.
 */
internal class OwnedListingVideoReader(configuredOrigin:String,owner:String,
                                       private val transport:MarketTransport,
                                       private val isCurrent:()->Boolean) {
    // Validate the immutable configured origin and owner once. No per-read origin or owner input.
    private val binding=ListingVideoScope(configuredOrigin,owner,owner)

    suspend fun read(itemId:String):ListingVideoObservation {
        currentCoroutineContext().ensureActive()
        if(!isCurrent())return ListingVideoObservation.Unknown
        val scope=try {binding.copy(item=itemId)}
        catch(_:IllegalArgumentException){return ListingVideoObservation.Unknown}
        val query=mapOf(
            "id" to "eq."+scope.item,
            "user_id" to "eq."+scope.owner,
            // Do not add !inner: an explicitly empty relation is a valid owner observation.
            "select" to "id,user_id,status,deleted_at,item_videos(id,user_id,item_id,video_url,thumbnail_url)",
            "deleted_at" to "is.null",
            "status" to "neq.deleted"
        )
        val reply=try {
            transport.send(MarketRequest("GET","rest/v1/items",query))
        } catch(e:CancellationException){throw e}
          catch(_:Exception){return ListingVideoObservation.Unknown}
        currentCoroutineContext().ensureActive()
        if(!isCurrent() || reply.status!=200)return ListingVideoObservation.Unknown
        // Actual A1MarketTransport returns both the parsed JSON value and its row list.
        // A blank/JSON-object/malformed response must never be treated as known absence.
        val envelope=reply.value as? List<*> ?:return ListingVideoObservation.Unknown
        if(envelope!=reply.rows)return ListingVideoObservation.Unknown
        return observeListingVideo(scope,reply.status,reply.rows)
    }
}
