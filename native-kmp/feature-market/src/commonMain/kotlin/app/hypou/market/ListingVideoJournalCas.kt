package app.hypou.market

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Dormant adapter over the EXISTING owner-private MarketJournalStorage and
 * canonical l-<item> key. No other queue, storage implementation, network,
 * background worker, photo change, or public API. Do not wire into a live
 * MarketFileStore until DurableMarketplace's mixed v1/v2 readers are ready.
 *
 * MarketFileStore on Android already implements file-lock, exact raw CAS and
 * fsync+same-directory rename. The CAS, not an in-memory Mutex, arbitrates
 * concurrent adapter instances. This class does not claim power-loss proof.
 */
internal sealed interface ListingVideoCasRead {
    data object Absent: ListingVideoCasRead
    data object Occupied: ListingVideoCasRead // v1, malformed, unknown, foreign origin: never overwrite
    data object Unconfirmed: ListingVideoCasRead // read error / closed lease
    data class Found(val record: ListingVideoJournalV2): ListingVideoCasRead
}

internal sealed interface ListingVideoCasResult {
    data object Conflict: ListingVideoCasResult // exact expected raw value did not match
    data object Unconfirmed: ListingVideoCasResult // could have committed; read on explicit reopen, never repeat a write
    data class Advanced(val record: ListingVideoJournalV2): ListingVideoCasResult
    data class Claimed(val ticket: ListingVideoDispatchTicket): ListingVideoCasResult
}

/** Only a successful, fresh intent CAS may construct a one-shot ticket.
 * A decoded intent is never a ticket. No ticket is serialized or restored.
 * Future dispatch must also check the member/route and scoped network request
 * immediately before actual I/O. Consuming checks the exact current local
 * record again; it performs no remote I/O.
 */
internal sealed interface ListingVideoDispatchTicket {
    val scope: ListingVideoScope
    val phase: ListingVideoJournalPhase
    fun take(): ListingVideoJournalV2?
}
private class FreshListingVideoDispatchTicket(
    private val record: ListingVideoJournalV2, private val stillIntent: () -> Boolean
): ListingVideoDispatchTicket {
    private val used = MutableStateFlow(false)
    override val scope get() = record.scope
    override val phase get() = record.phase
    override fun take(): ListingVideoJournalV2? {
        if (!used.compareAndSet(false,true)) return null
        return if (stillIntent()) record else null
    }
}

