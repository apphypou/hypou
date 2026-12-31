package app.hypou.comms

import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

/** Synthetic external registry; no real Activity, URI provider, permission,
 * content read, persisted grant or user file. */
class ChatGallerySelectionExchangeProof {
    private val uri=Uri.parse("content://synthetic.hypou.invalid/gallery")
    private class Port:ChatGalleryLaunchPort {
        lateinit var callback:(Uri?)->Unit
        var launches=0
        var unregisters=0
        var immediate=false
        var throwLaunch=false
        var throwRegister=false
        var throwUnregister=false
        override fun register(key:String,callback:(Uri?)->Unit):ChatGalleryLaunchRegistration {
            check(key.startsWith("hypou-gallery-v2-"))
            this.callback=callback
            if(immediate)callback(null)
            if(throwRegister)error("synthetic uncertain registration")
            return object:ChatGalleryLaunchRegistration {
                override fun launch(mimeTypes:Array<String>){
                    check(mimeTypes.contentEquals(arrayOf("image/*","video/*","audio/*")))
                    launches++
                    if(throwLaunch)error("synthetic uncertain launch")
                }
                override fun unregister(){unregisters++;if(throwUnregister)error("synthetic unregister failure")}
            }
        }
    }
    private fun main(block:()->Unit) {
        val r=AtomicReference<Result<Unit>>()
        InstrumentationRegistry.getInstrumentation().runOnMainSync{r.set(runCatching(block))}
        checkNotNull(r.get()).getOrThrow()
    }
    @Test fun logicalRetirementKeepsExactRegistrationUntilLateResultAndNeverAdoptsUri()=main{
        val p=Port();var results=0;var late=0
        lateinit var exchange:ChatGallerySelectionExchange
        exchange=ChatGallerySelectionExchange(p,{true},{results++},{late++;assertTrue(exchange.cleanup())})
        assertTrue(runBlocking{exchange.begin()});assertEquals(1,p.launches)
        assertFalse(exchange.cleanup());assertEquals(0,p.unregisters)
        p.callback(uri)
        assertEquals(0,results);assertEquals(1,late);assertEquals(1,p.unregisters)
        p.callback(uri);assertEquals(1,late);assertTrue(exchange.cleanup());assertEquals(1,p.unregisters)
    }
    @Test fun prematureRegistrationCallbackCannotBelongToNotYetLaunchedRequest()=main{
        val p=Port().apply{immediate=true};var deliveries=0
        val exchange=ChatGallerySelectionExchange(p,{true},{deliveries++},{deliveries++})
        assertFalse(runBlocking{exchange.begin()})
        assertEquals(0,p.launches);assertEquals(0,deliveries)
        assertTrue(exchange.cleanup());assertEquals(1,p.unregisters)
    }
    @Test fun throwingLaunchIsUncertainAndRequiresExactResultBeforeRelease()=main{
        val p=Port().apply{throwLaunch=true};var late=0
        lateinit var exchange:ChatGallerySelectionExchange
        exchange=ChatGallerySelectionExchange(p,{true},{fail("retired result delivered")},{late++;assertTrue(exchange.cleanup())})
        assertFalse(runBlocking{exchange.begin()});assertEquals(1,p.launches)
        assertFalse(exchange.cleanup());assertEquals(0,p.unregisters)
        p.callback(null)
        assertEquals(1,late);assertTrue(exchange.cleanup());assertEquals(1,p.unregisters)
    }
    @Test fun exactOldResultCannotRetireReplacementArbiterClaim()=main{
        val arbiter=ChatCaptureArbiter();val old=arbiter.newScope();val fresh=arbiter.newScope()
        val p=Port()
        lateinit var exchange:ChatGallerySelectionExchange
        lateinit var permit:ChatCaptureArbiter.Permit
        exchange=ChatGallerySelectionExchange(p,{arbiter.isCurrent(permit)},{fail("stale gallery result")},{assertTrue(arbiter.finish(permit))})
        permit=checkNotNull(arbiter.claim(old,ChatCaptureArbiter.Kind.GALLERY,exchange::cleanup))
        assertTrue(runBlocking{exchange.begin()})
        assertFalse(arbiter.retire(old))
        assertNull(arbiter.claim(fresh,ChatCaptureArbiter.Kind.CAMERA){true})
        p.callback(uri)
        val next=checkNotNull(arbiter.claim(fresh,ChatCaptureArbiter.Kind.CAMERA){true})
        p.callback(uri)
        assertTrue(arbiter.isCurrent(next));assertTrue(arbiter.finish(next))
    }
    @Test fun unregisterFailureRetainsExactRegistrationUntilExplicitRetry()=main{
        val p=Port().apply{throwUnregister=true};var deliveries=0
        val exchange=ChatGallerySelectionExchange(p,{true},{deliveries++;assertEquals(uri,it)},{fail("unexpected late")})
        assertTrue(runBlocking{exchange.begin()})
        p.callback(uri)
        assertEquals(1,deliveries);assertFalse(exchange.cleanup());assertEquals(1,p.unregisters)
        p.throwUnregister=false
        assertTrue(exchange.cleanup());assertEquals(2,p.unregisters)
        p.callback(uri);assertEquals(1,deliveries)
    }
    @Test fun invalidSchemeIsAnExactReturnedCancellationNotAStreamAdmission()=main{
        val p=Port();var deliveries=0
        val exchange=ChatGallerySelectionExchange(p,{true},{deliveries++;assertNull(it)},{fail("unexpected late")})
        assertTrue(runBlocking{exchange.begin()});p.callback(Uri.parse("file:///synthetic"))
        assertEquals(1,deliveries);assertTrue(exchange.cleanup())
    }
    @Test fun registrationFailureWithoutExactHandleRemainsHeldWithoutInventedCleanup()=main{
        val p=Port().apply{throwRegister=true};var deliveries=0
        val exchange=ChatGallerySelectionExchange(p,{true},{deliveries++},{deliveries++})
        assertFalse(runBlocking{exchange.begin()})
        assertFalse(exchange.cleanup());p.callback(null);assertFalse(exchange.cleanup())
        assertEquals(0,p.launches);assertEquals(0,p.unregisters);assertEquals(0,deliveries)
    }

