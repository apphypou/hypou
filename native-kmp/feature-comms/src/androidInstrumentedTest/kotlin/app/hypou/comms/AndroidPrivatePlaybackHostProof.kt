package app.hypou.comms

import android.graphics.Bitmap
import android.util.Base64
import androidx.compose.ui.semantics.SemanticsProperties
import java.security.MessageDigest
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import android.os.SystemClock
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.URL
import java.net.ProtocolException
import java.security.cert.Certificate
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import javax.net.ssl.HttpsURLConnection
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** Actual typed CommsScreen + local playback gateway with synthetic in-memory
 * HTTP only. Generated 2x2 JPEG; no real account, URL, provider, user image,
 * camera, microphone or external playback. Source held until exact typed
 * chat and local playback integration parent are accepted. */
class AndroidPrivatePlaybackHostProof {
    @get:Rule val ui=createComposeRule()
    private companion object {
    private val owner="00000000-0000-4000-8000-000000000001"
    private val peer="00000000-0000-4000-8000-000000000002"
    private val thread="00000000-0000-4000-8000-000000000003"
    private val match="00000000-0000-4000-8000-000000000004"
    private val file="00000000-0000-4000-8000-000000000005"
    private val message="00000000-0000-4000-8000-000000000006"
    private val time="2026-01-01T00:00:00Z"
    private fun jpeg():ByteArray{
        val image=Bitmap.createBitmap(2,2,Bitmap.Config.ARGB_8888)
        try{image.eraseColor(0xff325588.toInt());return ByteArrayOutputStream().use{out->
            check(image.compress(Bitmap.CompressFormat.JPEG,90,out));out.toByteArray()
        }}finally{image.recycle()}
    }
    /** Original generated silent AAC, no external music or user content. */
    private fun silentAudio():ByteArray{
        val bytes=Base64.decode("AAAAHGZ0eXBNNEEgAAACAE00QSBpc29taXNvMgAACbptb292AAAAbG12aGQAAAAAAAAAAAAAAAAAAAPoAAAnEAABAAABAAAAAAAAAAAAAAAAAQAAAAAAAAAAAAAAAAAAAAEAAAAAAAAAAAAAAAAAAEAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAACAAAI5XRyYWsAAABcdGtoZAAAAAMAAAAAAAAAAAAAAAEAAAAAAAAnEAAAAAAAAAAAAAAAAQEAAAAAAQAAAAAAAAAAAAAAAAAAAAEAAAAAAAAAAAAAAAAAAEAAAAAAAAAAAAAAAAAAACRlZHRzAAAAHGVsc3QAAAAAAAAAAQAAJxAAAAQAAAEAAAAACF1tZGlhAAAAIG1kaGQAAAAAAAAAAAAAAAAAAKxEAAa+qFXEAAAAAAAtaGRscgAAAAAAAAAAc291bgAAAAAAAAAAAAAAAFNvdW5kSGFuZGxlcgAAAAgIbWluZgAAABBzbWhkAAAAAAAAAAAAAAAkZGluZgAAABxkcmVmAAAAAAAAAAEAAAAMdXJsIAAAAAEAAAfMc3RibAAAAGpzdHNkAAAAAAAAAAEAAABabXA0YQAAAAAAAAABAAAAAAAAAAAAAQAQAAAAAKxEAAAAAAA2ZXNkcwAAAAADgICAJQABAASAgIAXQBUAAAAAAD6AAAAFfgWAgIAFEghW5QAGgICAAQIAAAAgc3R0cwAAAAAAAAACAAABrwAABAAAAAABAAACqAAAABxzdHNjAAAAAAAAAAEAAAABAAABsAAAAAEAAAbUc3RzegAAAAAAAAAAAAABsAAAABUAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAVAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAAAQAAAAEAAAABAAAABRzdGNvAAAAAAAAAAEAAAnmAAAAGnNncGQBAAAAcm9sbAAAAAIAAAAB//8AAAAcc2JncAAAAAByb2xsAAAAAQAAAbAAAAABAAAAYXVkdGEAAABZbWV0YQAAAAAAAAAhaGRscgAAAAAAAAAAbWRpcmFwcGwAAAAAAAAAAAAAAAAsaWxzdAAAACSpdG9vAAAAHGRhdGEAAAABAAAAAExhdmY2MS43LjEwMwAAAAhmcmVlAAAG6m1kYXTeAgBMYXZjNjEuMTkuMTAxAAIwQA4BGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAfeAgBMYXZjNjEuMTkuMTAxAAIwQA4BGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAH",Base64.NO_WRAP)
        assertEquals("3e0bc149d51d412951de9d7edcc2871702339ada2c98c69ab6112890e7e1677e",
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(""){"%02x".format(it)})
        return bytes
    }
    }
    private class Reply(val status:Int,val bytes:ByteArray,val mime:String="application/json")
    private class Wire(url:URL,private val answer:(Wire)->Reply,
        private val stream:((ByteArray)->InputStream)?=null,
        private val disconnected:()->Unit={}):HttpsURLConnection(url){
        val sent=ByteArrayOutputStream()
        private val reply by lazy{answer(this)}
        override fun setRequestMethod(value:String){
            if(value=="PATCH"){if(connected)throw ProtocolException("Already connected");method=value}
            else super.setRequestMethod(value)
        }
        override fun getResponseCode()=reply.status
        override fun getContentType()=reply.mime
        override fun getContentLengthLong()=reply.bytes.size.toLong()
        override fun getHeaderField(name:String?):String?=null
        override fun getInputStream()=stream?.invoke(reply.bytes)?:ByteArrayInputStream(reply.bytes)
        override fun getOutputStream()=sent
        override fun disconnect(){disconnected()}
        override fun connect(){}
        override fun usingProxy()=false
        override fun getCipherSuite()="synthetic"
        override fun getLocalCertificates():Array<Certificate>?=null
        override fun getServerCertificates():Array<Certificate> = emptyArray()
        override fun getPeerPrincipal():java.security.Principal?=null
    }
    internal class Fixture(private val held:Boolean=false,private val audio:Boolean=false){
        private val path="$thread/$owner/$file.${if(audio)"m4a" else "jpg"}"
        private val relative="/object/sign/chat-media-private/$path?token=synthetic.fixture"
        val calls=CopyOnWriteArrayList<String>()
        val signs=AtomicInteger();val downloads=AtomicInteger();val closed=AtomicInteger();val mediaDisconnected=AtomicInteger()
        val started=AtomicBoolean();val scratch=AtomicReference<ByteArray?>()
        val release=CountDownLatch(1)
        val threadId get()=thread
        private val data=if(audio)silentAudio() else jpeg()
        fun gateway()=AndroidCommsGateway("https://synthetic.hypou.invalid","public-fixture",owner,
            {ChatIdentity(owner,"fixture")},{_,_->CommsSubscription{}},
            {url->
                val isMedia=url.path=="/storage/v1/object/sign/chat-media-private/$path" && url.query!=null
                Wire(url,{c->reply(c)},if(isMedia)({bytes->
                    object:ByteArrayInputStream(bytes){
                        override fun read(out:ByteArray,offset:Int,len:Int):Int{
                            val n=super.read(out,offset,len)
                            if(n>0 && held && started.compareAndSet(false,true)){
                                scratch.set(out);check(release.await(8,TimeUnit.SECONDS))
                            }
                            return n
                        }
                        override fun close(){closed.incrementAndGet();super.close()}
                    }
                })else null,{if(isMedia)mediaDisconnected.incrementAndGet()})
            },{it=="fixture"})
        private fun reply(c:Wire):Reply{
            val url=c.url
            calls+=c.requestMethod+" "+url.path
            fun json(s:String)=Reply(200,s.toByteArray())
            return when(url.path){
                "/rest/v1/rpc/conversation_page"->json("[]")
                "/rest/v1/profiles"->json("""[{"user_id":"$owner","chat_terms_accepted_at":"$time"}]""")
                "/rest/v1/messages"->if(c.requestMethod=="PATCH")Reply(204,ByteArray(0))else json("""[{"id":"$message","conversation_id":"$thread","sender_id":"$owner","created_at":"$time","content":"${if(audio)"Áudio" else "Foto"}","message_type":"${if(audio)"audio" else "image"}","deleted_at":null,"request_id":${if(audio)"\"$file\"" else "null"},"media_url":"chat-media-private:$path"}]""")
                "/rest/v1/conversations"->json("""[{"id":"$thread","match_id":"$match"}]""")
                "/rest/v1/matches"->json("""[{"id":"$match","user_a_id":"$owner","user_b_id":"$peer","status":"accepted"}]""")
                "/storage/v1/object/sign/chat-media-private/$path"->if(c.requestMethod=="POST"){
                    check(c.getRequestProperty("Authorization")=="Bearer fixture")
                    check(c.sent.toString("UTF-8").contains("\"expiresIn\":600"))
                    signs.incrementAndGet();json("""{"signedURL":"$relative"}""")
                }else{
                    check(c.requestMethod=="GET" && url.query=="token=synthetic.fixture")
                    check(!c.instanceFollowRedirects && c.getRequestProperty("Authorization")==null && c.getRequestProperty("apikey")==null)
                    check(c.getRequestProperty("Accept-Encoding")=="identity")
                    downloads.incrementAndGet();Reply(200,data,if(audio)"audio/mp4" else "image/jpeg")
                }
                else->error("unexpected synthetic route")
            }
        }
        fun finished(){release.countDown();data.fill(0)}
    }
    private fun waitMedia(){
        ui.waitUntil(6000){ui.onAllNodesWithText("Abrir mídia").fetchSemanticsNodes().isNotEmpty()}
    }
    @Test fun typedHostTapSignsExactObjectOnceAndShowsOwnedLocalImageNotRemoteViewer(){
        val f=Fixture()
        try{
            val g=f.gateway();ui.setContent{CommsScreen(g,conversation=thread)};waitMedia()
            ui.onNodeWithText("Abrir mídia").performClick()
            ui.waitUntil(8000){ui.onAllNodesWithContentDescription("Foto da conversa").fetchSemanticsNodes().isNotEmpty()}
            assertEquals(1,f.signs.get());assertEquals(1,f.downloads.get());assertEquals(1,f.closed.get())
            ui.onNodeWithText("Fechar").performClick()
            ui.onNodeWithText("Abrir mídia").assertExists()
            assertFalse(f.calls.any{it.contains("/rpc/send_message")})
        }finally{f.finished()}
    }
    @Test fun routeRetiredDuringBoundedLocalDownloadWipesScratchAndCannotOpenOldViewer(){
        val f=Fixture(held=true)
        try{
            val g=f.gateway();ui.setContent{CommsScreen(g,conversation=thread)};waitMedia()
            ui.onNodeWithText("Abrir mídia").performClick();ui.waitUntil(6000){f.started.get()}
            ui.onNodeWithText("Voltar").performClick()
            f.release.countDown()
            ui.waitUntil(6000){f.closed.get()==1 && f.scratch.get()?.all{it==0.toByte()}==true}
            ui.onNodeWithContentDescription("Foto da conversa").assertDoesNotExist()
            assertEquals(1,f.signs.get());assertEquals(1,f.downloads.get())
        }finally{f.finished()}
    }

