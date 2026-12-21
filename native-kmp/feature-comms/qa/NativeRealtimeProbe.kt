package app.hypou.comms
import okhttp3.*
import okhttp3.mockwebserver.*
import okhttp3.tls.*
import org.json.JSONObject
import java.net.InetAddress
import java.util.concurrent.*
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.*
import org.junit.Test
/** Optional JVM host test, not Android instrumentation: trusted temp TLS cert and no external traffic. */
class NativeRealtimeProbe {
    @Test fun realLoopbackFramesAreScopedAndCancellationClosesTheSocket() {
        val server=MockWebServer()
        val cert=HeldCertificate.Builder().addSubjectAlternativeName("localhost").build()
        val serverTLS=HandshakeCertificates.Builder().heldCertificate(cert).build()
        val clientTLS=HandshakeCertificates.Builder().addTrustedCertificate(cert.certificate).build()
        server.useHttps(serverTLS.sslSocketFactory(),false)
        val gotFrame=CompletableFuture<String>();val closed=CountDownLatch(1)
        server.enqueue(MockResponse().withWebSocketUpgrade(object:WebSocketListener(){
            override fun onMessage(ws:WebSocket,text:String){
                val f=JSONObject(text);if(f.optString("event")!="phx_join")return
                gotFrame.complete(text);val topic=f.getString("topic")
                fun event(t:String,e:String,ref:String,p:JSONObject)=JSONObject().put("topic",t).put("event",e).put("ref",ref).put("payload",p).toString()
                ws.send(event(topic,"phx_reply","1",JSONObject().put("status","ok")))
                ws.send(event("realtime:foreign","postgres_changes","2",JSONObject()))
                ws.send(event(topic,"postgres_changes","3",JSONObject()))
            }
            override fun onFailure(ws:WebSocket,t:Throwable,response:Response?){closed.countDown()}
            override fun onClosed(ws:WebSocket,code:Int,reason:String){closed.countDown()}
        }))
        server.start(InetAddress.getLoopbackAddress(),0)
        val client=OkHttpClient.Builder().sslSocketFactory(clientTLS.sslSocketFactory(),clientTLS.trustManager).build()
        val f=CommsFixture();val count=AtomicInteger();val received=CountDownLatch(2)
        val obs=AndroidChatRealtime(server.url("/"),"fixture-public",f.account,{ChatIdentity(f.account,"fixture-user")},client)
        val sub=obs.observe(f.thread){count.incrementAndGet();received.countDown()}
        try {
            val join=JSONObject(gotFrame.get(8,TimeUnit.SECONDS));assertEquals("fixture-user",join.getJSONObject("payload").getString("access_token"))
            val cfg=join.getJSONObject("payload").getJSONObject("config").getJSONArray("postgres_changes").getJSONObject(0)
            assertEquals("messages",cfg.getString("table"));assertEquals("conversation_id=eq."+f.thread,cfg.getString("filter"))
            assertTrue(received.await(5,TimeUnit.SECONDS));sub.cancel();assertTrue(closed.await(3,TimeUnit.SECONDS));assertEquals(2,count.get())
            assertEquals(1,server.requestCount)
        } finally {sub.cancel();client.dispatcher.executorService.shutdownNow();client.connectionPool.evictAll();server.shutdown()}
    }
}
