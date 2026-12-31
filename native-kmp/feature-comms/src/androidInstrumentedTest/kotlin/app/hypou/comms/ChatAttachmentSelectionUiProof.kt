package app.hypou.comms

import android.net.Uri
import android.content.Context
import android.graphics.Bitmap
import android.provider.MediaStore
import java.io.File
import android.os.Looper
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.InputStream
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Isolated UI: the selection fixture never launches an external Activity or
 * touches a ContentResolver, URI provider, decoder, network or real account.
 * Actual FilePicker, local prepare core and explicit attachment action run. */
@RunWith(AndroidJUnit4::class)
class ChatAttachmentSelectionUiProof {
    @get:Rule val ui=createComposeRule()
    private val fixture=CommsFixture()
    private val firstOwner=fixture.account
    private val otherOwner="22222222-2222-4222-8222-222222222222"
    private val uri=Uri.parse("content://synthetic.hypou.invalid/attachment")
    private val raw=byteArrayOf(1,2,3,4)
    private val jpeg=byteArrayOf(9,8,7,6)

    private class Route(val owner:String){
        var enabled by mutableStateOf(true)
        var visible by mutableStateOf(true)
        var head by mutableStateOf<Long?>(1L)
            private set
        private val headWitness=AtomicReference<Long?>(1L)
        val current=AtomicBoolean(true)
        val credential=AtomicBoolean(true)
        fun replaceHead(value:Long?){headWitness.set(value);head=value}
        fun writeLease():(()->Boolean)? {
            val captured=head ?:return null
            return if(enabled && visible && current.get() && headWitness.get()==captured)
                ({current.get() && headWitness.get()==captured}) else null
        }
        fun readLease():(()->Boolean)? =
            if(current.get())({current.get()}) else null
    }
    private inner class Selection(
        val declared:String="image/png",
        private val holdImage:Boolean=false,
        private val readHook:()->Unit={}
    ):ChatAttachmentSelectionFixture,ChatAttachmentPrepareInput,ChatAttachmentPrepareTransform {
        val launches=AtomicInteger();val mimeCalls=AtomicInteger();val opens=AtomicInteger()
        val requestedTypes=AtomicReference<List<String>?>()
        val reads=AtomicInteger();val closes=AtomicInteger();val transforms=AtomicInteger()
        val scratch=AtomicReference<ByteArray?>();val borrowed=AtomicReference<ByteArray?>()
        val encoded=AtomicReference<ByteArray?>();val transformStarted=AtomicBoolean()
        val release=CompletableDeferred<Unit>()
        private val callbacks=mutableListOf<(Uri?)->Unit>()
        override fun launch(generation:Long,deliver:(Uri?)->Unit){
            check(Looper.myLooper()===Looper.getMainLooper() && generation>0L)
            callbacks+=deliver;launches.incrementAndGet()
        }
        override fun launch(generation:Long,mimeTypes:Array<String>,deliver:(Uri?)->Unit){
            requestedTypes.set(mimeTypes.toList());launch(generation,deliver)
        }
        fun respond(which:Int=0,value:Uri?=uri){
            check(Looper.myLooper()===Looper.getMainLooper())
            callbacks[which](value)
        }
        override fun input(uri:Uri):ChatAttachmentPrepareInput{check(uri==this@ChatAttachmentSelectionUiProof.uri);return this}
        override fun transform(uri:Uri):ChatAttachmentPrepareTransform{check(uri==this@ChatAttachmentSelectionUiProof.uri);return this}
        override fun declaredMime():String{mimeCalls.incrementAndGet();return declared}
        override fun open():InputStream {
            opens.incrementAndGet()
            return object:InputStream(){
                private var sent=false
                override fun read():Int=error("unexpected scalar read")
                override fun read(out:ByteArray,offset:Int,length:Int):Int{
                    reads.incrementAndGet();scratch.set(out)
                    if(sent)return -1
                    check(length>=raw.size)
                    raw.copyInto(out,offset);sent=true;readHook();return raw.size
                }
                override fun close(){closes.incrementAndGet()}
            }
        }
        override suspend fun image(bytes:ByteArray,current:suspend ()->Unit):ByteArray{
            transforms.incrementAndGet();borrowed.set(bytes);current()
            check(bytes.contentEquals(raw));val result=jpeg.copyOf();encoded.set(result)
            var transferred=false
            try{
                transformStarted.set(true)
                if(holdImage)release.await()
                current()
                transferred=true
                return result
            }finally{if(!transferred)result.fill(0)}
        }
        override suspend fun av(bytes:ByteArray,declared:String,current:suspend ()->Unit){
            transforms.incrementAndGet();borrowed.set(bytes);current()
            // Real bounded byte reader, no native codec.
            ChatAttachmentMetadataBytes(bytes,declared){true}.use{r->
                val out=ByteArray(raw.size)
                try{check(r.read(0,out,0,out.size)==raw.size && out.contentEquals(raw))}
                finally{out.fill(0)}
            }
            current()
        }
    }
    private inner class Files(private val ambiguous:Boolean=false,private val holdUpload:Boolean=false,private val afterHeldUpload:()->Unit={},private val actualCameraJpeg:Boolean=false):AndroidChatFiles{
        val uploadBorrow=AtomicReference<ByteArray?>();val uploadEntered=AtomicBoolean();val releaseUpload=CompletableDeferred<Unit>()
        val uploads=AtomicInteger();val posts=AtomicInteger();val reads=AtomicInteger();val refreshes=AtomicInteger()
        val attempted=AtomicReference<SelectedChatFile?>();val receipt=AtomicReference<CommsMessage?>()
        override suspend fun uploadMedia(f:SelectedChatFile,bytes:ByteArray){
            if(actualCameraJpeg){check(f.mime=="image/jpeg" && bytes.size in 4..65536 && bytes[0]==0xff.toByte() && bytes[1]==0xd8.toByte())}
            else check(bytes.contentEquals(if(f.mime=="image/jpeg")jpeg else raw))
            check(attempted.compareAndSet(null,f));uploads.incrementAndGet()
            if(holdUpload){
                uploadBorrow.set(bytes);uploadEntered.set(true)
                // In-flight blocking I/O may outlive coroutine cancellation until
                // it relinquishes the borrowed bytes. No network or real file.
                withContext(NonCancellable){releaseUpload.await();check(bytes.contentEquals(if(f.mime=="image/jpeg")jpeg else raw));afterHeldUpload()}
            }
        }
        private fun ack(f:SelectedChatFile)=CommsMessage(
            "00000000-0000-4000-8000-000000000090",f.thread,f.owner,"2026-01-01T00:00:00Z",
            "Anexo",f.kind,false,if(f.usesRpcRequestId)f.id else null,f.reference)
        override suspend fun sendMedia(f:SelectedChatFile):CommsMessage{
            check(attempted.get()==f);posts.incrementAndGet()
            if(ambiguous)error("synthetic uncertain receipt")
            return ack(f)
        }
        override suspend fun mediaReceipt(f:SelectedChatFile):CommsMessage?{
            check(attempted.get()==f);reads.incrementAndGet();return receipt.get()
        }
        fun makeReceipt(){receipt.set(ack(checkNotNull(attempted.get())))}
        override suspend fun playback(m:CommsMessage):String=error("not used")
        override suspend fun deleteMine(m:CommsMessage)=error("not used")
    }
    private class CameraRig:ChatCameraLaunchPort,ChatCameraUiLifecycle {
        private lateinit var app:Context
        data class Result(val callback:(Boolean)->Unit,var uri:Uri?=null,var cancelled:Boolean=false)
        private val results=mutableListOf<Result>()
        private var onStop:(()->Unit)?=null
        private var onDestroy:(()->Unit)?=null
        val launches=AtomicInteger()
        fun attach(context:Context){app=context.applicationContext}
        override fun register(key:String,callback:(Boolean)->Unit):ChatCameraLaunchRegistration{
            check(key.startsWith("hypou-camera-v1-"))
            val entry=Result(callback);results+=entry
            return object:ChatCameraLaunchRegistration{
                override fun launch(uri:Uri){
                    check(!entry.cancelled && entry.uri==null && ChatCameraPaths.validUri(app,uri))
                    val intent=ChatPhotoTakePicture().createIntent(app,uri)
                    check(intent.action==MediaStore.ACTION_IMAGE_CAPTURE && intent.clipData?.itemCount==1)
                    entry.uri=uri;launches.incrementAndGet()
                }
                override fun unregister(){entry.cancelled=true}
            }
        }
        override fun bind(onStop:()->Unit,onDestroy:()->Unit):()->Unit {
            check(this.onStop==null && this.onDestroy==null)
            this.onStop=onStop;this.onDestroy=onDestroy
            return {if(this.onStop===onStop)this.onStop=null;if(this.onDestroy===onDestroy)this.onDestroy=null}
        }
        fun stop(){checkNotNull(onStop).invoke()}
        fun result(index:Int,ok:Boolean,write:Boolean=ok){
            val result=results[index]
            if(write){
                check(!result.cancelled)
                val bitmap=Bitmap.createBitmap(2,2,Bitmap.Config.ARGB_8888)
                try{
                    bitmap.eraseColor(0xff325588.toInt())
                    checkNotNull(app.contentResolver.openOutputStream(checkNotNull(result.uri),"w")).use{
                        check(bitmap.compress(Bitmap.CompressFormat.JPEG,90,it))
                    }
                }finally{bitmap.recycle()}
            }
            // Retain old callback deliberately to model a queued stale result.
            result.callback(ok)
        }
        fun removed(index:Int):Boolean {
            val uri=checkNotNull(results[index].uri)
            return !File(File(app.cacheDir,ChatCameraPaths.DIRECTORY),uri.pathSegments.last()).exists()
        }
    }

