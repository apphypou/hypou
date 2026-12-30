package app.hypou.explore

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*

/** Same approved media-origin gate, anonymous one-hop read and bounded bitmap decode. */
internal suspend fun loadExploreBitmap(source:String):Bitmap? = loadExploreBitmapScoped(source,{true},{true})

/** Same anonymous bounded loader. Avatar caller supplies only atomic UI-route
 * permits and a synchronous exact member witness, never Compose state in IO.
 * A blocking already-started GET cannot be undone; no late bitmap is admitted. */
internal suspend fun loadExploreBitmapScoped(source:String,ioCurrent:()->Boolean,
    memberCurrent:()->Boolean,
    get:(java.net.URI)->ExploreImageResponse={ExploreImageHttp.get(it)},
    decode:(ByteArray,BitmapFactory.Options)->Bitmap?={bytes,options->
        BitmapFactory.decodeByteArray(bytes,0,bytes.size,options)
    }):Bitmap? {
    // Keep ownership until the suspension returns to its caller. Prompt
    // cancellation of withContext must not lose a decoded, unadmitted bitmap.
    val pending=java.util.concurrent.atomic.AtomicReference<Bitmap?>(null)
    try {
        val result=withContext(Dispatchers.IO){
            fun active(){
                ensureActive()
                if(!ioCurrent() || !memberCurrent() || !ioCurrent())
                    throw CancellationException("Media route retired.")
            }
            active()
            val bytes=ExplorePublicImageFetch.read(source,{url->
                active();get(url)
            },::active) ?: return@withContext null
            active()
            val bounds=BitmapFactory.Options().also { it.inJustDecodeBounds=true }
            BitmapFactory.decodeByteArray(bytes,0,bytes.size,bounds)
            active()
            if(bounds.outWidth !in 1..16384 || bounds.outHeight !in 1..16384) return@withContext null
            var scale=1
            while(maxOf(bounds.outWidth,bounds.outHeight)/scale>640) scale*=2
            active()
            val bitmap=decode(bytes,BitmapFactory.Options().also { it.inSampleSize=scale })
            pending.set(bitmap)
            active()
            bitmap
        }
        currentCoroutineContext().ensureActive()
        if(result==null)return null
        if(!ioCurrent() || !memberCurrent() || !ioCurrent())return null
        check(pending.compareAndSet(result,null))
        return result
    } catch(e:CancellationException) { throw e }
    catch(_:Exception) { return null }
    finally {
        // Only an untransferred candidate is owned here. Never recycle a
        // successfully admitted/displayed Compose bitmap.
        pending.getAndSet(null)?.let{if(!it.isRecycled)it.recycle()}
    }
}
private sealed interface ThumbnailDisplay {
    data object Loading:ThumbnailDisplay
    data object Failed:ThumbnailDisplay
    data class Ready(val bitmap:Bitmap):ThumbnailDisplay
}

/** A new URL owns a distinct composition and cancellable operation; retry never changes URL or policy. */
@Composable internal fun ExploreThumbnail(source:String,frame:ExplorePhotoFrame?=null,description:String="Foto do anúncio",
                                          loader:suspend (String)->Bitmap? = ::loadExploreBitmap,showLifecycle:Boolean=false) {
    key(source) {
        var attempt by remember{mutableStateOf(0L)}
        var display by remember(attempt){mutableStateOf<ThumbnailDisplay>(ThumbnailDisplay.Loading)}
        val load by rememberUpdatedState(loader)
        LaunchedEffect(attempt) {
            val ticket=attempt
            val bitmap=try{load(source)}catch(e:CancellationException){throw e}catch(_:Exception){null}
            currentCoroutineContext().ensureActive()
            if(ticket==attempt)display=if(bitmap==null)ThumbnailDisplay.Failed else ThumbnailDisplay.Ready(bitmap)
        }
        val image=(display as? ThumbnailDisplay.Ready)?.bitmap
        if(image!=null && frame!=null) {
            // Align within the crop and clip seller zoom inside the fixed media frame.
            Box(Modifier.fillMaxSize().clipToBounds(),contentAlignment=Alignment.Center){
                val ax=((frame.x.coerceIn(0.0,100.0)-50.0)/50.0).toFloat()
                val ay=((frame.y.coerceIn(0.0,100.0)-50.0)/50.0).toFloat()
                val zoom=frame.scale.coerceIn(1.0,3.0).toFloat()
                Image(image.asImageBitmap(),description,Modifier.fillMaxSize().graphicsLayer {
                    scaleX=zoom;scaleY=zoom;transformOrigin=TransformOrigin((ax+1f)/2f,(ay+1f)/2f)
                },alignment=BiasAlignment(ax,ay),contentScale=ContentScale.Crop)
            }
        } else if(image!=null) Image(image.asImageBitmap(),description,Modifier.fillMaxWidth().heightIn(max=220.dp),contentScale=ContentScale.Fit)
        else if(!showLifecycle)Text("Prévia da foto indisponível")
        else {
            val loading=display==ThumbnailDisplay.Loading
            Column(Modifier.fillMaxWidth().heightIn(min=112.dp).padding(4.dp)
                .testTag(if(loading)"explore.thumbnail.loading" else "explore.thumbnail.failed")
                .semantics{liveRegion=LiveRegionMode.Polite},
                horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
                if(loading){
                    CircularProgressIndicator(Modifier.size(28.dp))
                    Spacer(Modifier.height(8.dp));Text("Carregando foto…")
                }else{
                    Text("Prévia da foto indisponível")
                    TextButton(modifier=Modifier.testTag("explore.thumbnail.retry"),onClick={
                        if(display==ThumbnailDisplay.Failed){display=ThumbnailDisplay.Loading;attempt++}
                    }){Text("Tentar novamente")}
                }
            }
        }
    }
}