    @Test fun explicitInlineAudioPlayStartsOnceAndCloseOrRouteRetirementReleasesExactNativePlayer(){
        val f=Fixture(audio=true)
        try{
            val g=f.gateway();ui.setContent{CommsScreen(g,conversation=thread)}
            ui.waitUntil(6000){ui.onAllNodesWithText("Reproduzir áudio").fetchSemanticsNodes().isNotEmpty()}
            assertEquals(0,f.signs.get());assertEquals(0,f.downloads.get())
            assertTrue(ChatNativePlaybackProcess.fence.available())
            ui.onNodeWithTag("comms.media.inline-audio").assertDoesNotExist()
            fun explicitPlay(expected:Int){
                ui.onNodeWithText("Reproduzir áudio").performClick()
                ui.waitUntil(8000){ui.onAllNodesWithText("Pausar").fetchSemanticsNodes().isNotEmpty()}
                ui.onNodeWithTag("comms.media.inline-audio").assertIsDisplayed()
                ui.onNodeWithTag("comms.media.playback-control").assert(
                    SemanticsMatcher.expectValue(SemanticsProperties.StateDescription,"Reprodução iniciada"))
                // Duration is read from the actual prepared ten-second AAC,
                // not assigned from a fake caption or waveform.
                ui.onNodeWithText("/ 0:10",substring=true).assertExists()
                ui.onNodeWithText("Fechar").assertDoesNotExist() // no modal
                assertEquals(expected,f.signs.get());assertEquals(expected,f.downloads.get());assertEquals(expected,f.closed.get())
                assertFalse(ChatNativePlaybackProcess.fence.available())
            }
            explicitPlay(1)
            ui.onNodeWithText("Fechar áudio").performClick()
            ui.waitUntil(6000){ChatNativePlaybackProcess.fence.available() &&
                ui.onAllNodesWithTag("comms.media.inline-audio").fetchSemanticsNodes().isEmpty()}
            ui.onNodeWithText("Reproduzir áudio").assertExists()
            assertEquals(1,f.signs.get());assertEquals(1,f.downloads.get())
            explicitPlay(2) // second distinct, explicit user Play
            ui.onNodeWithText("Voltar").performClick()
            ui.waitUntil(6000){ChatNativePlaybackProcess.fence.available() &&
                ui.onAllNodesWithTag("comms.media.inline-audio").fetchSemanticsNodes().isEmpty()}
            assertEquals(2,f.signs.get());assertEquals(2,f.downloads.get())
            assertFalse(f.calls.any{it.contains("/rpc/send_message")})
        }finally{f.finished()}
    }
    @Test fun staleInlineAudioPlayTapRetiredDuringBoundedDownloadNeverStartsOrPublishes(){
        val f=Fixture(held=true,audio=true)
        try{
            val g=f.gateway();ui.setContent{CommsScreen(g,conversation=thread)}
            ui.waitUntil(6000){ui.onAllNodesWithText("Reproduzir áudio").fetchSemanticsNodes().isNotEmpty()}
            assertEquals(0,f.signs.get());assertEquals(0,f.downloads.get())
            ui.onNodeWithText("Reproduzir áudio").performClick();ui.waitUntil(6000){f.started.get()}
            ui.onNodeWithText("Voltar").performClick()
            f.release.countDown()
            ui.waitUntil(6000){f.mediaDisconnected.get()==1 && f.closed.get()==1 &&
                f.scratch.get()?.all{it==0.toByte()}==true && ChatNativePlaybackProcess.fence.available()}
            ui.onNodeWithTag("comms.media.inline-audio").assertDoesNotExist()
            ui.onNodeWithText("Pausar").assertDoesNotExist()
            assertEquals(1,f.signs.get());assertEquals(1,f.downloads.get())
        }finally{f.finished()}
    }
}

