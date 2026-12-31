package app.hypou.market

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics

/**
 * No production caller. The editor may admit only the exact repository instance,
 * admitted existing listing object and live owner/session/route/foreground lease.
 * The future host must bind transport to that exact member and publish lease changes
 * on Main, including route loss or background; no provider/signer is invoked here.
 * The host MUST additionally call retire() synchronously at each owner/session/route/
 * foreground loss, before any replacement or possible restoration. SnapshotFlow is
 * a secondary display observer only, not a security fence; never rearm this binding.
 */
internal class ListingFormVideoStatusBinding(
    private val repository: MarketRepository,
    private val listing: MarketListing,
    scope: ListingVideoScope,
    transport: MarketTransport,
    private val current: () -> Boolean,
    explicitStagingOptIn: Boolean = false,
    private val onRetired:()->Unit={},
) {
    init { require(listing.id == scope.item && listing.editing) }
    // UI actor only. Sticky local mismatch retirement avoids writing Compose state
    // during admission in composition; explicit host retirement also wakes observers.
    private var retired = false
    private val retirementSignal = mutableStateOf(false)
    private fun isCurrent() = !retirementSignal.value && !retired && current()
    val controller = ListingVideoOwnerStatus(scope,::isCurrent,transport,explicitStagingOptIn)
    private fun retireSticky(){if(!retired){retired=true;controller.retire();onRetired()}}
    fun retire(){retireSticky();retirementSignal.value=true}
    // Existing composition is being replaced; keep the authority sticky without
    // writing observable state during the new composition's remember block.
    internal fun retireForReplacement(){retireSticky()}
    // snapshotFlow is a read-only snapshot: do NOT call admits()/retire() inside it.
    fun observesCurrent(service: MarketRepository,initial: MarketListing?): Boolean =
        repository === service && listing === initial && isCurrent()
    fun admits(service: MarketRepository,initial: MarketListing?): Boolean {
        if(!observesCurrent(service,initial)){retireSticky();return false}
        return controller.state != ListingVideoOwnerStatus.State.DISABLED &&
            controller.state != ListingVideoOwnerStatus.State.RETIRED
    }
}

/** Text-only metadata. No private URL, thumbnail, player, preview fetch or mutation. */
@Composable internal fun ListingFormVideoStatus(
    state: ListingVideoOwnerStatus.State,
    enabled: Boolean,
    onCheck: () -> Unit,
) {
    if (state == ListingVideoOwnerStatus.State.RETIRED || state == ListingVideoOwnerStatus.State.DISABLED ||
        state == ListingVideoOwnerStatus.State.NEW_LISTING_NOT_ENABLED) return
    Column {
        Text("Vídeo do anúncio")
        Text(when(state) {
            ListingVideoOwnerStatus.State.CHECKING -> "Consultando vídeo…"
            ListingVideoOwnerStatus.State.VERIFIED_PRESENT -> "Vídeo existente. Edição indisponível nesta prévia."
            ListingVideoOwnerStatus.State.VERIFIED_ABSENT -> "Nenhum vídeo neste anúncio."
            ListingVideoOwnerStatus.State.UNKNOWN -> "Não foi possível conferir o vídeo."
            else -> "Vídeo ainda não consultado."
        },modifier=Modifier.testTag("listing.video.status").semantics { liveRegion=LiveRegionMode.Polite })
        TextButton(
            enabled=enabled && state != ListingVideoOwnerStatus.State.CHECKING,
            modifier=Modifier.testTag("listing.video.check"),
            onClick=onCheck,
        ){ Text("Consultar vídeo") }
    }
}