    @Composable private fun Screen(route:Route,selection:Selection,files:Files,camera:CameraRig?=null,
        boundVoice:(()->BoundVoicePort)?=null,useSyntheticGallery:Boolean=true,gallery:GalleryRig?=null,typedSheet:Boolean=false){
        key(route){
            val context=LocalContext.current
            val headValue=route.head
            val exactWrite=route.writeLease()
            val witness=remember(route){ChatCameraCaptureWitness({route.current.get()}){route.credential.get()}}
            val admission=remember(route,headValue){
                if(headValue==null || exactWrite==null)null else
                    ChatCameraHeadAdmission(headValue,exactWrite,ChatLocalAttachmentPermit{route.credential.get()})
            }
            val cameraConfig=camera?.let{
                it.attach(context)
                ChatCameraUiInput(it,it,witness,admission)
            }
            Column{
                FilePicker(context,fixture.thread,route.owner,files,route.enabled,route.visible,
                    writeLease=route::writeLease,readLease=route::readLease,authorityHead=route.head,
                    localPreparationLease={ChatLocalAttachmentPermit{route.credential.get()}},
                    pickerCurrent={route.current.get()},selectionFixture=selection.takeIf{useSyntheticGallery},cameraUi=cameraConfig,
                    boundVoiceFactory=boundVoice,galleryLaunchPort=gallery,typedAttachmentSheet=typedSheet){files.refreshes.incrementAndGet()}
            }
        }
    }
    private fun mount(route:Route,selection:Selection,files:Files){ui.setContent{Screen(route,selection,files)}}
    private fun choose(selection:Selection,expected:Int=1){
        ui.onNodeWithText("Anexar mídia").performClick()
        ui.waitUntil(5000){selection.launches.get()==expected}
    }
    private fun waitSend(){
        ui.waitUntil(5000){ui.onAllNodesWithText("Enviar anexo").fetchSemanticsNodes().isNotEmpty()}
        ui.onNodeWithText("Enviar anexo").assertIsDisplayed()
    }
    private fun noWrites(files:Files){
        assertEquals(0,files.uploads.get());assertEquals(0,files.posts.get());assertEquals(0,files.reads.get())
    }
    private fun zero(ref:AtomicReference<ByteArray?>)=ref.get()?.all{it==0.toByte()}==true

