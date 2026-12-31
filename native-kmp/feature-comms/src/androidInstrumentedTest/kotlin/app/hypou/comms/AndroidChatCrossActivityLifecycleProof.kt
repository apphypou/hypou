package app.hypou.comms

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.provider.MediaStore
import android.util.Base64
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.SideEffect
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import java.io.ByteArrayInputStream
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.*
import org.junit.Test

/** Two explicitly addressed, opaque test APK Activities. No intent filters,
 * actual camera/gallery application, permission request, physical sensor or
 * additional permission. Both run in the same owned API35 test UID. */
class CaptureRegistryHostActivity:ComponentActivity()

private enum class ReturnKind { CAMERA, GALLERY }
private class PendingReturn(val kind:ReturnKind){
    val cameraUri=AtomicReference<Uri?>()
    val galleryUri=Uri.parse("content://synthetic.hypou.invalid/audio-"+UUID.randomUUID())
    val MIME=AtomicReference<List<String>?>()
    val instance=AtomicReference<SyntheticMediaReturnActivity?>()
    val resumed=CountDownLatch(1)
    val sent=AtomicBoolean(false)
}
private object SyntheticReturnSlot {
    val pending=AtomicReference<PendingReturn?>()
}
class SyntheticMediaReturnActivity:ComponentActivity(){
    private lateinit var exact:PendingReturn
    override fun onCreate(state:Bundle?){
        super.onCreate(state)
        check(packageName=="app.hypou.comms.kmp.test")
        check(intent.component?.className==SyntheticMediaReturnActivity::class.java.name)
        exact=checkNotNull(SyntheticReturnSlot.pending.get())
        check(exact.instance.compareAndSet(null,this))
        if(exact.kind==ReturnKind.CAMERA){
            check(intent.action==MediaStore.ACTION_IMAGE_CAPTURE)
            @Suppress("DEPRECATION")
            val given=checkNotNull(intent.getParcelableExtra<Uri>(MediaStore.EXTRA_OUTPUT))
            check(given==exact.cameraUri.get() && ChatCameraPaths.validUri(this,given))
            check(intent.clipData?.itemCount==1 && intent.clipData?.getItemAt(0)?.uri==given)
            val grantMask=Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            check((intent.flags and grantMask)==grantMask)
            check((intent.flags and (Intent.FLAG_GRANT_PREFIX_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION))==0)
        }else{
            check(intent.action==Intent.ACTION_OPEN_DOCUMENT && exact.MIME.get()==listOf("audio/*"))
        }
        // Opaque full Activity; the test explicitly finishes only after the
        // previous actual host has dispatched onStop. No system UI is opened.
        setContentView(FrameLayout(this).apply{setBackgroundColor(Color.BLACK)})
    }
    override fun onResume(){super.onResume();exact.resumed.countDown()}
    internal fun returnGenerated(){
        check(Looper.myLooper()===Looper.getMainLooper())
        check(SyntheticReturnSlot.pending.get()===exact && exact.instance.get()===this && exact.sent.compareAndSet(false,true))
        if(exact.kind==ReturnKind.CAMERA){
            val uri=checkNotNull(exact.cameraUri.get())
            val bitmap=Bitmap.createBitmap(2,2,Bitmap.Config.ARGB_8888)
            try{
                bitmap.eraseColor(0xff325588.toInt())
                checkNotNull(contentResolver.openOutputStream(uri,"w")).use{
                    check(bitmap.compress(Bitmap.CompressFormat.JPEG,90,it))
                }
            }finally{bitmap.recycle()}
            setResult(Activity.RESULT_OK,Intent())
        }else{
            // Opaque selection: no external provider or persistable grant.
            setResult(Activity.RESULT_OK,Intent().setData(exact.galleryUri))
        }
        finish()
    }
    internal fun abortWithoutContent(){setResult(Activity.RESULT_CANCELED);finish()}
    override fun onDestroy(){
        if(::exact.isInitialized)exact.instance.compareAndSet(this,null)
        super.onDestroy()
    }
}

