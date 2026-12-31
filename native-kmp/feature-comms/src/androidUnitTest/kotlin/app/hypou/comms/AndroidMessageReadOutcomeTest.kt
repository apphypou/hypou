package app.hypou.comms

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONException
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.OutputStream
import java.net.SocketTimeoutException
import java.net.URL
import java.security.cert.Certificate
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import javax.net.ssl.HttpsURLConnection

/** Real adapter, injected local HTTPS response fixtures only. No provider, network,
 * account credentials, writes, retry, or production API invocation. */
class AndroidMessageReadOutcomeTest {
    private val me="00000000-0000-4000-8000-000000000001"
    private val other="00000000-0000-4000-8000-000000000002"
    private val thread="00000000-0000-4000-8000-000000000003"
    private val message="00000000-0000-4000-8000-000000000004"
    private val stamp="2026-01-01T12:34:00.123456Z"
    private val admitted=ChatIdentity(me,"fixture-token")
    private val route=AtomicBoolean(true)
    private val head=AtomicBoolean(true)
    private val identity=AtomicReference(admitted)
    private val opened=AtomicInteger()
    private val bodies=AtomicInteger()
    private val disconnected=AtomicInteger()
    private val requests=CopyOnWriteArrayList<String>()
    private fun current()=route.get() && head.get()
    private fun bound(value:ChatIdentity)=value==admitted
    private class Local(url:URL,val status:()->Int,val payload:String,val read:()->Unit,
        val closed:()->Unit):HttpsURLConnection(url) {
        var sentExpectedAuthorization=false
            private set
        override fun setRequestProperty(key:String,value:String){
            if(key=="Authorization")sentExpectedAuthorization=value=="Bearer fixture-token"
            super.setRequestProperty(key,value)
        }
        override fun getResponseCode()=status()
        override fun getInputStream():ByteArrayInputStream{read();return ByteArrayInputStream(payload.toByteArray(Charsets.UTF_8))}
        override fun getOutputStream():OutputStream=error("No outgoing write in read fixture.")
        override fun disconnect(){closed()}
        override fun connect(){}
        override fun usingProxy()=false
        override fun getCipherSuite()="fixture"
        override fun getPeerPrincipal():java.security.Principal?=null
        override fun getLocalCertificates():Array<Certificate>?=null
        override fun getServerCertificates():Array<Certificate> = emptyArray()
    }
    private data class Reply(val status:()->Int,val payload:String="[]",val beforeBodyRead:()->Unit={})
    private fun gateway(answer:(URL)->Reply):AndroidCommsGateway =
        AndroidCommsGateway("https://fixture.example.invalid","fixture-public",me,{identity.get()},
            {_,_->CommsSubscription{}},{url->
                opened.incrementAndGet()
                val reply=answer(url)
                lateinit var local:Local
                local=Local(url,{
                    requests.add(local.requestMethod+" "+url.path)
                    assertFalse(local.instanceFollowRedirects)
                    assertTrue(local.sentExpectedAuthorization)
                    reply.status()
                },reply.payload,{bodies.incrementAndGet();reply.beforeBodyRead()},{disconnected.incrementAndGet()})
                local
            })
    private suspend fun read(g:AndroidCommsGateway,before:ChatPageKey?=null)=
        g.messagesScopedOutcome(thread,before,::current,::bound)
    private fun assertNoRetryOrWrite(count:Int,expected:List<String> = List(count){"GET /rest/v1/messages"}){
        assertEquals(count,opened.get());assertEquals(count,disconnected.get())
        assertEquals(expected,requests.toList())
    }
    private suspend inline fun <reified T:Throwable> expectFailure(crossinline block:suspend ()->Unit){
        var actual:Throwable?=null
        try{block()}catch(e:Throwable){actual=e}
        assertTrue("Expected fixed exception type.",actual is T)
    }
    @Test fun confirmed401And403AreTypedOnlyOnExactCurrentMessageRead()=runBlocking{
        for(status in listOf(401,403)){
            val g=gateway{Reply({status},"not a successful payload")}
            assertSame(AndroidMessageReadOutcome.ConfirmedHttpDenied,read(g))
        }
        assertEquals(0,bodies.get());assertNoRetryOrWrite(2)
    }
    @Test fun legacyMessagesApisStillThrowForConfirmedDenial()=runBlocking{
        for(status in listOf(401,403)){
            val g=gateway{Reply({status})}
            expectFailure<ChatReadDenied>{g.messagesScoped(thread,null,::current,::bound)}
            expectFailure<ChatReadDenied>{g.messages(thread,null)}
        }
        assertEquals(0,bodies.get());assertNoRetryOrWrite(4)
    }
    @Test fun routeAndHeadRetirementBeforeOrDuringDeniedResponseAreCancellation()=runBlocking{
        for(fence in listOf(route,head)){
            fence.set(false)
            val unopened=gateway{Reply({401})}
            expectFailure<CancellationException>{read(unopened)}
            fence.set(true)
            for(status in listOf(401,403)){
                val g=gateway{Reply({fence.set(false);status})}
                expectFailure<CancellationException>{read(g)}
                fence.set(true)
            }
        }
        assertEquals(0,bodies.get());assertNoRetryOrWrite(4)
    }
    @Test fun staleDifferentOwnerAndSameOwnerCredentialReplacementNeverBecomeDenied()=runBlocking{
        for(replacement in listOf(ChatIdentity(other,"fixture-other"),ChatIdentity(me,"fixture-renewed"))){
            for(status in listOf(401,403)){
                val g=gateway{Reply({identity.set(replacement);status})}
                expectFailure<CancellationException>{read(g)}
                identity.set(admitted)
            }
        }
        assertEquals(0,bodies.get());assertNoRetryOrWrite(4)
    }
    @Test fun tokenRotationWithinSameOwnerSessionCannotAuthorizeOldBearerDenial()=runBlocking{
        // A durable checkpoint may accept a refreshed bearer carrying the same
        // session id. The real message outcome binds the exact bearer as well.
        val sessionFence:(ChatIdentity)->Boolean={it.accountId==me}
        for(status in listOf(401,403)){
            val g=gateway{Reply({identity.set(ChatIdentity(me,"fixture-renewed"));status})}
            expectFailure<CancellationException>{g.messagesScopedOutcome(thread,null,::current,sessionFence)}
            identity.set(admitted)
        }
        assertEquals(0,bodies.get());assertNoRetryOrWrite(2)
    }
    @Test fun preexistingWrongCredentialFenceRefusesBeforeNetworkFixture()=runBlocking{
        identity.set(ChatIdentity(me,"fixture-renewed"))
        val g=gateway{Reply({401})}
        expectFailure<CancellationException>{read(g)}
        identity.set(ChatIdentity(other,"fixture-other"))
        expectFailure<IllegalArgumentException>{read(g)}
        assertNoRetryOrWrite(0);assertEquals(0,bodies.get())
    }
    @Test fun successfulPayloadRetiredDuringBodyReadIsNotAllowedOrDenied()=runBlocking{
        val retiredRoute=gateway{Reply({200},"[]",{route.set(false)})}
        expectFailure<CancellationException>{read(retiredRoute)};route.set(true)
        val sessionFence:(ChatIdentity)->Boolean={it.accountId==me}
        val rotated=gateway{Reply({200},"[]",{identity.set(ChatIdentity(me,"fixture-renewed"))})}
        expectFailure<CancellationException>{rotated.messagesScopedOutcome(thread,null,::current,sessionFence)}
        assertEquals(2,bodies.get());assertNoRetryOrWrite(2)
    }
    @Test fun injectedChatReadDeniedExceptionRemainsExceptionalNotHttpOutcome()=runBlocking{
        val g=gateway{Reply({throw ChatReadDenied()})}
        expectFailure<ChatReadDenied>{read(g)}
        assertEquals(0,bodies.get());assertNoRetryOrWrite(1)
    }
    @Test fun explicitAndInFlightCancellationNeverBecomeDenied()=runBlocking{
        val direct=gateway{Reply({throw CancellationException("fixture cancellation")})}
        expectFailure<CancellationException>{read(direct)}
        val entered=CompletableDeferred<Unit>();val release=CountDownLatch(1)
        val delayed=gateway{Reply({entered.complete(Unit);check(release.await(8,TimeUnit.SECONDS));403})}
        val pending=async{read(delayed)}
        try{
            withTimeout(6_000){entered.await()}
            pending.cancel()
        }finally{release.countDown()}
        expectFailure<CancellationException>{pending.await()}
        assertEquals(0,bodies.get());assertNoRetryOrWrite(2)
    }
    @Test fun emptyAndCanonicalSuccessfulRowsStayAllowedWithoutExtraFetches()=runBlocking{
        val empty=gateway{Reply({200})}
        assertEquals(emptyList<CommsMessage>(),(read(empty) as AndroidMessageReadOutcome.Allowed).messages)
        val row=JSONObject().put("id",message).put("conversation_id",thread).put("sender_id",other)
            .put("created_at",stamp).put("content","Mensagem sintética").put("message_type","text")
            .put("deleted_at",JSONObject.NULL).put("request_id",JSONObject.NULL)
            .put("media_url",JSONObject.NULL).put("read_at",JSONObject.NULL)
        val page=gateway{Reply({200},"["+row.toString()+"]")}
        val result=read(page,ChatPageKey(stamp,message)) as AndroidMessageReadOutcome.Allowed
        assertEquals(listOf(CommsMessage(message,thread,other,stamp,"Mensagem sintética","text",false,null)),result.messages)
        assertEquals(2,bodies.get());assertNoRetryOrWrite(2)
    }
    @Test fun malformedSuccessfulPayload404500AndTimeoutRemainDistinctFailures()=runBlocking{
        val bad=gateway{Reply({200},"{broken")}
        expectFailure<JSONException>{read(bad)}
        for(status in listOf(404,500)){
            val g=gateway{Reply({status},"[]")}
            expectFailure<IllegalStateException>{read(g)}
        }
        val timed=gateway{Reply({throw SocketTimeoutException("fixture timeout")})}
        expectFailure<SocketTimeoutException>{read(timed)}
        assertEquals(1,bodies.get());assertNoRetryOrWrite(4)
    }
    @Test fun termsRemainSeparateLegacyReadBeforeMessageOutcomeAndNeverWrite()=runBlocking{
        val deniedTerms=gateway{Reply({403})}
        expectFailure<ChatReadDenied>{deniedTerms.acceptedTermsScoped(::current,::bound)}
        val g=gateway{url->
            when(url.path){
                "/rest/v1/profiles"->Reply({200},"["+JSONObject().put("user_id",me).put("chat_terms_accepted_at",stamp).toString()+"]")
                "/rest/v1/messages"->Reply({401})
                else->error("Unexpected request.")
            }
        }
        assertTrue(g.acceptedTermsScoped(::current,::bound))
        assertSame(AndroidMessageReadOutcome.ConfirmedHttpDenied,read(g))
        assertEquals(1,bodies.get())
        assertNoRetryOrWrite(3,listOf("GET /rest/v1/profiles","GET /rest/v1/profiles","GET /rest/v1/messages"))
    }
}