    @Test fun deferredOpaqueSelectionWaitsForFreshForegroundHeadAndOnlyExplicitSendWrites(){
        val route=Route(firstOwner);val s=Selection();val files=Files()
        mount(route,s,files);choose(s)
        ui.runOnIdle{route.visible=false;route.enabled=false;route.replaceHead(null);s.respond()}
        ui.onNodeWithText("Arquivo escolhido. Verifique a conversa para preparar.").assertExists()
        ui.runOnIdle{assertEquals(0,s.mimeCalls.get());assertEquals(0,s.opens.get());noWrites(files)}
        ui.runOnIdle{route.replaceHead(2L);route.visible=true;route.enabled=true}
        ui.waitUntil(5000){s.transforms.get()==1 && s.closes.get()==1}
        waitSend()
        ui.runOnIdle{
            assertEquals(1,s.mimeCalls.get());assertEquals(1,s.opens.get());assertTrue(zero(s.borrowed));noWrites(files)
        }
        ui.onNodeWithText("Enviar anexo").performClick()
        ui.onNodeWithText("Anexo enviado.").assertExists()
        ui.runOnIdle{
            assertEquals(1,files.uploads.get());assertEquals(1,files.posts.get());assertEquals(0,files.reads.get())
            assertEquals(1,files.refreshes.get());assertEquals("image/jpeg",files.attempted.get()?.mime)
            assertEquals(firstOwner,files.attempted.get()?.owner)
        }
    }

    @Test fun cancellationInvalidUriAndRemovedDeferredSelectionNeverOpenLocalInput(){
        val route=Route(firstOwner);val s=Selection();val files=Files()
        mount(route,s,files);choose(s)
        ui.runOnIdle{s.respond(value=null)}
        choose(s,2);ui.runOnIdle{s.respond(1,Uri.parse("file:///synthetic-attachment"))}
        choose(s,3)
        ui.runOnIdle{route.visible=false;route.enabled=false;route.replaceHead(null);s.respond(2)}
        ui.onNodeWithText("Remover seleção").performClick()
        ui.runOnIdle{route.visible=true;route.enabled=true;route.replaceHead(3L)}
        ui.onNodeWithText("Anexar mídia").assertExists()
        ui.onNodeWithText("Enviar anexo").assertDoesNotExist()
        ui.runOnIdle{assertEquals(0,s.mimeCalls.get());assertEquals(0,s.opens.get());noWrites(files)}
    }