private class ExplicitSyntheticTakePicture(private val p:PendingReturn):ActivityResultContract<Uri,Boolean>(){
    private val stock=ChatPhotoTakePicture()
    override fun createIntent(context:Context,input:Uri):Intent {
        check(p.kind==ReturnKind.CAMERA && p.cameraUri.compareAndSet(null,input))
        return stock.createIntent(context,input).setComponent(ComponentName(context,SyntheticMediaReturnActivity::class.java))
    }
    override fun parseResult(resultCode:Int,intent:Intent?):Boolean=stock.parseResult(resultCode,intent)
}
private class ExplicitSyntheticAudioDocument(private val p:PendingReturn):ActivityResultContract<Array<String>,Uri?>(){
    private val stock=ActivityResultContracts.OpenDocument()
    override fun createIntent(context:Context,input:Array<String>):Intent {
        check(p.kind==ReturnKind.GALLERY && input.toList()==listOf("audio/*"))
        check(p.MIME.compareAndSet(null,input.toList()))
        return stock.createIntent(context,input).setComponent(ComponentName(context,SyntheticMediaReturnActivity::class.java))
    }
    override fun parseResult(resultCode:Int,intent:Intent?):Uri?=stock.parseResult(resultCode,intent)
}

/** Real ActivityResultRegistry dispatch and real Activity lifecycle only.
 * The explicit synthetic contract cannot resolve to a real camera/picker.
 * Generated same-UID JPEG and silent AAC bytes; no user file, permission
 * dialog, real microphone, actual remote or external UID grant. */
class AndroidChatCrossActivityLifecycleProof {
    private val i=InstrumentationRegistry.getInstrumentation()
    private val owner="00000000-0000-4000-8000-000000000001"
    private fun owned(){
        assertEquals(35,Build.VERSION.SDK_INT)
        assertTrue(Build.HARDWARE in setOf("ranchu","goldfish"))
        assertEquals("app.hypou.comms.kmp.test",i.context.packageName)
        assertEquals("app.hypou.comms.kmp.test",i.targetContext.packageName)
    }
    private suspend fun <T> main(block:suspend ()->T):T=withContext(Dispatchers.Main.immediate){block()}
    private suspend fun awaitMain(block:()->Boolean){
        repeat(120){if(main{block()})return;delay(50)}
        assertTrue("Exact Activity lifecycle/result did not arrive",main{block()})
    }
    private fun awaitStop(p:PendingReturn,stopped:CountDownLatch){
        assertTrue("Synthetic explicit Activity did not resume",p.resumed.await(8,TimeUnit.SECONDS))
        assertTrue("Actual old host did not dispatch onStop",stopped.await(8,TimeUnit.SECONDS))
    }
    private suspend fun finishSynthetic(p:PendingReturn){
        main{checkNotNull(p.instance.get()).returnGenerated()}
    }
    private fun discardSyntheticOnMain(p:PendingReturn){
        check(Looper.myLooper()===Looper.getMainLooper())
        p.instance.get()?.abortWithoutContent()
    }
    private fun assertEmptyCamera(activity:Activity){
        val root=File(activity.cacheDir.canonicalFile,ChatCameraPaths.DIRECTORY)
        assertTrue(root.canonicalFile==root.absoluteFile && (!root.exists() || root.isDirectory && root.list()?.isEmpty()==true))
    }

    @Test fun defaultOffCompositionNeverSuppliesNativeActivityCaptureHost(){
        owned()
        ActivityScenario.launch(CaptureRegistryHostActivity::class.java).use{scenario->
            val observed=AtomicReference<Boolean?>()
            val ready=CountDownLatch(1)
            scenario.onActivity{a->
                assertNull(createAndroidChatCaptureHost(a,owner,false))
                assertNull(createAndroidChatCaptureHost(a,"invalid-owner",true))
                a.setContent{
                    AndroidChatCaptureHost(owner){
                        val configured=LocalChatCaptureHost.current!=null
                        SideEffect{observed.set(configured);ready.countDown()}
                    }
                }
            }
            assertTrue(ready.await(8,TimeUnit.SECONDS));assertEquals(false,observed.get())
            assertNull(SyntheticReturnSlot.pending.get())
        }
    }

