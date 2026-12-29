package app.hypou.market

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex

/**
 * Dormant narrow coordinator. The FUTURE caller must supply the actual
 * DurableMarketplace instance writes Mutex from its private entrypoint, not
 * a new independent mutex or an already-held one. The callback must invoke
 * the future private non-locking staged/effect helpers only, never public
 * save/resume/acknowledge (which acquire the same mutex).
 *
 * This code has no active caller and performs no remote operation on its own.
 * The coordinator checks exact connection/store identity, nonblocking instance
 * tryLock, then the real Android owner file gate. No lock acquisition from
 * the reverse direction, no queue, no runBlocking or UI waiting.
 */
internal class AndroidListingOwnerOperationCoordinator(
    private val binding:ListingOwnerConnectionBinding,store:MarketFileStore,
    private val instanceWrites:Mutex
) {
    init {require(binding.ownsStorage(store,store)){"Armazenamento da sessão diferente."}}
    private val gate=store.listingOwnerOperationGate()

    suspend fun <T> run(item:String,timeoutMillis:Long,routeCurrent:()->Boolean,
        block:suspend (ListingOwnerOperationLease)->T):ListingOwnerOperationResult<T> {
        val scope=binding.scope(item)
        val current={binding.isCurrent(scope) && routeCurrent()}
        currentCoroutineContext().ensureActive()
        if(!current())return ListingOwnerOperationResult.LeaseClosed
        val token=Any()
        // No wait if the actual instance lock is occupied; specifically reject
        // reentry instead of waiting forever under an already-held mutex.
        if(!instanceWrites.tryLock(token))return ListingOwnerOperationResult.Busy
        try {
            currentCoroutineContext().ensureActive()
            if(!current())return ListingOwnerOperationResult.LeaseClosed
            val result=gate.run(scope,timeoutMillis,current,block)
            currentCoroutineContext().ensureActive()
            return if(current())result else ListingOwnerOperationResult.LeaseClosed
        } finally {
            instanceWrites.unlock(token)
        }
    }
}

// Future private DurableMarketplace entrypoint constructs this coordinator with
// connection.listingOwnerConnectionBinding(), its exact MarketFileStore, and
// its actual private writes mutex. No convenience host factory can substitute
// an unrelated mutex, and no such caller is installed by this candidate.
