package app.hypou.bridge

import org.junit.Assert.*
import org.junit.Test

class AndroidChatNotificationTapTest {
    private val a="10000000-0000-4000-8000-000000000001"
    private val b="10000000-0000-4000-8000-000000000002"
    private val id="20000000-0000-4000-8000-000000000001"
    private val th="30000000-0000-4000-8000-000000000001"
    private val scope=Any()
    private var foreground=true
    private var time=10L
    private val replay=AndroidChatNotificationTap.ProcessReplay()
    private val gate=AndroidChatNotificationTap(a,scope,{foreground},{time},replay,true)
    private fun hint(kind:String="message",delivery:String=id,thread:String=th)=AndroidChatNotificationTap.Hint(kind,delivery,thread)
    private fun proof(s:Any=scope,owner:String=a,delivery:String=id,thread:String=th,
                      kind:AndroidChatNotificationTap.Kind=AndroidChatNotificationTap.Kind.MESSAGE,deadline:Long=110L)=
        AndroidChatNotificationTap.TrustedDelivery(s,owner,delivery,thread,kind,deadline)
    private fun member(p:AndroidChatNotificationTap.Permit,s:Any=scope,owner:String=a,thread:String=th,allowed:Boolean=true)=
        AndroidChatNotificationTap.Membership(p,s,owner,thread,allowed)
    private val tap=AndroidChatNotificationTap.Action.DEFAULT_TAP
    private fun begin()=gate.begin(tap,hint(),proof())
    private fun deny(p:AndroidChatNotificationTap.Permit?,m:AndroidChatNotificationTap.Membership?)=
        assertFalse(gate.finish(checkNotNull(p),m){ fail("unexpected preview") })

