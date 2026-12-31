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
import java.util.UUID

/** Main-thread, composition-bound picker identity. Foreground/head renewal
 * after opaque DocumentsUI is not a new owner or form. The callback carries its
 * exact generation; the URI remains ephemeral until a fresh authority admits
 * local preparation. A retired composition cannot return any selection. */
internal class ChatAttachmentPickerGate<T:Any>(private val current:()->Boolean={true}) {
    data class View(val request:Long?,val selected:Boolean,val retired:Boolean)
    private var generation=0L
    private var request:Long?=null
    private var launched=false
    private var selected:T?=null
    private var retired=false
    val view get()=View(request,selected!=null,retired)
    private fun live():Boolean{
        if(retired)return false
        if(!current()){retire();return false}
        return true
    }
    fun begin(eligible:Boolean):Long? {
        if(!eligible || !live() || request!=null || selected!=null)return null
        check(generation<Long.MAX_VALUE);generation++
        request=generation;launched=false;return generation
    }
    fun claimLaunch(id:Long,eligible:Boolean):Boolean {
        if(!live() || request!=id || launched)return false
        if(!eligible){request=null;return false}
        launched=true;return true
    }
    fun receive(id:Long,result:T?):Boolean {
        if(!live() || request!=id || !launched)return false
        request=null;launched=false;selected=result;return true
    }
    fun take(eligible:Boolean):T? {
        if(!live() || !eligible || request!=null)return null
        return selected.also{selected=null}
    }
    fun remove(){if(live() && request==null)selected=null}
    fun retire(){retired=true;request=null;selected=null;launched=false}
    fun launchFailed(id:Long){if(request==id)retire()}
}

internal suspend fun prepareChatAttachmentFromUri(context:Context,uri:Uri,permit:()->Boolean,local:ChatLocalAttachmentPermit):Pair<String,ByteArray> =
    prepareChatAttachmentLocal(uri.scheme=="content",permit,local::valid,
        object:ChatAttachmentPrepareInput{
            override fun declaredMime()=context.contentResolver.getType(uri)
            override fun open()=context.contentResolver.openInputStream(uri)
        },
        object:ChatAttachmentPrepareTransform{
            override suspend fun image(bytes:ByteArray,current:suspend ()->Unit):ByteArray {
                val options=BitmapFactory.Options().apply{inJustDecodeBounds=true}
                current();BitmapFactory.decodeByteArray(bytes,0,bytes.size,options);current()
                require(options.outWidth>0 && options.outHeight>0)
                var sample=1;while(maxOf(options.outWidth,options.outHeight)/sample>1600)sample*=2
                options.inSampleSize=sample;options.inJustDecodeBounds=false
                current();val bitmap=requireNotNull(BitmapFactory.decodeByteArray(bytes,0,bytes.size,options))
                var unreturned:ByteArray?=null
                try{
                    val encoded=try{
                        current()
                        ChatAttachmentJpegOutput().use{out->
                            current();check(bitmap.compress(Bitmap.CompressFormat.JPEG,82,out));current()
                            val compressed=out.take();unreturned=compressed;current()
                            compressed
                        }
                    }finally{bitmap.recycle()}
                    // Transfer only after compression, output close and bitmap
                    // recycle all returned; any failure still owns the bytes.
                    unreturned=null
                    return encoded
                }finally{unreturned?.fill(0)}
            }
            override suspend fun av(bytes:ByteArray,declared:String,current:suspend ()->Unit){
                // Validate the same bounded payload, not a second provider opening.
                current()
                val job=checkNotNull(currentCoroutineContext()[Job])
                val source=AndroidChatAttachmentMetadataSource(
                    ChatAttachmentMetadataBytes(bytes,declared){job.isActive && permit()})
                try{
                    val r=MediaMetadataRetriever()
                    try{
                        current();source.requireCurrent();r.setDataSource(source);current();source.requireCurrent()
                        val meta=if(declared.startsWith("video/"))MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO else MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO
                        current();require(r.extractMetadata(meta)=="yes");current();source.requireCurrent()
                    }finally{r.release()}
                }finally{source.close()}
                current()
            }
        })

/** Synthetic local selection fixture only. Ordinary callers leave this null.
 * The fixture is captured once per picker form; it can emit the same opaque
 * callback as DocumentsUI, but must not invoke provider/network/codec work in
 * launch/input/transform factory methods. The real local prepare core, exact
 * credential/route checks and explicit send action remain authoritative. */
