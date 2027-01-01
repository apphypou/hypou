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
import java.util.concurrent.atomic.AtomicBoolean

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

internal suspend fun prepareChatAttachmentFromUri(context:Context,uri:Uri,permit:()->Boolean,local:ChatLocalAttachmentPermit,expectedMimePrefix:String?=null):Pair<String,ByteArray> =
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
        },expectedMimePrefix=expectedMimePrefix)

/** Synthetic local selection fixture only. Ordinary callers leave this null.
 * The fixture is captured once per picker form; it can emit the same opaque
 * callback as DocumentsUI, but must not invoke provider/network/codec work in
 * launch/input/transform factory methods. The real local prepare core, exact
 * credential/route checks and explicit send action remain authoritative. */
internal interface ChatAttachmentSelectionFixture {
    fun launch(generation:Long,deliver:(Uri?)->Unit)
    fun launch(generation:Long,mimeTypes:Array<String>,deliver:(Uri?)->Unit)=launch(generation,deliver)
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
    selectionFixture:ChatAttachmentSelectionFixture?=null,cameraUi:ChatCameraUiInput?=null,
    boundVoiceFactory:(()->BoundVoicePort)?=null,galleryLaunchPort:ChatGalleryLaunchPort?=null,
    typedAttachmentSheet:Boolean=false,refresh:suspend ()->Unit) {
    val picker=remember(account,thread){ChatAttachmentPickerGate<Uri>(pickerCurrent)}
    val formAlive=remember(picker){AtomicBoolean(true)}
    val scope=rememberCoroutineScope();var attempt by remember(picker){mutableStateOf<ChatMediaAttempt?>(null)}
    var payload by remember(picker){mutableStateOf<ChatDraftPayload?>(null)};var busy by remember(picker){mutableStateOf(false)}
    var note by remember(picker){mutableStateOf("")}
    fun localFormCurrent()=formAlive.get() && pickerCurrent()
    fun retireDraft(){payload?.retire();payload=null;attempt=null}
    val activeWriteLease by rememberUpdatedState(writeLease)
    val activeLocalPreparation by rememberUpdatedState(localPreparationLease)
    val latestEnabled by rememberUpdatedState(enabled)
    val latestVisible by rememberUpdatedState(visible)
    val admittedFixture=remember(picker){selectionFixture}
    // The configured path is injected only in isolated synthetic tests. Ordinary
    // callers leave cameraUi null and retain existing picker/voice behavior.
    val initialCamera=remember(picker){cameraUi}
    val initialVoice=remember(picker){boundVoiceFactory}
    val initialGallery=remember(picker){galleryLaunchPort}
    val typedSheet=remember(picker){typedAttachmentSheet}
    var sheetShown by remember(picker){mutableStateOf(false)}
    var requestChoice by remember(picker){mutableStateOf<Pair<Long,ChatAttachmentChoice>?>(null)}
    val latestGallery by rememberUpdatedState(galleryLaunchPort)
    var voiceOccupied by remember(picker){mutableStateOf(false)}
    val latestCamera by rememberUpdatedState(cameraUi)
    val captureArbiter=remember(picker){if(initialCamera!=null || initialVoice!=null || initialGallery!=null)ChatConfiguredLocalCapture.arbiter else null}
    val captureScope=remember(picker){captureArbiter?.newScope()}
    val camera=remember(picker){initialCamera?.let{config->
        ChatCameraDraftControl(context,config.port,checkNotNull(captureArbiter),checkNotNull(captureScope),::localFormCurrent,{latestVisible})
    }}
    var lifecycleReady by remember(picker){mutableStateOf(false)}
    val cameraAttempt=camera?.attempt
    val cameraPhase=cameraAttempt?.camera?.view?.collectAsState()?.value?.phase
    var galleryClaim by remember(picker){mutableStateOf<ChatCaptureArbiter.Permit?>(null)}
    var galleryHolder by remember(picker){mutableStateOf<java.util.concurrent.atomic.AtomicReference<ChatGallerySelectionExchange?>?>(null)}
    fun galleryConfigured()=captureArbiter==null || ((admittedFixture!=null)!=(initialGallery!=null) && latestGallery===initialGallery)
    val galleryWorking=remember(picker){AtomicBoolean(false)}
    var pickerView by remember(picker){mutableStateOf(picker.view)}
    fun releaseGallery(){
        val p=galleryClaim ?:return
        val arbiter=checkNotNull(captureArbiter)
        if(galleryWorking.get() || picker.view.request!=null || picker.view.selected)return
        if(arbiter.finish(p) || !arbiter.retains(p)){galleryClaim=null;galleryHolder=null}
    }
    fun updatePicker(){
        pickerView=picker.view
        if(pickerView.request==null && !pickerView.selected && !galleryWorking.get())requestChoice=null
        releaseGallery()
    }
    fun retireForm(){
        formAlive.set(false);sheetShown=false;picker.retire();requestChoice=null;retireDraft()
        // For a disposed form with local I/O in flight, retirement holds the
        // exact gallery claim until its coroutine releases the bytes.
        if(captureArbiter!=null && captureScope!=null)captureArbiter.retire(captureScope)
        camera?.cancel();releaseGallery()
    }
    DisposableEffect(picker){onDispose{retireForm()}}
    LaunchedEffect(visible,enabled){if(!visible || !enabled)sheetShown=false}
    LaunchedEffect(initialGallery,latestGallery){
        if(initialGallery!==latestGallery){picker.retire();updatePicker()}
    }
    if(camera!=null && initialCamera!=null){
        // Direct lifecycle port (synthetic in this isolated path), not inferred
        // from a delayed recomposition of the visible flag.
        DisposableEffect(camera,initialCamera.lifecycle){
            val dispose=try{
                initialCamera.lifecycle.bind({camera.background()},{retireForm()}).also{lifecycleReady=true}
            }catch(e:CancellationException){throw e}
            catch(_:Exception){note="Ciclo de captura indisponível.";null}
            onDispose{
                lifecycleReady=false
                try{camera.cancel()}
                finally{
                    try{dispose?.invoke()}
                    catch(e:CancellationException){throw e}
                    catch(_:Exception){/* exact Activity adapter already marked old listener inert */}
                }
            }
        }
        LaunchedEffect(camera,latestCamera?.terminallyClosed,latestCamera?.port,latestCamera?.lifecycle){
            if(latestCamera==null || latestCamera?.port!==initialCamera.port || latestCamera?.lifecycle!==initialCamera.lifecycle || latestCamera?.terminallyClosed==true)camera.cancel()
        }
        LaunchedEffect(cameraAttempt,cameraPhase){
            camera.tick()
            val remaining=camera.attempt?.camera?.millisUntilExpiry()
            if(remaining!=null){delay(remaining);camera.tick()}
        }
        val head=latestCamera?.head
        LaunchedEffect(cameraAttempt,cameraPhase,head,enabled,visible){
            if(cameraPhase==ChatCameraSelectionPhase.RETURNED && head!=null && enabled && visible){
                // Stable scope: a PREPARING phase update must not cancel its
                // very own local transformation.
                scope.launch(Dispatchers.Main,start=CoroutineStart.UNDISPATCHED){
                    camera.prepare(head){content->
                        if(!localFormCurrent() || !latestEnabled || !latestVisible ||
                            latestCamera?.terminallyClosed!=false || latestCamera?.head!==head ||
                            !head.current() || activeWriteLease()?.invoke()!=true ||
                            busy || attempt!=null || payload!=null || picker.view.request!=null || picker.view.selected)
                            false
                        else{
                            val file=ChatMediaRules().select(thread,account,UUID.randomUUID().toString(),"image/jpeg",content.size.toLong())
                            if(file==null)false else{
                                val prepared=ChatMediaAttempt(file)
                                payload=ChatDraftPayload(content);attempt=prepared;note="Foto selecionada. Nada foi enviado.";true
                            }
                        }
                    }
                }
            }
        }
    }
    pickerView.request?.let{request->key(picker,request){
        val choice=requestChoice?.takeIf{it.first==request}?.second
        val mimeTypes=if(choice==null)arrayOf("image/*","video/*","audio/*") else arrayOf(choice.mimePrefix+"*")
        val deliver:(Uri?)->Unit={uri->
            picker.receive(request,uri?.takeIf{it.scheme=="content"});updatePicker()
        }
        val launchSelection:suspend ()->Unit=if(initialGallery!=null){
            {
                val p=checkNotNull(galleryClaim)
                val arbiter=checkNotNull(captureArbiter)
                val holder=checkNotNull(galleryHolder)
                check(arbiter.isCurrent(p) && galleryConfigured() && localFormCurrent())
                val exchange=ChatGallerySelectionExchange(initialGallery,
                    {localFormCurrent() && arbiter.isCurrent(p) && picker.view.request==request && galleryConfigured()},
                    deliver,{
                        // Exact retained callback may retire OLD request/lease only.
                        if(galleryClaim===p){picker.retire();updatePicker()}
                    })
                check(holder.compareAndSet(null,exchange))
                check(exchange.begin(choice))
            }
        }else if(admittedFixture==null){
            val pick=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument(),deliver)
            ({pick.launch(mimeTypes)})
        }else ({admittedFixture.launch(request,mimeTypes,deliver)})
        LaunchedEffect(request){
            val eligible=latestEnabled && latestVisible && activeWriteLease()?.invoke()==true && galleryConfigured() && (!typedSheet || choice!=null)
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
            if(local==null || !local.valid() || !permit() || !localFormCurrent()){
                note="Sessão local não confirmada. Verifique a conversa."
                return@LaunchedEffect
            }
            val expectedPrefix=requestChoice?.second?.mimePrefix
            if(typedSheet && expectedPrefix==null){picker.remove();updatePicker();return@LaunchedEffect}
            if(captureArbiter!=null)galleryWorking.set(true)
            val uri=picker.take(true);if(uri==null)galleryWorking.set(false);updatePicker()
            if(uri!=null){
                busy=true
                // Stable form scope; consuming the selection must not cancel
                // preparation because the effect's own selected key changed.
                scope.launch(Dispatchers.Main,start=if(captureArbiter==null)CoroutineStart.DEFAULT else CoroutineStart.UNDISPATCHED){
                    var unpublished:ByteArray?=null
                    try {
                        val (mime,content)=if(admittedFixture==null)
                            prepareChatAttachmentFromUri(context,uri,{permit() && localFormCurrent()},local,expectedPrefix)
                        else prepareChatAttachmentLocal(uri.scheme=="content",{permit() && localFormCurrent()},local::valid,
                            admittedFixture.input(uri),admittedFixture.transform(uri),expectedMimePrefix=expectedPrefix)
                        unpublished=content
                        if(!permit() || !localFormCurrent() || !local.valid() || !permit() || !localFormCurrent() || !latestEnabled || !latestVisible || attempt!=null || payload!=null)return@launch
                        val f=requireNotNull(ChatMediaRules().select(thread,account,UUID.randomUUID().toString(),mime,content.size.toLong()))
                        val prepared=ChatMediaAttempt(f)
                        payload=ChatDraftPayload(content);unpublished=null;attempt=prepared;note="Arquivo selecionado. Nada foi enviado."
                    }catch(e:CancellationException){throw e}
                    catch(_:Exception){note="Não foi possível preparar o arquivo."}
                    finally{unpublished?.fill(0);busy=false;galleryWorking.set(false);requestChoice=null;releaseGallery()}
                }
            }
        }
    }
    val a=attempt
    if(a==null){
        fun beginAttachment(choice:ChatAttachmentChoice?){
            if(camera?.occupied==true || voiceOccupied || busy || !localFormCurrent() || !galleryConfigured() ||
                picker.view.request!=null || picker.view.selected || picker.view.retired || attempt!=null || payload!=null ||
                (typedSheet && choice==null))return
            val eligible=latestEnabled && latestVisible && activeWriteLease()?.invoke()==true
            if(captureArbiter!=null && captureScope!=null && eligible){
                val holder=java.util.concurrent.atomic.AtomicReference<ChatGallerySelectionExchange?>(null)
                val p=captureArbiter.claim(captureScope,ChatCaptureArbiter.Kind.GALLERY){
                    !galleryWorking.get() && picker.view.request==null && !picker.view.selected &&
                        (holder.get()?.cleanup()!=false)
                } ?: return
                galleryClaim=p;galleryHolder=holder
            }
            val generation=picker.begin(eligible)
            requestChoice=if(generation!=null && choice!=null)generation to choice else null
            updatePicker()
        }
        val attachEnabled=enabled && visible && !busy && !voiceOccupied && camera?.occupied!=true &&
            galleryConfigured() && !pickerView.retired && pickerView.request==null && !pickerView.selected
        TextButton(enabled=attachEnabled,onClick={
            if(typedSheet){if(attachEnabled && localFormCurrent())sheetShown=true}
            else beginAttachment(null)
        }){Text("Anexar mídia")}
        if(typedSheet)ChatAttachmentActionSheet(sheetShown,attachEnabled,onChoose={choice->
            sheetShown=false;beginAttachment(choice)
        },onDismiss={sheetShown=false})
        if(camera!=null){
            val available=lifecycleReady && latestCamera?.witness!=null && latestCamera?.head!=null && latestCamera?.terminallyClosed==false &&
                latestCamera?.port===initialCamera?.port && latestCamera?.lifecycle===initialCamera?.lifecycle
            TextButton(enabled=enabled && visible && available && !voiceOccupied && !camera.occupied && !busy && galleryClaim==null &&
                pickerView.request==null && !pickerView.selected,onClick={
                val config=latestCamera ?: return@TextButton
                val witness=config.witness ?: return@TextButton
                val head=config.head ?: return@TextButton
                if(!lifecycleReady || config.port!==initialCamera?.port || config.lifecycle!==initialCamera?.lifecycle || config.terminallyClosed || voiceOccupied || galleryClaim!=null || picker.view.request!=null || picker.view.selected ||
                    busy || attempt!=null || payload!=null || activeWriteLease()?.invoke()!=true || !localFormCurrent())return@TextButton
                scope.launch(Dispatchers.Main,start=CoroutineStart.UNDISPATCHED){camera.begin(true,witness,head)}
            }){Text("Tirar foto")}
            if(camera.occupied){
                Text(if(cameraPhase==ChatCameraSelectionPhase.CLEANUP_HELD)"Limpeza da foto não confirmada." else "Captura de foto em andamento.")
                TextButton(onClick={camera.cancel()}){Text("Cancelar captura")}
            }
        }
        if(galleryClaim!=null && !galleryWorking.get() && pickerView.request==null && !pickerView.selected){
            Text("Seletor anterior ainda não liberado.")
            TextButton(onClick={releaseGallery()}){Text("Tentar liberar seleção")}
        }
        if(pickerView.selected){
            Text("Arquivo escolhido. Verifique a conversa para preparar.")
            TextButton(enabled=!busy,onClick={picker.remove();updatePicker()}){Text("Remover seleção")}
        }
        fun receiveVoice(recorded:ByteArray){
            var transferred=false
            try{
                if(!localFormCurrent() || !latestEnabled || !latestVisible || activeWriteLease()?.invoke()!=true || busy || attempt!=null || payload!=null || galleryClaim!=null || camera?.occupied==true || picker.view.request!=null || picker.view.selected)return
                val f=ChatMediaRules().select(thread,account,UUID.randomUUID().toString(),"audio/mp4",recorded.size.toLong())
                if(f!=null){
                    val prepared=ChatMediaAttempt(f)
                    payload=ChatDraftPayload(recorded);transferred=true;attempt=prepared;note="Áudio gravado. Toque em enviar para compartilhar."
                }
            }finally{if(!transferred)recorded.fill(0)}
        }
        if(initialVoice!=null && captureArbiter!=null && captureScope!=null){
            BoundVoiceCaptureButton(captureArbiter,captureScope,visible,
                enabled && !busy && galleryClaim==null && camera?.occupied!=true && pickerView.request==null && !pickerView.selected,
                ::localFormCurrent,initialVoice,{voiceOccupied=it},::receiveVoice)
        }else if(captureArbiter==null)VoiceCaptureButton(context,visible,enabled&&!busy&&pickerView.request==null&&!pickerView.selected,voice,permission,::receiveVoice)
    }
    else{
        fun execute(action:ChatAttachmentAction){
            if(busy || !visible || (if(action==ChatAttachmentAction.VERIFY)!verifyEnabled else !enabled))return
            val lease=(if(action==ChatAttachmentAction.VERIFY)readLease() else activeWriteLease()) ?: return
            val permit={lease() && localFormCurrent()}
            if(!permit())return
            val owned=payload ?: return
            busy=true;scope.launch{
                try{
                    // The selected bytes remain exact while the structured transport can read them.
                    // A retired form must not treat a denied loan as a remote send failure/retry.
                    val receipt=owned.borrow { selected ->
                        Pair(Unit,performChatAttachmentAction(a,action,selected,service,permit,identityCurrent))
                    } ?: return@launch
                    if(!permit() || payload!==owned || attempt!==a)return@launch
                    val result=receipt.second
                    if(result!=null && a.confirm(result)){
                        retireDraft();note="Anexo enviado."
                        try{refresh()}catch(e:CancellationException){throw e}catch(_:Exception){note="Anexo enviado. Não foi possível atualizar."}
                    }else note=if(action==ChatAttachmentAction.VERIFY)"Aguardando confirmação. Não foi reenviado." else "Envio não confirmado."
                }catch(e:CancellationException){throw e}
                catch(_:ChatReadDenied){
                    if(!localFormCurrent() || payload!==owned || attempt!==a)return@launch
                    // Re-run existing authenticated route read/retirement logic;
                    // never retry the attachment mutation from an authorization failure.
                    note="Acesso não confirmado. Verifique a conversa."
                    try{refresh()}catch(e:CancellationException){throw e}catch(_:Exception){}
                }catch(_:ChatWriteUnavailable){
                    if(!localFormCurrent() || payload!==owned || attempt!==a)return@launch
                    note="Conversa indisponível para novos envios. Verifique a tentativa."
                    try{refresh()}catch(e:CancellationException){throw e}catch(_:Exception){}
                }catch(_:Exception){
                    if(!localFormCurrent() || payload!==owned || attempt!==a)return@launch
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
        if(a.stage==MediaStage.SELECTED)TextButton(enabled=!busy,onClick={retireDraft();note=""}){Text("Remover anexo")}
    }
    if(note.isNotEmpty())Text(note,style=MaterialTheme.typography.labelSmall)
}
