package app.hypou.comms

import org.junit.Assert.*
import org.junit.Test

class BoundVoiceFinishTest {
    private class Port(val bytes:ByteArray=byteArrayOf(1,2,3)):BoundVoicePort {
        var cleanOk=true;var cleanCalls=0;var finishCalls=0;var atFinish:()->Unit={};var atCleanup:()->Unit={}
        override fun granted()=true
        override fun request(result:(Boolean)->Unit)=error("permission already granted")
        override fun start(interrupted:()->Unit)=Unit
        override fun finish():ByteArray {finishCalls++;atFinish();return bytes}
        override fun cleanup():Boolean {cleanCalls++;atCleanup();return cleanOk}
    }
    @Test fun finishHandsExactBytesOnlyAfterCleanupAndMakesNewCaptureAvailable(){
        val a=ChatCaptureArbiter();val scope=a.newScope();val p=Port()
        val c=VoiceButtonAttempt(a,scope){true}
        assertTrue(c.begin(p));assertEquals(VoiceButtonAttempt.Phase.RECORDING,c.phase)
        assertNull(a.claim(scope,ChatCaptureArbiter.Kind.CAMERA){true})
        assertSame(p.bytes,c.finishRecording());assertEquals(1,p.cleanCalls)
        assertEquals(VoiceButtonAttempt.Phase.IDLE,c.phase);assertNotNull(a.claim(scope,ChatCaptureArbiter.Kind.CAMERA){true})
    }
    @Test fun incompleteCleanupNeverHandsBytesAndBlocksGalleryCameraUntilExactRetry(){
        val a=ChatCaptureArbiter();val s=a.newScope();val p=Port();val c=VoiceButtonAttempt(a,s){true}
        assertTrue(c.begin(p));p.cleanOk=false;assertNull(c.finishRecording())
        assertArrayEquals(ByteArray(p.bytes.size),p.bytes);assertEquals(VoiceButtonAttempt.Phase.CLEANUP_HELD,c.phase)
        assertNull(a.claim(s,ChatCaptureArbiter.Kind.GALLERY){true});assertNull(a.claim(a.newScope(),ChatCaptureArbiter.Kind.CAMERA){true})
        p.cleanOk=true;assertTrue(c.stop());assertNotNull(a.claim(a.newScope(),ChatCaptureArbiter.Kind.GALLERY){true})
    }
    @Test fun retirementDuringFinalizingWipesLateBytesAndDoesNotRetireNewCamera(){
        val a=ChatCaptureArbiter();val s=a.newScope();val p=Port();val c=VoiceButtonAttempt(a,s){true}
        p.atFinish={c.retire();assertNotNull(a.claim(a.newScope(),ChatCaptureArbiter.Kind.CAMERA){true})}
        assertTrue(c.begin(p));assertNull(c.finishRecording());assertArrayEquals(ByteArray(p.bytes.size),p.bytes)
        assertEquals(1,p.cleanCalls);assertEquals(VoiceButtonAttempt.Phase.RETIRED,c.phase)
    }
    @Test fun routeRetirementDuringFinishDiscardsBytesWithNoSendAuthority(){
        val a=ChatCaptureArbiter();val s=a.newScope();val p=Port();var active=true
        val c=VoiceButtonAttempt(a,s){active};p.atFinish={active=false}
        assertTrue(c.begin(p));assertNull(c.finishRecording());assertArrayEquals(ByteArray(p.bytes.size),p.bytes)
        assertEquals(1,p.cleanCalls)
    }
    @Test fun metadataHandleMustReleaseBeforeTemporaryFileDeletion(){
        val ledger=VoiceCaptureCleanupLedger();val calls=mutableListOf<String>();var clean=false
        ledger.beforeAcquire(VoiceCaptureCleanupLedger.Resource.TEMPORARY_FILE){calls+="file";true}
        ledger.beforeAcquire(VoiceCaptureCleanupLedger.Resource.RECORDER){calls+="recorder";true}
        ledger.beforeAcquire(VoiceCaptureCleanupLedger.Resource.METADATA_RETRIEVER){calls+="metadata";clean}
        assertFalse(ledger.clean());assertEquals(listOf("recorder","metadata"),calls)
        clean=true;assertTrue(ledger.clean());assertEquals(listOf("recorder","metadata","metadata","file"),calls)
    }
    @Test fun staleRouteBetweenPermissionAndStartReleasesReservation(){
        val a=ChatCaptureArbiter();val s=a.newScope();val p=Port();var currentChecks=0
        val c=VoiceButtonAttempt(a,s){++currentChecks<3}
        assertTrue(c.begin(p));assertEquals(VoiceButtonAttempt.Phase.IDLE,c.phase)
        assertEquals(1,p.cleanCalls);assertNotNull(a.claim(a.newScope(),ChatCaptureArbiter.Kind.GALLERY){true})
    }

    @Test fun throwingRouteAtExplicitFinishCleansExactRecorderWithoutReturningBytes(){
        val a=ChatCaptureArbiter();val s=a.newScope();val p=Port();var refuse=false
        val c=VoiceButtonAttempt(a,s){if(refuse)error("synthetic route failure");true}
        assertTrue(c.begin(p));refuse=true
        assertNull(c.finishRecording());assertEquals(0,p.finishCalls);assertEquals(1,p.cleanCalls)
        assertEquals(VoiceButtonAttempt.Phase.IDLE,c.phase)
        assertNotNull(a.claim(a.newScope(),ChatCaptureArbiter.Kind.CAMERA){true})
    }
    @Test fun cancelledRouteAtExplicitFinishRetainsFailedCleanupAndOriginalCancellation(){
        val a=ChatCaptureArbiter();val s=a.newScope();val p=Port();var refuse=false
        val err=java.util.concurrent.CancellationException("synthetic route canceled")
        val c=VoiceButtonAttempt(a,s){if(refuse)throw err;true}
        assertTrue(c.begin(p));refuse=true
        p.atCleanup={throw java.util.concurrent.CancellationException("secondary cleanup cancellation")}
        try{c.finishRecording();fail("cancellation lost")}catch(e:java.util.concurrent.CancellationException){assertSame(err,e)}
        assertEquals(0,p.finishCalls);assertEquals(1,p.cleanCalls)
        assertEquals(VoiceButtonAttempt.Phase.CLEANUP_HELD,c.phase)
        assertNull(a.claim(a.newScope(),ChatCaptureArbiter.Kind.GALLERY){true})
        p.atCleanup={};assertTrue(c.stop());assertNotNull(a.claim(a.newScope(),ChatCaptureArbiter.Kind.CAMERA){true})
    }
}
