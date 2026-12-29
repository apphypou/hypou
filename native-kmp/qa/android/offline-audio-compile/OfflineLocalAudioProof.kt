package app.hypou.nativepreview

import android.Manifest
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaPlayer
import android.os.Build
import android.os.SystemClock
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Test
import org.junit.runner.RunWith

/**
 * OPTIONAL isolated platform-only proof; not ordinary connectedAndroidTest inventory.
 * No microphone, provider, network, user audio, music, signed media or real account.
 * No host-audio access. Outer caller must prove fresh disposable API35, exact APKs,
 * OFF manifest/flags, no host input, private audio sink and verified cleanup.
 * Playback timeline is evidence of platform API progress, not audible output.
 */
@RunWith(AndroidJUnit4::class)
class OfflineLocalAudioProof {
    private val instrumentation get()=InstrumentationRegistry.getInstrumentation()
    private val target get()=instrumentation.targetContext
    private val rate=16000
    private val samples=64000
    private val expectedWav="f751fd7094be088dc785125e4a1a0222a17c2bd20469aa31728ca5e515ed5809"
    private fun gate() {
        val args=InstrumentationRegistry.getArguments()
        check(args.getString("hypouOfflineAudioGate")=="local-audio-platform-v1")
        check(Build.VERSION.SDK_INT==35 && target.packageName=="app.hypou.nativepreview")
        check(BuildConfig.DEBUG && !BuildConfig.HYPOU_STAGING_ENABLED &&
            BuildConfig.HYPOU_STAGING_HOST=="" && BuildConfig.HYPOU_STAGING_KEY=="" &&
            !BuildConfig.HYPOU_ANDROID_GOOGLE_ENABLED && !BuildConfig.HYPOU_ANDROID_PREVIEW_LINKS)
        for(field in listOf("HYPOU_ANDROID_VOICE_SDK","HYPOU_ANDROID_VOICE_ENABLED",
            "HYPOU_ANDROID_FCM_SDK","HYPOU_ANDROID_FCM_ENABLED")){
            val f=try{BuildConfig::class.java.getField(field)}catch(_:NoSuchFieldException){continue}
            check(!f.getBoolean(null))
        }
        check(target.checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_DENIED)
    }
    private fun digest(bytes:ByteArray)=MessageDigest.getInstance("SHA-256").digest(bytes)
        .joinToString(""){"%02x".format(it.toInt() and 255)}
    private fun wave():ByteArray {
        // Exact original 4s all-zero mono PCM16 at 16kHz; no samples acquired externally.
        val b=ByteBuffer.allocate(44+samples*2).order(ByteOrder.LITTLE_ENDIAN)
        b.put("RIFF".toByteArray(Charsets.US_ASCII));b.putInt(b.capacity()-8)
        b.put("WAVEfmt ".toByteArray(Charsets.US_ASCII));b.putInt(16)
        b.putShort(1);b.putShort(1);b.putInt(rate);b.putInt(rate*2)
        b.putShort(2);b.putShort(16);b.put("data".toByteArray(Charsets.US_ASCII));b.putInt(samples*2)
        check(b.position()==44)
        return b.array().also{check(it.size==128044 && digest(it)==expectedWav)}
    }
    private fun <T> withPrivateFixture(suffix:String,build:(File)->Unit,action:(File)->T):T {
        check(suffix in listOf(".wav",".m4a"))
        val root=target.noBackupFilesDir.canonicalFile
        val file=File.createTempFile("offline-local-audio-",suffix,root)
        try {
            check(file.canonicalFile.parentFile==root)
            build(file)
            val st=Os.lstat(file.absolutePath)
            check(OsConstants.S_ISREG(st.st_mode) && st.st_uid==android.os.Process.myUid() &&
                st.st_nlink==1L && st.st_size in 1L..524288L && (st.st_mode and 0x12)==0)
            return action(file)
        }finally{
            check(file.delete())
            try{Os.lstat(file.absolutePath);error("Fixture remains")}
            catch(e:ErrnoException){check(e.errno==OsConstants.ENOENT)}
        }
    }
    private fun encodeAac(file:File) {
        // Original all-zero PCM16, same sample count. Actual Android AAC-LC hardware/
        // software encoder selected by platform; no specific implementation claimed.
        val format=MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC,rate,1).apply{
            setInteger(MediaFormat.KEY_AAC_PROFILE,MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE,32000)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE,2048)
            setInteger(MediaFormat.KEY_PCM_ENCODING,android.media.AudioFormat.ENCODING_PCM_16BIT)
        }
        val encoder=MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        var muxer:MediaMuxer?=null
        var codecStarted=false;var muxStarted=false
        try {
            encoder.configure(format,null,null,MediaCodec.CONFIGURE_FLAG_ENCODE)
            val output=MediaMuxer(file.absolutePath,MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            muxer=output
            encoder.start();codecStarted=true
            val info=MediaCodec.BufferInfo()
            var cursor=0;var inputEos=false;var outputEos=false;var track=-1
            var previous=-1L;var frames=0;var encoded=0
            val silence=ByteArray(2048)
            val deadline=SystemClock.elapsedRealtime()+20000L
            while(!outputEos){
                check(SystemClock.elapsedRealtime()<deadline)
                if(!inputEos){
                    val index=encoder.dequeueInputBuffer(10000)
                    if(index>=0){
                        val input=checkNotNull(encoder.getInputBuffer(index));input.clear()
                        val pts=cursor*1000000L/rate
                        if(cursor==samples){
                            encoder.queueInputBuffer(index,0,0,pts,MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputEos=true
                        }else{
                            val n=minOf(1024,samples-cursor,input.remaining()/2);check(n>0)
                            input.put(silence,0,n*2)
                            encoder.queueInputBuffer(index,0,n*2,pts,0);cursor+=n
                        }
                    }else check(index==MediaCodec.INFO_TRY_AGAIN_LATER)
                }
                when(val index=encoder.dequeueOutputBuffer(info,10000)){
                    MediaCodec.INFO_TRY_AGAIN_LATER -> Unit
                    MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        check(!muxStarted && track<0)
                        val actual=encoder.outputFormat
                        check(actual.getString(MediaFormat.KEY_MIME)==MediaFormat.MIMETYPE_AUDIO_AAC &&
                            actual.getInteger(MediaFormat.KEY_SAMPLE_RATE)==rate &&
                            actual.getInteger(MediaFormat.KEY_CHANNEL_COUNT)==1)
                        track=output.addTrack(actual);output.start();muxStarted=true
                    }
                    else -> {
                        check(index>=0)
                        try{
                            if(info.size>0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG==0){
                                check(muxStarted && track>=0 && info.offset>=0 && info.size<=65536)
                                check(info.presentationTimeUs>=0 && info.presentationTimeUs>previous)
                                val bytes=checkNotNull(encoder.getOutputBuffer(index))
                                check(info.offset+info.size<=bytes.capacity())
                                bytes.position(info.offset);bytes.limit(info.offset+info.size)
                                output.writeSampleData(track,bytes,info)
                                previous=info.presentationTimeUs;frames++;encoded+=info.size
                                check(frames<=256 && encoded<=262144)
                            }
                            outputEos=info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM!=0
                        }finally{encoder.releaseOutputBuffer(index,false)}
                    }
                }
            }
            check(inputEos && cursor==samples && muxStarted && frames in 30..256 && encoded>0)
            output.stop();muxStarted=false
            encoder.stop();codecStarted=false
        }finally{
            try{if(muxStarted)muxer?.stop()}finally{
                try{muxer?.release()}finally{
                    try{if(codecStarted)encoder.stop()}finally{encoder.release()}
                }
            }
        }
    }
    private fun inspect(file:File,mime:String) {
        val extractor=MediaExtractor()
        try{
            FileInputStream(file).use{extractor.setDataSource(it.fd,0,file.length())}
            check(extractor.trackCount==1)
            val f=extractor.getTrackFormat(0)
            check(f.getString(MediaFormat.KEY_MIME)==mime &&
                f.getInteger(MediaFormat.KEY_SAMPLE_RATE)==rate && f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)==1)
            check(f.getLong(MediaFormat.KEY_DURATION) in 3800000L..4300000L)
            extractor.selectTrack(0)
            val data=ByteBuffer.allocate(65536)
            var n=0;var previous=-1L
            while(true){
                data.clear()
                val size=extractor.readSampleData(data,0)
                if(size<0)break
                check(size in 1..65536 && extractor.sampleTime>=0 && extractor.sampleTime>=previous)
                if(mime==MediaFormat.MIMETYPE_AUDIO_RAW){
                    for(i in 0 until size)check(data.get(i)==0.toByte())
                }
                previous=extractor.sampleTime;n++;check(n<=1024)
                if(!extractor.advance())break
            }
            check(n>0)
        }finally{extractor.release()}
    }
    private fun <T> main(block:()->T):T {
        var result:Result<T>?=null
        instrumentation.runOnMainSync{result=runCatching(block)}
        return checkNotNull(result).getOrThrow()
    }
    private fun await(condition:()->Boolean){
        val deadline=SystemClock.elapsedRealtime()+8000L
        do{if(condition())return;SystemClock.sleep(25)}while(SystemClock.elapsedRealtime()<deadline)
        error("Actual platform playback state did not reach expected state")
    }
    private fun provePlayback(file:File,completeNaturally:Boolean){
        val error=AtomicInteger(0);val prepared=CountDownLatch(1);val completed=CountDownLatch(1)
        val player=main{MediaPlayer()}
        try {
            main{
                player.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                player.setOnErrorListener{_,what,extra->error.compareAndSet(0,if(what!=0)what else if(extra!=0)extra else -1)
                    prepared.countDown();completed.countDown();true}
                player.setOnPreparedListener{prepared.countDown()}
                player.setOnCompletionListener{completed.countDown()}
                FileInputStream(file).use{player.setDataSource(it.fd,0,file.length())}
                player.prepareAsync()
            }
            check(prepared.await(10,TimeUnit.SECONDS) && error.get()==0)
            main{check(player.duration in 3800..4300 && !player.isPlaying);player.setVolume(0f,0f);player.start()}
            await{check(error.get()==0);main{player.isPlaying && player.currentPosition>=150}}
            if(completeNaturally){
                check(completed.await(10,TimeUnit.SECONDS) && error.get()==0)
                main{check(!player.isPlaying && player.currentPosition>=3500);player.stop();check(!player.isPlaying)}
            }else{
                main{player.pause()}
                await{check(error.get()==0);main{!player.isPlaying}}
                // Bounded pause stability then resume. No fake clock or fake player.
                val paused=main{player.currentPosition}
                SystemClock.sleep(200)
                check(kotlin.math.abs(main{player.currentPosition}-paused)<=120)
                main{player.start()}
                await{check(error.get()==0);main{player.isPlaying && player.currentPosition>paused+100}}
                main{player.stop();check(!player.isPlaying)}
                SystemClock.sleep(100)
                check(error.get()==0 && completed.count==1L)
            }
        }finally{
            main{player.setOnPreparedListener(null);player.setOnCompletionListener(null);player.setOnErrorListener(null);player.release()}
        }
        check(target.checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_DENIED)
    }
    @Test(timeout=120000L)
    fun originalPcmWavActualPlatformPauseResumeStopAndRelease(){
        gate()
        withPrivateFixture(".wav",{it.writeBytes(wave())}){file->
            inspect(file,MediaFormat.MIMETYPE_AUDIO_RAW)
            provePlayback(file,false)
        }
    }
    @Test(timeout=120000L)
    fun originalSilenceEncodedAacMp4ActualPlatformCompletionAndRelease(){
        gate()
        withPrivateFixture(".m4a",::encodeAac){file->
            inspect(file,MediaFormat.MIMETYPE_AUDIO_AAC)
            provePlayback(file,true)
        }
    }
}
