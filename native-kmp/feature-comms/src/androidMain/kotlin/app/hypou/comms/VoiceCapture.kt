package app.hypou.comms
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalView
import android.media.MediaMetadataRetriever
import android.view.View
import java.io.File

private class Voice(private val context:Context) {
    private var recorder:MediaRecorder?=null; private var file:File?=null
    fun start(onInterrupted:()->Unit) {
        cancel()
        check(context.checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED)
        try {
            val tmp=File.createTempFile("hypou-voice-",".m4a",context.cacheDir);file=tmp
            @Suppress("DEPRECATION") val r=if(Build.VERSION.SDK_INT>=31)MediaRecorder(context)else MediaRecorder()
            recorder=r;r.setAudioSource(MediaRecorder.AudioSource.MIC);r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);r.setAudioSamplingRate(44100);r.setAudioEncodingBitRate(64000)
            r.setOutputFile(tmp.absolutePath);r.setMaxDuration(120000);r.setMaxFileSize(10L*1024*1024)
            r.setOnInfoListener{_,what,_->if(what==MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED||what==MediaRecorder.MEDIA_RECORDER_INFO_MAX_FILESIZE_REACHED){cancel();onInterrupted()}}
            r.setOnErrorListener{_,_,_->cancel();onInterrupted()};r.prepare();r.start()
        }catch(e:Exception){cancel();throw e}
    }
    fun finish():ByteArray {
        val tmp=requireNotNull(file);val r=requireNotNull(recorder)
        try{
            r.setOnErrorListener(null);r.setOnInfoListener(null);r.stop()
            require(tmp.length() in 1..(10L*1024*1024));val meta=MediaMetadataRetriever()
            try{meta.setDataSource(tmp.absolutePath);check(meta.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)=="yes")}finally{meta.release()}
            return tmp.readBytes()
        } finally {cancel()}
    }
    fun cancel(){
        val r=recorder;recorder=null
        if(r!=null){r.setOnInfoListener(null);r.setOnErrorListener(null);runCatching{r.release()}}
        file?.delete();file=null
    }
}
@Composable internal fun VoiceCaptureButton(context:Context,visible:Boolean,enabled:Boolean,receive:(ByteArray)->Unit) {
    val voice=remember(context){Voice(context)};var recording by remember{mutableStateOf(false)};var permissionPending by remember{mutableStateOf(false)}
    var message by remember{mutableStateOf("")}
    val isForeground by rememberUpdatedState(visible);val permitted by rememberUpdatedState(enabled)
    fun start(){
        if(!isForeground||!permitted)return
        try{voice.start{recording=false;message="Gravação interrompida. Nenhum áudio enviado."};recording=true;message="Gravando."}
        catch(_:Exception){recording=false;message="Não foi possível iniciar o microfone."}
    }
    val ask=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){granted->
        if(permissionPending){permissionPending=false;if(granted)start()else message="Microfone não autorizado."}
    }
    DisposableEffect(voice){onDispose{voice.cancel();permissionPending=false}}
    LaunchedEffect(visible,enabled){if(!visible||!enabled){voice.cancel();recording=false;permissionPending=false;message=""}}
    if(recording){
        TextButton(onClick={try{val b=voice.finish();recording=false;message="";receive(b)}catch(_:Exception){recording=false;message="Não foi possível concluir a gravação."}}){Text("Concluir gravação")}
        TextButton(onClick={voice.cancel();recording=false;message=""}){Text("Cancelar gravação")}
    }else TextButton(enabled=visible&&enabled&&!permissionPending,onClick={
        if(context.checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED)start()
        else{permissionPending=true;ask.launch(Manifest.permission.RECORD_AUDIO)}
    }){Text("Gravar áudio")}
    if(message.isNotEmpty())Text(message,style=MaterialTheme.typography.labelSmall)
}
