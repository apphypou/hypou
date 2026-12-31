package app.hypou.comms

import android.net.Uri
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
        val reads=AtomicInteger();val closes=AtomicInteger();val transforms=AtomicInteger()
        val scratch=AtomicReference<ByteArray?>();val borrowed=AtomicReference<ByteArray?>()
        val encoded=AtomicReference<ByteArray?>();val transformStarted=AtomicBoolean()
        val release=CompletableDeferred<Unit>()
        private val callbacks=mutableListOf<(Uri?)->Unit>()
        override fun launch(generation:Long,deliver:(Uri?)->Unit){
            check(Looper.myLooper()===Looper.getMainLooper() && generation>0L)
            callbacks+=deliver;launches.incrementAndGet()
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
    private inner class Files(private val ambiguous:Boolean=false,private val holdUpload:Boolean=false,private val afterHeldUpload:()->Unit={}):AndroidChatFiles{
        val uploadBorrow=AtomicReference<ByteArray?>();val uploadEntered=AtomicBoolean();val releaseUpload=CompletableDeferred<Unit>()
        val uploads=AtomicInteger();val posts=AtomicInteger();val reads=AtomicInteger();val refreshes=AtomicInteger()
        val attempted=AtomicReference<SelectedChatFile?>();val receipt=AtomicReference<CommsMessage?>()
        override suspend fun uploadMedia(f:SelectedChatFile,bytes:ByteArray){
            check(bytes.contentEquals(if(f.mime=="image/jpeg")jpeg else raw))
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
    @Composable private fun Screen(route:Route,selection:Selection,files:Files){
        key(route){
            Column{
                FilePicker(LocalContext.current,fixture.thread,route.owner,files,route.enabled,route.visible,
                    writeLease=route::writeLease,readLease=route::readLease,authorityHead=route.head,
                    localPreparationLease={ChatLocalAttachmentPermit{route.credential.get()}},
                    pickerCurrent={route.current.get()},selectionFixture=selection){files.refreshes.incrementAndGet()}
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
}
