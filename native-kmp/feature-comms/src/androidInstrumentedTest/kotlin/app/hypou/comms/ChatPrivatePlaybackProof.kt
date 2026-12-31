package app.hypou.comms

import android.util.Base64
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.net.URI
import java.net.URL
import java.security.cert.Certificate
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

/** Generated silent AAC fixture only; all HTTP input is an injected local
 * connection. No actual signed URL, account, external provider or network. */
class ChatPrivatePlaybackProof {
    private val base=URI("https://fixture.hypou.invalid")
    private val path="00000000-0000-4000-8000-000000000001/00000000-0000-4000-8000-000000000002/00000000-0000-4000-8000-000000000003.m4a"
    private val relative="/object/sign/chat-media-private/$path?token=synthetic.fixture"
    private val fixture="AAAAHGZ0eXBpc29tAAACAGlzb21pc28ybXA0MQAAAAhmcmVlAAAAGG1kYXQBGCAHARggBwEYIAcBGCAHAAADDm1vb3YAAABsbXZoZAAAAAAAAAAAAAAAAAAAA+gAAAAyAAEAAAEAAAAAAAAAAAAAAAABAAAAAAAAAAAAAAAAAAAAAQAAAAAAAAAAAAAAAAAAQAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAIAAAI5dHJhawAAAFx0a2hkAAAAAwAAAAAAAAAAAAAAAQAAAAAAAAAyAAAAAAAAAAAAAAABAQAAAAABAAAAAAAAAAAAAAAAAAAAAQAAAAAAAAAAAAAAAAAAQAAAAAAAAAAAAAAAAAAAJGVkdHMAAAAcZWxzdAAAAAAAAAABAAAAMgAABAAAAQAAAAABsW1kaWEAAAAgbWRoZAAAAAAAAAAAAAAAAAAArEQAAAydVcQAAAAAAC1oZGxyAAAAAAAAAABzb3VuAAAAAAAAAAAAAAAAU291bmRIYW5kbGVyAAAAAVxtaW5mAAAAEHNtaGQAAAAAAAAAAAAAACRkaW5mAAAAHGRyZWYAAAAAAAAAAQAAAAx1cmwgAAAAAQAAASBzdGJsAAAAfnN0c2QAAAAAAAAAAQAAAG5tcDRhAAAAAAAAAAEAAAAAAAAAAAABABAAAAAArEQAAAAAADZlc2RzAAAAAAOAgIAlAAEABICAgBdAFQAAAAAAfQAAAAbUBYCAgAUSCFblAAaAgIABAgAAABRidHJ0AAAAAAAAfQAAAAbUAAAAIHN0dHMAAAAAAAAAAgAAAAMAAAQAAAAAAQAAAJ0AAAAcc3RzYwAAAAAAAAABAAAAAQAAAAQAAAABAAAAFHN0c3oAAAAAAAAABAAAAAQAAAAUc3RjbwAAAAAAAAABAAAALAAAABpzZ3BkAQAAAHJvbGwAAAACAAAAAf//AAAAHHNiZ3AAAAAAcm9sbAAAAAEAAAAEAAAAAQAAAGF1ZHRhAAAAWW1ldGEAAAAAAAAAIWhkbHIAAAAAAAAAAG1kaXJhcHBsAAAAAAAAAAAAAAAALGlsc3QAAAAkqXRvbwAAABxkYXRhAAAAAQAAAABMYXZmNjEuNy4xMDM="
    private fun bytes()=Base64.decode(fixture,Base64.NO_WRAP)
    private class Wire(url:URL,private val data:ByteArray,private val status:Int=200,
        private val mime:String="audio/mp4",private val declared:Long=data.size.toLong(),
        private val encoding:String?=null,private val afterRead:(ByteArray)->Unit={}):HttpsURLConnection(url){
        var reads=0;var closes=0;var disconnected=0
        override fun getResponseCode():Int {
            check(requestMethod=="GET" && !instanceFollowRedirects)
            check(getRequestProperty("Authorization")==null && getRequestProperty("apikey")==null)
            check(getRequestProperty("Accept-Encoding")=="identity")
            return status
        }
        override fun getContentType()=mime
        override fun getContentLengthLong()=declared
        override fun getHeaderField(name:String?):String?=if(name=="Content-Encoding")encoding else null
        override fun getInputStream():InputStream {
            reads++
            return object:ByteArrayInputStream(data){
                override fun read(b:ByteArray,off:Int,len:Int):Int {
                    val n=super.read(b,off,len)
                    if(n>0)afterRead(b)
                    return n
                }
                override fun close(){closes++;super.close()}
            }
        }
        override fun disconnect(){disconnected++}
        override fun connect(){}
        override fun usingProxy()=false
        override fun getCipherSuite()="synthetic"
        override fun getLocalCertificates():Array<Certificate>?=null
        override fun getServerCertificates():Array<Certificate> = emptyArray()
        override fun getPeerPrincipal():java.security.Principal?=null
    }
    @Test fun exactSignedObjectRejectsExternalOriginWrongPathDuplicateTokenAndFragment(){
        val allowed=ChatPrivatePlaybackRules.signed(base,path,relative)
        assertEquals(base.host,allowed.uri.host)
        assertEquals("/storage/v1/object/sign/chat-media-private/$path",allowed.uri.rawPath)
        for(bad in listOf("https://external.invalid$relative","//external.invalid$relative",
            relative+"&token=replay",relative+"&download=1",relative+"#fragment",
            relative.replace("000000000003.m4a","000000000099.m4a"),relative.replace("?token=","?other="))){
            try{ChatPrivatePlaybackRules.signed(base,path,bad);fail("invalid signed object accepted")}catch(_:Exception){}
        }
    }
    @Test fun boundedExactGeneratedPayloadUsesOneNonredirectGetAndRetiresOwnedBytes()=runBlocking{
        val generated=bytes();val calls=AtomicInteger();var wire:Wire?=null
        val exact=ChatPrivatePlaybackRules.signed(base,path,relative)
        val media=fetchChatPrivatePlayback(exact,"audio",{true},{true}){url->
            calls.incrementAndGet();assertEquals(exact.uri.toASCIIString(),url.toExternalForm())
            Wire(url,generated).also{wire=it}
        }
        val captured=AtomicReference<ByteArray>()
        try{
            assertEquals("audio/mp4",media.mime)
            assertEquals(true,media.borrow{data->captured.set(data);data.contentEquals(generated)})
            assertEquals(1,calls.get());assertEquals(1,wire?.reads);assertEquals(1,wire?.closes);assertEquals(1,wire?.disconnected)
        }finally{media.retire();generated.fill(0)}
        assertTrue(checkNotNull(captured.get()).all{it==0.toByte()})
        assertNull(media.borrow{error("retired payload")})
    }
    @Test fun redirectWrongMimeEncodingAndOversizeNeverOpenBodyOrRetry()=runBlocking{
        val exact=ChatPrivatePlaybackRules.signed(base,path,relative)
        for(mode in 0..3){
            val count=AtomicInteger();var w:Wire?=null
            try {
                fetchChatPrivatePlayback(exact,"audio",{true},{true}){url->
                    count.incrementAndGet()
                    when(mode){
                        0->Wire(url,byteArrayOf(1),status=302)
                        1->Wire(url,byteArrayOf(1),mime="video/mp4")
                        2->Wire(url,byteArrayOf(1),encoding="gzip")
                        else->Wire(url,byteArrayOf(1),declared=ChatAttachmentLocalRead.AUDIO_CAP.toLong()+1)
                    }.also{w=it}
                }
                fail("invalid transport accepted")
            }catch(_:IllegalArgumentException){}catch(_:IllegalStateException){}
            assertEquals(1,count.get());assertEquals(0,w?.reads);assertEquals(1,w?.disconnected)
        }
    }
    @Test fun credentialOrRouteRetiredDuringReadClosesAndWipesScratch()=runBlocking{
        val exact=ChatPrivatePlaybackRules.signed(base,path,relative)
        for(credential in listOf(false,true)){
            val route=AtomicBoolean(true);val local=AtomicBoolean(true)
            val scratch=AtomicReference<ByteArray>()
            var w:Wire?=null
            try{
                fetchChatPrivatePlayback(exact,"audio",{route.get()},{local.get()}){url->
                    Wire(url,byteArrayOf(1,2,3),afterRead={b->
                        scratch.set(b)
                        if(credential)local.set(false) else route.set(false)
                    }).also{w=it}
                };fail("retired payload accepted")
            }catch(_:CancellationException){}
            assertEquals(1,w?.reads);assertEquals(1,w?.closes);assertEquals(1,w?.disconnected)
            assertTrue(checkNotNull(scratch.get()).all{it==0.toByte()})
        }
    }
    @Test fun declaredSizeMismatchCannotPublishEvenThoughReadEndedCleanly()=runBlocking{
        val exact=ChatPrivatePlaybackRules.signed(base,path,relative)
        var w:Wire?=null
        try{
            fetchChatPrivatePlayback(exact,"audio",{true},{true}){url->Wire(url,byteArrayOf(1,2),declared=3L).also{w=it}}
            fail("framing mismatch accepted")
        }catch(_:IllegalArgumentException){}
        assertEquals(1,w?.closes);assertEquals(1,w?.disconnected)
    }
}
