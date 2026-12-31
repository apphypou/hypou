package app.hypou.comms

import android.graphics.Bitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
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
    private val owner="00000000-0000-4000-8000-000000000001"
    private val peer="00000000-0000-4000-8000-000000000002"
    private val thread="00000000-0000-4000-8000-000000000003"
    private val match="00000000-0000-4000-8000-000000000004"
    private val file="00000000-0000-4000-8000-000000000005"
    private val message="00000000-0000-4000-8000-000000000006"
    private val time="2026-01-01T00:00:00Z"
    private val path="$thread/$owner/$file.jpg"
    private val relative="/object/sign/chat-media-private/$path?token=synthetic.fixture"
    private fun jpeg():ByteArray{
        val image=Bitmap.createBitmap(2,2,Bitmap.Config.ARGB_8888)
        try{image.eraseColor(0xff325588.toInt());return ByteArrayOutputStream().use{out->
            check(image.compress(Bitmap.CompressFormat.JPEG,90,out));out.toByteArray()
        }}finally{image.recycle()}
    }
    private class Reply(val status:Int,val bytes:ByteArray,val mime:String="application/json")
    private class Wire(url:URL,private val answer:(Wire)->Reply,
        private val stream:((ByteArray)->InputStream)?=null):HttpsURLConnection(url){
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
        override fun disconnect(){}
        override fun connect(){}
        override fun usingProxy()=false
        override fun getCipherSuite()="synthetic"
        override fun getLocalCertificates():Array<Certificate>?=null
        override fun getServerCertificates():Array<Certificate> = emptyArray()
        override fun getPeerPrincipal():java.security.Principal?=null
    }
    private inner class Fixture(private val held:Boolean=false){
        val calls=CopyOnWriteArrayList<String>()
        val signs=AtomicInteger();val downloads=AtomicInteger();val closed=AtomicInteger()
        val started=AtomicBoolean();val scratch=AtomicReference<ByteArray?>()
        val release=CountDownLatch(1)
        private val data=jpeg()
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
                })else null)
            },{it=="fixture"})
        private fun reply(c:Wire):Reply{
            val url=c.url
            calls+=c.requestMethod+" "+url.path
            fun json(s:String)=Reply(200,s.toByteArray())
            return when(url.path){
                "/rest/v1/rpc/conversation_page"->json("[]")
                "/rest/v1/profiles"->json("""[{"user_id":"$owner","chat_terms_accepted_at":"$time"}]""")
                "/rest/v1/messages"->if(c.requestMethod=="PATCH")Reply(204,ByteArray(0))else json("""[{"id":"$message","conversation_id":"$thread","sender_id":"$owner","created_at":"$time","content":"Foto","message_type":"image","deleted_at":null,"request_id":null,"media_url":"chat-media-private:$path"}]""")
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
                    downloads.incrementAndGet();Reply(200,data,"image/jpeg")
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
}