internal class ListingVideoJournalCas(
    configuredOrigin: String, owner: String,
    private val store: MarketJournalStorage, private val isCurrent: () -> Boolean
) {
    private val binding = ListingVideoScope(configuredOrigin,owner,owner)
    private fun scope(item: String) = binding.copy(item=item)
    private fun bound(record: ListingVideoJournalV2) =
        record.scope == scope(record.scope.item) && record.key == "l-" + record.scope.item
    private fun current() = isCurrent()

    /** Read only. A record may identify an outstanding intent for reconciliation,
     * but neither Found nor Absent authorizes an external mutation.
     */
    fun read(item: String): ListingVideoCasRead {
        val requested = scope(item)
        val key = "l-" + requested.item
        if (!current()) return ListingVideoCasRead.Unconfirmed
        val raw = try { store.read(requested.owner,key) }
        catch (e:CancellationException) { throw e }
        catch (_:Exception) { return ListingVideoCasRead.Unconfirmed }
        if (!current()) return ListingVideoCasRead.Unconfirmed
        if (raw == null) return ListingVideoCasRead.Absent
        val row = try { ListingVideoJournalV2.decode(raw,requested,key) }
        catch (e:CancellationException) { throw e }
        catch (_:Exception) { return ListingVideoCasRead.Occupied }
        if (!current()) return ListingVideoCasRead.Unconfirmed
        return ListingVideoCasRead.Found(row)
    }

    /** Explicit consented new listing; reserve IDs before staging. Only null
     * can be replaced and even a byte-identical existing reservation conflicts.
     * Never silently overwrite or adopt a previous photo-only or video attempt.
     */
    fun reserve(listing: MarketListing, uploadId: String): ListingVideoCasResult {
        val row = ListingVideoJournalV2.reserve(scope(listing.id),uploadId,listing)
        return commit(null,row,dispatch=false)
    }

    private fun commit(before: ListingVideoJournalV2?, after: ListingVideoJournalV2,
        dispatch: Boolean): ListingVideoCasResult {
        check(bound(after) && (before == null || bound(before)))
        val intent = after.phase in setOf(ListingVideoJournalPhase.ITEM_INTENT,
            ListingVideoJournalPhase.OBJECT_INTENT, ListingVideoJournalPhase.ROW_INTENT,
            ListingVideoJournalPhase.MODERATION_INTENT)
        check(dispatch == intent)
        if (before != null) {
            check(before.scope == after.scope && before.key == after.key &&
                before.uploadId == after.uploadId && before.listing == after.listing &&
                after.phase.ordinal == before.phase.ordinal+1)
        } else check(after.phase == ListingVideoJournalPhase.RESERVED)
        val expected = before?.encode()
        val next = after.encode()
        if (!current()) return ListingVideoCasResult.Unconfirmed
        val changed = try {
            store.replace(after.scope.owner,after.key,expected,next)
        } catch (e:CancellationException) { throw e }
          catch (_:Exception) { return ListingVideoCasResult.Unconfirmed }
        // Lease could have closed after durable rename and before return. Never
        // issue a ticket in that case, do not roll back, delete, or retry.
        if (!current()) return ListingVideoCasResult.Unconfirmed
        if (!changed) return ListingVideoCasResult.Conflict
        return if (dispatch) ListingVideoCasResult.Claimed(
            FreshListingVideoDispatchTicket(after) { exactCurrentIntent(after) }
        ) else ListingVideoCasResult.Advanced(after)
    }

    private fun exactCurrentIntent(record: ListingVideoJournalV2): Boolean {
        if (!current()) return false
        val raw = try { store.read(record.scope.owner,record.key) }
        catch (e:CancellationException) { throw e }
        catch (_:Exception) { return false }
        return current() && raw == record.encode()
    }

    // These explicit methods are the only transitions. No general caller-supplied
    // raw replacement or "set phase" API. A fresh network receipt is still
    // required by the underlying reducer as applicable.
    fun recordStage(before: ListingVideoJournalV2,draft: ListingVideoDraft) =
        commit(before,before.recordStage(draft),false)
    fun claimItemWrite(before: ListingVideoJournalV2) =
        commit(before,before.claimItemWrite(),true)
    fun observePending(before: ListingVideoJournalV2,admission: PendingListingVideoAdmission) =
        commit(before,before.observePending(admission),false)
    fun recordPhotosReady(before: ListingVideoJournalV2,admission: PendingListingVideoAdmission) =
        commit(before,before.recordPhotosReady(admission),false)
    fun claimObjectWrite(before: ListingVideoJournalV2,admission: PendingListingVideoAdmission,
        plan: ListingVideoPlan.Replace) =
        commit(before,before.claimObjectWrite(admission,plan),true)
    fun observeObject(before: ListingVideoJournalV2,plan: ListingVideoPlan.Replace,proof: ListingVideoObjectReceipt) =
        commit(before,before.observeObject(plan,proof),false)
    fun claimRowWrite(before: ListingVideoJournalV2,admission: PendingListingVideoAdmission,
        plan: ListingVideoPlan.Replace,proof: ListingVideoObjectReceipt) =
        commit(before,before.claimRowWrite(admission,plan,proof),true)
    fun observeRow(before: ListingVideoJournalV2,admission: PendingListingVideoAdmission,
        plan: ListingVideoPlan.Replace,proof: ListingVideoObjectReceipt) =
        commit(before,before.observeRow(admission,plan,proof),false)
    fun claimModeration(before: ListingVideoJournalV2,admission: PendingListingVideoAdmission,
        plan: ListingVideoPlan.Replace,proof: ListingVideoObjectReceipt) =
        commit(before,before.claimModeration(admission,plan,proof),true)
    fun observeModeration(before: ListingVideoJournalV2,receipt: ListingVideoModerationReceipt) =
        commit(before,before.observeModeration(receipt),false)
}