    @Test fun oldOwnerCallbackCannotReturnSelectionToReplacementForm(){
        val old=Route(firstOwner);val fresh=Route(otherOwner);val a=Selection();val b=Selection();val f=Files();val g=Files()
        var showing by mutableStateOf(false)
        ui.setContent{if(showing)Screen(fresh,b,g) else Screen(old,a,f)}
        choose(a);ui.runOnIdle{old.current.set(false);showing=true};ui.waitForIdle()
        ui.runOnIdle{a.respond()}
        ui.onNodeWithText("Anexar mídia").assertExists()
        ui.onNodeWithText("Enviar anexo").assertDoesNotExist()
        ui.runOnIdle{
            assertEquals(0,a.mimeCalls.get());assertEquals(0,b.mimeCalls.get());noWrites(f);noWrites(g)
        }
    }

    @Test fun credentialRetirementDuringActualBoundedReadClosesAndCannotStageOrSend(){
        val route=Route(firstOwner);val s=Selection(readHook={route.credential.set(false)});val files=Files()
        mount(route,s,files);choose(s);ui.runOnIdle{s.respond()}
        ui.waitUntil(5000){s.closes.get()==1 && zero(s.scratch)}
        ui.onNodeWithText("Enviar anexo").assertDoesNotExist()
        ui.runOnIdle{assertEquals(1,s.opens.get());assertEquals(0,s.transforms.get());noWrites(files)}
    }

    @Test fun ownerDisposalDuringHeldImageTransformWipesUnpublishedBytesAndNeverRestoresSelection(){
        val old=Route(firstOwner);val fresh=Route(otherOwner);val a=Selection(holdImage=true);val b=Selection();val f=Files();val g=Files()
        var showing by mutableStateOf(false)
        ui.setContent{if(showing)Screen(fresh,b,g) else Screen(old,a,f)}
        choose(a);ui.runOnIdle{a.respond()}
        ui.waitUntil(5000){a.transformStarted.get()}
        ui.runOnIdle{old.current.set(false);showing=true};ui.waitForIdle()
        a.release.complete(Unit)
        ui.waitUntil(5000){zero(a.borrowed) && zero(a.encoded)}
        ui.onNodeWithText("Anexar mídia").assertExists()
        ui.onNodeWithText("Enviar anexo").assertDoesNotExist()
        ui.runOnIdle{assertEquals(1,a.closes.get());assertEquals(0,b.opens.get());noWrites(f);noWrites(g)}
    }

    @Test fun ambiguousSelectedVideoVerificationIsReadOnlyAndNeverPostsAgain(){
        val route=Route(firstOwner);val s=Selection("video/mp4");val files=Files(ambiguous=true)
        mount(route,s,files);choose(s);ui.runOnIdle{s.respond()}
        ui.waitUntil(5000){s.transforms.get()==1 && s.closes.get()==1}
        waitSend();ui.runOnIdle{noWrites(files)}
        ui.onNodeWithText("Enviar anexo").performClick()
        ui.onNodeWithText("Envio não confirmado.").assertExists()
        ui.runOnIdle{assertEquals(1,files.uploads.get());assertEquals(1,files.posts.get());assertEquals(0,files.reads.get())}
        ui.onNodeWithText("Verificar envio").performClick()
        ui.onNodeWithText("Aguardando confirmação. Não foi reenviado.").assertExists()
        ui.runOnIdle{assertEquals(1,files.uploads.get());assertEquals(1,files.posts.get());assertEquals(1,files.reads.get());files.makeReceipt()}
        ui.onNodeWithText("Verificar envio").performClick()
        ui.onNodeWithText("Anexo enviado.").assertExists()
        ui.runOnIdle{
            assertEquals(1,files.uploads.get());assertEquals(1,files.posts.get());assertEquals(2,files.reads.get())
            assertEquals(1,files.refreshes.get());assertEquals("video/mp4",files.attempted.get()?.mime)
            assertEquals(1,s.opens.get());assertEquals(1,s.closes.get())
        }
    }

    @Test fun removedDraftAndConfirmedSendWipeTheirExactOwnedPayloads(){
        val route=Route(firstOwner);val s=Selection();val files=Files()
        mount(route,s,files);choose(s);ui.runOnIdle{s.respond()};waitSend()
        val removed=checkNotNull(s.encoded.get())
        assertArrayEquals(jpeg,removed)
        ui.onNodeWithText("Remover anexo").performClick()
        ui.runOnIdle{assertTrue(removed.all{it==0.toByte()});noWrites(files)}
        choose(s,2);ui.runOnIdle{s.respond(1)};waitSend()
        val sent=checkNotNull(s.encoded.get())
        assertNotSame(removed,sent);assertArrayEquals(jpeg,sent)
        ui.onNodeWithText("Enviar anexo").performClick()
        ui.onNodeWithText("Anexo enviado.").assertExists()
        ui.runOnIdle{
            assertTrue(sent.all{it==0.toByte()})
            assertEquals(1,files.uploads.get());assertEquals(1,files.posts.get());assertEquals(1,files.refreshes.get())
        }
    }

