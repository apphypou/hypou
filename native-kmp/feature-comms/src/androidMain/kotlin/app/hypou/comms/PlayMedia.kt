package app.hypou.comms

import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.*
import java.io.ByteArrayOutputStream
import java.net.URL
import javax.net.ssl.HttpsURLConnection

@Composable internal fun PlayMedia(url:String,kind:String,close:()->Unit) {
    var failure by remember(url){mutableStateOf(false)}
    var bitmap by remember(url){mutableStateOf<android.graphics.Bitmap?>(null)}
    var video by remember(url){mutableStateOf<VideoView?>(null)}
    if(kind=="image")LaunchedEffect(url) {
        try {
            bitmap=withContext(Dispatchers.IO) {
                val c=URL(url).openConnection() as HttpsURLConnection;c.connectTimeout=8000;c.readTimeout=12000;c.instanceFollowRedirects=false
                try{check(c.responseCode==200);val bytes=c.inputStream.use{input->val out=ByteArrayOutputStream();val buf=ByteArray(65536);var n=input.read(buf)
                        while(n>=0){ensureActive();if(n>0){check(out.size()+n<=10*1024*1024);out.write(buf,0,n)};n=input.read(buf)};out.toByteArray()}
                    val opts=BitmapFactory.Options().apply{inJustDecodeBounds=true};BitmapFactory.decodeByteArray(bytes,0,bytes.size,opts)
                    require(opts.outWidth>0&&opts.outHeight>0);var sample=1;while(maxOf(opts.outWidth,opts.outHeight)/sample>1600)sample*=2
                    opts.inSampleSize=sample;opts.inJustDecodeBounds=false;requireNotNull(BitmapFactory.decodeByteArray(bytes,0,bytes.size,opts))
                }finally{c.disconnect()}
            }
        }catch(e:CancellationException){throw e}catch(_:Exception){failure=true}
    }
    DisposableEffect(url){onDispose{video?.stopPlayback()}}
    AlertDialog(onDismissRequest=close,confirmButton={TextButton(onClick=close){Text("Fechar")}},title={Text(if(kind=="image")"Foto" else "Mídia")},text={
        if(failure)Text("Não foi possível abrir a mídia.")
        else if(kind=="image"){val image=bitmap;if(image==null)CircularProgressIndicator()else Image(image.asImageBitmap(),"Foto da conversa",Modifier.fillMaxWidth())}
        else AndroidView(factory={ctx->VideoView(ctx).apply{
            val controls=MediaController(ctx);controls.setAnchorView(this);setMediaController(controls);video=this;setOnErrorListener{_,_,_->failure=true;true}
            setVideoURI(Uri.parse(url));setOnPreparedListener{controls.show(0)}
        }},modifier=Modifier.fillMaxWidth().heightIn(min=140.dp))
    })
}
