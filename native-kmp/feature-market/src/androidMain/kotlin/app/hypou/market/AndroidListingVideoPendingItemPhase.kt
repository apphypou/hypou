package app.hypou.market

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex

/** Local journal progress only; not a published listing or moderation result. */
internal sealed interface ListingVideoPendingItemPhaseState {
    data object Held:ListingVideoPendingItemPhaseState
    data class PendingObserved(val record:ListingVideoJournalV2):ListingVideoPendingItemPhaseState
}

/**
 * Dormant first remote phase. The future Android host must explicitly enable
 * held-v2 readers and migrate ALL competing v1 listing byte/cleanup operations
 * to the same owner fence before installing a caller. No active caller here.
 * Local prep remains a separate immutable phase and no photos/video/row or
 * moderation networking is invoked by this class.
 */
internal class AndroidListingVideoPendingItemPhase(
    private val binding:ListingOwnerConnectionBinding,private val store:MarketFileStore,
    actualInstanceWrites:Mutex,private val vault:AndroidListingVideoVault,
    private val laneFactory:(()->Boolean)->OwnedListingVideoPendingItemLane
) {
    init {require(binding.ownsStorage(store,store))}
    private val coordinator=AndroidListingOwnerOperationCoordinator(binding,store,actualInstanceWrites)

    /** Explicit first submission, never an automatic retry. All declared
     * local JPEGs must exist with exact length and v1 JPEG boundary bytes,
     * and actual staged video must rehash, before claiming any item intent.
     * This is not a photo decoder or storage upload receipt.
     */
    suspend fun createFromStaged(item:String,userConfirmed:Boolean,routeCurrent:()->Boolean):
        ListingOwnerOperationResult<ListingVideoPendingItemPhaseState> {
        require(userConfirmed)
        val scope=binding.scope(item)
        return coordinator.run(scope.item,90_000,routeCurrent){lease->
            val current={lease.isCurrent(scope)&&routeCurrent()}
            val cas=ListingVideoJournalCas(scope.origin,scope.owner,store,current)
            try{
                val staged=(cas.read(scope.item) as? ListingVideoCasRead.Found)?.record
                    ?:return@run ListingVideoPendingItemPhaseState.Held
                if(staged.phase!=ListingVideoJournalPhase.STAGED || !current())
                    return@run ListingVideoPendingItemPhaseState.Held
                val draft=checkNotNull(staged.staged)
                if(!vault.verify(scope,draft)||!current()||!photosReady(staged,current))
                    return@run ListingVideoPendingItemPhaseState.Held
                currentCoroutineContext().ensureActive()
                if(!current())return@run ListingVideoPendingItemPhaseState.Held
                val intended=staged.claimItemWrite()
                val ticket=(cas.claimItemWrite(staged) as? ListingVideoCasResult.Claimed)?.ticket
                    ?:return@run ListingVideoPendingItemPhaseState.Held
                // Only the fresh one-shot ticket can cause the lane's single POST.
                // Hold gate through exact GET readback and next local CAS.
                val result=laneFactory(current).create(ticket)
                finish(cas,intended,result,current)
            }catch(e:CancellationException){throw e}
             catch(_:Exception){ListingVideoPendingItemPhaseState.Held}
        }
    }

    /** Explicit verify-only after an uncertain or interrupted ITEM_INTENT.
     * Even a 404 or empty result remains held, with no second POST or ticket.
     * No local media stage/upload is needed or performed by this read.
     */
    suspend fun verifyOutstanding(item:String,routeCurrent:()->Boolean):
        ListingOwnerOperationResult<ListingVideoPendingItemPhaseState> {
        val scope=binding.scope(item)
        return coordinator.run(scope.item,60_000,routeCurrent){lease->
            val current={lease.isCurrent(scope)&&routeCurrent()}
            val cas=ListingVideoJournalCas(scope.origin,scope.owner,store,current)
            try{
                val intent=(cas.read(scope.item) as? ListingVideoCasRead.Found)?.record
                    ?:return@run ListingVideoPendingItemPhaseState.Held
                if(intent.phase!=ListingVideoJournalPhase.ITEM_INTENT||!current())
                    return@run ListingVideoPendingItemPhaseState.Held
                finish(cas,intent,laneFactory(current).verifyOnly(intent),current)
            }catch(e:CancellationException){throw e}
             catch(_:Exception){ListingVideoPendingItemPhaseState.Held}
        }
    }

    private suspend fun photosReady(record:ListingVideoJournalV2,current:()->Boolean):Boolean {
        for(photo in record.listing.photos){
            currentCoroutineContext().ensureActive()
            if(!current()||photo.existing)return false
            val bytes=store.load(record.scope.owner,MarketRules.uuid(photo.id)) ?:return false
            if(bytes.size!=photo.jpegBytes || bytes.size !in 4..10*1024*1024 ||
                bytes[0]!=0xff.toByte() || bytes[1]!=0xd8.toByte() ||
                bytes[bytes.size-2]!=0xff.toByte() || bytes.last()!=0xd9.toByte())return false
        }
        return current()
    }

    private suspend fun finish(cas:ListingVideoJournalCas,expected:ListingVideoJournalV2,
        result:PendingListingVideoItemResult,current:()->Boolean):ListingVideoPendingItemPhaseState {
        currentCoroutineContext().ensureActive()
        if(!current()||result !is PendingListingVideoItemResult.Observed ||
            result.intent.encode()!=expected.encode())return ListingVideoPendingItemPhaseState.Held
        return when(val next=cas.observePending(expected,result.admission)){
            is ListingVideoCasResult.Advanced -> if(current())
                ListingVideoPendingItemPhaseState.PendingObserved(next.record)
                else ListingVideoPendingItemPhaseState.Held
            else -> ListingVideoPendingItemPhaseState.Held
        }
    }
}