    @Test fun disposalRetiresSelectedDraftButCannotWipeReplacement(){
        val old=Route(firstOwner);val fresh=Route(otherOwner);val a=Selection();val b=Selection();val f=Files();val g=Files()
        var showing by mutableStateOf(false)
        ui.setContent{if(showing)Screen(fresh,b,g) else Screen(old,a,f)}
        choose(a);ui.runOnIdle{a.respond()};waitSend()
        val retired=checkNotNull(a.encoded.get())
        assertArrayEquals(jpeg,retired)
        ui.runOnIdle{old.current.set(false);showing=true};ui.waitForIdle()
        assertTrue(retired.all{it==0.toByte()})
        choose(b);ui.runOnIdle{b.respond()};waitSend()
        val current=checkNotNull(b.encoded.get())
        assertArrayEquals(jpeg,current)
        ui.runOnIdle{assertTrue(retired.all{it==0.toByte()});noWrites(f);noWrites(g)}
    }

    @Test fun disposalDuringHeldUploadDefersWipeButNeverPublishesOldReceipt(){
        val old=Route(firstOwner);val fresh=Route(otherOwner);val a=Selection();val b=Selection();val f=Files(holdUpload=true);val g=Files()
        var showing by mutableStateOf(false)
        ui.setContent{if(showing)Screen(fresh,b,g) else Screen(old,a,f)}
        choose(a);ui.runOnIdle{a.respond()};waitSend()
        val retired=checkNotNull(a.encoded.get())
        ui.onNodeWithText("Enviar anexo").performClick()
        ui.waitUntil(5000){f.uploadEntered.get()}
        try{
            assertSame(retired,f.uploadBorrow.get())
            ui.runOnIdle{old.current.set(false);showing=true};ui.waitForIdle()
            assertArrayEquals(jpeg,retired)
            assertEquals(0,f.posts.get());assertEquals(0,f.refreshes.get())
            choose(b);ui.runOnIdle{b.respond()};waitSend()
            assertArrayEquals(jpeg,checkNotNull(b.encoded.get()))
        }finally{f.releaseUpload.complete(Unit)}
        ui.waitUntil(5000){retired.all{it==0.toByte()}}
        ui.runOnIdle{
            assertArrayEquals(jpeg,checkNotNull(b.encoded.get()))
            assertEquals(0,f.posts.get());assertEquals(0,f.refreshes.get());noWrites(g)
        }
        ui.onNodeWithText("Enviar anexo").assertExists()
        ui.onNodeWithText("Anexo enviado.").assertDoesNotExist()
    }

    @Test fun lateDeniedUploadFromDisposedFormDoesNotRefreshReplacement(){
        val old=Route(firstOwner);val fresh=Route(otherOwner);val a=Selection();val b=Selection();val f=Files(holdUpload=true,afterHeldUpload={throw ChatReadDenied()});val g=Files()
        var showing by mutableStateOf(false)
        ui.setContent{if(showing)Screen(fresh,b,g) else Screen(old,a,f)}
        choose(a);ui.runOnIdle{a.respond()};waitSend()
        val retired=checkNotNull(a.encoded.get())
        ui.onNodeWithText("Enviar anexo").performClick()
        ui.waitUntil(5000){f.uploadEntered.get()}
        try{
            assertSame(retired,f.uploadBorrow.get())
            ui.runOnIdle{old.current.set(false);showing=true};ui.waitForIdle()
            assertArrayEquals(jpeg,retired)
            assertEquals(0,f.posts.get());assertEquals(0,f.refreshes.get())
            choose(b);ui.runOnIdle{b.respond()};waitSend()
            assertArrayEquals(jpeg,checkNotNull(b.encoded.get()))
        }finally{f.releaseUpload.complete(Unit)}
        ui.waitUntil(5000){retired.all{it==0.toByte()}}
        ui.runOnIdle{
            assertArrayEquals(jpeg,checkNotNull(b.encoded.get()))
            assertEquals(0,f.posts.get());assertEquals(0,f.refreshes.get());noWrites(g)
        }
        ui.onNodeWithText("Enviar anexo").assertExists()
        ui.onNodeWithText("Anexo enviado.").assertDoesNotExist()
    }

