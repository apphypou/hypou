package app.hypou.market

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Boundary for future authenticated storage verification, not a storage implementation.
 * A storage adapter must derive these values from the actual same-origin owned object's
 * successful byte read and computed digest. No caller-supplied "uploaded=true" shortcut.
 * This phase neither fetches bytes nor invokes any storage endpoint.
 */
internal sealed interface ListingVideoObjectReceipt {
    fun matches(plan:ListingVideoPlan.Replace):Boolean
}
private data class VerifiedListingVideoObject(val scope:ListingVideoScope,
    val path:String,val draft:ListingVideoDraft):ListingVideoObjectReceipt {
    override fun matches(plan:ListingVideoPlan.Replace):Boolean =
        scope==plan.scope && path==plan.scope.proposedPath(plan.draft) && draft==plan.draft
}
internal fun verifyListingVideoObjectRead(plan:ListingVideoPlan.Replace,scope:ListingVideoScope,
    status:Int,path:String,mime:String,byteCount:Long,sha256:String):ListingVideoObjectReceipt? {
    if(status!=200 || scope!=plan.scope || path!=scope.proposedPath(plan.draft) ||
        mime!=plan.draft.format.mime || byteCount!=plan.draft.byteCount ||
        sha256!=plan.draft.sha256)return null
    return VerifiedListingVideoObject(scope,path,plan.draft)
}

internal sealed interface ListingVideoRowResult {
    // Desired state observed before any mutation in this invocation, not a claim of causation.
    data class AlreadyObserved(val rowId:String):ListingVideoRowResult
    // Desired state independently observed after exactly one attempt; may reconcile lost ack.
    data class ConfirmedAfterAttempt(val rowId:String):ListingVideoRowResult
    data object Unknown:ListingVideoRowResult
    data object Changed:ListingVideoRowResult
    data object Denied:ListingVideoRowResult
}

/** No automatic retry, media, journal, provider or form integration. Future host must
 * bind the same trusted configured origin, normal A1 transport, and owner/route lifetime. */
internal class OwnedListingVideoRowWriter(configuredOrigin:String,owner:String,
    private val transport:A1MarketTransport,private val isCurrent:()->Boolean) {
    private val binding=ListingVideoScope(configuredOrigin,owner,owner)
    private val reader=OwnedListingVideoReader(configuredOrigin,owner,transport,isCurrent)
    private val writes=Mutex()

    suspend fun replace(plan:ListingVideoPlan.Replace,objectReceipt:ListingVideoObjectReceipt?):ListingVideoRowResult =
        writes.withLock { replaceLocked(plan,objectReceipt) }
    private suspend fun replaceLocked(plan:ListingVideoPlan.Replace,objectReceipt:ListingVideoObjectReceipt?):ListingVideoRowResult {
        currentCoroutineContext().ensureActive()
        if(!isCurrent() || !bound(plan.scope))return ListingVideoRowResult.Unknown
        val before=reader.read(plan.scope.item)
        currentCoroutineContext().ensureActive()
        if(!isCurrent())return ListingVideoRowResult.Unknown
        if(before is ListingVideoObservation.Known && before.scope==plan.scope &&
            before.row.rawUrl==plan.newUrl && before.row.thumbnailUrl==plan.thumbnailUrl &&
            (plan.expected==null || before.row.id==plan.expected!!.id))
            return ListingVideoRowResult.AlreadyObserved(before.row.id)
        when(before){
            ListingVideoObservation.Unknown -> return ListingVideoRowResult.Unknown
            is ListingVideoObservation.VerifiedAbsent ->
                if(before.scope!=plan.scope || plan.expected!=null)return ListingVideoRowResult.Changed
            is ListingVideoObservation.Known ->
                if(before.scope!=plan.scope || before.row!=plan.expected)return ListingVideoRowResult.Changed
        }
        // Confirmed existing object is required only for a new row mutation, not an already
        // observed terminal state. A stale/mismatched proof never reaches the transport.
        if(objectReceipt==null || !objectReceipt.matches(plan))return ListingVideoRowResult.Unknown
        val reply=attempt(plan,objectReceipt)
        val after=reader.read(plan.scope.item)
        currentCoroutineContext().ensureActive()
        if(!isCurrent() || reply==null || !validEnvelope(reply))return ListingVideoRowResult.Unknown
        return result(verifyListingVideoReplacement(plan,reply.status,reply.rows,after))
    }
    suspend fun remove(plan:ListingVideoPlan.Remove):ListingVideoRowResult =
        writes.withLock { removeLocked(plan) }
    private suspend fun removeLocked(plan:ListingVideoPlan.Remove):ListingVideoRowResult {
        currentCoroutineContext().ensureActive()
        if(!isCurrent() || !bound(plan.scope))return ListingVideoRowResult.Unknown
        val before=reader.read(plan.scope.item)
        currentCoroutineContext().ensureActive()
        if(!isCurrent())return ListingVideoRowResult.Unknown
        when(before) {
            ListingVideoObservation.Unknown -> return ListingVideoRowResult.Unknown
            is ListingVideoObservation.VerifiedAbsent ->
                return if(before.scope==plan.scope)ListingVideoRowResult.AlreadyObserved(plan.expected.id)
                    else ListingVideoRowResult.Unknown
            is ListingVideoObservation.Known ->
                if(before.scope!=plan.scope || before.row!=plan.expected)return ListingVideoRowResult.Changed
        }
        val reply=attempt(plan,null)
        val after=reader.read(plan.scope.item)
        currentCoroutineContext().ensureActive()
        if(!isCurrent() || reply==null || !validEnvelope(reply))return ListingVideoRowResult.Unknown
        return result(verifyListingVideoRemoval(plan,reply.status,reply.rows,after))
    }

    private fun bound(scope:ListingVideoScope)=scope.origin==binding.origin && scope.owner==binding.owner
    private suspend fun attempt(plan:ListingVideoPlan,objectReceipt:ListingVideoObjectReceipt?):MarketReply? {
        currentCoroutineContext().ensureActive()
        if(!isCurrent())return null
        return try{transport.sendOwnedListingVideoRow(plan,objectReceipt)}
        catch(e:CancellationException){throw e}
        // Malformed JSON, lack of session, or policy failure is not a valid uncertain
        // HTTP receipt. Callers must explicitly read/reopen before considering a retry.
        catch(_:Exception){null}
    }
    private fun validEnvelope(reply:MarketReply):Boolean =
        when(reply.status){
            200,201 -> reply.value is List<*> && reply.value==reply.rows
            204,0,in 400..599 -> reply.value==null && reply.rows.isEmpty()
            else -> false
        }
    private fun result(receipt:ListingVideoReceipt):ListingVideoRowResult=when(receipt){
        is ListingVideoReceipt.Confirmed -> ListingVideoRowResult.ConfirmedAfterAttempt(receipt.rowId)
        ListingVideoReceipt.Unconfirmed -> ListingVideoRowResult.Unknown
        ListingVideoReceipt.Denied -> ListingVideoRowResult.Denied
    }
}
