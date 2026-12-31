package app.hypou.comms

import org.junit.Assert.*
import org.junit.Test

class VoiceButtonAttemptTest {
    private class Port: VoiceButtonAttempt.Port {
        var permit=false;var askThrow=false;var syncInterrupt=false;var cleanOk=true
        var requested=0;var started=0;var cleaned=0
        lateinit var result:(Boolean)->Unit;lateinit var interrupt:()->Unit
        override fun granted()=permit
        override fun request(result:(Boolean)->Unit){this.result=result;requested++;if(askThrow)error("synthetic launch failure")}
        override fun start(interrupted:()->Unit){interrupt=interrupted;started++;if(syncInterrupt) interrupted()}
        override fun cleanup():Boolean {cleaned++;return cleanOk}
    }
    private val a=ChatCaptureArbiter();private val s=a.newScope(); private var current=true
    private val v=VoiceButtonAttempt(a,s){ current }
    private val phase get()=v.phase
    @Test fun synchronousInterruptionDoesNotRestoreRecordingAfterStartReturns() {
        val p=Port().apply{permit=true;syncInterrupt=true};assertTrue(v.begin(p))
        assertEquals(VoiceButtonAttempt.Phase.IDLE,phase);assertEquals(1,p.started);assertEquals(1,p.cleaned)
    }
    @Test fun throwingPermissionLaunchDoesNotStrandButtonWhenCleanupConfirmed() {
        val p=Port().apply{askThrow=true};assertTrue(v.begin(p));assertEquals(VoiceButtonAttempt.Phase.IDLE,phase)
        assertEquals(0,p.started);assertEquals(1,p.cleaned);assertTrue(v.begin(Port()))
    }
    @Test fun unconfirmedLaunchCleanupBlocksAllModesAndStaleResultNeverStartsRecorder() {
        val p=Port().apply{askThrow=true;cleanOk=false};assertTrue(v.begin(p))
        assertEquals(VoiceButtonAttempt.Phase.CLEANUP_HELD,phase)
        p.result(true);assertEquals(0,p.started);assertNull(a.claim(a.newScope(), ChatCaptureArbiter.Kind.CAMERA){true})
        p.cleanOk=true;assertTrue(v.stop());assertEquals(VoiceButtonAttempt.Phase.IDLE,phase)
    }
    @Test fun latePermissionCallbackCannotResolveAReplacementPermissionRequest() {
        val old=Port();val fresh=Port();v.begin(old);assertTrue(v.stop());v.begin(fresh)
        old.result(true);assertEquals(0,fresh.started);assertEquals(0,old.started)
        assertEquals(VoiceButtonAttempt.Phase.PERMISSION,phase)
        fresh.result(true);fresh.result(true);assertEquals(1,fresh.started);assertEquals(VoiceButtonAttempt.Phase.RECORDING,phase)
    }
    @Test fun lateInterruptionCannotCancelNewRecording() {
        val old=Port().apply{permit=true};val fresh=Port().apply{permit=true}
        v.begin(old);v.stop();v.begin(fresh);old.interrupt()
        assertEquals(VoiceButtonAttempt.Phase.RECORDING,phase);assertEquals(0,fresh.cleaned)
    }
    @Test fun retiringPendingPermissionMakesLaterGrantInert() {
        val p=Port();v.begin(p);assertTrue(v.retire());p.result(true)
        assertEquals(0,p.started);assertEquals(VoiceButtonAttempt.Phase.RETIRED,phase);assertFalse(v.begin(Port()))
    }
    @Test fun staleRouteCannotStartAfterUserGrant() {
        val p=Port();v.begin(p);current=false;p.result(true);assertEquals(0,p.started);assertEquals(1,p.cleaned)
    }
    @Test fun disposingIdleButtonDoesNotCancelAnotherCaptureSharingRoute() {
        var canceled=0;val camera=a.claim(s,ChatCaptureArbiter.Kind.CAMERA){++canceled;true}!!
        assertTrue(v.retire());assertEquals(0,canceled);assertTrue(a.isCurrent(camera))
    }
    @Test fun routeOwnerMayRetireBeforeButtonWithoutFalseStrandedCleanup() {
        val old=Port();assertTrue(v.begin(old));assertTrue(a.retire(s));assertEquals(1,old.cleaned)
        assertTrue(v.retire());assertEquals(VoiceButtonAttempt.Phase.RETIRED,phase);assertEquals(1,old.cleaned)
        old.result(true);assertEquals(0,old.started)
    }
    @Test fun deniedPermissionNeverStartsRecorderAndDoesNotRetryImplicitly() {
        val p=Port();v.begin(p);p.result(false);assertEquals(0,p.started);assertEquals(1,p.requested)
        assertEquals(VoiceButtonAttempt.Phase.IDLE,phase)
    }
}