internal interface ChatAttachmentSelectionFixture {
    fun launch(generation:Long,deliver:(Uri?)->Unit)
    fun input(uri:Uri):ChatAttachmentPrepareInput
    fun transform(uri:Uri):ChatAttachmentPrepareTransform
}

@Composable internal fun FilePicker(context:Context,thread:String,account:String,service:AndroidChatFiles,enabled:Boolean,visible:Boolean,voice:VoiceSource?=null,permission:VoicePermissionPort?=null,
    verifyEnabled:Boolean=enabled,writeLease:()->(()->Boolean)? = { { true } },readLease:()->(()->Boolean)? = { { true } },
    authorityHead:Long?=null,
    localPreparationLease:()->ChatLocalAttachmentPermit? = {
        if(service is AndroidCommsGateway)null else ChatLocalAttachmentPermit{true}
    },
    identityCurrent:((ChatIdentity)->Boolean)?=null,pickerCurrent:()->Boolean={true},
    selectionFixture:ChatAttachmentSelectionFixture?=null,refresh:suspend ()->Unit) {
    val scope=rememberCoroutineScope();var attempt by remember(thread){mutableStateOf<ChatMediaAttempt?>(null)}
    var bytes by remember(thread){mutableStateOf<ByteArray?>(null)};var busy by remember(thread){mutableStateOf(false)}
    var note by remember(thread){mutableStateOf("")}
    val activeWriteLease by rememberUpdatedState(writeLease)
    val activeLocalPreparation by rememberUpdatedState(localPreparationLease)
    val latestEnabled by rememberUpdatedState(enabled)
    val latestVisible by rememberUpdatedState(visible)
    val picker=remember(account,thread){ChatAttachmentPickerGate<Uri>(pickerCurrent)}
    val admittedFixture=remember(picker){selectionFixture}
    var pickerView by remember(picker){mutableStateOf(picker.view)}
    fun updatePicker(){pickerView=picker.view}
    DisposableEffect(picker){onDispose{picker.retire()}}
    pickerView.request?.let{request->key(picker,request){
        val deliver:(Uri?)->Unit={uri->
            picker.receive(request,uri?.takeIf{it.scheme=="content"});updatePicker()
        }
        val launchSelection:()->Unit=if(admittedFixture==null){
            val pick=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument(),deliver)
            ({pick.launch(arrayOf("image/*","video/*","audio/*"))})
        }else ({admittedFixture.launch(request,deliver)})
        LaunchedEffect(request){
            val eligible=latestEnabled && latestVisible && activeWriteLease()?.invoke()==true
            val claimed=picker.claimLaunch(request,eligible);updatePicker()
            if(claimed)try{launchSelection()}
                catch(e:CancellationException){picker.launchFailed(request);updatePicker();throw e}
                catch(_:RuntimeException){picker.launchFailed(request);updatePicker();note="Não foi possível abrir o seletor. Volte e tente novamente."}
        }
    }}
    // Callback can arrive before Activity STARTED or before a fresh status read.
    // Wait with the URI only in memory; no ContentResolver until current authority.
    // A newly confirmed head may coalesce UNKNOWN -> OPEN without changing
    // enabled. The actual head is a wake key for the same deferred selection.
    LaunchedEffect(pickerView.selected,enabled,visible,authorityHead){
        val permit=activeWriteLease()
        if(pickerView.selected && enabled && visible && permit!=null && permit()){
            val local=activeLocalPreparation()
            if(local==null || !local.valid() || !permit() || !pickerCurrent()){
                note="Sessão local não confirmada. Verifique a conversa."
                return@LaunchedEffect
            }
            val uri=picker.take(true);updatePicker()
            if(uri!=null){
                busy=true
                // Stable form scope; consuming the selection must not cancel
                // preparation because the effect's own selected key changed.
                scope.launch(Dispatchers.Main){
                    var unpublished:ByteArray?=null
                    try {
                        val (mime,content)=if(admittedFixture==null)
                            prepareChatAttachmentFromUri(context,uri,{permit() && pickerCurrent()},local)
                        else prepareChatAttachmentLocal(uri.scheme=="content",{permit() && pickerCurrent()},local::valid,
                            admittedFixture.input(uri),admittedFixture.transform(uri))
                        unpublished=content
                        if(!permit() || !pickerCurrent() || !local.valid() || !permit() || !latestEnabled || !latestVisible)return@launch
                        val f=requireNotNull(ChatMediaRules().select(thread,account,UUID.randomUUID().toString(),mime,content.size.toLong()))
                        attempt=ChatMediaAttempt(f);bytes=content;unpublished=null;note="Arquivo selecionado. Nada foi enviado."
                    }catch(e:CancellationException){throw e}
                    catch(_:Exception){note="Não foi possível preparar o arquivo."}
                    finally{unpublished?.fill(0);busy=false}
                }
            }
        }
    }
    val a=attempt
    if(a==null){
        TextButton(enabled=enabled && visible && !busy && !pickerView.retired && pickerView.request==null && !pickerView.selected,onClick={
            picker.begin(latestEnabled && latestVisible && activeWriteLease()?.invoke()==true);updatePicker()
        }){Text("Anexar mídia")}
        if(pickerView.selected){
            Text("Arquivo escolhido. Verifique a conversa para preparar.")
            TextButton(enabled=!busy,onClick={picker.remove();updatePicker()}){Text("Remover seleção")}
        }
        VoiceCaptureButton(context,visible,enabled&&!busy&&pickerView.request==null&&!pickerView.selected,voice,permission){recorded->
            if(!pickerCurrent() || !latestEnabled || !latestVisible || activeWriteLease()?.invoke()!=true)return@VoiceCaptureButton
            val f=ChatMediaRules().select(thread,account,UUID.randomUUID().toString(),"audio/mp4",recorded.size.toLong())
            if(f!=null){attempt=ChatMediaAttempt(f);bytes=recorded;note="Áudio gravado. Toque em enviar para compartilhar."}
        }}
    else{
        fun execute(action:ChatAttachmentAction){
            if(busy || !visible || (if(action==ChatAttachmentAction.VERIFY)!verifyEnabled else !enabled))return
            val lease=(if(action==ChatAttachmentAction.VERIFY)readLease() else activeWriteLease()) ?: return
            val permit={lease() && pickerCurrent()}
            if(!permit())return
            busy=true;scope.launch{
                try{
                    val result=performChatAttachmentAction(a,action,bytes,service,permit,identityCurrent)
                    if(!permit())return@launch
                    if(result!=null && a.confirm(result)){
                        attempt=null;bytes=null;note="Anexo enviado."
                        try{refresh()}catch(e:CancellationException){throw e}catch(_:Exception){note="Anexo enviado. Não foi possível atualizar."}
                    }else note=if(action==ChatAttachmentAction.VERIFY)"Aguardando confirmação. Não foi reenviado." else "Envio não confirmado."
                }catch(e:CancellationException){throw e}
                catch(_:ChatReadDenied){
                    // Re-run existing authenticated route read/retirement logic;
                    // never retry the attachment mutation from an authorization failure.
                    note="Acesso não confirmado. Verifique a conversa."
                    try{refresh()}catch(e:CancellationException){throw e}catch(_:Exception){}
                }catch(_:ChatWriteUnavailable){
                    note="Conversa indisponível para novos envios. Verifique a tentativa."
                    try{refresh()}catch(e:CancellationException){throw e}catch(_:Exception){}
                }catch(_:Exception){
                    note=if(action==ChatAttachmentAction.VERIFY)"Não foi possível verificar o envio." else "Envio não confirmado."
                }finally{busy=false}
            }
        }
        val awaiting=a.stage==MediaStage.AWAITING_RECEIPT
        TextButton(enabled=(if(awaiting)verifyEnabled else enabled) && visible && !busy,onClick={execute(if(awaiting)ChatAttachmentAction.VERIFY else ChatAttachmentAction.SEND)}){
            Text(if(awaiting)"Verificar envio" else "Enviar anexo")
        }
        if(awaiting && a.file.usesRpcRequestId && !a.discardRequested)
            TextButton(enabled=enabled && visible && !busy,onClick={execute(ChatAttachmentAction.RETRY_AUDIO)}){Text("Tentar reenviar áudio")}
        if(a.stage==MediaStage.SELECTED)TextButton(enabled=!busy,onClick={attempt=null;bytes=null;note=""}){Text("Remover anexo")}
    }
    if(note.isNotEmpty())Text(note,style=MaterialTheme.typography.labelSmall)
}
