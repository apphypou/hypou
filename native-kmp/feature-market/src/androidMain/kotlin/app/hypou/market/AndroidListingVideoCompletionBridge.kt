package app.hypou.market

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * Held actual local adapter for v4. Construct ONLY inside the existing
 * AndroidListingOwnerOperationCoordinator's block (actual DurableMarketplace
 * instance mutex + exact physical owner gate). No new owner mutex or transport.
 * Uses the exact same store root as reserveAndStageConfirmed; never reopens the
 * original picker. Future mixed v4 readers and competing legacy writes must be
 * reviewed before a real caller activates this adapter.
 *
 * No actual upload, row write, moderation or rollback. The next dispatcher
 * must consume a fresh effect ticket *inside this same lease*. A restored
 * journal supplies only read-only verification state.
 */
internal class AndroidListingVideoCompletionBridge(
    private val binding:ListingOwnerConnectionBinding,private val store:MarketFileStore,
    private val lease:ListingOwnerOperationLease
) {
    private val scope=lease.scope
    init {require(binding.ownsStorage(store,store) && binding.scope(scope.item)==scope)}
    private val vault=AndroidListingVideoVault(store.listingVideoPrivateRoot())
    private fun current()=binding.isCurrent(scope) && lease.isCurrent(scope)
    private val cas=ListingVideoCompletionV4Cas(scope,store,::current)
    private suspend fun exactLocal(plan:ListingVideoPlan.Replace):Boolean {
        currentCoroutineContext().ensureActive()
        if(!current() || plan.scope!=scope)return false
        val verified=try{vault.verify(scope,plan.draft)}
            catch(e:CancellationException){throw e}
            catch(_:Exception){false}
        currentCoroutineContext().ensureActive()
        return verified && current()
    }
    fun readForBegin(ready:ListingVideoPhotoPhaseV3)=cas.readForBegin(ready)
    fun readForTransition(before:ListingVideoCompletionV4)=cas.readForTransition(before)
    suspend fun begin(ready:ListingVideoPhotoPhaseV3,snapshot:ListingVideoCompletionSnapshot,
        userConfirmed:Boolean):ListingVideoCompletionCasResult {
        require(userConfirmed && ready.scope==scope)
        if(!exactLocal(listingVideoCompletionPlan(ready)))return ListingVideoCompletionCasResult.Unconfirmed
        return cas.begin(ready,snapshot,true)
    }
    suspend fun claimObjectWrite(before:ListingVideoCompletionV4,snapshot:ListingVideoCompletionSnapshot,
        userConfirmed:Boolean):ListingVideoCompletionCasResult {
        require(userConfirmed && before.scope==scope)
        if(!exactLocal(before.plan))return ListingVideoCompletionCasResult.Unconfirmed
        return cas.claimObjectWrite(before,snapshot,true)
    }
    // All later transitions use actual independent remote byte/row/moderation
    // receipts from a separately verified future adapter. A local rehash is
    // never substituted for remote object verification.
    fun observeObject(before:ListingVideoCompletionV4,snapshot:ListingVideoCompletionSnapshot,proof:ListingVideoCompletionObjectReceipt)=
        cas.observeObject(before,snapshot,proof)
    fun claimRowWrite(before:ListingVideoCompletionV4,snapshot:ListingVideoCompletionSnapshot,proof:ListingVideoCompletionObjectReceipt,
        userConfirmed:Boolean)=cas.claimRowWrite(before,snapshot,proof,userConfirmed)
    fun observeRow(before:ListingVideoCompletionV4,snapshot:ListingVideoCompletionSnapshot,proof:ListingVideoCompletionObjectReceipt)=
        cas.observeRow(before,snapshot,proof)
    fun claimModeration(before:ListingVideoCompletionV4,snapshot:ListingVideoCompletionSnapshot,proof:ListingVideoCompletionObjectReceipt,
        userConfirmed:Boolean)=cas.claimModeration(before,snapshot,proof,userConfirmed)
    fun observeModeration(before:ListingVideoCompletionV4,receipt:ListingVideoCompletionModerationReceipt,
        snapshot:ListingVideoCompletionSnapshot,proof:ListingVideoCompletionObjectReceipt)=cas.observeModeration(before,receipt,snapshot,proof)
}
