package app.hypou.comms

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaDataSource
import android.media.MediaPlayer
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.*

/** Local playback uses only the exact bounded bytes. No remote URL, player
 * HTTP connection, extra headers or native provider request. This different
 * adapter deliberately reuses the already-tested synchronized borrowed-range
 * primitive, and detaches before the owner's byte loan is released. Native
 * decoder/renderer proof requires a separate generated-media emulator test. */
internal class ChatPlaybackDataSource(private val local:ChatAttachmentMetadataBytes):MediaDataSource(){
    override fun getSize()=local.length()
    override fun readAt(position:Long,buffer:ByteArray,offset:Int,size:Int)=local.read(position,buffer,offset,size)
    override fun close()=local.close()
}

/** Local viewer only. Feature caller owns exact route and local credential.
 * Modal playback requires an explicit Play control; inline audio can consume
 * the exact one-shot original Play tap after native preparation. No signed
 * prefetch, background play, invented audio waveform or duration. */
@Composable internal fun PlayPrivateMedia(media:ChatPrivatePlayback,
    inlineAudioStart:ChatInlineAudioStart?=null,close:()->Unit) {
    val inlineAudio=inlineAudioStart!=null && media.kind=="audio"
    require(inlineAudioStart==null || inlineAudio)
    val active=remember(media){AtomicBoolean(true)}
    val scope=rememberCoroutineScope()
    val latestClose by rememberUpdatedState(close)
    var failure by remember(media){mutableStateOf(false)}
    var bitmap by remember(media){mutableStateOf<Bitmap?>(null)}
    var surface by remember(media){mutableStateOf<Surface?>(null)}
    var holderOwner by remember(media){mutableStateOf<SurfaceHolder?>(null)}
    var player by remember(media){mutableStateOf<MediaPlayer?>(null)}
    var ready by remember(media){mutableStateOf(false)}
    var playing by remember(media){mutableStateOf(false)}
    var commandState by remember(media){mutableStateOf("Preparando mídia")}
    var inlineStarting by remember(media,inlineAudioStart){mutableStateOf(inlineAudio)}
    var durationMs by remember(media){mutableIntStateOf(0)}
    var positionMs by remember(media){mutableIntStateOf(0)}
    var videoDimensions by remember(media){mutableStateOf<Pair<Int,Int>?>(null)}
    // Decoder metadata is an untrusted layout input even for local media.
    // Unknown/extreme dimensions use the bounded viewport, never unchecked
    // Compose constraints or invented aspect metadata.
    fun saneDimensions(width:Int,height:Int):Pair<Int,Int>? {
        if(width !in 1..32768 || height !in 1..32768)return null
        val aspect=width.toDouble()/height
        return if(aspect in (1.0/64.0)..64.0)width to height else null
    }
    fun current()=active.get() && media.current()
    fun closeNow(){if(active.compareAndSet(true,false)){inlineAudioStart?.retire();media.retire();latestClose()}}
    fun retireOnly(){active.set(false);inlineAudioStart?.retire();media.retire()}
    DisposableEffect(media){onDispose{
        retireOnly()
        bitmap?.recycle();bitmap=null
    }}
    LaunchedEffect(media){
        // Local-only credential check. No refresh, provider or external access.
        try{
            while(current()){
                if(!media.valid()){closeNow();return@LaunchedEffect}
                delay(1000)
            }
            if(active.get())closeNow()
        }catch(e:CancellationException){
            // A canceled composition is already gone. Do not call a stale
            // UI dismiss callback after a replacement is mounted.
            if(currentCoroutineContext().isActive)closeNow() else retireOnly()
            throw e
        }
    }
    if(media.kind=="image")LaunchedEffect(media){
        val handoff=AtomicReference<Bitmap?>(null)
        try {
            if(!ChatNativePlaybackProcess.fence.available()){failure=true;return@LaunchedEffect}
            val decoded=media.borrow{bytes->
                withContext(Dispatchers.IO){
                    ensureActive();check(current())
                    val opts=BitmapFactory.Options().apply{inJustDecodeBounds=true}
                    BitmapFactory.decodeByteArray(bytes,0,bytes.size,opts)
                    require(opts.outWidth in 1..32768 && opts.outHeight in 1..32768)
                    var sample=1
                    while(maxOf(opts.outWidth,opts.outHeight)/sample>1600)sample*=2
                    opts.inSampleSize=sample;opts.inJustDecodeBounds=false
                    val result=checkNotNull(BitmapFactory.decodeByteArray(bytes,0,bytes.size,opts))
                    check(handoff.compareAndSet(null,result))
                    ensureActive();check(current());result
                }
            }
            if(decoded==null || !current() || !media.valid() || !ChatNativePlaybackProcess.fence.available()){
                media.retire();failure=true;return@LaunchedEffect
            }
            check(handoff.compareAndSet(decoded,null));bitmap=decoded
        }catch(e:CancellationException){
            if(currentCoroutineContext().isActive)closeNow() else retireOnly()
            throw e
        }
        catch(_:Exception){if(current())failure=true}
        finally{handoff.getAndSet(null)?.recycle()}
    }else LaunchedEffect(media,surface,failure){
        if(failure)return@LaunchedEffect
        val target=surface
        if(media.kind=="video" && target==null)return@LaunchedEffect
        try {
            media.borrow{bytes->
                val source=ChatPlaybackDataSource(ChatAttachmentMetadataBytes(bytes,media.mime,::current))
                var exact:MediaPlayer?=null
                var constructionUnknown=false
                val done=CompletableDeferred<Unit>()
                val fence=ChatNativePlaybackProcess.fence
                val token=fence.claim{
                    // Revoke exact borrowed reads even if native stop/release
                    // is uncertain. Only a confirmed native release frees
                    // the process reservation for a replacement viewer.
                    var detached=false
                    try{source.close();detached=true}catch(_:Exception){}
                    val old=exact
                    if(old==null)detached && !constructionUnknown
                    else{
                        try{old.setOnPreparedListener(null)}catch(_:Exception){}
                        try{old.setOnCompletionListener(null)}catch(_:Exception){}
                        try{old.setOnErrorListener(null)}catch(_:Exception){}
                        try{old.setOnVideoSizeChangedListener(null)}catch(_:Exception){}
                        try{old.pause()}catch(_:Exception){}
                        try{old.stop()}catch(_:Exception){}
                        try{old.reset()}catch(_:Exception){}
                        try{old.release();exact=null;constructionUnknown=false;detached}
                        catch(_:Exception){false}
                    }
                }
                if(token==null){source.close();failure=true;return@borrow Unit}
                try{
                    check(current())
                    constructionUnknown=true
                    val mp=MediaPlayer();exact=mp;constructionUnknown=false
                    mp.setOnPreparedListener { prepared->
                        if(current() && player===prepared){
                            durationMs=try{prepared.duration.coerceAtLeast(0)}catch(_:Exception){0}
                            positionMs=0
                            if(media.kind=="video"){
                                val dimensions=try{prepared.videoWidth to prepared.videoHeight}catch(_:Exception){null}
                                videoDimensions=dimensions?.let{(w,h)->saneDimensions(w,h)}
                            }
                            ready=true;commandState="Reprodução pronta"
                            if(inlineAudio){
                                if(inlineAudioStart?.consume(media)==true){
                                    commandState="Comando de reprodução recebido"
                                    scope.launch{
                                        try{
                                            if(!current() || player!==prepared || !ready || !media.valid() ||
                                                !current() || player!==prepared || !ready){
                                                if(current() && player===prepared)commandState="Comando indisponível"
                                                return@launch
                                            }
                                            prepared.start()
                                            playing=true;commandState="Reprodução iniciada"
                                        }catch(e:CancellationException){throw e}
                                        catch(_:Exception){if(current() && player===prepared){failure=true;commandState="Falha na reprodução"}}
                                        finally{if(player===prepared)inlineStarting=false}
                                    }
                                }else inlineStarting=false
                            }
                        }else done.complete(Unit)
                    }
                    mp.setOnCompletionListener { completed->if(player===completed){playing=false;positionMs=durationMs;commandState="Reprodução concluída"} }
                    mp.setOnVideoSizeChangedListener { changed,width,height->if(current() && player===changed)videoDimensions=saneDimensions(width,height) }
                    mp.setOnErrorListener { failed,_,_->
                        if(player===failed && current()){failure=true;inlineStarting=false;commandState="Falha na reprodução"}
                        done.complete(Unit);true
                    }
                    if(target!=null)mp.setSurface(target)
                    mp.setDataSource(source)
                    player=mp;ready=false;playing=false;durationMs=0;positionMs=0;videoDimensions=null;commandState="Preparando mídia"
                    mp.prepareAsync()
                    done.await()
                }finally{
                    val old=exact
                    try{fence.finish(token)}finally{
                        // No retained native source can access the byte loan
                        // after close even when the decoder release is held.
                        source.close()
                        if(player===old){player=null;ready=false;playing=false;durationMs=0;positionMs=0;videoDimensions=null;commandState="Preparando mídia"}
                    }
                }
            }
        }catch(e:CancellationException){throw e}
        catch(_:Exception){if(current())failure=true}
    }
    LaunchedEffect(player,playing){
        val exact=player ?:return@LaunchedEffect
        while(playing && current() && player===exact){
            positionMs=try{exact.currentPosition.coerceIn(0,durationMs.coerceAtLeast(0))}catch(_:Exception){break}
            delay(250)
        }
    }
    fun toggle(){
        if(inlineStarting)return
        val exact=player ?:return
        commandState="Comando de reprodução recebido"
        scope.launch{
            if(!current() || !media.valid() || player!==exact || !ready){
                if(current() && player===exact)commandState="Comando indisponível"
                return@launch
            }
            try{
                if(exact.isPlaying){exact.pause();playing=false;commandState="Reprodução pausada"}
                else{exact.start();playing=true;commandState="Reprodução iniciada"}
            }catch(_:Exception){if(current()){failure=true;commandState="Falha na reprodução"}}
        }
    }
    fun clock(ms:Int):String {
        val seconds=ms.coerceAtLeast(0)/1000
        return "${seconds/60}:${(seconds%60).toString().padStart(2,'0')}"
    }
    @Composable fun Controls(dark:Boolean){
        Column{
            if(durationMs>0){
                Text("${clock(positionMs)} / ${clock(durationMs)}",color=if(dark)Color.White else MaterialTheme.colorScheme.onSurface)
            }
            TextButton(enabled=ready && !inlineStarting,onClick=::toggle,modifier=Modifier.testTag("comms.media.playback-control").semantics{stateDescription=commandState},
                colors=if(dark)ButtonDefaults.textButtonColors(contentColor=Color.White,disabledContentColor=Color.Gray)
                else ButtonDefaults.textButtonColors()){
                Text(if(playing)"Pausar" else "Reproduzir")
            }
        }
    }
    @Composable fun VideoSurface(modifier:Modifier){
        AndroidView(factory={ctx->
            SurfaceView(ctx).apply{holder.addCallback(object:SurfaceHolder.Callback{
                override fun surfaceCreated(holder:SurfaceHolder){if(current()){holderOwner=holder;surface=holder.surface}}
                override fun surfaceChanged(holder:SurfaceHolder,format:Int,width:Int,height:Int){}
                override fun surfaceDestroyed(holder:SurfaceHolder){if(holderOwner===holder){holderOwner=null;surface=null}}
            })}
        },modifier=modifier)
    }
    if(inlineAudio)Surface(
        modifier=Modifier.fillMaxWidth().padding(top=6.dp).testTag("comms.media.inline-audio"),
        shape=RoundedCornerShape(12.dp),color=MaterialTheme.colorScheme.surface
    ){
        Column(Modifier.padding(horizontal=8.dp,vertical=4.dp)){
            if(failure)Text("Não foi possível abrir a mídia.")
            else{
                if(!ready || inlineStarting)LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical=6.dp))
                Controls(false)
            }
            TextButton(onClick=::closeNow){Text("Fechar áudio")}
        }
    }
    else if(media.kind=="audio") AlertDialog(onDismissRequest=::closeNow,
        confirmButton={TextButton(onClick=::closeNow){Text("Fechar")}},
        title={Text("Áudio")},text={
            Column{
                if(failure)Text("Não foi possível abrir a mídia.")
                else {if(!ready)CircularProgressIndicator();Controls(false)}
            }
        })
    else Dialog(onDismissRequest=::closeNow,properties=DialogProperties(usePlatformDefaultWidth=false,decorFitsSystemWindows=false)){
        Box(Modifier.fillMaxSize().background(Color.Black).testTag("comms.media.fullscreen")){
            if(failure)Text("Não foi possível abrir a mídia.",color=Color.White,modifier=Modifier.align(Alignment.Center))
            else if(media.kind=="image"){
                val image=bitmap
                if(image==null)CircularProgressIndicator(color=Color.White,modifier=Modifier.align(Alignment.Center))
                else LocalZoomImage(image)
            }else{
                // Keep the native video surface and its explicit controls in
                // separate non-overlapping layout regions, not a Z overlay.
                Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
                    horizontalAlignment=Alignment.CenterHorizontally){
                    Spacer(Modifier.height(56.dp))
                    BoxWithConstraints(Modifier.fillMaxWidth().weight(1f),contentAlignment=Alignment.Center){
                        val dimensions=videoDimensions
                        val fit=if(dimensions==null)Modifier.fillMaxSize() else{
                            val aspect=dimensions.first.toFloat()/dimensions.second
                            if(maxHeight.value>0f && maxWidth.value/maxHeight.value>=aspect)
                                Modifier.fillMaxHeight().aspectRatio(aspect,matchHeightConstraintsFirst=true)
                            else Modifier.fillMaxWidth().aspectRatio(aspect)
                        }
                        VideoSurface(fit.testTag("comms.media.video-surface"))
                        if(!ready)CircularProgressIndicator(color=Color.White,modifier=Modifier.align(Alignment.Center))
                    }
                    Box(Modifier.padding(bottom=12.dp)){Controls(true)}
                }
            }
            TextButton(onClick=::closeNow,colors=ButtonDefaults.textButtonColors(contentColor=Color.White),
                modifier=Modifier.align(Alignment.TopEnd).windowInsetsPadding(WindowInsets.safeDrawing).padding(8.dp)){
                Text("Fechar")
            }
        }
    }
}

@Composable private fun LocalZoomImage(image:Bitmap){
    var transform by remember(image){mutableStateOf(LocalImageTransform())}
    Box(Modifier.fillMaxSize().clipToBounds().pointerInput(image){
        detectTransformGestures{centroid,pan,zoom,_->
            transform=localImageTransform(transform,zoom,pan.x,pan.y,
                centroid.x-size.width/2f,centroid.y-size.height/2f,size.width.toFloat(),size.height.toFloat(),
                image.width.toFloat(),image.height.toFloat())
        }
    },contentAlignment=Alignment.Center){
        Image(image.asImageBitmap(),"Foto da conversa",Modifier.fillMaxSize().testTag("comms.media.zoom-image").semantics{
            stateDescription="Zoom "+(transform.scale*100).toInt()+"%"
        }.graphicsLayer{
            scaleX=transform.scale;scaleY=transform.scale;translationX=transform.x;translationY=transform.y
        },contentScale=ContentScale.Fit)
    }
}
