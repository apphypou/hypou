package app.hypou.comms

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.net.ProtocolException
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLDecoder
import java.security.cert.Certificate
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import javax.net.ssl.HttpsURLConnection

/** Actual gateway receipt PATCH, only an in-memory HTTPS transport fixture. */
class AndroidReadReceiptOutcomeTest {
    private val me="00000000-0000-4000-8000-000000000001"
    private val peer="00000000-0000-4000-8000-000000000002"
    private val thread="00000000-0000-4000-8000-000000000003"
    private val admitted=ChatIdentity(me,"fixture-token")
    private val identity=AtomicReference(admitted)
    private val route=AtomicBoolean(true)
    private val head=AtomicBoolean(true)
    private val opened=AtomicInteger()
    private val disconnected=AtomicInteger()
    private val outputs=AtomicInteger()
    private val reads=AtomicInteger()
    private val dispatched=AtomicInteger()
    private val methods=CopyOnWriteArrayList<String>()
    private fun current()=route.get() && head.get()
    private fun bound(value:ChatIdentity)=value==admitted

    private class Local(url:URL,val reply:()->Int,val bodyRead:()->Unit,val bodyOpen:()->Unit,
        val beforeDispatch:(Local)->Unit,val closed:()->Unit):HttpsURLConnection(url){
        val sent=ByteArrayOutputStream()
        override fun setRequestMethod(value:String){
            if(value=="PATCH"){if(connected)throw ProtocolException("Already connected");method=value}
            else super.setRequestMethod(value)
        }
        fun query()=url.query.orEmpty().split('&').filter{it.isNotEmpty()}.associate{
            val p=it.split('=',limit=2)
            URLDecoder.decode(p[0],"UTF-8") to URLDecoder.decode(p[1],"UTF-8")
        }
        override fun getResponseCode():Int{beforeDispatch(this);return reply()}
        override fun getOutputStream():OutputStream{bodyOpen();return sent}
        override fun getInputStream():ByteArrayInputStream{bodyRead();return ByteArrayInputStream(byteArrayOf())}
        override fun disconnect(){closed()}
        override fun connect(){}
        override fun usingProxy()=false
        override fun getCipherSuite()="fixture"
        override fun getPeerPrincipal():java.security.Principal?=null
        override fun getLocalCertificates():Array<Certificate>?=null
        override fun getServerCertificates():Array<Certificate> = emptyArray()
    }

