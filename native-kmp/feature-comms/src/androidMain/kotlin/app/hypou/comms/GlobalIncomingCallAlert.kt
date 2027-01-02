package app.hypou.comms

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

/** Source-only foreground surface. Its caller supplies an explicitly staged controller;
 * this function never constructs a transport, subscribes to realtime, requests a
 * permission, plays sound, posts a notification or accepts/declines a call.
 * Mount above conversation routes, not inside a conversation. The actual host
 * injection remains disabled until member/foreground and backend gates are validated.
 * The controller must independently read the live enabled/member/foreground
 * lease, including between recompositions and inside explicit gestures. */
@Composable fun GlobalIncomingCallAlert(
    controller:GlobalIncomingCallAlertController,
    enabled:Boolean,
    foreground:Boolean,
    refreshSignal:Long,
    onInspectConversation:(String)->Unit,
    modifier:Modifier=Modifier,
    presentationRoute:Any?=null,
    gestureCurrent:()->Boolean={true}
) {
    val admitted=enabled && foreground
    val currentAdmission by rememberUpdatedState(admitted)
    val state by controller.state.collectAsState()
    DisposableEffect(controller,admitted){onDispose{controller.retire()}}
    LaunchedEffect(controller,admitted,refreshSignal){
        if(admitted)controller.refresh() else controller.retire()
    }
    if(!admitted)return
    val notice=(state as? GlobalIncomingAlertState.Ringing)?.notice ?:return
    // Foundation click semantics can otherwise retarget an old node to a new
    // notice after refresh. Keep only this presentation keyed to its exact identity.
    key(notice,presentationRoute){Card(modifier.fillMaxWidth().testTag("incoming.global.alert")){
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text("Chamada de áudio recebida",style=MaterialTheme.typography.titleMedium)
            Text("Abra a conversa para verificar a chamada.")
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                OutlinedButton(onClick={if(currentAdmission && gestureCurrent())controller.dismiss(notice)},modifier=Modifier.weight(1f)){
                    Text("Dispensar aviso")
                }
                Button(onClick={if(currentAdmission && gestureCurrent())controller.inspect(notice)?.let(onInspectConversation)},modifier=Modifier.weight(1f)){
                    Text("Abrir conversa")
                }
            }
        }
    }}
}
