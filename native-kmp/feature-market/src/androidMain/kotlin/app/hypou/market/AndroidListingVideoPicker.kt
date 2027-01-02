package app.hypou.market

import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first

/** Dormant create-only capability. The authenticated host must remember one binding for
 * the exact owner/project/item/form instance. isCurrent MUST be thread-safe; revoked
 * must become true before owner retirement and NEVER become false again for this binding.
 * No fixture, edit listing, ordinary photo save or offer may supply this capability. */
internal class AndroidListingVideoPickerBinding(val scope:ListingVideoScope,
    val leaseIdentity:Any,val revoked:StateFlow<Boolean>,val isCurrent:()->Boolean) {
    fun active()=!revoked.value && isCurrent()
}

/** A marker cannot grant a staging capability: only this file's private concrete
 * implementation is accepted. The URI is consumed atomically at most once. */
internal sealed interface AndroidPickedListingVideo
private class PickedVideo(val binding:AndroidListingVideoPickerBinding,uri:Uri):AndroidPickedListingVideo {
    private val picked=AtomicReference<Uri?>(uri)
    fun consume():Uri=checkNotNull(picked.getAndSet(null)){"Seleção de vídeo já utilizada."}
}

internal class AndroidListingVideoPickerState(private val binding:AndroidListingVideoPickerBinding) {
    private val gate=ListingVideoPickerGate<Uri>(binding::active)
    var view by mutableStateOf(gate.view);private set
    private fun update(){view=gate.view}
    fun begin()=gate.begin().also{update()}
    fun claimLaunch(id:Long)=gate.claimLaunch(id).also{update()}
    fun result(id:Long,uri:Uri?) {
        // The system picker may also cancel; do not retain a non-content result.
        if(uri!=null && uri.scheme!="content")gate.rejectSelection(id) else gate.receive(id,uri)
        update()
    }
    fun remove(){gate.remove();update()}
    fun launchFailed(id:Long){gate.launchFailed(id);update()}
    fun close(){gate.retire();update()}
    /** Explicit consented and price-reviewed submit only; do not save URI in journal or saved state. */
    fun takeForConfirmedSave():AndroidPickedListingVideo? =
        gate.take()?.let{PickedVideo(binding,it)}.also{update()}
    /** Future explicit Preview button only. Shares the same one-shot gate. */
    fun takeForExplicitPreview():AndroidPickedListingVideo? = takeForConfirmedSave()
}

/** OFF by default; current MarketScreen has no caller. No local staging or network
 * from rendering, picker launch/result, selection removal, cancellation or restoration. */
@Composable internal fun rememberAndroidListingVideoPicker(
    binding:AndroidListingVideoPickerBinding?=null
):AndroidListingVideoPickerState? {
    if(binding==null || Build.VERSION.SDK_INT<27)return null
    val state=remember(binding){AndroidListingVideoPickerState(binding)}
    DisposableEffect(state){onDispose{state.close()}}
    LaunchedEffect(binding){binding.revoked.first{it};state.close()}
    return state
}

@Composable internal fun AndroidListingVideoField(state:AndroidListingVideoPickerState?,
    editable:Boolean,inspectionOnly:Boolean=false) {
    if(state==null)return
    val view=state.view
    val request=view.pending
    if(request!=null) {
        // Register a fresh launcher inside a generation-specific composition group.
        // Removed groups unregister. Each callback captures its own immutable id;
        // even a late prior callback cannot complete a newer pending request.
        key(state,request) {
            val choose=rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()){
                uri:Uri?->state.result(request,uri)
            }
            // Registration is installed by rememberLauncherForActivityResult's
            // DisposableEffect; launch from the effect after composition.
            LaunchedEffect(request){
                if(state.claimLaunch(request))try {
                    choose.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                } catch(e:CancellationException){state.launchFailed(request);throw e}
                  catch(_:RuntimeException){state.launchFailed(request)}
            }
        }
    }
    Column {
        Text("Vídeo opcional · até 50 MB")
        if(view.selected)Text(if(inspectionOnly)"Vídeo selecionado. Confira localmente." else "Vídeo selecionado. A validação acontece ao enviar.")
        TextButton(enabled=editable && view.available && request==null,onClick={state.begin()}){
            Text(if(view.selected)"Escolher outro vídeo" else "Escolher vídeo")
        }
        if(view.selected)TextButton(enabled=editable && view.available && request==null,onClick={state.remove()}){
            Text("Remover vídeo")
        }
        if(!view.available)Text("Seleção encerrada. Reabra o formulário para selecionar.")
    }
}

/** Exact local path from a consented new-listing reservation to the private decoded vault.
 * Caller MUST hold the existing DurableMarketplace owner/write lease, and use the real
 * same-key v2 CAS to assert the reservation and to commit its staged descriptor. The CAS
 * must recheck owner and raw reserved record within the serialized write transaction.
 * No ordinary save fallback if this throws. An interrupted/unknown CAS retains the private
 * file for exact same-owner/item/upload-id reconciliation; never enumerate/adopt.
 * Native decoder may not promptly interrupt. No result is published after lease revocation.
 * Not callable by any shipped UI until mixed journal readers and caller gates are verified. */
