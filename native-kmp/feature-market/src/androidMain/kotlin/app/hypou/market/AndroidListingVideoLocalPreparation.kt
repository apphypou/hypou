package app.hypou.market

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex

/** These are local preparation observations, never remote listing receipts. */
internal sealed interface ListingVideoLocalPreparationState {
    data object Absent:ListingVideoLocalPreparationState
    data object Held:ListingVideoLocalPreparationState
    data class ReservedHeld(val record:ListingVideoJournalV2):ListingVideoLocalPreparationState
    data class VerifiedStaged(val record:ListingVideoJournalV2):ListingVideoLocalPreparationState
    data class HeldPhase(val record:ListingVideoJournalV2):ListingVideoLocalPreparationState
}

/**
 * Dormant create-only local wiring. The Android factory binds the actual
 * connection, exact MarketFileStore, actual repository instance mutex,
 * private vault/root and actual frame verifier. No HTTP, picker reopen,
 * publication, moderation, cleanup, background task or public caller.
 */
internal class AndroidListingVideoLocalPreparation(
    private val binding:ListingOwnerConnectionBinding,
    private val store:MarketFileStore,
    actualInstanceWrites:Mutex,
    private val vault:AndroidListingVideoVault,
    private val verifier:ListingVideoFrameVerifier
) {
    init {require(binding.ownsStorage(store,store))}
    // Construct the coordinator here from the SAME bound store and actual
    // instance mutex, rather than accepting a possibly mismatched external gate.
    private val coordinator=AndroidListingOwnerOperationCoordinator(binding,store,actualInstanceWrites)
    private class HeldPreparation:Exception()

    /** Explicit consented, price-reviewed Save only. Preview already exists as
     * an ephemeral form snapshot; item/upload identities are durably reserved
     * before copying a single byte into the committed listing vault.
     */
    suspend fun reserveAndStageConfirmed(listing:MarketListing,uploadId:String,
        priceReviewed:Boolean,preview:ListingVideoPreviewLease,previewIdentity:Any,
        routeCurrent:()->Boolean):ListingOwnerOperationResult<ListingVideoLocalPreparationState> {
        require(priceReviewed && listing.consent && !listing.editing && listing.editContext==null)
        listing.validate()
        val scope=binding.scope(listing.id)
        val current={routeCurrent() && preview.matches(scope,previewIdentity)}
        return coordinator.run(scope.item,270_000,current){lease->
            fun active(){if(!lease.isCurrent(scope) || !current())throw HeldPreparation()}
            val cas=ListingVideoJournalCas(scope.origin,scope.owner,store){
                lease.isCurrent(scope) && current()
            }
            try {
                active()
                // Acquire and verify the exclusive ready snapshot BEFORE the
                // reservation callback; keep this same preview operation through
                // the vault copy, EOF fingerprint and actual decoder/readback.
                val staged=preview.reserveAndStage(scope,previewIdentity,uploadId,vault,verifier,
                    reserve={
                        active()
                        when(val result=cas.reserve(listing,uploadId)){
                            is ListingVideoCasResult.Advanced -> result.record
                            else -> throw HeldPreparation()
                        }
                    },
                    assertPersistedReserved={expected->
                        active()
                        val seen=cas.read(scope.item) as? ListingVideoCasRead.Found
                            ?:throw HeldPreparation()
                        if(seen.record.encode()!=expected.encode() ||
                            expected.phase!=ListingVideoJournalPhase.RESERVED)throw HeldPreparation()
                        active()
                    },casRecordStage={before,draft->
                        active()
                        when(val result=cas.recordStage(before,draft)){
                            is ListingVideoCasResult.Advanced -> result.record
                            else -> throw HeldPreparation()
                        }
                    })
                active()
                ListingVideoLocalPreparationState.VerifiedStaged(staged)
            }catch(e:CancellationException){throw e}
             catch(_:Exception){
                // A reservation and/or exact private bytes may exist after a
                // lost CAS, cancellation or decoder failure. Never infer absence,
                // discard bytes, reselect UUID or retry here. Read explicitly.
                ListingVideoLocalPreparationState.Held
            }
        }
    }

    /** Explicit inspection only. No journal transition or local byte deletion,
     * no provider URI or network. A RESERVED record lacks durable expected
     * fingerprint; even if bytes exist, do NOT adopt them or stage again.
     * A STAGED record becomes a local verified observation only after rehashing
     * actual private bytes. Later phases remain held for their own verification.
     */
    suspend fun inspect(item:String,routeCurrent:()->Boolean):
        ListingOwnerOperationResult<ListingVideoLocalPreparationState> {
        val scope=binding.scope(item)
        return coordinator.run(scope.item,30_000,routeCurrent){lease->
            val cas=ListingVideoJournalCas(scope.origin,scope.owner,store){lease.isCurrent(scope)&&routeCurrent()}
            val state=when(val read=cas.read(scope.item)){
                ListingVideoCasRead.Absent -> ListingVideoLocalPreparationState.Absent
                ListingVideoCasRead.Occupied,ListingVideoCasRead.Unconfirmed -> ListingVideoLocalPreparationState.Held
                is ListingVideoCasRead.Found -> when(read.record.phase){
                    ListingVideoJournalPhase.RESERVED -> ListingVideoLocalPreparationState.ReservedHeld(read.record)
                    ListingVideoJournalPhase.STAGED -> {
                        val expected=checkNotNull(read.record.staged)
                        val verified=try{vault.verify(scope,expected)}
                            catch(e:CancellationException){throw e}
                            catch(_:Exception){false}
                        if(verified && lease.isCurrent(scope) && routeCurrent())
                            ListingVideoLocalPreparationState.VerifiedStaged(read.record)
                        else ListingVideoLocalPreparationState.Held
                    }
                    else -> ListingVideoLocalPreparationState.HeldPhase(read.record)
                }
            }
            if(lease.isCurrent(scope)&&routeCurrent())state else ListingVideoLocalPreparationState.Held
        }
    }
}