    @Test fun throwingCurrentPredicateFailsClosedAndRetiresExactObservedResult()=main{
        val p=Port();var failRoute=false;var deliveries=0;var retired=0
        lateinit var exchange:ChatGallerySelectionExchange
        exchange=ChatGallerySelectionExchange(p,{if(failRoute)error("synthetic route failure") else true},
            {deliveries++},{retired++;assertTrue(exchange.cleanup())})
        assertTrue(runBlocking{exchange.begin()});failRoute=true
        p.callback(uri)
        assertEquals(0,deliveries);assertEquals(1,retired);assertEquals(1,p.unregisters)
        p.callback(uri);assertEquals(1,retired)
    }
    @Test fun cancelledCurrentPredicatePreservesCancellationAndRetiresObservedResult()=main{
        val p=Port();var cancel=false;var retired=0
        val failure=kotlinx.coroutines.CancellationException("synthetic cancelled route")
        lateinit var exchange:ChatGallerySelectionExchange
        exchange=ChatGallerySelectionExchange(p,{if(cancel)throw failure else true},
            {fail("cancelled route delivered")},{retired++;assertTrue(exchange.cleanup())})
        assertTrue(runBlocking{exchange.begin()});cancel=true
        try{p.callback(uri);fail("cancellation swallowed")}catch(e:kotlinx.coroutines.CancellationException){assertSame(failure,e)}
        assertEquals(1,retired);assertEquals(1,p.unregisters)
    }
    @Test fun throwingResultConsumerCannotLeaveClaimOrReplayOldUri()=main{
        val p=Port();var retired=0;var callbacks=0
        lateinit var exchange:ChatGallerySelectionExchange
        exchange=ChatGallerySelectionExchange(p,{true},{callbacks++;error("synthetic consumer throw")},
            {retired++;assertTrue(exchange.cleanup())})
        assertTrue(runBlocking{exchange.begin()});p.callback(uri);p.callback(uri)
        assertEquals(1,callbacks);assertEquals(1,retired);assertEquals(1,p.unregisters)
    }
}
