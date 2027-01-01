package app.hypou.comms
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*

internal const val MicrophonePermissionDenied="Microfone não autorizado."
internal const val MicrophonePermissionGuidance="Libere o microfone nas configurações do Android e tente novamente."
internal const val MicrophonePermissionPending="Aguardando autorização do microfone."

@Composable internal fun VoiceCaptureButton(context:Context,visible:Boolean,enabled:Boolean,device:VoiceSource?=null,permission:VoicePermissionPort?=null,receive:(ByteArray)->Unit) {
    val voice=remember(context,device){device?:AndroidVoiceRecorder(context)};var recording by remember{mutableStateOf(false)};var permissionPending by remember{mutableStateOf(false)}
    var message by remember{mutableStateOf("")}
    val isForeground by rememberUpdatedState(visible);val permitted by rememberUpdatedState(enabled)
    fun start(){
        if(!isForeground||!permitted)return
        try{voice.start{recording=false;message="Gravação interrompida. Nenhum áudio enviado."};recording=true;message="Gravando."}
        catch(_:Exception){recording=false;message="Não foi possível iniciar o microfone."}
    }
    val permissionResult:(Boolean)->Unit={granted->
        if(permissionPending){permissionPending=false;if(granted)start()else message=MicrophonePermissionDenied}
    }
    val ask=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){granted->permissionResult(granted)}
    DisposableEffect(voice){onDispose{voice.cancel();permissionPending=false}}
    LaunchedEffect(visible,enabled){if(!visible||!enabled){voice.cancel();recording=false;permissionPending=false;message=""}}
    if(recording){
        TextButton(onClick={try{val b=voice.finish();recording=false;message="";receive(b)}catch(_:Exception){recording=false;message="Não foi possível concluir a gravação."}}){Text("Concluir gravação")}
        TextButton(onClick={voice.cancel();recording=false;message=""}){Text("Cancelar gravação")}
    }else TextButton(enabled=visible&&enabled&&!permissionPending,onClick={
        if(permission?.granted() ?: (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED))start()
        else{permissionPending=true;if(permission!=null)permission.request(permissionResult) else ask.launch(Manifest.permission.RECORD_AUDIO)}
    }){Text("Gravar áudio")}
    // Only reflect the actual pending callback, never infer permanent denial.
    val status=if(permissionPending)MicrophonePermissionPending else message
    if(status.isNotEmpty())Text(status,style=MaterialTheme.typography.labelSmall)
    if(status==MicrophonePermissionDenied)Text(MicrophonePermissionGuidance,style=MaterialTheme.typography.labelSmall)
}