    @Test fun configuredCameraStagesSameUidPhotoAfterExplicitGestureAndNewHead(){
        val route=Route(firstOwner);val s=Selection();val files=Files(actualCameraJpeg=true);val camera=CameraRig()
        ui.setContent{Screen(route,s,files,camera)}
        ui.onNodeWithText("Tirar foto").assertIsDisplayed()
        ui.onNodeWithText("Gravar áudio").assertDoesNotExist()
        ui.runOnIdle{assertEquals(0,camera.launches.get());noWrites(files)}
        ui.onNodeWithText("Tirar foto").performClick()
        ui.waitUntil(5000){camera.launches.get()==1}
        ui.onNodeWithText("Anexar mídia").assertIsNotEnabled()
        ui.runOnIdle{
            camera.stop()
            route.visible=false;route.enabled=false;route.replaceHead(null)
            camera.result(0,true)
        }
        ui.onNodeWithText("Enviar anexo").assertDoesNotExist()
        ui.runOnIdle{assertFalse(camera.removed(0));noWrites(files)}
        ui.runOnIdle{route.replaceHead(2L);route.visible=true;route.enabled=true}
        waitSend()
        ui.onNodeWithText("Foto selecionada. Nada foi enviado.").assertExists()
        ui.runOnIdle{assertTrue(camera.removed(0));noWrites(files);assertEquals(0,s.launches.get())}
        ui.onNodeWithText("Enviar anexo").performClick()
        ui.onNodeWithText("Anexo enviado.").assertExists()
        ui.runOnIdle{assertEquals(1,files.uploads.get());assertEquals(1,files.posts.get());assertEquals(1,files.refreshes.get())}
    }

    @Test fun configuredCameraAndGalleryClaimsExcludeEachOtherUntilExplicitCleanup(){
        val route=Route(firstOwner);val s=Selection();val files=Files();val camera=CameraRig()
        ui.setContent{Screen(route,s,files,camera)}
        choose(s)
        ui.onNodeWithText("Tirar foto").assertIsNotEnabled()
        ui.runOnIdle{s.respond(value=null)}
        ui.onNodeWithText("Tirar foto").assertIsEnabled().performClick()
        ui.waitUntil(5000){camera.launches.get()==1}
        ui.onNodeWithText("Anexar mídia").assertIsNotEnabled()
        ui.onNodeWithText("Cancelar captura").performClick()
        ui.onNodeWithText("Anexar mídia").assertIsEnabled()
        ui.runOnIdle{assertTrue(camera.removed(0));camera.result(0,false,false);noWrites(files)}
        ui.onNodeWithText("Enviar anexo").assertDoesNotExist()
        ui.onNodeWithText("Tirar foto").assertIsEnabled()
    }

    @Test fun replacedConfiguredCameraFormRetiresExactOutputAndCannotAdoptLateResult(){
        val old=Route(firstOwner);val fresh=Route(otherOwner);val a=Selection();val b=Selection();val f=Files();val g=Files()
        val oldCamera=CameraRig();val freshCamera=CameraRig()
        var showing by mutableStateOf(false)
        ui.setContent{if(showing)Screen(fresh,b,g,freshCamera) else Screen(old,a,f,oldCamera)}
        ui.onNodeWithText("Tirar foto").performClick()
        ui.waitUntil(5000){oldCamera.launches.get()==1}
        ui.runOnIdle{old.current.set(false);showing=true};ui.waitForIdle()
        ui.onNodeWithText("Tirar foto").assertIsEnabled()
        ui.runOnIdle{assertTrue(oldCamera.removed(0));oldCamera.result(0,true,false)}
        ui.onNodeWithText("Enviar anexo").assertDoesNotExist()
        ui.onNodeWithText("Tirar foto").performClick()
        ui.waitUntil(5000){freshCamera.launches.get()==1}
        ui.runOnIdle{oldCamera.result(0,true,false);noWrites(f);noWrites(g)}
        ui.onNodeWithText("Cancelar captura").performClick()
        ui.runOnIdle{assertTrue(freshCamera.removed(0))}
        ui.onNodeWithText("Enviar anexo").assertDoesNotExist()
    }