/** Same owned API35 test Activity, moved to STARTED (onPause, not onStop).
 * No permission, hardware, external provider or extra manifest component. */
class AndroidInlineAudioPauseHostProof {
    @get:Rule val ui=createAndroidComposeRule<CaptureRegistryHostActivity>()
    @Test fun activityPauseRetiresHeldInlinePlayBeforeStopAndResumeCannotReplay(){
        val f=AndroidPrivatePlaybackHostProof.Fixture(held=true,audio=true)
        val scenario=ui.activityRule.scenario
        try{
            val g=f.gateway();ui.setContent{CommsScreen(g,conversation=f.threadId)}
            ui.waitUntil(6000){ui.onAllNodesWithText("Reproduzir áudio").fetchSemanticsNodes().isNotEmpty()}
            assertEquals(0,f.signs.get());assertEquals(0,f.downloads.get())
            ui.onNodeWithText("Reproduzir áudio").performClick();ui.waitUntil(6000){f.started.get()}
            scenario.moveToState(Lifecycle.State.STARTED)
            scenario.onActivity{assertEquals(Lifecycle.State.STARTED,it.lifecycle.currentState)}
            f.release.countDown()
            // Do not query Compose while its Activity is paused. The exact old
            // bounded read must close and zero scratch before the resumed UI.
            // The exact media connection's disconnect occurs after the read's
            // finally zeroization and supplies a happens-before acknowledgement.
            val deadline=SystemClock.elapsedRealtime()+6000
            while(SystemClock.elapsedRealtime()<deadline &&
                !(f.mediaDisconnected.get()==1 && f.closed.get()==1 && f.scratch.get()?.all{it==0.toByte()}==true && ChatNativePlaybackProcess.fence.available())){
                Thread.sleep(20)
            }
            assertEquals(1,f.mediaDisconnected.get());assertEquals(1,f.closed.get());assertTrue(f.scratch.get()?.all{it==0.toByte()}==true)
            assertTrue(ChatNativePlaybackProcess.fence.available())
            scenario.moveToState(Lifecycle.State.RESUMED)
            ui.waitUntil(6000){ui.onAllNodesWithText("Reproduzir áudio").fetchSemanticsNodes().isNotEmpty()}
            ui.onNodeWithText("Reproduzir áudio").assertIsEnabled()
            ui.onNodeWithTag("comms.media.inline-audio").assertDoesNotExist()
            ui.onNodeWithText("Pausar").assertDoesNotExist()
            assertEquals(1,f.signs.get());assertEquals(1,f.downloads.get())
            assertFalse(f.calls.any{it.contains("/rpc/send_message")})
        }finally{f.finished();scenario.moveToState(Lifecycle.State.RESUMED)}
    }
}
