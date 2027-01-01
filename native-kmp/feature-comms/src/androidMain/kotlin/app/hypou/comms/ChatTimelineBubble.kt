package app.hypou.comms

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** Native typed attachment action hosted inside the existing timeline
 * presentation. Reuse its exact timestamp/receipt/side validation, not a
 * second interpretation. No signed URL, thumbnail prefetch, fabricated
 * waveform/duration or inferred read state. */
@Composable internal fun ChatTimelineBubble(
    message:CommsMessage,owner:String,showOpen:Boolean,openAllowed:Boolean,deleteAllowed:Boolean,
    onOpen:()->Unit,onDelete:()->Unit,inlineAudioAction:Boolean=false,
    inlineMedia:@Composable ()->Unit={}
){
    val mediaLabel=when(message.kind){"image"->"Abrir foto do chat";"video"->"Abrir vídeo do chat";"audio"->if(inlineAudioAction)"Reproduzir áudio do chat" else "Abrir áudio do chat";else->null}
    ChatMessageBubble(message,owner){
        if(!message.deleted && showOpen && mediaLabel!=null){
            FilledTonalButton(enabled=openAllowed,onClick=onOpen,
                modifier=Modifier.padding(top=6.dp).semantics{contentDescription=mediaLabel}){
                Text(if(message.kind=="audio" && inlineAudioAction)"Reproduzir áudio" else "Abrir mídia")
            }
        }
        if(!message.deleted && message.kind=="audio" && inlineAudioAction)inlineMedia()
        if(!message.deleted && deleteAllowed)
            TextButton(onClick=onDelete){Text("Excluir")}
    }
}

/** Exact finite choice for an explicit local attachment. Caller must bind
 * the media category to that request and verify declared MIME before any read.
 * Camera and recording use their own exact capture claims, never this sheet. */
internal enum class ChatAttachmentChoice(val mimePrefix:String,val title:String){
    PHOTO("image/","Foto"),VIDEO("video/","Vídeo"),AUDIO("audio/","Arquivo de áudio")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun ChatAttachmentActionSheet(
    visible:Boolean,enabled:Boolean,onChoose:(ChatAttachmentChoice)->Unit,onDismiss:()->Unit
){
    if(!visible)return
    var chosen by remember{mutableStateOf(false)}
    ModalBottomSheet(onDismissRequest=onDismiss,sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true)){
        Column(Modifier.fillMaxWidth().padding(bottom=12.dp)){
            Text("Anexar mídia",style=MaterialTheme.typography.titleLarge,
                modifier=Modifier.padding(horizontal=20.dp,vertical=12.dp))
            for(choice in ChatAttachmentChoice.entries){
                ListItem(
                    headlineContent={Text(choice.title)},
                    modifier=Modifier.clickable(enabled=enabled && !chosen){
                        if(enabled && !chosen){chosen=true;onChoose(choice)}
                    })
            }
            TextButton(onClick=onDismiss,modifier=Modifier.align(Alignment.End).padding(end=12.dp)){
                Text("Cancelar")
            }
        }
    }
}