    @Test fun sharedConfiguredVoiceCameraGalleryUseOneExactAdmissionScope(){
        val route=Route(firstOwner);val s=Selection();val files=Files();val camera=CameraRig()
        val starts=AtomicInteger();val cleaned=AtomicInteger()
        val voice:()->BoundVoicePort={
            object:BoundVoicePort{
                override fun granted()=true
                override fun request(result:(Boolean)->Unit)=error("No permission Activity")
                override fun start(interrupted:()->Unit){starts.incrementAndGet()}
                override fun finish():ByteArray=error("Only cancel in this test")
                override fun cleanup():Boolean {cleaned.incrementAndGet();return true}
            }
        }
        ui.setContent{Screen(route,s,files,camera,voice)}
        ui.onNodeWithText("Gravar áudio").performClick()
        ui.waitUntil(5000){starts.get()==1}
        ui.onNodeWithText("Tirar foto").assertIsNotEnabled()
        ui.onNodeWithText("Anexar mídia").assertIsNotEnabled()
        ui.onNodeWithText("Cancelar gravação").performClick()
        ui.onNodeWithText("Tirar foto").assertIsEnabled()
        assertEquals(1,cleaned.get())
        ui.onNodeWithText("Tirar foto").performClick()
        ui.waitUntil(5000){camera.launches.get()==1}
        ui.onNodeWithText("Gravar áudio").assertIsNotEnabled()
        ui.onNodeWithText("Anexar mídia").assertIsNotEnabled()
        ui.onNodeWithText("Cancelar captura").performClick()
        ui.onNodeWithText("Gravar áudio").assertIsEnabled()
        choose(s)
        ui.onNodeWithText("Gravar áudio").assertIsNotEnabled()
        ui.onNodeWithText("Tirar foto").assertIsNotEnabled()
        ui.runOnIdle{s.respond(value=null);noWrites(files);assertTrue(camera.removed(0))}
    }

    @Test fun configuredFormWithoutSyntheticGalleryOrWithReplacedPortNeverLaunchesThem(){
        val route=Route(firstOwner);val s=Selection();val files=Files()
        val old=CameraRig();val replacement=CameraRig()
        var switch by mutableStateOf(false)
        ui.setContent{Screen(route,s,files,if(switch)replacement else old,useSyntheticGallery=false)}
        ui.onNodeWithText("Anexar mídia").assertIsNotEnabled()
        ui.onNodeWithText("Tirar foto").assertIsEnabled()
        ui.runOnIdle{switch=true};ui.waitForIdle()
        ui.onNodeWithText("Tirar foto").assertIsNotEnabled()
        ui.runOnIdle{assertEquals(0,old.launches.get());assertEquals(0,replacement.launches.get());noWrites(files)}
    }

    private class GalleryRig(private val throwing:Boolean=false):ChatGalleryLaunchPort {
        val launches=AtomicInteger()
        val unregisters=AtomicInteger()
        private lateinit var callback:(Uri?)->Unit
        override fun register(key:String,callback:(Uri?)->Unit):ChatGalleryLaunchRegistration{
            check(key.startsWith("hypou-gallery-v2-"));this.callback=callback
            return object:ChatGalleryLaunchRegistration{
                override fun launch(mimeTypes:Array<String>){
                    check(mimeTypes.contentEquals(arrayOf("image/*","video/*","audio/*")))
                    launches.incrementAndGet()
                    if(throwing)error("synthetic uncertain external launch")
                }
                override fun unregister(){unregisters.incrementAndGet()}
            }
        }
        fun returned(uri:Uri?){callback(uri)}
    }

    @Test fun retiredExternalGalleryHoldsSharedCaptureUntilExactLateResultThenNeverAdoptsIt(){
        val old=Route(firstOwner);val fresh=Route(otherOwner);val a=Selection();val b=Selection()
        val f=Files();val g=Files();val oldGallery=GalleryRig();val freshGallery=GalleryRig()
        val oldCamera=CameraRig();val freshCamera=CameraRig()
        var showing by mutableStateOf(false)
        ui.setContent{
            if(showing)Screen(fresh,b,g,freshCamera,useSyntheticGallery=false,gallery=freshGallery)
            else Screen(old,a,f,oldCamera,useSyntheticGallery=false,gallery=oldGallery)
        }
        ui.onNodeWithText("Anexar mídia").performClick()
        ui.waitUntil(5000){oldGallery.launches.get()==1}
        ui.runOnIdle{old.current.set(false);showing=true};ui.waitForIdle()
        ui.runOnIdle{assertEquals(0,oldGallery.unregisters.get())}
        ui.onNodeWithText("Tirar foto").performClick() // hard shared arbiter denies new form
        ui.runOnIdle{assertEquals(0,freshCamera.launches.get())}
        ui.runOnIdle{oldGallery.returned(Uri.parse("content://synthetic.hypou.invalid/stale"))}
        ui.runOnIdle{assertEquals(1,oldGallery.unregisters.get());noWrites(f);noWrites(g)}
        ui.onNodeWithText("Enviar anexo").assertDoesNotExist()
        ui.onNodeWithText("Tirar foto").performClick()
        ui.waitUntil(5000){freshCamera.launches.get()==1}
        ui.runOnIdle{oldGallery.returned(Uri.parse("content://synthetic.hypou.invalid/replay"));assertEquals(1,oldGallery.unregisters.get())}
        ui.onNodeWithText("Cancelar captura").performClick()
        ui.runOnIdle{assertTrue(freshCamera.removed(0));noWrites(f);noWrites(g)}
    }