    private fun gateway(bodyRead:()->Unit={},bodyOpen:()->Unit={},reply:()->Int)=
        AndroidCommsGateway("https://fixture.example.invalid","fixture-public",me,{identity.get()},
            {_,_->CommsSubscription{}},{url->
                opened.incrementAndGet()
                Local(url,reply,{reads.incrementAndGet();bodyRead()},
                    {outputs.incrementAndGet();bodyOpen()},{c->
                        dispatched.incrementAndGet()
                        methods.add(c.requestMethod+" "+url.path)
                        assertEquals("https",url.protocol)
                        assertEquals("fixture.example.invalid",url.host)
                        assertEquals("PATCH",c.requestMethod)
                        assertEquals("/rest/v1/messages",url.path)
                        assertEquals(mapOf("conversation_id" to "eq.$thread","sender_id" to "neq.$me","read_at" to "is.null"),c.query())
                        assertEquals("Bearer fixture-token",c.getRequestProperty("Authorization"))
                        assertEquals("fixture-public",c.getRequestProperty("apikey"))
                        assertEquals("application/json",c.getRequestProperty("Content-Type"))
                        assertFalse(c.instanceFollowRedirects)
                        val payload=JSONObject(c.sent.toString("UTF-8"))
                        assertEquals(setOf("read_at"),payload.keys().asSequence().toSet())
                        assertTrue(payload.getString("read_at").matches(Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2}\\.[0-9]{3}Z")))
                    },{disconnected.incrementAndGet()})
            })
    private suspend fun read(g:AndroidCommsGateway)=g.readReceiptOutcome(thread,::current,::bound)
    private fun exact(count:Int,bodyReads:Int) {
        assertEquals(count,opened.get());assertEquals(count,disconnected.get())
        assertEquals(count,outputs.get());assertEquals(count,dispatched.get())
        assertEquals(bodyReads,reads.get())
        assertEquals(List(count){"PATCH /rest/v1/messages"},methods.toList())
    }
    private suspend inline fun <reified T:Throwable> expectFailure(crossinline block:suspend ()->Unit){
        var actual:Throwable?=null
        try{block()}catch(e:Throwable){actual=e}
        assertTrue("Expected fixed exception type.",actual is T)
    }

    @Test fun rejected503ReceiptIsTypedWithOrWithoutLegacyScreenFence()=runBlocking{
        val g=gateway{503}
        assertSame(AndroidReadReceiptOutcome.REJECTED_HTTP_STATUS,read(g))
        assertSame(AndroidReadReceiptOutcome.REJECTED_HTTP_STATUS,g.readReceiptOutcome(thread,null,null))
        exact(2,0)
    }
    @Test fun authenticated401And403StayDistinctFromOtherRejectedReceiptStatus()=runBlocking{
        for(status in listOf(401,403)){
            val g=gateway{status}
            assertSame(AndroidReadReceiptOutcome.CONFIRMED_HTTP_DENIED,read(g))
        }
        for(status in listOf(301,404,429,500)){
            val g=gateway{status}
            assertSame(AndroidReadReceiptOutcome.REJECTED_HTTP_STATUS,read(g))
        }
        exact(6,0)
    }
    @Test fun invalidAndNonfinalStatusRemainExceptionalNotHttpRejection()=runBlocking{
        for(status in listOf(-1,0,99,100,199,600)){
            val g=gateway{status}
            expectFailure<IllegalStateException>{read(g)}
        }
        exact(6,0)
    }
    @Test fun successful204And200RequireSamePayloadBoundaryAndNeverRetry()=runBlocking{
        for(status in listOf(200,204)){
            val g=gateway{status}
            assertSame(AndroidReadReceiptOutcome.CONFIRMED,read(g))
        }
        exact(2,2)
    }
    @Test fun exactSuccessfulReceiptInvalidatesUnreadReadOnceWithoutOptimisticCount()=runBlocking{
        val g=gateway{204}
        assertNull(g.unreadReceiptRefresh.value)
        assertSame(AndroidReadReceiptOutcome.CONFIRMED,read(g))
        val first=requireNotNull(g.unreadReceiptRefresh.value)
        assertSame(AndroidReadReceiptOutcome.CONFIRMED,read(g))
        val second=requireNotNull(g.unreadReceiptRefresh.value)
        assertNotSame(first,second)
        exact(2,2)
    }
    @Test fun unreadInvalidationRequiresBothReceiptFencesAndConfirmedHttp()=runBlocking{
        val unfenced=gateway{204}
        for(pair in listOf<Pair<(() -> Boolean)?,((ChatIdentity)->Boolean)?>>(null to null,::current to null,null to ::bound)){
            assertSame(AndroidReadReceiptOutcome.CONFIRMED,unfenced.readReceiptOutcome(thread,pair.first,pair.second))
            assertNull(unfenced.unreadReceiptRefresh.value)
        }
        for(status in listOf(401,403,301,429,503)){
            val g=gateway{status}
            assertNotSame(AndroidReadReceiptOutcome.CONFIRMED,read(g))
            assertNull(g.unreadReceiptRefresh.value)
        }
        exact(8,3)
    }
    @Test fun retiredSuccessfulHttpOrTransportFailureCannotInvalidateUnreadRead()=runBlocking{
        val routeRetired=gateway(bodyRead={head.set(false)}){204}
        expectFailure<CancellationException>{read(routeRetired)}
        assertNull(routeRetired.unreadReceiptRefresh.value)
        head.set(true)
        val rotated=gateway(bodyRead={identity.set(ChatIdentity(me,"fixture-renewed"))}){204}
        expectFailure<CancellationException>{read(rotated)}
        assertNull(rotated.unreadReceiptRefresh.value)
        identity.set(admitted)
        val timeout=gateway{throw SocketTimeoutException("fixture timeout")}
        expectFailure<SocketTimeoutException>{read(timeout)}
        assertNull(timeout.unreadReceiptRefresh.value)
        exact(3,2)
    }

    @Test fun legacyReadAndScopedReadStillThrowForExpectedHttpFailures()=runBlocking{
        val denied=gateway{403}
        expectFailure<ChatReadDenied>{denied.read(thread)}
        expectFailure<ChatReadDenied>{denied.readScoped(thread,::current,::bound)}
        val failed=gateway{503}
        expectFailure<IllegalStateException>{failed.read(thread)}
        expectFailure<IllegalStateException>{failed.readScoped(thread,::current,::bound)}
        exact(4,0)
    }
    @Test fun staleRouteAndHeadBeforeDispatchOpenNoConnection()=runBlocking{
        for(f in listOf(route,head)){
            f.set(false)
            expectFailure<CancellationException>{read(gateway{503})}
            f.set(true)
        }
        exact(0,0)
    }
    @Test fun routeHeadAndCredentialRetirementDuringStatusNeverReturnAnOutcome()=runBlocking{
        for(f in listOf(route,head)){
            for(status in listOf(403,503,204)){
                val g=gateway{f.set(false);status}
                expectFailure<CancellationException>{read(g)}
                f.set(true)
            }
        }
        for(replacement in listOf(ChatIdentity(me,"fixture-renewed"),ChatIdentity(peer,"fixture-other"))){
            for(status in listOf(403,503,204)){
                val g=gateway{identity.set(replacement);status}
                expectFailure<CancellationException>{read(g)}
                identity.set(admitted)
            }
        }
        exact(12,0)
    }
    @Test fun routeOnlyFenceRetirementAfterIoBeforeCallerResumeCannotReturnAResult()=runBlocking{
        for((index,status) in listOf(403,503).withIndex()){
            val queue=LinkedBlockingQueue<Runnable>()
            val dispatcher=object:CoroutineDispatcher(){
                override fun dispatch(context:CoroutineContext,block:Runnable){check(queue.offer(block))}
            }
            val parent=SupervisorJob()
            val entered=CountDownLatch(1)
            val release=CountDownLatch(1)
            val g=gateway{entered.countDown();check(release.await(8,TimeUnit.SECONDS));status}
            val pending=CoroutineScope(parent+dispatcher).async{g.readReceiptOutcome(thread,::current,null)}
            try{
                // Force caller suspension before IO completes: otherwise a
                // fast withContext result may return without a queued resume.
                checkNotNull(queue.poll(6,TimeUnit.SECONDS)).run()
                assertTrue(entered.await(6,TimeUnit.SECONDS))
                assertFalse(pending.isCompleted)
                assertEquals(index,disconnected.get())
                assertTrue(queue.isEmpty())
                release.countDown()
                val resume=checkNotNull(queue.poll(6,TimeUnit.SECONDS))
                assertEquals(index+1,disconnected.get())
                assertFalse(pending.isCompleted)
                route.set(false)
                resume.run()
                assertTrue(pending.isCompleted)
                expectFailure<CancellationException>{pending.await()}
            }finally{
                release.countDown()
                route.set(true);parent.cancel()
                while(true){val remaining=queue.poll() ?: break;remaining.run()}
            }
        }
        exact(2,0)
    }
    @Test fun successfulBodyRetirementCannotConfirmReceipt()=runBlocking{
        val g=gateway(bodyRead={head.set(false)}){204}
        expectFailure<CancellationException>{read(g)}
        exact(1,1)
    }
    @Test fun injectedTransportAndDenialExceptionsRemainExceptional()=runBlocking{
        val timeout=gateway{throw SocketTimeoutException("fixture timeout")}
        expectFailure<SocketTimeoutException>{read(timeout)}
        val denied=gateway{throw ChatReadDenied()}
        expectFailure<ChatReadDenied>{read(denied)}
        val invalid=gateway{throw IllegalStateException("fixture invalid")}
        expectFailure<IllegalStateException>{read(invalid)}
        exact(3,0)
    }
    @Test fun explicitAndInflightCancellationCannotBecomeReceiptResult()=runBlocking{
        val canceled=gateway{throw CancellationException("fixture canceled")}
        expectFailure<CancellationException>{read(canceled)}
        val entered=CompletableDeferred<Unit>();val release=CountDownLatch(1)
        val delayed=gateway{entered.complete(Unit);check(release.await(8,TimeUnit.SECONDS));503}
        val pending=async{read(delayed)}
        try{withTimeout(6_000){entered.await()};pending.cancel()}
        finally{release.countDown()}
        expectFailure<CancellationException>{pending.await()}
        exact(2,0)
    }
}
