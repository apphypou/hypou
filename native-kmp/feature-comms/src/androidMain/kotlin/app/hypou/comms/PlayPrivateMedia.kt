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
    fun current()=active.get() && media.current()
    fun closeNow(){active.set(false);media.retire();latestClose()}
    DisposableEffect(media){onDispose{
        active.set(false);media.retire()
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
            if(active.get())closeNow()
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
        }catch(e:CancellationException){throw e}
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
                        if(current() && player===prepared)ready=true else done.complete(Unit)
                    }
                    mp.setOnCompletionListener { completed->if(player===completed)playing=false }
                    mp.setOnErrorListener { failed,_,_->
                        if(player===failed && current())failure=true
                        done.complete(Unit);true
                    }
                    if(target!=null)mp.setSurface(target)
                    mp.setDataSource(source)
                    player=mp;ready=false;playing=false
                    mp.prepareAsync()
                    done.await()
                }finally{
                    val old=exact
                    try{fence.finish(token)}finally{
                        // No retained native source can access the byte loan
                        // after close even when the decoder release is held.
                        source.close()
                        if(player===old){player=null;ready=false;playing=false}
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
                    },modifier=Modifier.fillMaxWidth().heightIn(min=140.dp))
                    if(!ready)CircularProgressIndicator()
                    TextButton(enabled=ready,onClick={
                        val exact=player ?:return@TextButton
                        scope.launch{
                            if(!current() || !media.valid() || player!==exact || !ready)return@launch
                            try{
                                if(exact.isPlaying){exact.pause();playing=false}
                                else{exact.start();playing=true}
                            }catch(_:Exception){if(current())failure=true}
                        }
                    }){Text(if(playing)"Pausar" else "Reproduzir")}
                }
            }
        })
}