    @Test fun returnedExternalGalleryCancellationReleasesExactClaimWithoutAnyContentRead(){
        val route=Route(firstOwner);val s=Selection();val files=Files();val camera=CameraRig();val gallery=GalleryRig()
        ui.setContent{Screen(route,s,files,camera,useSyntheticGallery=false,gallery=gallery)}
        ui.onNodeWithText("Anexar mídia").performClick()
        ui.waitUntil(5000){gallery.launches.get()==1}
        ui.onNodeWithText("Tirar foto").assertIsNotEnabled()
        ui.runOnIdle{gallery.returned(null)}
        ui.onNodeWithText("Tirar foto").assertIsEnabled()
        ui.runOnIdle{assertEquals(1,gallery.unregisters.get());assertEquals(0,s.opens.get());noWrites(files)}
        ui.onNodeWithText("Enviar anexo").assertDoesNotExist()
    }

    @Test fun throwingExternalGalleryLaunchRemainsHeldUntilExactResultNotListenerUnregister(){
        val route=Route(firstOwner);val s=Selection();val files=Files();val camera=CameraRig();val gallery=GalleryRig(throwing=true)
        ui.setContent{Screen(route,s,files,camera,useSyntheticGallery=false,gallery=gallery)}
        ui.onNodeWithText("Anexar mídia").performClick()
        ui.waitUntil(5000){gallery.launches.get()==1}
        ui.onNodeWithText("Seletor anterior ainda não liberado.").assertExists()
        ui.onNodeWithText("Tentar liberar seleção").performClick()
        ui.runOnIdle{assertEquals(0,gallery.unregisters.get())}
        ui.onNodeWithText("Tirar foto").assertIsNotEnabled()
        ui.runOnIdle{assertEquals(0,camera.launches.get());gallery.returned(null)}
        ui.runOnIdle{assertEquals(1,gallery.unregisters.get());noWrites(files)}
        ui.onNodeWithText("Tirar foto").performClick()
        ui.waitUntil(5000){camera.launches.get()==1}
        ui.onNodeWithText("Cancelar captura").performClick()
        ui.runOnIdle{assertTrue(camera.removed(0))}
    }

    @Test fun typedAttachmentSheetDoesNotLaunchUntilChoiceAndRejectsMismatchedDeclaredMimeBeforeOpening(){
        val route=Route(firstOwner);val selection=Selection("image/png");val files=Files()
        ui.setContent{Screen(route,selection,files,typedSheet=true)}
        ui.onNodeWithText("Anexar mídia").performClick()
        ui.onNodeWithText("Vídeo").assertIsDisplayed()
        ui.runOnIdle{assertEquals(0,selection.launches.get());noWrites(files)}
        ui.onNodeWithText("Vídeo").performClick()
        ui.waitUntil(5000){selection.launches.get()==1}
        ui.runOnIdle{assertEquals(listOf("video/*"),selection.requestedTypes.get());selection.respond()}
        ui.waitUntil(5000){selection.mimeCalls.get()==1}
        ui.onNodeWithText("Não foi possível preparar o arquivo.").assertExists()
        ui.onNodeWithText("Enviar anexo").assertDoesNotExist()
        ui.runOnIdle{assertEquals(0,selection.opens.get());assertEquals(0,selection.transforms.get());noWrites(files)}
    }

    @Test fun typedPhotoChoiceStagesOnlySelectedMimeAndRequiresExplicitSend(){
        val route=Route(firstOwner);val selection=Selection("image/png");val files=Files()
        ui.setContent{Screen(route,selection,files,typedSheet=true)}
        ui.onNodeWithText("Anexar mídia").performClick()
        ui.onNodeWithText("Foto").performClick()
        ui.waitUntil(5000){selection.launches.get()==1}
        ui.runOnIdle{assertEquals(listOf("image/*"),selection.requestedTypes.get());selection.respond()}
        waitSend()
        ui.runOnIdle{assertEquals(1,selection.opens.get());noWrites(files)}
        ui.onNodeWithText("Enviar anexo").performClick()
        ui.onNodeWithText("Anexo enviado.").assertExists()
        ui.runOnIdle{assertEquals(1,files.uploads.get());assertEquals(1,files.posts.get())}
    }

    @Test fun typedSheetCancelNeverClaimsOrLaunchesGallery(){
        val route=Route(firstOwner);val selection=Selection();val files=Files()
        ui.setContent{Screen(route,selection,files,typedSheet=true)}
        ui.onNodeWithText("Anexar mídia").performClick()
        ui.onNodeWithText("Arquivo de áudio").assertIsDisplayed()
        ui.onNodeWithText("Cancelar").performClick()
        ui.onNodeWithText("Arquivo de áudio").assertDoesNotExist()
        ui.runOnIdle{assertEquals(0,selection.launches.get());assertEquals(0,selection.opens.get());noWrites(files)}
    }
}
