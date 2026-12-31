package app.hypou.comms

import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CancellationException
import app.hypou.comms.ChatCaptureArbiter.Kind
import app.hypou.comms.VoiceCaptureCleanupLedger.Resource

class ChatCaptureArbiterTest {
    @Test fun excludesOtherKindsAndOtherScopesForEachKind() {
        for(k in Kind.entries) {
            val a=ChatCaptureArbiter(); val owner=a.newScope(); val other=a.newScope()
            val p=a.claim(owner,k){true}!!
            for(c in Kind.entries) { assertNull(a.claim(owner,c){true});assertNull(a.claim(other,c){true}) }
            assertTrue(a.isCurrent(p)); assertTrue(a.finish(p)); assertFalse(a.isCurrent(p))
            assertNotNull(a.claim(other,k){true})
        }
    }
    @Test fun delayedOldCallbackCannotCleanReplacement() {
        val a=ChatCaptureArbiter(); val s=a.newScope()
        var old=0; var replacement=0
        val p=a.claim(s,Kind.VOICE){++old;true}!!
        assertTrue(a.finish(p))
        val next=a.claim(s,Kind.VOICE){++replacement;true}!!
        assertFalse(a.finish(p)); assertFalse(a.isCurrent(p))
        assertEquals(1,old);assertEquals(0,replacement); assertTrue(a.isCurrent(next))
    }
    @Test fun cleanupFailRetainsExclusionAndAllowsOnlyExactTicketToRetry() {
        val a=ChatCaptureArbiter();val s=a.newScope();var times=0
        val p=a.claim(s,Kind.CAMERA){++times>=2}!!
        assertFalse(a.finish(p));assertFalse(a.isCurrent(p))
        assertNull(a.claim(a.newScope(),Kind.GALLERY){true})
        val fake=ChatCaptureArbiter.Permit(s,Kind.CAMERA)
        assertFalse(a.finish(fake));assertEquals(1,times)
        assertTrue(a.finish(p));assertNotNull(a.claim(s,Kind.VOICE){true})
    }
    @Test fun retirementIsStickyAcrossAttemptsAndStaleScopeDoesNotRetireNewOne() {
        val a=ChatCaptureArbiter(); val s=a.newScope();val n=a.newScope()
        val p=a.claim(s,Kind.GALLERY){true}!!
        assertTrue(a.retire(s));assertFalse(a.isCurrent(p));assertNull(a.claim(s,Kind.GALLERY){true})
        val next=a.claim(n,Kind.CAMERA){true}!!
        assertTrue(a.retire(s));assertTrue(a.isCurrent(next))
    }
    @Test fun cancellationRetainsPermitButDoesNotSwallowOriginal() {
        val a=ChatCaptureArbiter();val s=a.newScope();var tries=0
        val err=CancellationException("synthetic")
        val p=a.claim(s,Kind.VOICE){if(++tries==1)throw err;true}!!
        try { a.retire(s);fail() } catch(e:CancellationException){assertSame(err,e)}
        assertFalse(a.isCurrent(p));assertNull(a.claim(a.newScope(),Kind.GALLERY){true})
        assertTrue(a.finish(p));assertNull(a.claim(s,Kind.VOICE){true})
    }
    @Test fun reentrantCompletionCannotReopenScopeOrGetAReplacementDuringRelease() {
        val a=ChatCaptureArbiter();val s=a.newScope();lateinit var p:ChatCaptureArbiter.Permit
        p=a.claim(s,Kind.CAMERA){assertFalse(a.isCurrent(p));assertFalse(a.finish(p));assertNull(a.claim(a.newScope(),Kind.GALLERY){true});true}!!
        assertTrue(a.finish(p))
    }
    @Test fun reentrantScopeRetirementConfirmsCleanupOnlyNotContinuedAdmission() {
        val a=ChatCaptureArbiter();val s=a.newScope()
        val p=a.claim(s,Kind.VOICE) { assertFalse(a.retire(s));true }!!
        assertTrue(a.finish(p));assertFalse(a.isCurrent(p))
        assertNull(a.claim(s,Kind.GALLERY){true});assertNotNull(a.claim(a.newScope(),Kind.GALLERY){true})
    }
    @Test fun foreignScopesAndTicketsNeverActOnArbiter() {
        val a=ChatCaptureArbiter();val b=ChatCaptureArbiter();val s=a.newScope()
        val p=a.claim(s,Kind.VOICE){true}!!
        assertFalse(b.retire(s));assertNull(b.claim(s,Kind.GALLERY){true});assertFalse(b.finish(p));assertTrue(a.isCurrent(p))
    }
    @Test fun unconfirmedRecorderReleaseDefersTemporaryFileAndPreservesExactHandles() {
        val l=VoiceCaptureCleanupLedger();val calls=mutableListOf<String>();var released=false
        l.beforeAcquire(Resource.TEMPORARY_FILE){calls.add("file");true}
        l.beforeAcquire(Resource.RECORDER){calls.add("recorder");released}
        l.beforeAcquire(Resource.PERMISSION_REGISTRATION){calls.add("permission");true}
        assertFalse(l.clean());assertEquals(listOf("permission","recorder"),calls)
        released=true;assertTrue(l.clean());assertEquals(listOf("permission","recorder","recorder","file"),calls)
        assertTrue(l.clean());assertEquals(4,calls.size)
    }
    @Test fun permissionUnregisterFailureDoesNotPreventStoppingRecorder() {
        val l=VoiceCaptureCleanupLedger();var db=0;var reg=0
        l.beforeAcquire(Resource.PERMISSION_REGISTRATION){if (++reg==1) error("synthetic");true}
        l.beforeAcquire(Resource.RECORDER){db++;true}
        assertFalse(l.clean());assertEquals(1,db);assertTrue(l.clean());assertEquals(1,db)
    }
    @Test fun unresolvedFileDeletionKeepsReplacementBlockedUntilConfirmed() {
        val a=ChatCaptureArbiter();val old=a.newScope();val l=VoiceCaptureCleanupLedger();var ok=false
        val p=a.claim(old,Kind.VOICE,l::clean)!!
        l.beforeAcquire(Resource.TEMPORARY_FILE){ok}
        assertFalse(a.retire(old));assertNull(a.claim(a.newScope(),Kind.CAMERA){true})
        ok=true;assertTrue(a.finish(p));assertNotNull(a.claim(a.newScope(),Kind.CAMERA){true})
    }
    @Test fun ledgerCannotRegisterTwiceOrAfterRetirement() {
        val l=VoiceCaptureCleanupLedger();l.beforeAcquire(Resource.RECORDER){true}
        try{l.beforeAcquire(Resource.RECORDER){true};fail()}catch(_:IllegalStateException){}
        assertTrue(l.clean())
        try{l.beforeAcquire(Resource.TEMPORARY_FILE){true};fail()}catch(_:IllegalStateException){}
    }
    @Test fun cancellationFromUnregisterStillAttemptsRecorderAndFileThenPropagates() {
        val l=VoiceCaptureCleanupLedger();val err=CancellationException("synthetic");val calls=mutableListOf<String>();var first=true
        l.beforeAcquire(Resource.PERMISSION_REGISTRATION){calls.add("permission");if (first){first=false;throw err};true}
        l.beforeAcquire(Resource.RECORDER){calls.add("recorder");true}
        l.beforeAcquire(Resource.TEMPORARY_FILE){calls.add("file");true}
        try{l.clean();fail()}catch(e:CancellationException){assertSame(err,e)}
        assertTrue(l.clean());assertEquals(listOf("permission","recorder","file","permission"),calls)
    }

    @Test fun unconfirmedExtractorReleaseRetainsExactFileAndArbiterUntilRetry() {
        val a=ChatCaptureArbiter();val scope=a.newScope();val l=VoiceCaptureCleanupLedger()
        val calls=mutableListOf<String>();var released=false
        val p=a.claim(scope,Kind.VOICE,l::clean)!!
        l.beforeAcquire(Resource.TEMPORARY_FILE){calls.add("file");true}
        l.beforeAcquire(Resource.RECORDER){calls.add("recorder");true}
        l.beforeAcquire(Resource.METADATA_RETRIEVER){calls.add("metadata");true}
        l.beforeAcquire(Resource.MEDIA_EXTRACTOR){calls.add("extractor");released}
        assertFalse(a.finish(p));assertEquals(listOf("recorder","metadata","extractor"),calls)
        assertNull(a.claim(a.newScope(),Kind.CAMERA){true})
        released=true;assertTrue(a.finish(p))
        assertEquals(listOf("recorder","metadata","extractor","extractor","file"),calls)
        assertNotNull(a.claim(a.newScope(),Kind.GALLERY){true})
    }
}
