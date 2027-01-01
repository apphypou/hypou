package app.hypou.comms

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*

internal fun voiceTerminationLabel(state:ForegroundVoiceState):String =
    if(state.incoming && state.phase==CallPhase.RINGING)"Recusar" else "Encerrar"

/** Only instantiated for an authenticated, enabled staging conversation. Explicit tap requests
 * Android's real permission; no pre-grant, no automatic launch, no notification-triggered call. */
@Composable fun ForegroundVoicePanel(call:AndroidForegroundVoice,thread:String,
                                     incoming:suspend (String)->String?={null}) {
    key(call,thread) { ScopedVoicePanel(call,thread,incoming) }
}
@Composable private fun ScopedVoicePanel(call:AndroidForegroundVoice,thread:String,incoming:suspend (String)->String?) {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    val state by call.state.collectAsState()
    var foreground by remember { mutableStateOf(true) }
    var pending by remember { mutableStateOf<AndroidForegroundVoice.PermissionAttempt?>(null) }
    var permissionDenied by remember { mutableStateOf(false) }
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){ granted ->
        val attempt=pending;pending=null
        if(granted && foreground && attempt!=null)scope.launch{call.resumePermission(attempt)}
        else if(attempt!=null && foreground)permissionDenied=true
    }
    fun request(action:String){
        if(!foreground || pending!=null)return
        val attempt=call.permissionAttempt(thread,answer=action=="accept") ?: return
        permissionDenied=false
        if(context.checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED)
            scope.launch{call.resumePermission(attempt)}
        else {
            pending=attempt
            try{permission.launch(Manifest.permission.RECORD_AUDIO)}
            catch(_:Exception){pending=null;permissionDenied=true}
        }
    }
    DisposableEffect(context,call){
        fun activity(c:Context):Activity?=when(c){is Activity->c;is ContextWrapper->if(c.baseContext===c)null else activity(c.baseContext);else->null}
        val own=activity(context)
        val callbacks=object:Application.ActivityLifecycleCallbacks {
            override fun onActivityStarted(a:Activity){if(a===own)foreground=true}
            override fun onActivityStopped(a:Activity){if(a===own){foreground=false;call.background()}}
            override fun onActivityCreated(a:Activity,b:Bundle?){};override fun onActivityResumed(a:Activity){}
            override fun onActivityPaused(a:Activity){};override fun onActivitySaveInstanceState(a:Activity,b:Bundle){}
            override fun onActivityDestroyed(a:Activity){}
        }
        own?.application?.registerActivityLifecycleCallbacks(callbacks)
        onDispose{foreground=false;call.background();own?.application?.unregisterActivityLifecycleCallbacks(callbacks)}
    }
    val reader by rememberUpdatedState(incoming)
    LaunchedEffect(call,thread,foreground){
        if(foreground)while(isActive){
            if(call.state.value.occupied)call.refresh()
            else try{reader(thread)?.let { call.inspectIncoming(it,thread) }}catch(e:CancellationException){throw e}catch(_:Exception){}
            delay(1800L)
        }
    }
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(4.dp)){
        if(!state.occupied)TextButton(enabled=foreground && pending==null,onClick={request("start")}){Text("Chamada de voz")}
        else {
            Text(when(state.phase){
                CallPhase.RINGING->"Aguardando chamada"
                CallPhase.ACCEPTED->"Conectando áudio"
                CallPhase.CONNECTED->"Participante conectado"
                CallPhase.RECONNECTING->"Reconectando"
                else->"Verificando chamada"
            })
            if(state.incoming && state.phase==CallPhase.RINGING)Button(enabled=foreground&&pending==null,onClick={request("accept")}){Text("Atender")}
            TextButton(onClick={scope.launch{call.hangUp()}}){Text(voiceTerminationLabel(state))}
        }
        if(permissionDenied)Text("Permita o microfone para conversar.")
        if(state.notice.isNotEmpty())Text(state.notice)
    }
}