internal class AndroidListingVideoReservedStage(context:Context) {
    private val app=context.applicationContext
    private val vault=AndroidListingVideoVault(app.noBackupFilesDir)
    private val verifier=AndroidListingVideoFrameVerifier(app.noBackupFilesDir)

    suspend fun stageReservedSelection(
        selected:AndroidPickedListingVideo,
        reserved:ListingVideoJournalV2,
        binding:AndroidListingVideoPickerBinding,
        assertPersistedReserved:suspend (ListingVideoJournalV2)->Unit,
        casRecordStage:suspend (ListingVideoJournalV2,ListingVideoDraft)->ListingVideoJournalV2
    ):ListingVideoJournalV2 = coroutineScope {
        require(Build.VERSION.SDK_INT>=27)
        val picked=selected as? PickedVideo ?:error("Seleção de vídeo inválida.")
        require(picked.binding===binding && picked.binding.leaseIdentity===binding.leaseIdentity)
        require(binding.scope==reserved.scope && reserved.phase==ListingVideoJournalPhase.RESERVED)
        fun active(){check(binding.active()){"Sua sessão mudou. Reabra o Mercado."}}
        active()
        val work=async(start=CoroutineStart.LAZY) {
            active();assertPersistedReserved(reserved);active()
            val uri=picked.consume()
            require(uri.scheme=="content")
            val resolver=app.contentResolver
            // MIME preflight only. Actual bytes and a real bounded decoded frame
            // are independently verified by the private vault.
            val format=withContext(Dispatchers.IO){
                active()
                val measured=ListingVideoFormat.fromMime(resolver.getType(uri).orEmpty())
                    ?:error("Formato do vídeo indisponível.")
                active();measured
            }
            active()
            val draft=vault.stage(reserved.scope,reserved.uploadId,format,{
                active()
                val source=resolver.openInputStream(uri) ?:error("Não foi possível abrir o vídeo.")
                ListingVideoLeaseInputStream(source,::active)
            }, ListingVideoFrameVerifier {file,kind ->
                active()
                verifier.verify(file,kind).also{active()}
            })
            active();check(vault.verify(reserved.scope,draft));active()
            val candidate=reserved.recordStage(draft)
            // A guard outside CAS cannot itself prove atomic identity; the caller
            // must additionally enforce owner/raw-record inside the actual CAS.
            val committed=casRecordStage(reserved,draft)
            active();check(committed.encode()==candidate.encode()){"Preparação local não confirmada."}
            committed
        }
        // Sticky revocation signal cancels the IO lane even when the user is not
        // touching the form. Per-read and decoder guards are independent backstops.
        val watcher=launch(start=CoroutineStart.UNDISPATCHED){
            binding.revoked.first{it}
            work.cancel(CancellationException("Listing video owner lease retired."))
        }
        try { work.await() } finally { watcher.cancel() }
    }
}

/** Dormant factory: ownerScope must be canceled on form removal, and binding revoked
 * before any owner/session transition. No content acquired by construction. */
internal fun newListingVideoPreviewLease(context:Context,binding:AndroidListingVideoPickerBinding,
    ownerScope:CoroutineScope):ListingVideoPreviewLease {
    require(Build.VERSION.SDK_INT>=27 && binding.active())
    return ListingVideoPreviewLease(context.applicationContext.noBackupFilesDir,binding.scope,
        binding.leaseIdentity,binding.revoked,binding.isCurrent,ownerScope)
}

/** Explicit Preview gesture only. The file-private selected capability is consumed
 * here; never return its URI or reopen it in a later confirmed Save. */
internal suspend fun capturePickedListingVideoPreview(context:Context,selected:AndroidPickedListingVideo,
    binding:AndroidListingVideoPickerBinding,lease:ListingVideoPreviewLease):ListingVideoPreviewInfo {
    require(Build.VERSION.SDK_INT>=27)
    val picked=selected as? PickedVideo ?:error("Seleção de vídeo inválida.")
    require(picked.binding===binding && lease.matches(binding.scope,binding.leaseIdentity))
    val resolver=context.applicationContext.contentResolver
    return lease.capture(open={
        check(binding.active())
        val uri=picked.consume()
        require(uri.scheme=="content")
        val format=ListingVideoFormat.fromMime(resolver.getType(uri).orEmpty()) ?:error("Formato do vídeo indisponível.")
        check(binding.active())
        val input=resolver.openInputStream(uri) ?:error("Não foi possível abrir o vídeo.")
        ListingVideoPreviewSource(format,ListingVideoLeaseInputStream(input){
            check(binding.active()){"Prévia encerrada."}
        })
    },verifier={root->AndroidListingVideoFrameVerifier(root)})
}
