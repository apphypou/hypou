package app.hypou.market

import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow

internal sealed interface ListingVideoPhotoBridgeRead {
    data object Absent:ListingVideoPhotoBridgeRead
    data object Occupied:ListingVideoPhotoBridgeRead
    data object Unconfirmed:ListingVideoPhotoBridgeRead
    data class HeldV2(val record:ListingVideoJournalV2):ListingVideoPhotoBridgeRead
    data class FoundV3(val record:ListingVideoPhotoPhaseV3):ListingVideoPhotoBridgeRead
}
internal sealed interface ListingVideoPhotoBridgeResult {
    data object Held:ListingVideoPhotoBridgeResult
    data object Conflict:ListingVideoPhotoBridgeResult
    data object Unconfirmed:ListingVideoPhotoBridgeResult
    data class Claimed(val ticket:ListingVideoPhotoIntentTicket):ListingVideoPhotoBridgeResult
}

/** Volatile one-use LOCAL intent ticket, never restored from a raw v3 record.
 * It must be consumed while the SAME owner-operation lease is held. A local
 * claim is not a proof of server object absence/continuity or authorization to
 * bypass future photo-specific transport and backend gates. No dispatcher.
 */
internal sealed interface ListingVideoPhotoIntentTicket {
    val scope:ListingVideoScope
    fun take():ListingVideoPhotoPhaseV3?
}
private class FreshPhotoIntentTicket(private val record:ListingVideoPhotoPhaseV3,
    private val stillCurrentIntent:()->Boolean):ListingVideoPhotoIntentTicket {
    override val scope get()=record.scope
    private val used=MutableStateFlow(false)
    override fun take():ListingVideoPhotoPhaseV3? {
        if(!used.compareAndSet(false,true))return null
        return if(stillCurrentIntent())record else null
    }
}

/**
 * Dormant exact v2→v3 local CAS bridge, used INSIDE the same actual Android
 * owner-operation coordinator lease before any future photo effect. Reads the
 * exact persisted v2 PENDING_OBSERVED; rehashes actual selected local JPEGs;
 * performs a typed read-only fresh pending/empty image relation; only then
 * proposes one same-key v3 PHOTOS_INTENT compare-and-swap.
 *
 * No automatic upgrade/read migration, use of preexisting v2 READY, storage
 * POST, JPEG upload, deletion or active caller. Real v3 readers and all
 * competing v1 cleanup/reserve owner fences must exist before activating.
 * Old held v2 requires new explicit review; even then an empty relation does
 * not prove there was no orphaned storage object. Future dispatch must separately
 * establish fresh effect continuity or authenticated absence, and physical
 * no-auto-retry policy. This bridge itself never sends any mutation.
 */