    @Test fun realActivityStopAndCameraRegistryReturnRequireFreshHeadBeforeGeneratedJpegCanPublish(){
        owned()
        ActivityScenario.launch(CaptureRegistryHostActivity::class.java).use{scenario->
            val ref=AtomicReference<CaptureRegistryHostActivity>();scenario.onActivity{ref.set(it)};val a=checkNotNull(ref.get())
            val p=PendingReturn(ReturnKind.CAMERA);check(SyntheticReturnSlot.pending.compareAndSet(null,p))
            val current=AtomicBoolean(true);val visible=AtomicBoolean(true);val head=AtomicLong(1);val stopped=CountDownLatch(1)
            var coordinator:ChatCameraSelectionCoordinator?=null;var dispose:(()->Unit)?=null
            val published=AtomicInteger();val prepared=AtomicInteger()
            fun admission(id:Long=head.get(),old:ChatLocalAttachmentPermit?=null)=ChatCameraHeadAdmission(
                id,{head.get()==id && current.get()},old?:ChatLocalAttachmentPermit{head.get()==id && current.get()})
            val first=admission()
            try{runBlocking{
                main{
                    assertEmptyCamera(a)
                    val config=checkNotNull(createAndroidChatCaptureHost(a,owner,true,cameraContract=ExplicitSyntheticTakePicture(p)))
                    val store=ChatCameraOutputStore(a.applicationContext)
                    val gate=ChatCameraCaptureGate({current.get()},{android.os.SystemClock.elapsedRealtime()},store::allocate,30000)
                    val c=ChatCameraSelectionCoordinator(gate,config.cameraPort,{current.get()},{visible.get()},android.os.SystemClock::elapsedRealtime)
                    coordinator=c
                    dispose=config.lifecycle.bind({visible.set(false);c.background();stopped.countDown()},{current.set(false);c.close()})
                    assertTrue(c.begin(true,ChatCameraCaptureWitness({current.get()}){true},first))
                }
                awaitStop(p,stopped)
                assertFalse(visible.get())
                finishSynthetic(p)
                awaitMain{a.lifecycle.currentState==Lifecycle.State.RESUMED && coordinator?.view?.value?.phase==ChatCameraSelectionPhase.RETURNED}
                val c=checkNotNull(coordinator)
                suspend fun accept(h:ChatCameraHeadAdmission)=main{
                    c.prepareAndPublish(h,{uri,permit,local->
                        prepared.incrementAndGet()
                        prepareChatAttachmentFromUri(a.applicationContext,uri,permit,local)
                    }){bytes->
                        try{
                            assertTrue(bytes.size in 4..65536)
                            assertEquals(0xff,bytes[0].toInt() and 255)
                            assertEquals(0xd8,bytes[1].toInt() and 255)
                            assertEmptyCamera(a)
                            published.incrementAndGet();true
                        }finally{bytes.fill(0)}
                    }
                }
                assertFalse(accept(first));visible.set(true);assertFalse(accept(first))
                head.set(2);assertFalse(accept(admission(old=first.local)))
                assertEquals(0,prepared.get());assertEquals(0,published.get())
                assertTrue(accept(admission()))
                assertEquals(1,prepared.get());assertEquals(1,published.get())
                assertEmptyCamera(a)
            }}finally{
                var released=false
                try{
                    runBlocking{
                        try{main{try{discardSyntheticOnMain(p)}finally{coordinator?.let{assertTrue(it.close())}}}}
                        finally{
                            try{awaitMain{p.instance.get()==null}}
                            finally{main{dispose?.invoke()}}
                        }
                    }
                    released=true
                }finally{
                    // Unknown cleanup keeps this exact test slot occupied;
                    // another attempt cannot inherit a late Activity.
                    if(released)check(SyntheticReturnSlot.pending.compareAndSet(p,null))
                }
            }
        }
    }

