package app.hypou.market

import android.os.Build
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Held local inspection only: there is deliberately no host caller. A future
 * issuer must bind the exact repository and authenticated owner lifetime. This
 * is NOT a grant to use the normal listing save or to publish any video.
 * Parent must synchronously retire before route or owner replacement.
 */
internal class ListingFormLocalVideoInspectionBinding(
    private val repository:MarketRepository,
    private val origin:String,
    private val owner:String,
    private val current:()->Boolean,
    val explicitLocalInspection:Boolean=false,
) {
    private val claimed=AtomicBoolean(false)
    private val revoked=MutableStateFlow(false)
    private fun active():Boolean {
        if(revoked.value)return false
        val live=try{current()}catch(_:Exception){false}
        if(!live)retire()
        return live && !revoked.value
    }
    fun retire(){revoked.value=true}
    fun claim(service:MarketRepository,initial:MarketListing?,item:String):AndroidListingVideoPickerBinding? {
        if(!explicitLocalInspection || service!==repository || initial!=null ||
            Build.VERSION.SDK_INT<27 || !active() || !claimed.compareAndSet(false,true))return null
        val scope=runCatching{ListingVideoScope(origin,owner,item)}.getOrNull() ?:return null
        if(!active())return null
        return AndroidListingVideoPickerBinding(scope,Any(),revoked,::active)
    }
}

private sealed interface LocalInspectionState {
    data object Selecting:LocalInspectionState
    data object Checking:LocalInspectionState
    data class Decoded(val info:ListingVideoPreviewInfo):LocalInspectionState
    data object Unavailable:LocalInspectionState
    data object Removing:LocalInspectionState
    data object Removed:LocalInspectionState
    data object CleanupHeld:LocalInspectionState
}

/**
 * One preview attempt per exact form. The existing picker consumes a capability
 * once; capturePickedListingVideoPreview opens the content stream once and
 * applies the existing isolated preview/vault-shaped file and frame verifier.
 * This is a text receipt of local frame validation, not a displayed thumbnail,
 * durable staging receipt, video playback, upload or publication.
 */
@Composable internal fun ListingFormLocalVideoInspection(
    binding:AndroidListingVideoPickerBinding?,
    editable:Boolean,
) {
    val context=LocalContext.current
    val ownerScope=rememberCoroutineScope()
    val picker=rememberAndroidListingVideoPicker(binding)
    var state by remember(binding){mutableStateOf<LocalInspectionState>(LocalInspectionState.Selecting)}
    var lease by remember(binding){mutableStateOf<ListingVideoPreviewLease?>(null)}
    if(binding==null || picker==null){
        Text("Inspeção de vídeo indisponível.",modifier=Modifier.testTag("listing.video.local.status"))
        return
    }
    val revoked by binding.revoked.collectAsState()
    val live=!revoked && binding.active()
    val currentState=state
    Column {
        Text("Inspeção local · não publica o anúncio")
        if(currentState==LocalInspectionState.Selecting && live){
            AndroidListingVideoField(picker,editable,inspectionOnly=true)
            TextButton(enabled=editable && picker.view.selected && picker.view.pending==null,
                modifier=Modifier.testTag("listing.video.local.verify"),
                onClick={
                    if(!editable || state!=LocalInspectionState.Selecting || !binding.active())return@TextButton
                    val picked=picker.takeForExplicitPreview() ?:return@TextButton
                    state=LocalInspectionState.Checking
                    ownerScope.launch {
                        try {
                            val owned=newListingVideoPreviewLease(context,binding,ownerScope)
                            lease=owned
                            val info=capturePickedListingVideoPreview(context,picked,binding,owned)
                            if(binding.active())state=LocalInspectionState.Decoded(info)
                        }catch(e:CancellationException){
                            if(currentCoroutineContext().isActive && binding.active())state=LocalInspectionState.Unavailable
                            throw e
                        }catch(_:Exception){if(binding.active())state=LocalInspectionState.Unavailable}
                    }
                }){Text("Conferir vídeo localmente")}
        }
        Text(if(!live)"Inspeção encerrada." else when(currentState){
            LocalInspectionState.Selecting -> "Nenhum quadro de vídeo validado."
            LocalInspectionState.Checking -> "Conferindo vídeo localmente…"
            is LocalInspectionState.Decoded -> "Quadro validado localmente · ${currentState.info.width} × ${currentState.info.height} · ${currentState.info.byteCount} bytes"
            LocalInspectionState.Unavailable -> "Não foi possível validar o vídeo."
            LocalInspectionState.Removing -> "Removendo prévia local…"
            LocalInspectionState.Removed -> "Prévia local removida. Reabra o formulário para conferir outro vídeo."
            LocalInspectionState.CleanupHeld -> "Não foi possível confirmar a remoção local."
        },modifier=Modifier.testTag("listing.video.local.status"))
        if(live && (currentState is LocalInspectionState.Decoded || currentState==LocalInspectionState.Unavailable)){
            TextButton(enabled=editable,modifier=Modifier.testTag("listing.video.local.remove"),
                onClick={
                    if(!binding.active() || state !is LocalInspectionState.Decoded && state!=LocalInspectionState.Unavailable)
                        return@TextButton
                    state=LocalInspectionState.Removing
                    picker.close()
                    ownerScope.launch {
                        val owned=lease
                        try {
                            owned?.close()
                            if(binding.active())state=if(owned?.cleanupIsUnconfirmed()==true)
                                LocalInspectionState.CleanupHeld else LocalInspectionState.Removed
                        }catch(e:CancellationException){
                            if(currentCoroutineContext().isActive && binding.active())state=LocalInspectionState.CleanupHeld
                            throw e
                        }catch(_:Exception){if(binding.active())state=LocalInspectionState.CleanupHeld}
                    }
                }){Text("Remover prévia local")}
        }
    }
}