internal class AndroidListingVideoPhotoIntentBridge(
    private val binding:ListingOwnerConnectionBinding,
    private val journal:MarketJournalStorage,private val photos:MarketPhotoVault,
    private val lease:ListingOwnerOperationLease
) {
    private val scope=lease.scope
    private val key="l-"+scope.item
    init {
        require(binding.ownsStorage(journal,photos) && binding.scope(scope.item)==scope)
    }
    private fun current()=binding.isCurrent(scope) && lease.isCurrent(scope)
    fun read():ListingVideoPhotoBridgeRead {
        if(!current())return ListingVideoPhotoBridgeRead.Unconfirmed
        val raw=try{journal.read(scope.owner,key)}
            catch(e:CancellationException){throw e}
            catch(_:Exception){return ListingVideoPhotoBridgeRead.Unconfirmed}
        if(!current())return ListingVideoPhotoBridgeRead.Unconfirmed
        if(raw==null)return ListingVideoPhotoBridgeRead.Absent
        val read=try{
            when{
                raw.startsWith("1:2")->ListingVideoPhotoBridgeRead.HeldV2(ListingVideoJournalV2.decode(raw,scope,key))
                raw.startsWith("1:3")->ListingVideoPhotoBridgeRead.FoundV3(ListingVideoPhotoPhaseV3.decode(raw,scope,key))
                else->ListingVideoPhotoBridgeRead.Occupied
            }
        }catch(e:CancellationException){throw e}
         catch(_:Exception){ListingVideoPhotoBridgeRead.Occupied}
        return if(current())read else ListingVideoPhotoBridgeRead.Unconfirmed
    }

    /** Explicit fresh consent/review only; neither a passive read nor a
     * restored v3 intent returns a fresh ticket. A caller-supplied manifest or
     * stale empty receipt is not accepted: measure bytes and read under this lease.
     */
    suspend fun claimConfirmedFreshPhotos(expected:ListingVideoJournalV2,userConfirmed:Boolean,
        reader:OwnedListingVideoEmptyPhotosReader):ListingVideoPhotoBridgeResult {
        require(userConfirmed)
        currentCoroutineContext().ensureActive()
        if(!current())return ListingVideoPhotoBridgeResult.Unconfirmed
        if(expected.scope!=scope||expected.key!=key||expected.phase!=ListingVideoJournalPhase.PENDING_OBSERVED)
            return ListingVideoPhotoBridgeResult.Held
        val existing=read()
        if(existing is ListingVideoPhotoBridgeRead.Unconfirmed)return ListingVideoPhotoBridgeResult.Unconfirmed
        val actual=(existing as? ListingVideoPhotoBridgeRead.HeldV2)?.record
            ?:return ListingVideoPhotoBridgeResult.Conflict
        if(actual.encode()!=expected.encode())return ListingVideoPhotoBridgeResult.Conflict
        val manifest=measure(actual) ?:return if(current())ListingVideoPhotoBridgeResult.Held
            else ListingVideoPhotoBridgeResult.Unconfirmed
        currentCoroutineContext().ensureActive()
        if(!current())return ListingVideoPhotoBridgeResult.Unconfirmed
        val admission=reader.read(actual) ?:return if(current())ListingVideoPhotoBridgeResult.Held
            else ListingVideoPhotoBridgeResult.Unconfirmed
        currentCoroutineContext().ensureActive()
        if(!current())return ListingVideoPhotoBridgeResult.Unconfirmed
        val next=try{ListingVideoPhotoPhaseV3.begin(actual,manifest,admission)}
            catch(e:CancellationException){throw e}
            catch(_:Exception){return ListingVideoPhotoBridgeResult.Held}
        val rawBefore=actual.encode();val rawNext=next.encode()
        if(!current())return ListingVideoPhotoBridgeResult.Unconfirmed
        val committed=try{journal.replace(scope.owner,key,rawBefore,rawNext)}
            catch(e:CancellationException){throw e}
            catch(_:Exception){return ListingVideoPhotoBridgeResult.Unconfirmed}
        if(!current())return ListingVideoPhotoBridgeResult.Unconfirmed
        if(!committed)return ListingVideoPhotoBridgeResult.Conflict
        return ListingVideoPhotoBridgeResult.Claimed(FreshPhotoIntentTicket(next){
            exactCurrent(rawNext)
        })
    }

    private fun exactCurrent(raw:String):Boolean {
        if(!current())return false
        val stored=try{journal.read(scope.owner,key)}
            catch(e:CancellationException){throw e}
            catch(_:Exception){return false}
        return current()&&stored==raw
    }

    /** Actual local staged JPEG bytes, not URI/provider/HEAD or metadata.
     * One bounded file at a time using the exact existing photo vault and
     * canonical owner/photo UUID. Markers are not a JPEG decoder.
     */
    private suspend fun measure(record:ListingVideoJournalV2):ListingVideoPhotoManifest? {
        val listing=record.listing
        val measured=mutableListOf<ListingVideoPhotoFingerprint>()
        return try{
            for((position,photo) in listing.photos.withIndex()){
                currentCoroutineContext().ensureActive()
                if(!current()||photo.existing||photo.id!=MarketRules.uuid(photo.id))return null
                val bytes=photos.load(scope.owner,photo.id) ?:return null
                if(bytes.size!=photo.jpegBytes||bytes.size !in 4..10*1024*1024 ||
                    bytes[0]!=0xff.toByte() || bytes[1]!=0xd8.toByte() ||
                    bytes[bytes.size-2]!=0xff.toByte() || bytes.last()!=0xd9.toByte())return null
                val sha=MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(""){
                    (it.toInt() and 255).toString(16).padStart(2,'0')
                }
                if(!current())return null
                measured+=ListingVideoPhotoFingerprint(photo.id,position,bytes.size,sha)
            }
            currentCoroutineContext().ensureActive()
            if(!current())return null
            ListingVideoPhotoManifest.freeze(scope,listing,measured)
        }catch(e:CancellationException){throw e}
         catch(_:Exception){null}
    }
}