    private fun silentAudio():ByteArray{
        val b=Base64.decode("AAAAHGZ0eXBpc29tAAACAGlzb21pc28ybXA0MQAAAAhmcmVlAAABaG1kYXQBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHAAADDm1vb3YAAABsbXZoZAAAAAAAAAAAAAAAAAAAA+gAAAfQAAEAAAEAAAAAAAAAAAAAAAABAAAAAAAAAAAAAAAAAAAAAQAAAAAAAAAAAAAAAAAAQAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAIAAAI5dHJhawAAAFx0a2hkAAAAAwAAAAAAAAAAAAAAAQAAAAAAAAfQAAAAAAAAAAAAAAABAQAAAAABAAAAAAAAAAAAAAAAAAAAAQAAAAAAAAAAAAAAAAAAQAAAAAAAAAAAAAAAAAAAJGVkdHMAAAAcZWxzdAAAAAAAAAABAAAH0AAABAAAAQAAAAABsW1kaWEAAAAgbWRoZAAAAAAAAAAAAAAAAAAArEQAAVyIVcQAAAAAAC1oZGxyAAAAAAAAAABzb3VuAAAAAAAAAAAAAAAAU291bmRIYW5kbGVyAAAAAVxtaW5mAAAAEHNtaGQAAAAAAAAAAAAAACRkaW5mAAAAHGRyZWYAAAAAAAAAAQAAAAx1cmwgAAAAAQAAASBzdGJsAAAAfnN0c2QAAAAAAAAAAQAAAG5tcDRhAAAAAAAAAAEAAAAAAAAAAAABABAAAAAArEQAAAAAADZlc2RzAAAAAAOAgIAlAAEABICAgBdAFQAAAAAAfQAAAAVvBYCAgAUSCFblAAaAgIABAgAAABRidHJ0AAAAAAAAfQAAAAVvAAAAIHN0dHMAAAAAAAAAAgAAAFcAAAQAAAAAAQAAAIgAAAAcc3RzYwAAAAAAAAABAAAAAQAAAFgAAAABAAAAFHN0c3oAAAAAAAAABAAAAFgAAAAUc3RjbwAAAAAAAAABAAAALAAAABpzZ3BkAQAAAHJvbGwAAAACAAAAAf//AAAAHHNiZ3AAAAAAcm9sbAAAAAEAAABYAAAAAQAAAGF1ZHRhAAAAWW1ldGEAAAAAAAAAIWhkbHIAAAAAAAAAAG1kaXJhcHBsAAAAAAAAAAAAAAAALGlsc3QAAAAkqXRvbwAAABxkYXRhAAAAAQAAAABMYXZmNjEuNy4xMDM=",Base64.NO_WRAP)
        assertEquals("9d3a6229a3118151b38aa5b88933f2b44bbad3f4621d9eff746ddf543769c7e9",
            MessageDigest.getInstance("SHA-256").digest(b).joinToString(""){"%02x".format(it)})
        return b
    }

