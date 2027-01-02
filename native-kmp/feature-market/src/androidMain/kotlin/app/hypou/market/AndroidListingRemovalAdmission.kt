package app.hypou.market

import kotlinx.coroutines.CancellationException
import java.util.concurrent.atomic.AtomicBoolean

/** Local admission only. Neither this permit nor its guard is a server
 * deletion receipt, authorization to delete local bytes, or a retry token. */
internal sealed interface ListingRemovalPermit {
    fun take():ListingRemovalGuard?
}
internal sealed interface ListingRemovalGuard {
    val scope:ListingVideoScope
    fun currentAndAbsent():Boolean
}
private class ExactListingRemovalGuard(override val scope:ListingVideoScope,
    private val valid:()->Boolean):ListingRemovalGuard {
    private val retired=AtomicBoolean(false)
    override fun currentAndAbsent():Boolean {
        if(retired.get())return false
        val live=try{valid()}catch(e:CancellationException){retired.set(true);throw e}
            catch(_:LinkageError){false}
            catch(_:Exception){false}
        if(!live)retired.set(true)
        return live && !retired.get()
    }
}
private class OnceListingRemovalPermit(private val guard:ListingRemovalGuard):ListingRemovalPermit {
    private val taken=AtomicBoolean(false)
    override fun take():ListingRemovalGuard? =
        if(taken.compareAndSet(false,true) && guard.currentAndAbsent())guard else null
}

/**
 * Dormant local admission for a future private, non-locking whole-listing
 * removal operation. Construct ONLY inside actual owner's
 * AndroidListingOwnerOperationCoordinator lease (actual DurableMarketplace
 * instance mutex, then owner-wide operation lock). No active caller. The
 * existing public removeOwnedListing still must not be called recursively
 * from that lease.
 *
 * Deny any occupied canonical l-<item> journal, including V1–V4, terminal,
 * malformed or foreign data; never auto-acknowledge, clean, adopt or overwrite.
 * A failed/uncertain local read cannot be absence. This is NOT proof of no
 * orphaned local bytes or no server activity. Every participating listing
 * write / photo stage / cleanup must use the same owner gate before adoption.
 * The future dispatcher needs exact owner & terminal server tombstone readback.
 */
internal class AndroidListingRemovalAdmission(
    private val binding:ListingOwnerConnectionBinding,private val store:MarketFileStore,
    private val lease:ListingOwnerOperationLease
) {
    private val scope=lease.scope
    init {require(binding.ownsStorage(store,store) && binding.scope(scope.item)==scope)}
    private val claimed=AtomicBoolean(false)
    private fun current()=binding.isCurrent(scope) && lease.isCurrent(scope)
    private fun exactAbsent():Boolean=try{store.listingJournalDefinitelyAbsent(scope.owner,scope.item)}
        catch(e:CancellationException){throw e}
        catch(_:LinkageError){false}
        catch(_:Exception){false}
    private fun absent():Boolean {
        // Supplied member/route predicate must be thread-safe, sticky and
        // read-only. Recheck occupancy AFTER the last predicate invocation so
        // even an injected callback cannot add a journal between the first
        // absence observation and this admission result.
        if(!current() || !exactAbsent() || !current())return false
        return exactAbsent()
    }
    fun claim(userConfirmed:Boolean):ListingRemovalPermit? {
        require(userConfirmed)
        if(!claimed.compareAndSet(false,true))return null
        val guard=ExactListingRemovalGuard(scope,::absent)
        if(!guard.currentAndAbsent())return null
        return OnceListingRemovalPermit(guard)
    }
}
