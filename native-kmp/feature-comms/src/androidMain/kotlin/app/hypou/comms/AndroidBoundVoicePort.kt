package app.hypou.comms

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaMetadataRetriever
import android.media.MediaRecorder
import android.os.Build
import android.os.Looper
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.contract.ActivityResultContracts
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
    private var output:AndroidPrivateVoiceOutput?=null
    private var cleanupReady:()->Unit={}
    override fun onCleanupReady(retry:()->Unit){requireActive();cleanupReady=retry}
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
        val exchange=BoundVoicePermissionExchange(BoundVoicePermissionRegistry{ callback->
            val exact=registry.register("hypou-voice-v3-"+UUID.randomUUID(),
                ActivityResultContracts.RequestPermission()){approved->main();callback(approved)}
            object:BoundVoicePermissionRegistration {
                override fun launch()=exact.launch(Manifest.permission.RECORD_AUDIO)
                override fun unregister()=exact.unregister()
            }
        }) { cleanupReady() }
        ledger.beforeAcquire(VoiceCaptureCleanupLedger.Resource.PERMISSION_REGISTRATION,exchange::cleanup)
        exchange.request(result)
    }
    override fun start(interrupted:()->Unit) {
        requireActive()
        check(!recorderUsed && granted());recorderUsed=true
        val store=AndroidPrivateVoiceStore(app)
        var allocationUnknown=true
        ledger.beforeAcquire(VoiceCaptureCleanupLedger.Resource.TEMPORARY_FILE) {
            val exact=output
            if(exact==null)!allocationUnknown
            else if(exact.discard()){output=null;allocationUnknown=false;true}else false
        }
        val exactOutput=try{store.allocate()}
        catch(e:VoiceOutputAllocationProblem){allocationUnknown=!e.cleanupConfirmed;throw e}
        output=exactOutput;allocationUnknown=false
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
        r.setOutputFile(exactOutput.borrowDescriptor());r.setMaxDuration(120000);r.setMaxFileSize(10L*1024*1024)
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
        val ownedOutput=checkNotNull(output);val r=checkNotNull(recorder)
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
        exact.setDataSource(ownedOutput.borrowDescriptor())
        check(exact.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)=="yes")
        return ownedOutput.readCompleted()
    }
    override fun cleanup():Boolean {
        main();active=false
        return ledger.clean()
    }
}
