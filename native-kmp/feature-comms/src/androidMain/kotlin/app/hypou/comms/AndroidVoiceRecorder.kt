package app.hypou.comms
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaMetadataRetriever
import android.media.MediaRecorder
import android.os.Build
import java.io.File

/** Narrow test seam: compose tests can exercise permission/race/confirm without recording the device. */
internal interface VoiceSource {fun start(onInterrupted:()->Unit);fun finish():ByteArray; fun cancel()}
internal interface VoicePermissionPort {fun granted():Boolean;fun request(result:(Boolean)->Unit)}
internal class AndroidVoiceRecorder(private val context:Context):VoiceSource {
    private var recorder:MediaRecorder?=null; private var file:File?=null
    override fun start(onInterrupted:()->Unit) {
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
    override fun finish():ByteArray {
        val tmp=requireNotNull(file);val r=requireNotNull(recorder)
        try{
            r.setOnErrorListener(null);r.setOnInfoListener(null);r.stop()
            require(tmp.length() in 1..(10L*1024*1024));val meta=MediaMetadataRetriever()
            try{meta.setDataSource(tmp.absolutePath);check(meta.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)=="yes")}finally{meta.release()}
            return tmp.readBytes()
        } finally {cancel()}
    }
    override fun cancel(){
        val r=recorder;recorder=null
        if(r!=null){r.setOnInfoListener(null);r.setOnErrorListener(null);runCatching{r.release()}}
        file?.delete();file=null
    }
}
