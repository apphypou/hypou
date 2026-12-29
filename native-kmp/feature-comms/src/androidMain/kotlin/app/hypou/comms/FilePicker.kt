package app.hypou.comms

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.*
import java.io.ByteArrayOutputStream
import java.util.UUID

private suspend fun prepare(context:Context,uri:Uri):Pair<String,ByteArray> = withContext(Dispatchers.IO) {
    require(uri.scheme=="content");val cr=context.contentResolver
    val declared=requireNotNull(cr.getType(uri)).lowercase().substringBefore(';')
    val cap=(if(declared.startsWith("video/"))50 else if(declared.startsWith("image/"))15 else 10)*1024*1024
    val bytes=cr.openInputStream(uri)!!.use{src->val out=ByteArrayOutputStream();val buf=ByteArray(65536)
        var n=src.read(buf);while(n>=0){ensureActive();if(n>0){require(out.size()+n<=cap);out.write(buf,0,n)};n=src.read(buf)};out.toByteArray()}
    require(bytes.isNotEmpty())
    if(declared.startsWith("image/")){
        val options=BitmapFactory.Options().apply{inJustDecodeBounds=true}
        BitmapFactory.decodeByteArray(bytes,0,bytes.size,options);require(options.outWidth>0 && options.outHeight>0)
        var sample=1;while(maxOf(options.outWidth,options.outHeight)/sample>1600)sample*=2
        options.inSampleSize=sample;options.inJustDecodeBounds=false
        val bitmap=requireNotNull(BitmapFactory.decodeByteArray(bytes,0,bytes.size,options))
        try{val out=ByteArrayOutputStream();check(bitmap.compress(Bitmap.CompressFormat.JPEG,82,out));"image/jpeg" to out.toByteArray()}finally{bitmap.recycle()}
    }else{
        require(declared.startsWith("video/")||declared.startsWith("audio/"));val r=MediaMetadataRetriever()
        try {r.setDataSource(context,uri);val meta=if(declared.startsWith("video/"))MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO else MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO
            require(r.extractMetadata(meta)=="yes")
        }finally{r.release()}
        declared to bytes
    }
}

@Composable internal fun FilePicker(context:Context,thread:String,account:String,service:AndroidChatFiles,enabled:Boolean,visible:Boolean,voice:VoiceSource?=null,permission:VoicePermissionPort?=null,refresh:suspend ()->Unit) {
    val scope=rememberCoroutineScope();var attempt by remember(thread){mutableStateOf<ChatMediaAttempt?>(null)}
    var bytes by remember(thread){mutableStateOf<ByteArray?>(null)};var busy by remember(thread){mutableStateOf(false)}
    var note by remember(thread){mutableStateOf("")}
    val pick=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null)scope.launch {
            busy=true
            try{val (mime,content)=prepare(context,uri);val f=requireNotNull(ChatMediaRules().select(thread,account,UUID.randomUUID().toString(),mime,content.size.toLong()))
                attempt=ChatMediaAttempt(f);bytes=content;note="Arquivo selecionado. Nada foi enviado."}
            catch(e:CancellationException){throw e}catch(_:Exception){note="Não foi possível preparar o arquivo."}finally{busy=false}
        }
    }
    val a=attempt
    if(a==null){TextButton(enabled=enabled && !busy,onClick={pick.launch(arrayOf("image/*","video/*","audio/*"))}){Text("Anexar mídia")}
        VoiceCaptureButton(context,visible,enabled&&!busy,voice,permission){recorded->
            val f=ChatMediaRules().select(thread,account,UUID.randomUUID().toString(),"audio/mp4",recorded.size.toLong())
            if(f!=null){attempt=ChatMediaAttempt(f);bytes=recorded;note="Áudio gravado. Toque em enviar para compartilhar."}
        }}
    else{
        fun execute(action:ChatAttachmentAction){
            if(busy || !enabled)return
            busy=true;scope.launch{
                try{
                    val result=performChatAttachmentAction(a,action,bytes,service)
                    if(result!=null && a.confirm(result)){
                        attempt=null;bytes=null;note="Anexo enviado."
                        try{refresh()}catch(e:CancellationException){throw e}catch(_:Exception){note="Anexo enviado. Não foi possível atualizar."}
                    }else note=if(action==ChatAttachmentAction.VERIFY)"Aguardando confirmação. Não foi reenviado." else "Envio não confirmado."
                }catch(e:CancellationException){throw e}catch(_:Exception){
                    note=if(action==ChatAttachmentAction.VERIFY)"Não foi possível verificar o envio." else "Envio não confirmado."
                }finally{busy=false}
            }
        }
        val awaiting=a.stage==MediaStage.AWAITING_RECEIPT
        TextButton(enabled=enabled && !busy,onClick={execute(if(awaiting)ChatAttachmentAction.VERIFY else ChatAttachmentAction.SEND)}){
            Text(if(awaiting)"Verificar envio" else "Enviar anexo")
        }
        if(awaiting && a.file.usesRpcRequestId && !a.discardRequested)
            TextButton(enabled=enabled && !busy,onClick={execute(ChatAttachmentAction.RETRY_AUDIO)}){Text("Tentar reenviar áudio")}
        if(a.stage==MediaStage.SELECTED)TextButton(enabled=!busy,onClick={attempt=null;bytes=null;note=""}){Text("Remover anexo")}
    }
    if(note.isNotEmpty())Text(note,style=MaterialTheme.typography.labelSmall)
}
