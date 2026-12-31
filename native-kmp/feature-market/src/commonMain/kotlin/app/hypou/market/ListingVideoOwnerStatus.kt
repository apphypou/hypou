package app.hypou.market

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * Owner edit/detail metadata-only presenter. No SDK, media URL, signer, writes, upload,
 * thumbnail retrieval or automatic refresh. Future UI must create one instance per
 * exact admitted member/session/item route, serialize callbacks on its actor and retire
 * synchronously on Back, account/route change or foreground loss. No persisted state.
 */
internal class ListingVideoOwnerStatus(
    private val scope: ListingVideoScope?,
    private val stillCurrent: () -> Boolean,
    transport: MarketTransport?,
    private val explicitStagingOptIn: Boolean = false,
) {
    enum class State {
        DISABLED, NEW_LISTING_NOT_ENABLED, UNCHECKED, CHECKING,
        VERIFIED_ABSENT, VERIFIED_PRESENT, UNKNOWN, RETIRED,
    }
    // Source is constructed from this exact editor scope, never caller-provided reader.
    private val reader = if (explicitStagingOptIn && scope != null && transport != null)
        OwnedListingVideoReader(scope.origin, scope.owner, transport, stillCurrent) else null
    private var retired = false
    private var ticket: Any? = null
    private var shown = when {
        !explicitStagingOptIn -> State.DISABLED
        scope == null -> State.NEW_LISTING_NOT_ENABLED
        reader == null -> State.UNKNOWN
        else -> State.UNCHECKED
    }
    val state: State
        get() {
            if (explicitStagingOptIn && !retired && !stillCurrent()) retire()
            return shown
        }

    // These states never expose a URL, authorize media mutation, or mark draft saved.
    val mayEditVideo: Boolean get() = false

    fun retire() {
        retired = true
        ticket = null
        shown = State.RETIRED
    }

    /** Explicit user action only. No read on opening the form, no silent retries. */
    suspend fun check() {
        val currentScope = scope ?: return
        val source = reader ?: return
        if (state !in setOf(State.UNCHECKED, State.VERIFIED_ABSENT, State.VERIFIED_PRESENT, State.UNKNOWN)) return
        currentCoroutineContext().ensureActive()
        val probe = Any()
        ticket = probe
        shown = State.CHECKING
        try {
            val result = source.read(currentScope.item)
            currentCoroutineContext().ensureActive()
            if (!stillCurrent()) { retire(); return }
            if (retired || ticket !== probe) return
            shown = when (result) {
                is ListingVideoObservation.Known ->
                    if (result.scope == currentScope) State.VERIFIED_PRESENT else State.UNKNOWN
                is ListingVideoObservation.VerifiedAbsent ->
                    if (result.scope == currentScope) State.VERIFIED_ABSENT else State.UNKNOWN
                ListingVideoObservation.Unknown -> State.UNKNOWN
            }
        } catch (e: CancellationException) {
            if (ticket === probe) {
                if (!stillCurrent()) retire() else shown = State.UNKNOWN
            }
            throw e
        } catch (_: Exception) {
            if (ticket === probe) {
                if (!stillCurrent()) retire() else shown = State.UNKNOWN
            }
        } finally {
            if (ticket === probe) ticket = null
        }
    }
}
