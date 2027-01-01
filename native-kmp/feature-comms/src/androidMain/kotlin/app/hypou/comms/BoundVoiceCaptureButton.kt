package app.hypou.comms

import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.CancellationException

/** Direct user-facing shared capture adapter. An explicit port factory is required.
 * Camera/gallery/voice use one scope; the surrounding form owns scope retirement.
 * A factory must construct a new exact port without acquiring resources. */
@Composable internal fun BoundVoiceCaptureButton(
    arbiter:ChatCaptureArbiter,scope:ChatCaptureArbiter.Scope,
    visible:Boolean,enabled:Boolean,formCurrent:()->Boolean,
    factory:()->BoundVoicePort,onOccupiedChanged:(Boolean)->Unit={},receive:(ByteArray)->Unit
) {
    val latestVisible by rememberUpdatedState(visible)
    val latestEnabled by rememberUpdatedState(enabled)
    val latestForm by rememberUpdatedState(formCurrent)
    val latestFactory by rememberUpdatedState(factory)
    val latestReceive by rememberUpdatedState(receive)
    val latestOccupied by rememberUpdatedState(onOccupiedChanged)
    val controller=remember(arbiter,scope) {
        VoiceButtonAttempt(arbiter,scope) { latestVisible && latestEnabled && latestForm() }
    }
    val phase by controller.phases.collectAsState()
    val notice by controller.notices.collectAsState()
    var note by remember(controller){mutableStateOf("")}
    // Presentation hint only; the arbiter remains the synchronous authority.
    LaunchedEffect(controller,phase){latestOccupied(phase!=VoiceButtonAttempt.Phase.IDLE && phase!=VoiceButtonAttempt.Phase.RETIRED)}
    DisposableEffect(controller){onDispose{latestOccupied(!controller.retire())}}
    LaunchedEffect(controller,visible,enabled){
        if(!visible || !enabled){controller.stop();note=""}
    }
    when(phase) {
        VoiceButtonAttempt.Phase.RECORDING -> {
            TextButton(onClick={
                val bytes=controller.finishRecording()
                if(bytes==null)note="Não foi possível concluir a gravação."
                else {
                    var transferred=false
                    try {
                        if(latestVisible && latestEnabled && latestForm()){
                            latestReceive(bytes);transferred=true;note=""
                        }
                    }catch(e:CancellationException){throw e}
                    catch(_:Exception){note="Não foi possível concluir a gravação."}
                    finally{if(!transferred)bytes.fill(0)}
                }
            }){Text("Concluir gravação")}
            TextButton(onClick={controller.stop();note=""}){Text("Cancelar gravação")}
        }
        VoiceButtonAttempt.Phase.CLEANUP_HELD -> {
            TextButton(onClick={if(controller.stop())note=""}){Text("Tentar liberar captura")}
        }
        else -> TextButton(
            enabled=phase==VoiceButtonAttempt.Phase.IDLE && visible && enabled,
            onClick={
                note=""
                try{if(!controller.begin(latestFactory()))note="Outra captura está em andamento."}
                catch(e:CancellationException){throw e}
                catch(_:Exception){note="Não foi possível iniciar o microfone."}
            }
        ){Text("Gravar áudio")}
    }
    val text=if(note.isNotEmpty())note else when(notice){
        VoiceButtonAttempt.Notice.DENIED->MicrophonePermissionDenied
        VoiceButtonAttempt.Notice.INTERRUPTED->"Gravação interrompida. Nenhum áudio enviado."
        VoiceButtonAttempt.Notice.UNAVAILABLE->"Não foi possível iniciar o microfone."
        VoiceButtonAttempt.Notice.CLEANUP_HELD->"A captura anterior ainda não foi liberada."
        VoiceButtonAttempt.Notice.NONE->when(phase){
            VoiceButtonAttempt.Phase.PERMISSION->MicrophonePermissionPending
            VoiceButtonAttempt.Phase.STARTING->"Preparando microfone."
            VoiceButtonAttempt.Phase.RECORDING->"Gravando."
            VoiceButtonAttempt.Phase.FINALIZING->"Concluindo gravação."
            else->""
        }
    }
    if(text.isNotEmpty())Text(text,style=MaterialTheme.typography.labelSmall)
    if(text==MicrophonePermissionDenied)Text(MicrophonePermissionGuidance,style=MaterialTheme.typography.labelSmall)
}
