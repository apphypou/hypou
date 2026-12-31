package app.hypou.comms

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaMetadataRetriever
import android.media.MediaRecorder
import android.os.Build
import android.os.Looper
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.contract.ActivityResultContracts
import java.io.File
import java.util.UUID

/** One explicit operation-local port. Construction performs no I/O, permission activity
 * or recorder allocation. The host may configure this factory only after separate
 * real permission/recorder validation. Ordinary callers still use their existing adapter.
 */
internal class AndroidBoundVoicePort(
    context:Context,private val registry:ActivityResultRegistry
):BoundVoicePort {
    private val app=context.applicationContext
    private val ledger=VoiceCaptureCleanupLedger()
    private var active=true
    private var permissionUsed=false
    private var recorderUsed=false
    private var file:File?=null
    private var recorder:MediaRecorder?=null
    private var finishing=false
    private fun main(){check(Looper.myLooper()===Looper.getMainLooper())}
    private fun requireActive(){main();check(active)}
    override fun granted():Boolean {
        requireActive()
        return app.checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED
    }
    override fun request(result:(Boolean)->Unit) {
        requireActive();check(!permissionUsed);permissionUsed=true
        var launcher:ActivityResultLauncher<String>?=null
        var registrationUnknown=true
        var ready=false
        var premature=false
        var delivered=false
        ledger.beforeAcquire(VoiceCaptureCleanupLedger.Resource.PERMISSION_REGISTRATION) {
            val exact=launcher
            if(exact==null)!registrationUnknown
            else {exact.unregister();launcher=null;registrationUnknown=false;true}
        }
        // Unique registry callback for ONE attempt, never a reusable Boolean receiver.
        val exact=registry.register("hypou-voice-v2-"+UUID.randomUUID(),
            ActivityResultContracts.RequestPermission()){approved->
            main()
            if(!ready)premature=true
            else if(active && !delivered){delivered=true;result(approved)}
        }
        launcher=exact;registrationUnknown=false;ready=true
        if(premature){
            // A registration-time result cannot belong to our not-yet-launched request.
            delivered=true
            if(active)result(false)
            return
        }
        requireActive()
        exact.launch(Manifest.permission.RECORD_AUDIO)
    }
    override fun start(interrupted:()->Unit) {
        requireActive()
        check(!recorderUsed && granted());recorderUsed=true
        var creationUnknown=false
        val path=File(app.cacheDir,"hypou-voice-v2-"+UUID.randomUUID()+".m4a")
        ledger.beforeAcquire(VoiceCaptureCleanupLedger.Resource.TEMPORARY_FILE) {
            val exact=file
            if(exact==null)!creationUnknown
            else if(!exact.exists() || exact.delete()){file=null;true}else false
        }
        // Mark unproven creation before calling; never delete an unrelated collision.
        creationUnknown=true
        val created=path.createNewFile();creationUnknown=false
        check(created)
        file=path
        var constructionUnknown=true
        ledger.beforeAcquire(VoiceCaptureCleanupLedger.Resource.RECORDER) {
            val exact=recorder
            if(exact==null)!constructionUnknown
            else {
                // Listener failures cannot prevent releasing the exact recorder.
                // Delayed callbacks also check this attempt's active state and instance.
                try{exact.setOnInfoListener(null)}catch(_:Exception){}
                try{exact.setOnErrorListener(null)}catch(_:Exception){}
                exact.release();recorder=null;constructionUnknown=false;true
            }
        }
        @Suppress("DEPRECATION") val r=if(Build.VERSION.SDK_INT>=31)MediaRecorder(app)else MediaRecorder()
        recorder=r;constructionUnknown=false
        var starting=true
        var interruptedWhileStarting=false
        fun signal(source:MediaRecorder){
            main()
            if(active && !finishing && recorder===source && source===r){
                if(starting)interruptedWhileStarting=true else interrupted()
            }
        }
        r.setAudioSource(MediaRecorder.AudioSource.MIC)
        r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        r.setAudioSamplingRate(44100);r.setAudioEncodingBitRate(64000)
        r.setOutputFile(path.absolutePath);r.setMaxDuration(120000);r.setMaxFileSize(10L*1024*1024)
        r.setOnInfoListener{source,what,_->
            if(what==MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED ||
                what==MediaRecorder.MEDIA_RECORDER_INFO_MAX_FILESIZE_REACHED)signal(source)
        }
        r.setOnErrorListener{source,_,_->signal(source)}
        r.prepare()
        if(interruptedWhileStarting){starting=false;interrupted();return}
        requireActive()
        r.start()
        starting=false
        if(interruptedWhileStarting)interrupted() // nothing is acquired after this callback
    }
    override fun finish():ByteArray {
        requireActive()
        val tmp=checkNotNull(file);val r=checkNotNull(recorder)
        finishing=true
        r.setOnInfoListener(null);r.setOnErrorListener(null);r.stop()
        var meta:MediaMetadataRetriever?=null
        var constructionUnknown=true
        ledger.beforeAcquire(VoiceCaptureCleanupLedger.Resource.METADATA_RETRIEVER) {
            val exact=meta
            if(exact==null)!constructionUnknown
            else {exact.release();meta=null;constructionUnknown=false;true}
        }
        val exact=MediaMetadataRetriever();meta=exact;constructionUnknown=false
        exact.setDataSource(tmp.absolutePath)
        check(exact.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)=="yes")
        val length=tmp.length()
        require(length in 1..(10L*1024*1024))
        val bytes=ByteArray(length.toInt())
        var transferred=false
        try {
            tmp.inputStream().use{input->
                var read=0
                while(read<bytes.size){
                    val count=input.read(bytes,read,bytes.size-read)
                    check(count in 1..(bytes.size-read));read+=count
                }
                check(input.read()==-1)
            }
            transferred=true;return bytes
        }finally{if(!transferred)bytes.fill(0)}
    }
    override fun cleanup():Boolean {
        main();active=false
        return ledger.clean()
    }
}
