package app.hypou.comms

import org.junit.Assert.*
import org.junit.Test

class BoundVoicePermissionReceiptTest {
    private class Registry:BoundVoicePermissionRegistry {
        var callback:((Boolean)->Unit)?=null;var registrations=0;var launches=0;var unregisters=0
        var early=false;var throwLaunch=false;var throwUnregister=false
        override fun register(callback:(Boolean)->Unit):BoundVoicePermissionRegistration {
            registrations++;this.callback=callback
            if(early)callback(true)
            return object:BoundVoicePermissionRegistration {
                override fun launch(){launches++;if(throwLaunch)error("unknown launch")}
                override fun unregister(){unregisters++;if(throwUnregister)error("unknown unregister")}
            }
        }
    }
    @Test fun pendingCleanupDoesNotUnregisterUntilExactResultAndNeverDeliversRetiredGrant(){
        val r=Registry();var delivered=0;var retries=0
        val p=BoundVoicePermissionExchange(r){retries++};p.request{delivered++}
        assertFalse(p.cleanup());assertEquals(0,r.unregisters)
        r.callback!!(true);r.callback!!(false)
        assertEquals(0,delivered);assertEquals(1,retries);assertTrue(p.cleanup());assertEquals(1,r.unregisters)
    }
    @Test fun unknownLaunchCannotBeTreatedAsCompletedByUnregister(){
        val r=Registry().apply{throwLaunch=true};var results=0
        val p=BoundVoicePermissionExchange(r){}
        try{p.request{results++};fail()}catch(_:IllegalStateException){}
        assertFalse(p.cleanup());assertEquals(0,r.unregisters);assertEquals(0,results)
        r.callback!!(false);assertTrue(p.cleanup());assertEquals(1,r.unregisters);assertEquals(0,results)
    }
    @Test fun prematureRegistryResultCannotStartOrLaunchPermissionRequest(){
        val r=Registry().apply{early=true};val received=mutableListOf<Boolean>()
        val p=BoundVoicePermissionExchange(r){};p.request{received+=it}
        assertEquals(listOf(false),received);assertEquals(0,r.launches)
        assertTrue(p.cleanup());assertEquals(1,r.unregisters)
    }
    @Test fun unconfirmedUnregisterHoldsExactReferenceAndRetriesOnlyAfterObservedResult(){
        val r=Registry();val p=BoundVoicePermissionExchange(r){}
        p.request{};r.callback!!(true);r.throwUnregister=true
        try{p.cleanup();fail()}catch(_:IllegalStateException){}
        r.throwUnregister=false;assertTrue(p.cleanup());assertEquals(2,r.unregisters)
        assertTrue(p.cleanup());assertEquals(2,r.unregisters)
    }
    @Test fun lateResultReleasesOnlyOriginalArbiterReservationAfterFormRetirement(){
        val a=ChatCaptureArbiter();val old=a.newScope();val next=a.newScope()
        val r=Registry();var retry:()->Unit={};var starts=0
        val exchange=BoundVoicePermissionExchange(r){retry()}
        val port=object:BoundVoicePort {
            override fun granted()=false
            override fun onCleanupReady(callback:()->Unit){retry=callback}
            override fun request(result:(Boolean)->Unit)=exchange.request(result)
            override fun start(interrupted:()->Unit){starts++}
            override fun finish()=error("never started")
            override fun cleanup()=exchange.cleanup()
        }
        val oldButton=VoiceButtonAttempt(a,old){true}
        assertTrue(oldButton.begin(port));assertFalse(oldButton.retire())
        assertNull(a.claim(next,ChatCaptureArbiter.Kind.CAMERA){true})
        r.callback!!(true);assertEquals(0,starts)
        assertEquals(VoiceButtonAttempt.Phase.RETIRED,oldButton.phase)
        val camera=a.claim(next,ChatCaptureArbiter.Kind.CAMERA){true}!!
        r.callback!!(true);assertTrue(a.isCurrent(camera));assertEquals(1,r.unregisters)
    }
}
