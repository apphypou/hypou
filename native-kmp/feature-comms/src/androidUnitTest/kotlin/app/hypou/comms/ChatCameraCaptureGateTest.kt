package app.hypou.comms

import org.junit.Assert.*
import org.junit.Test

/** Pure state/lease tests only. No Android component or camera is invoked. */
class ChatCameraCaptureGateTest {
    private class Resource:ChatCameraResource {
        var grants=0;var deletes=0;var bounded=true;var revoke=true;var deleted=true
        var onDiscard:()->Unit={}
        override fun revokeGrant():Boolean{grants++;return revoke}
        override fun discard():Boolean{deletes++;onDiscard();return deleted}
        override fun hasBoundedOutput()=bounded
    }
    private class Fixture {
        var active=true;var now=100L;var alloc=0
        val resources=mutableListOf<Resource>()
        val gate=ChatCameraCaptureGate({active},{now},{Resource().also{alloc++;resources+=it}},1000)
        fun launched():Pair<ChatCameraCaptureGate.Ticket,Resource>{
            val t=checkNotNull(gate.begin(true))
            return t to checkNotNull(gate.claimLaunch(t,true))
        }
    }
    @Test fun noAllocationWithoutExplicitEligibleActionAndOneExactLaunch(){
        val f=Fixture();assertNull(f.gate.begin(false));assertEquals(0,f.alloc)
        val t=checkNotNull(f.gate.begin(true));assertNull(f.gate.begin(true));assertEquals(1,f.alloc)
        assertFalse(f.gate.receive(t,true));assertNull(f.gate.prepare(t,true))
        assertNotNull(f.gate.claimLaunch(t,true));assertNull(f.gate.claimLaunch(t,true))
        assertTrue(f.gate.pending)
    }
    @Test fun beforeLaunchRetiredForegroundOrExplicitCancelCleansExactTarget(){
        val f=Fixture();val t=checkNotNull(f.gate.begin(true));val target=f.resources.single()
        assertNull(f.gate.claimLaunch(t,false));assertEquals(1,target.deletes);assertFalse(f.gate.pending)
        val (next,r)=f.launched()
        assertFalse(f.gate.receive(t,true));assertEquals(0,r.deletes)
        f.gate.cancel(next);assertEquals(1,r.deletes);assertFalse(f.gate.receive(next,true))
    }
    @Test fun launchFailureAndFalseOrEmptyResultNeverPrepare(){
        for(kind in 0..2){
            val f=Fixture();val (t,r)=f.launched()
            when(kind){0->f.gate.launchFailed(t);1->assertFalse(f.gate.receive(t,false));else->{r.bounded=false;assertFalse(f.gate.receive(t,true))}}
            assertEquals(1,r.deletes);assertNull(f.gate.prepare(t,true));assertFalse(f.gate.pending)
        }
    }
    @Test fun successfulResultRevokesBeforePreparationAndFinishesOnlyAfterCleanup(){
        val f=Fixture();val (t,r)=f.launched()
        assertTrue(f.gate.receive(t,true));assertEquals(1,r.grants);assertEquals(0,r.deletes)
        assertFalse(f.gate.receive(t,true));assertNull(f.gate.prepare(t,false))
        val work=checkNotNull(f.gate.prepare(t,true));assertSame(r,work.target);assertTrue(work.current())
        assertNull(f.gate.prepare(t,true));assertTrue(f.gate.finish(work))
        assertFalse(work.current());assertEquals(1,r.deletes);assertFalse(f.gate.finish(work))
        assertFalse(f.gate.pending)
    }
    @Test fun expectedDelegatedStopKeepsOnlyPendingResultButOtherStopRetiresPreparation(){
        val f=Fixture();val (t,r)=f.launched();f.gate.background()
        assertTrue(f.gate.pending);assertEquals(0,r.deletes)
        assertEquals(1000L,checkNotNull(f.gate.millisUntilExpiry(t)))
        assertTrue(f.gate.receive(t,true));val w=checkNotNull(f.gate.prepare(t,true))
        f.gate.background();assertFalse(w.current());assertEquals(1,r.deletes);assertFalse(f.gate.finish(w))
        val (next,other)=f.launched();assertTrue(f.gate.receive(next,true))
        f.gate.background();assertEquals(1,other.deletes);assertNull(f.gate.prepare(next,true))
        val (third,last)=f.launched();f.gate.background();assertEquals(0,last.deletes)
        f.gate.background();assertEquals(1,last.deletes);assertFalse(f.gate.receive(third,true))
    }
    @Test fun closeOrOwnerRetirementIsStickyAndNoStaleCallbackCanRearm(){
        for(close in listOf(false,true)){
            val f=Fixture();val (t,r)=f.launched()
            if(close)assertTrue(f.gate.close()) else {f.active=false;f.gate.tick()}
            f.active=true
            assertEquals(1,r.deletes);assertFalse(f.gate.receive(t,true));assertNull(f.gate.begin(true))
        }
    }
    @Test fun expiredExternalCaptureAndReturnedOrPreparingWorkCannotPublish(){
        for(phase in 0..2){
            val f=Fixture();val (t,r)=f.launched();var w:ChatCameraCaptureGate.Work<Resource>?=null
            if(phase>=1)assertTrue(f.gate.receive(t,true))
            if(phase==2)w=checkNotNull(f.gate.prepare(t,true))
            f.now=1100L;f.gate.tick()
            assertEquals(1,r.deletes);assertFalse(f.gate.pending);assertFalse(f.gate.receive(t,true))
            w?.let{assertFalse(it.current());assertFalse(f.gate.finish(it))}
        }
    }
    @Test fun ownerOrTimeChangeDuringCleanupRejectsOtherwisePreparedDraft(){
        for(ownerChange in listOf(true,false)){
            val f=Fixture();val (t,r)=f.launched();assertTrue(f.gate.receive(t,true))
            val w=checkNotNull(f.gate.prepare(t,true))
            r.onDiscard={if(ownerChange)f.active=false else f.now=1100L}
            assertFalse(f.gate.finish(w));assertFalse(w.current());assertEquals(1,r.deletes)
        }
    }
    @Test fun unconfirmedGrantOrCleanupHoldsUntilExactDisposalAndDoesNotPublish(){
        val f=Fixture();val (t,r)=f.launched();r.revoke=false;r.deleted=false
        assertFalse(f.gate.receive(t,true));assertTrue(f.gate.cleanupHeld)
        assertNull(f.gate.begin(true));assertFalse(f.gate.retryCleanup());assertEquals(1,f.alloc)
        r.revoke=true;r.deleted=true;assertTrue(f.gate.retryCleanup());assertFalse(f.gate.cleanupHeld)
        val (next,other)=f.launched();assertTrue(f.gate.receive(next,true))
        val w=checkNotNull(f.gate.prepare(next,true));other.deleted=false
        assertFalse(f.gate.finish(w));assertTrue(f.gate.cleanupHeld);assertFalse(w.current())
        assertNull(f.gate.begin(true))
    }
    @Test fun forgedTicketAndPriorGenerationCannotClaimOrCompleteCurrentFile(){
        val f=Fixture();val (old,r)=f.launched();f.gate.cancel(old)
        val fresh=checkNotNull(f.gate.begin(true));assertTrue(fresh.generation>old.generation)
        val forged=ChatCameraCaptureGate.Ticket(fresh.generation)
        assertNull(f.gate.claimLaunch(old,true));assertNull(f.gate.claimLaunch(forged,true))
        val new=checkNotNull(f.gate.claimLaunch(fresh,true))
        assertFalse(f.gate.receive(old,true));assertFalse(f.gate.receive(forged,true))
        assertEquals(1,r.deletes);assertEquals(0,new.deletes)
        assertTrue(f.gate.receive(fresh,true))
    }
    @Test fun rootFenceBlocksReplacementAcrossDisposedGateUntilExactCleanup(){
        val fence=ChatCameraRootFence()
        val first=checkNotNull(fence.reserve("private-root"))
        // A local gate can disappear with a failed cleanup. Do not complete
        // its token when either revocation or unlink is unconfirmed.
        assertNull(fence.reserve("private-root"))
        assertFalse(fence.complete(ChatCameraRootFence.Token("private-root")))
        assertNull(fence.reserve("private-root"))
        assertTrue(fence.complete(first))
        assertNotNull(fence.reserve("private-root"))
    }
    @Test fun repeatedOldCleanupCannotReleaseReplacementRootToken(){
        val fence=ChatCameraRootFence();val first=checkNotNull(fence.reserve("a"))
        assertTrue(fence.complete(first))
        val replacement=checkNotNull(fence.reserve("a"))
        assertTrue(fence.complete(first));assertNull(fence.reserve("a"))
        assertFalse(fence.complete(ChatCameraRootFence.Token("a")));assertNull(fence.reserve("a"))
        assertTrue(fence.complete(replacement));assertNotNull(fence.reserve("a"))
    }
    @Test fun oneRootCompletionCannotAffectOtherRootAndOnlyExactTokenCompletes(){
        val fence=ChatCameraRootFence()
        val a=checkNotNull(fence.reserve("a"));val b=checkNotNull(fence.reserve("b"))
        assertNull(fence.reserve("a"));assertNull(fence.reserve("b"))
        assertTrue(fence.complete(a));assertNull(fence.reserve("b"))
        assertNotNull(fence.reserve("a"));assertTrue(fence.complete(b));assertNotNull(fence.reserve("b"))
    }
    @Test fun disposedOldResourceNeverTouchesSameNameReplacementEvenOnRepeatedCalls(){
        val roots=ChatCameraRootFence();val guard=Any();val oldToken=checkNotNull(roots.reserve("root"))
        val old=ChatCameraResourceFence(guard,{roots.owns(oldToken)},{roots.complete(oldToken)})
        val calls=mutableListOf<String>()
        fun oldRevoke():Boolean {calls+="old-revoke";return true}
        fun oldUnlink():Boolean {calls+="old-unlink";return true}
        assertTrue(old.discard(::oldRevoke,::oldUnlink))
        val nextToken=checkNotNull(roots.reserve("root"))
        val next=ChatCameraResourceFence(guard,{roots.owns(nextToken)},{roots.complete(nextToken)})
        assertTrue(old.discard(::oldRevoke,::oldUnlink))
        assertFalse(old.revoke(::oldRevoke));assertFalse(old.bounded{calls+="old-read";true})
        assertEquals(listOf("old-revoke","old-unlink"),calls)
        assertTrue(roots.owns(nextToken));assertNull(roots.reserve("root"))
        assertTrue(next.bounded{calls+="replacement-read";true})
        assertTrue(next.discard({calls+="replacement-revoke";true},{calls+="replacement-unlink";true}))
        assertEquals(listOf("old-revoke","old-unlink","replacement-read","replacement-revoke","replacement-unlink"),calls)
    }
    @Test fun cleanupRequiresBothOperationsAndKeepsExactTokenUntilRetry(){
        val roots=ChatCameraRootFence();val guard=Any();val token=checkNotNull(roots.reserve("root"))
        val fence=ChatCameraResourceFence(guard,{roots.owns(token)},{roots.complete(token)})
        var revokes=0;var unlinks=0
        assertFalse(fence.discard({revokes++;false},{unlinks++;true}))
        assertEquals(1,revokes);assertEquals(1,unlinks);assertTrue(roots.owns(token))
        assertFalse(fence.discard({revokes++;true},{unlinks++;false}))
        assertEquals(2,revokes);assertEquals(2,unlinks);assertNull(roots.reserve("root"))
        assertTrue(fence.discard({revokes++;true},{unlinks++;true}))
        assertFalse(roots.owns(token));assertEquals(3,revokes);assertEquals(3,unlinks)
    }
    @Test fun resourceWithoutExactActiveTokenCannotInvokeAnyRawOperation(){
        val roots=ChatCameraRootFence();val guard=Any();val live=checkNotNull(roots.reserve("root"))
        val forged=ChatCameraRootFence.Token("root")
        val fence=ChatCameraResourceFence(guard,{roots.owns(forged)},{roots.complete(forged)})
        var io=0
        fun action():Boolean{io++;return true}
        assertFalse(fence.revoke(::action));assertFalse(fence.bounded(::action));assertFalse(fence.discard(::action,::action))
        assertEquals(0,io);assertTrue(roots.owns(live));assertNull(roots.reserve("root"))
    }
}