    @Test fun defaultOffAndPayloadWithoutDeliveryBindingNeverMintPermit(){
        val off=AndroidChatNotificationTap(a,scope,{true},{time},replay)
        assertNull(off.begin(tap,hint(),proof()));assertNull(gate.begin(tap,hint(),null))
    }
    @Test fun foregroundCallDismissAndUnknownActionNeverStartRead(){
        for(action in AndroidChatNotificationTap.Action.values().filter{it!=tap})
            assertNull(gate.begin(action,hint("call"),proof(kind=AndroidChatNotificationTap.Kind.CALL)))
    }
    @Test fun expectedTypesYieldOnlyPreviewAfterSeparateMembership(){
        for(k in AndroidChatNotificationTap.Kind.values()){
            val gate=AndroidChatNotificationTap(a,scope,{true},{time},AndroidChatNotificationTap.ProcessReplay(),true)
            val p=checkNotNull(gate.begin(tap,hint(k.wire),proof(kind=k)))
            var previews=emptyList<String>()
            assertEquals(th,p.thread);assertTrue(previews.isEmpty())
            assertTrue(gate.finish(p,member(p)){ previews+=it })
            assertEquals(listOf(th),previews)
            assertFalse(gate.finish(p,member(p)){fail()})
        }
    }
    @Test fun foreignLeaseOwnerDeliveryThreadOrKindCannotMintPermit(){
        for(x in listOf(proof(s=Any()),proof(owner=b),proof(delivery=b),proof(thread=b),proof(kind=AndroidChatNotificationTap.Kind.CALL)))
            assertNull(gate.begin(tap,hint(),x))
        assertNull(gate.begin(tap,hint("open_url"),proof()))
    }
    @Test fun impossibleTargetOrMissingCorrelationNeverProducesLink(){
        for(s in listOf("","123","00000000-0000-0000-0000-000000000000","https://invalid.test","/chat/anything",th+"\n"))
            assertNull(gate.begin(tap,hint(thread=s),proof(thread=s)))
        assertNull(gate.begin(tap,hint(delivery=""),proof(delivery="")))
    }
    @Test fun staleAndFarFutureEvidenceRejected(){for(t in listOf(9L,10L,120011L,Long.MAX_VALUE))assertNull(gate.begin(tap,hint(),proof(deadline=t)))}
    @Test fun membershipResponseForOtherSessionCannotCommit(){val p=checkNotNull(begin());deny(p,member(p,s=Any()))}
    @Test fun anotherOwnersMembershipCannotCommit(){val p=checkNotNull(begin());deny(p,member(p,owner=b))}
    @Test fun membershipForDifferentThreadCannotCommit(){val p=checkNotNull(begin());deny(p,member(p,thread=b))}
    @Test fun deniedMembershipRetiresPermitAndBlocksReplay(){val p=checkNotNull(begin());deny(p,member(p,allowed=false));deny(p,member(p));assertNull(begin())}
    @Test fun noMembershipNoPreview(){deny(begin(),null)}
    @Test fun lostForegroundDoesNotReplayAfterResume(){val p=checkNotNull(begin());foreground=false;deny(p,member(p));foreground=true;assertNull(begin())}
    @Test fun retiredRouteAndOldPermitNeverOpen(){val p=checkNotNull(begin());gate.retire();deny(p,member(p));assertNull(begin())}
    @Test fun outstandingPermitDoesNotAcceptForgedOrParallelCompletion(){
        val p=checkNotNull(begin());val fake=AndroidChatNotificationTap.Permit(th)
        deny(fake,member(p));assertNull(gate.begin(tap,hint(delivery=b),proof(delivery=b)))
        assertTrue(gate.finish(checkNotNull(p),member(p)){})
    }
    @Test fun staleCompletionCannotConsumeFreshPermitAndClockRegressionRetires(){
        val old=checkNotNull(begin());time=110L
        val fresh=checkNotNull(gate.begin(tap,hint(delivery=b),proof(delivery=b,deadline=120)))
        deny(old,member(old));time=109L;deny(fresh,member(fresh));time=112L;assertNull(begin())
    }
    @Test fun duplicateDeliveryNeverReopensAndBoundRejectsInsteadOfEviction(){
        for(i in 1..1024){
            val d="44444444-0000-4000-8000-"+i.toString().padStart(12,'0')
            val p=checkNotNull(gate.begin(tap,hint(delivery=d),proof(delivery=d)))
            assertTrue(gate.finish(p,member(p)){});assertNull(gate.begin(tap,hint(delivery=d),proof(delivery=d)))
        }
        assertNull(begin())
    }
    @Test fun completionAtDeadlineDoesNotOpen(){val p=checkNotNull(begin());time=110L;deny(p,member(p))}
    @Test fun sameThreadMembershipReadForPreviousTapCannotAuthorizeReplacement(){
        val old=checkNotNull(begin());val oldResponse=member(old);time=110L
        val fresh=checkNotNull(gate.begin(tap,hint(delivery=b),proof(delivery=b,deadline=130)))
        deny(fresh,oldResponse);deny(fresh,member(fresh))
    }
    @Test fun sameDeliveryRejectedAcrossRouteAndOwnerReplacements(){
        val old=checkNotNull(begin())
        gate.retire()
        val nextScope=Any()
        val next=AndroidChatNotificationTap(b,nextScope,{true},{time},replay,true)
        assertNull(next.begin(tap,hint(),proof(s=nextScope,owner=b)))
        val p=checkNotNull(next.begin(tap,hint(delivery=b),proof(s=nextScope,owner=b,delivery=b)))
        deny(old,member(old))
        assertTrue(next.finish(p,member(p,s=nextScope,owner=b)){})
    }
    @Test fun rejectedProofDoesNotConsumeDeliveryAcrossRouteReplacement(){
        assertNull(gate.begin(tap,hint(),proof(owner=b)))
        val nextScope=Any()
        val next=AndroidChatNotificationTap(b,nextScope,{true},{time},replay,true)
        assertNotNull(next.begin(tap,hint(),proof(s=nextScope,owner=b)))
    }
    @Test fun wrongThreadCannotNavigateAndCannotStealPendingPermit(){
        val p=checkNotNull(begin());var caught=false
        val worker=Thread{try{gate.finish(p,member(p)){fail()}}catch(_:IllegalStateException){caught=true}}
        worker.start();worker.join();assertTrue(caught);assertTrue(gate.finish(p,member(p)){})
    }
}
