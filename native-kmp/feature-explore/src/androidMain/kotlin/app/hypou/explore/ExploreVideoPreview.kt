package app.hypou.explore

import android.net.Uri
import android.widget.VideoView
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

/** A detail-only, muted first clip. Never fetch the movie in a scrolling feed or before a deliberate tap.
 * Source and poster are accepted only from media origins configured in the read adapter. No custom credentials.
 */
@Composable internal fun ExploreVideoPreview(clip:ExploreVideo,photo:@Composable (String)->Unit) {
    val context=LocalContext.current
    var playing by remember(clip.source) {mutableStateOf(false)}
    var error by remember(clip.source) {mutableStateOf(false)}
    if(playing){
        val view=remember(clip.source){VideoView(context)}
        DisposableEffect(view) {
            val focus=android.view.ViewTreeObserver.OnWindowFocusChangeListener{if(!it){view.pause();playing=false}}
            view.viewTreeObserver.addOnWindowFocusChangeListener(focus)
            view.setOnPreparedListener { media->media.setVolume(0f,0f);media.isLooping=true;if(view.hasWindowFocus())view.start() }
            view.setOnErrorListener { _,_,_->error=true;playing=false;true }
            val url=Uri.parse(clip.source)
            if(url.scheme=="https" && url.host!=null && url.userInfo==null) view.setVideoURI(url) else {error=true;playing=false}
            onDispose {
                if(view.viewTreeObserver.isAlive)view.viewTreeObserver.removeOnWindowFocusChangeListener(focus)
                view.setOnPreparedListener(null);view.setOnErrorListener(null);view.stopPlayback()
            }
        }
        AndroidView(factory={view},modifier=Modifier.fillMaxWidth().height(190.dp))
        TextButton(onClick={playing=false}){Text("Fechar vídeo")}
    } else {
        clip.poster?.let { photo(it) }
        TextButton(onClick={error=false;playing=true},modifier=Modifier.testTag("explore.video.play")){
            Text(if(error)"Tentar reproduzir o vídeo" else "Reproduzir vídeo")
        }
    }
}
