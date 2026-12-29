package app.hypou.explore

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
/** Source came through the approved media-origin gate. Only the exact same-origin signed object may follow. */
@Composable internal fun ExploreThumbnail(source:String, frame:ExplorePhotoFrame?=null) {
    val bitmap by produceState<Bitmap?>(null,source) {
        value=null
        value=withContext(Dispatchers.IO) {
            try {
                val bytes=ExplorePublicImageFetch.read(source,{url->
                    ensureActive();ExploreImageHttp.get(url)
                },{ensureActive()}) ?: return@withContext null
                val bounds=BitmapFactory.Options().also { it.inJustDecodeBounds=true }
                BitmapFactory.decodeByteArray(bytes,0,bytes.size,bounds)
                if(bounds.outWidth !in 1..16384 || bounds.outHeight !in 1..16384) return@withContext null
                var scale=1
                while(maxOf(bounds.outWidth,bounds.outHeight)/scale>640) scale*=2
                ensureActive()
                BitmapFactory.decodeByteArray(bytes,0,bytes.size, BitmapFactory.Options().also { it.inSampleSize=scale })
            } catch(e:CancellationException) { throw e }
            catch(_:Exception) { null }
        }
    }
    val image=bitmap
    if(image!=null && frame!=null) {
        // Align within the crop and clip seller zoom inside the fixed media frame.
        Box(Modifier.fillMaxSize().clipToBounds(),contentAlignment=Alignment.Center){
            val ax=((frame.x.coerceIn(0.0,100.0)-50.0)/50.0).toFloat()
            val ay=((frame.y.coerceIn(0.0,100.0)-50.0)/50.0).toFloat()
            val zoom=frame.scale.coerceIn(1.0,3.0).toFloat()
            Image(image.asImageBitmap(),"Foto do anúncio",Modifier.fillMaxSize().graphicsLayer {
                scaleX=zoom;scaleY=zoom;transformOrigin=TransformOrigin((ax+1f)/2f,(ay+1f)/2f)
            },alignment=BiasAlignment(ax,ay),contentScale=ContentScale.Crop)
        }
    } else if(image!=null) Image(image.asImageBitmap(),"Foto do anúncio",Modifier.fillMaxWidth().heightIn(max=220.dp),contentScale=ContentScale.Fit)
    else Text("Prévia da foto indisponível")
}
