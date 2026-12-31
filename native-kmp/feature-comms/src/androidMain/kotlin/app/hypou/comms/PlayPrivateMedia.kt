package app.hypou.comms

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaDataSource
import android.media.MediaPlayer
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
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
 * User must explicitly press Play for audio/video. Nothing plays or signs
 * in the background; closing/dismounting retires the exact local payload. */
@Composable internal fun PlayPrivateMedia(media:ChatPrivatePlayback,close:()->Unit) {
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
    fun current()=active.get() && media.current()
    fun closeNow(){if(active.compareAndSet(true,false)){media.retire();latestClose()}}
    fun retireOnly(){active.set(false);media.retire()}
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
                        if(current() && player===prepared){ready=true;commandState="Reprodução pronta"} else done.complete(Unit)
                    }
                    mp.setOnCompletionListener { completed->if(player===completed){playing=false;commandState="Reprodução concluída"} }
                    mp.setOnErrorListener { failed,_,_->
                        if(player===failed && current()){failure=true;commandState="Falha na reprodução"}
                        done.complete(Unit);true
                    }
                    if(target!=null)mp.setSurface(target)
                    mp.setDataSource(source)
                    player=mp;ready=false;playing=false;commandState="Preparando mídia"
                    mp.prepareAsync()
                    done.await()
                }finally{
                    val old=exact
                    try{fence.finish(token)}finally{
                        // No retained native source can access the byte loan
                        // after close even when the decoder release is held.
                        source.close()
                        if(player===old){player=null;ready=false;playing=false;commandState="Preparando mídia"}
                    }
                }
            }
        }catch(e:CancellationException){throw e}
        catch(_:Exception){if(current())failure=true}
    }
    AlertDialog(onDismissRequest=::closeNow,confirmButton={TextButton(onClick=::closeNow){Text("Fechar")}},
        title={Text(if(media.kind=="image")"Foto" else "Mídia")},text={
            Column{
                if(failure)Text("Não foi possível abrir a mídia.")
                else if(media.kind=="image"){
                    val image=bitmap
                    if(image==null)CircularProgressIndicator()
                    else Image(image.asImageBitmap(),"Foto da conversa",Modifier.fillMaxWidth())
                }else{
                    if(media.kind=="video")AndroidView(factory={ctx->
                        SurfaceView(ctx).apply{holder.addCallback(object:SurfaceHolder.Callback{
                            override fun surfaceCreated(holder:SurfaceHolder){if(current()){holderOwner=holder;surface=holder.surface}}
                            override fun surfaceChanged(holder:SurfaceHolder,format:Int,width:Int,height:Int){}
                            override fun surfaceDestroyed(holder:SurfaceHolder){if(holderOwner===holder){holderOwner=null;surface=null}}
                        })}
                    },modifier=Modifier.fillMaxWidth().weight(1f,fill=false).heightIn(max=180.dp).testTag("comms.media.video-surface"))
                    if(!ready)CircularProgressIndicator()
                    TextButton(enabled=ready,modifier=Modifier.testTag("comms.media.playback-control").semantics{
                        stateDescription=commandState
                    },onClick={
                        val exact=player ?:return@TextButton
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
                    }){Text(if(playing)"Pausar" else "Reproduzir")}
                }
            }
        })
}
