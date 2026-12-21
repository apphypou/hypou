package app.hypou.comms

import java.io.*
import java.net.URL
import java.security.cert.Certificate
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Test
import kotlin.test.*

/** Local synchronous response fixture. No real URLs are opened and no credentials are used. */
class NativeLeaseProbe {
    private class Stub(u:URL,val reply:()->String):HttpsURLConnection(u) {
        override fun getInputStream():InputStream=reply().byteInputStream()
        override fun getOutputStream():OutputStream=ByteArrayOutputStream()
        override fun getResponseCode()=200
        override fun connect() {}
        override fun disconnect() {}
        override fun usingProxy()=false
        override fun getCipherSuite()="fixture"
        override fun getLocalCertificates():Array<Certificate>?=null
        override fun getServerCertificates():Array<Certificate> = emptyArray()
    }
    private val owner="11111111-1111-4111-8111-111111111111"
    private val other="22222222-2222-4222-8222-222222222222"
    private val thread="33333333-3333-4333-8333-333333333333"
    private val id="44444444-4444-4444-8444-444444444444"
    private val path="$thread/$owner/$id.jpg"
    private val media=CommsMessage(id,thread,owner,"now","foto","image",false,null,"chat-media-private:$path",null)
    @Test fun playbackReturnsOnlyToActiveOwnerEvenIfTokenRotates()= runBlocking {
        for(next in listOf(other,owner)){
            var active=ChatIdentity(owner,"fixture-one")
            val service=AndroidCommsGateway("https://chat.example.invalid","fixture",owner,{active},{_,_->CommsSubscription{}},{u->
                Stub(u){active=ChatIdentity(next,"fixture-two");JSONObject().put("signedURL","/object/sign/chat-media-private/$path?token=fixture").toString()}
            })
            if(next==owner)assertEquals("https://chat.example.invalid/storage/v1/object/sign/chat-media-private/$path?token=fixture",service.playback(media))
            else assertFailsWith<IllegalArgumentException>("discard old-account playback receipt"){ service.playback(media) }
        }
    }
}