    @Test fun realGalleryResultDeliveredAcrossActivityStopThenFreshHeadAdmitsOnlyGeneratedSilentAudio(){
        exerciseGallery(retirePending=false)
    }
    @Test fun retiredRealGalleryResultOnlyCompletesExactOldRegistrationWithoutReadingAudio(){
        exerciseGallery(retirePending=true)
    }
    private fun exerciseGallery(retirePending:Boolean){
        owned()
        ActivityScenario.launch(CaptureRegistryHostActivity::class.java).use{scenario->
            val ref=AtomicReference<CaptureRegistryHostActivity>();scenario.onActivity{ref.set(it)};val a=checkNotNull(ref.get())
            val p=PendingReturn(ReturnKind.GALLERY);check(SyntheticReturnSlot.pending.compareAndSet(null,p))
            val routeCurrent=AtomicBoolean(true);val visible=AtomicBoolean(true);val head=AtomicLong(1);val stopped=CountDownLatch(1)
            val received=AtomicInteger();val retired=AtomicInteger();val opens=AtomicInteger()
            val picker=ChatAttachmentPickerGate<Uri>{routeCurrent.get()}
            var exchange:ChatGallerySelectionExchange?=null;var dispose:(()->Unit)?=null
            try{runBlocking{
                main{
                    val config=checkNotNull(createAndroidChatCaptureHost(a,owner,true,galleryContract=ExplicitSyntheticAudioDocument(p)))
                    val id=checkNotNull(picker.begin(true));assertTrue(picker.claimLaunch(id,true))
                    val g=ChatGallerySelectionExchange(checkNotNull(config.galleryPort),{routeCurrent.get() && picker.view.request==id},{
                        assertEquals(p.galleryUri,it);assertTrue(picker.receive(id,it));received.incrementAndGet()
                    },{retired.incrementAndGet();picker.retire()})
                    exchange=g
                    dispose=config.lifecycle.bind({visible.set(false);stopped.countDown()},{routeCurrent.set(false);picker.retire()})
                    assertTrue(g.begin(ChatAttachmentChoice.AUDIO))
                }
                awaitStop(p,stopped);assertFalse(visible.get())
                val g=checkNotNull(exchange)
                if(retirePending)main{routeCurrent.set(false);picker.retire();assertFalse(g.cleanup())}
                else main{assertNull(picker.take(false))}
                finishSynthetic(p)
                awaitMain{a.lifecycle.currentState==Lifecycle.State.RESUMED && received.get()+retired.get()==1}
                if(retirePending){
                    main{assertTrue(g.cleanup());assertNull(picker.take(true))}
                    assertEquals(0,received.get());assertEquals(1,retired.get());assertEquals(0,opens.get())
                }else{
                    assertEquals(1,received.get());assertEquals(0,retired.get())
                    main{assertTrue(g.cleanup());assertNull(picker.take(false))}
                    assertEquals(0,opens.get())
                    visible.set(true);head.set(2)
                    val uri=main{checkNotNull(picker.take(visible.get() && head.get()==2L))}
                    assertEquals(p.galleryUri,uri)
                    val audio=silentAudio()
                    try{
                        val prepared=prepareChatAttachmentLocal(uri.scheme=="content",
                            {routeCurrent.get() && visible.get() && head.get()==2L},{routeCurrent.get()},
                            object:ChatAttachmentPrepareInput {
                                override fun declaredMime()="audio/mp4"
                                override fun open():ByteArrayInputStream{opens.incrementAndGet();return ByteArrayInputStream(audio)}
                            },
                            object:ChatAttachmentPrepareTransform{
                                override suspend fun image(bytes:ByteArray,current:suspend ()->Unit):ByteArray=error("No image decoder")
                                override suspend fun av(bytes:ByteArray,declared:String,current:suspend ()->Unit){
                                    current()
                                    val source=AndroidChatAttachmentMetadataSource(ChatAttachmentMetadataBytes(bytes,declared){routeCurrent.get() && visible.get() && head.get()==2L})
                                    val metadata=MediaMetadataRetriever()
                                    try{
                                        metadata.setDataSource(source)
                                        check(metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)=="yes")
                                        check(metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO)!="yes")
                                        source.requireCurrent();current()
                                    }finally{try{metadata.release()}finally{source.close()}}
                                }
                            },expectedMimePrefix="audio/")
                        try{assertEquals("audio/mp4",prepared.first);assertArrayEquals(audio,prepared.second)}
                        finally{prepared.second.fill(0)}
                    }finally{audio.fill(0)}
                    assertEquals(1,opens.get())
                }
            }}finally{
                var released=false
                try{
                    runBlocking{
                        try{
                            main{
                                routeCurrent.set(false);picker.retire()
                                if(exchange?.cleanup()==false)discardSyntheticOnMain(p)
                            }
                            exchange?.let{g->awaitMain{g.cleanup()}}
                        }finally{
                            try{main{try{dispose?.invoke()}finally{discardSyntheticOnMain(p)}}}
                            finally{awaitMain{p.instance.get()==null}}
                        }
                    }
                    released=true
                }finally{
                    // Do not clear an unknown registry/old Activity receipt,
                    // even after a failed test. No forced replay or bypass.
                    if(released)check(SyntheticReturnSlot.pending.compareAndSet(p,null))
                }
            }
        }
    }
}
