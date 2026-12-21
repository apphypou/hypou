package app.hypou.comms

import app.hypou.shared.*
import kotlin.test.*
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.async
import kotlinx.serialization.json.*

class NativeCallTest {
    val a="11111111-1111-4111-8111-111111111111";val b="22222222-2222-4222-8222-222222222222"
    val t="33333333-3333-4333-8333-333333333333";val id="44444444-4444-4444-8444-444444444444"
    val origin="wss://room.example.invalid";val call=NativeCall(id,t,a,b,CallKind.AUDIO)
    private fun row(s:CallStatus)=NativeCallRow(call,s)
    private fun flow(owner:String=a,s:CallStatus=CallStatus.RINGING)=NativeCallFlow(owner,row(s),1000)
    private fun json(s:CallStatus)=buildJsonObject{put("id",id);put("conversation_id",t);put("caller_id",a);put("callee_id",b);put("kind","audio");put("status",s.name.lowercase())}
    private fun ticket(url:String=origin,conv:String=t)=buildJsonObject{put("call_session_id",id);put("conversation_id",conv);put("caller_id",a);put("callee_id",b);put("kind","audio");put("url",url);put("token","fixture-only");put("room_name","fixture-room")}
    @Test fun outgoingRingTimeoutIs45SecondsAndWritesMissedOnlyOnce(){
        val f=flow();assertNull(f.timeout(45999));val m=assertNotNull(f.timeout(46000));assertEquals(CallStatus.MISSED,m.desired)
        assertNull(f.timeout(46001));assertTrue(f.reconcile(m,row(CallStatus.MISSED),46001));assertEquals(CallPhase.FINISHED,f.phase)
        assertFalse(f.received(row(CallStatus.ACCEPTED),46002));assertFalse(f.peerJoined(id,b));assertNull(f.hangUp())
    }
    @Test fun acceptVsTimeoutUsesCanonicalRowAndAcceptedDeadlineIsNotExtendedByDuplicates(){
        val f=flow();val missed=assertNotNull(f.timeout(46000))
        assertTrue(f.reconcile(missed,row(CallStatus.ACCEPTED),46001))
        f.received(row(CallStatus.ACCEPTED),69000);f.received(row(CallStatus.RINGING),71000)
        assertEquals(CallPhase.ACCEPTED,f.phase);assertNull(f.timeout(76000));assertEquals(CallStatus.ENDED,f.timeout(76001)?.desired)
    }
    @Test fun onlyRemotePeerCancelsWaitingAndReconnectIsNotAnEnd(){
        val f=flow();f.received(row(CallStatus.ACCEPTED),2000)
        assertFalse(f.peerJoined(id,a));assertFalse(f.peerJoined(t,b));assertTrue(f.peerJoined(id,b))
        assertEquals(CallPhase.CONNECTED,f.phase);assertNull(f.timeout(80000))
        f.reconnecting();assertNull(f.timeout(110000));assertTrue(f.peerJoined(id,b));assertEquals(CallStatus.ENDED,f.hangUp()?.desired)
    }
    @Test fun calleeActionsDontInventAcceptanceOrMissed(){
        val f=flow(b);assertNull(f.timeout(999999));assertFalse(f.peerJoined(id,a));assertEquals(CallStatus.ACCEPTED,f.accept()?.desired)
        assertNull(f.decline());assertEquals(CallPhase.RINGING,f.phase);f.received(row(CallStatus.ACCEPTED),5);assertTrue(f.peerJoined(id,a))
        assertEquals(CallStatus.DECLINED,flow(b).hangUp()?.desired);assertNull(flow().accept());assertNull(flow().decline())
    }
    @Test fun logoutInvalidatesPendingCompletionsAndNeverWrites(){
        val f=flow(b);val m=assertNotNull(f.decline());f.logout()
        assertFalse(f.reconcile(m,row(CallStatus.DECLINED),2));assertFalse(f.received(row(CallStatus.ENDED),3))
        assertNull(f.timeout(100000));assertNull(f.hangUp());assertEquals(CallPhase.DETACHED,f.phase)
        assertFails{flow(t)};assertFalse(flow().received(NativeCallRow(call.copy(conversation=b),CallStatus.ENDED),3))
    }
    @Test fun ticketShapeMatchesLegacyAndCannotEscapeExpectedRoomOriginOrScope()=runTest{
        val calls=mutableListOf<ApiRequest>();var reply=ticket()
        val outgoing=CallSignaling(a,ApiTransport{calls+=it;ApiResponse(200,reply.toString())},origin,{},{true})
        val v=outgoing.start(t,CallKind.AUDIO);assertEquals("NativeRoomTicket(redacted)",v.toString());assertEquals(call,v.call)
        val req=calls.single();assertTrue(req.authenticated);assertEquals(listOf("functions","v1","livekit-token"),req.path)
        assertEquals(buildJsonObject{put("action","start");put("conversation_id",t);put("kind","audio")},Json.parseToJsonElement(req.body!!))
        reply=ticket("wss://different.example.invalid");assertFails{outgoing.start(t,CallKind.AUDIO)}
        reply=ticket(conv=a);assertFails{outgoing.start(t,CallKind.AUDIO)}
    }
    @Test fun neverJoinsBeforeAcceptanceOrAfterTerminalAnd409IsNotRetried()=runTest{
        var count=0;var status=200;val io=CallSignaling(b,ApiTransport{ count++
            val body=Json.parseToJsonElement(it.body!!).jsonObject;assertEquals("join",body["action"]?.jsonPrimitive?.content)
            assertEquals(id,body["call_session_id"]?.jsonPrimitive?.content);ApiResponse(status,ticket().toString()) },origin,{},{true})
        for(s in listOf(CallStatus.RINGING,CallStatus.DECLINED,CallStatus.ENDED,CallStatus.MISSED))assertFails{io.joinAccepted(row(s))}
        assertEquals(0,count);assertEquals(call,io.joinAccepted(row(CallStatus.ACCEPTED)).call)
        status=410;assertFailsWith<CallUnavailable>{io.joinAccepted(row(CallStatus.ACCEPTED))}
        var starts=0;val un=CallSignaling(a,ApiTransport{starts++;throw ApiHttpException(409)},origin,{},{true})
        assertFailsWith<CallUnavailable>{un.start(t,CallKind.AUDIO)};assertEquals(1,starts)
    }
    @Test fun pairScopedMutationReturnsOnlyMatchingCanonicalReceiptAndRejectsStaleWrite()=runTest{
        val reqs=mutableListOf<ApiRequest>();var reply="[]";val io=CallSignaling(b,ApiTransport{reqs+=it;ApiResponse(200,reply)},origin,{},{true})
        val m=assertNotNull(flow(b).accept());assertFailsWith<CallReconcileRequired>{io.apply(m)}
        val q=reqs.single();assertEquals("PATCH",q.method);assertEquals("eq.ringing",q.query["status"]);assertEquals("eq.$id",q.query["id"])
        assertEquals("return=representation",q.headers["Prefer"]);assertEquals("(caller_id.eq.$b,callee_id.eq.$b)",q.query["or"])
        reply="["+json(CallStatus.MISSED)+"]";assertEquals(CallStatus.MISSED,io.fetch(id).status);assertEquals("GET",reqs.last().method)
        assertFailsWith<CallReconcileRequired>{io.apply(m)};reply="["+json(CallStatus.ACCEPTED)+"]";assertEquals(CallStatus.ACCEPTED,io.apply(m).status)
        val n=reqs.size;assertFails{io.apply(assertNotNull(flow().timeout(46000)))};assertEquals(n,reqs.size)
    }
    @Test fun revokedLeaseDuringTokenReplyAndNoTermsNeverConnect()=runTest{
        var live=true;var allowed=false;var hits=0
        val io=CallSignaling(a,ApiTransport{hits++;live=false;ApiResponse(200,ticket().toString())},origin,{check(live)},{allowed})
        assertFails{io.start(t,CallKind.AUDIO)};assertEquals(0,hits);allowed=true;assertFails{io.start(t,CallKind.AUDIO)}
        assertEquals(1,hits);assertFails{io.fetch(id)};assertEquals(1,hits)
    }
    @Test fun permissionAndNativeRoomAreNotTouchedAfterLogoutOrBeforeAccepted(){
        val callee=flow(b);var connects=0;var disconnects=0
        val media=object:NativeCallMedia{
            override suspend fun connect(ticket:NativeRoomTicket){connects++}
            override fun disconnect(){disconnects++}
        }
        val ticket=NativeRoomTicket(call,"room",origin,"fixture");val owner=NativeRoomLease(callee,media,{})
        runTest{
            assertFails{owner.connect(ticket)};assertEquals(0,connects)
            callee.received(row(CallStatus.ACCEPTED),0);owner.connect(ticket);assertEquals(1,connects)
            assertFails{owner.connect(ticket)};assertEquals(1,connects);callee.logout();owner.close()
            assertFails{owner.connect(ticket)};assertEquals(1,connects);assertTrue(disconnects>0)
        }
    }
    @Test fun delayedNativeJoinDisconnectedAgainWhenLogoutWon()=runTest{
        val f=flow();var liveRooms=0;var disconnects=0
        val begin=kotlinx.coroutines.CompletableDeferred<Unit>();val release=kotlinx.coroutines.CompletableDeferred<Unit>()
        val media=object:NativeCallMedia{
            override suspend fun connect(ticket:NativeRoomTicket){begin.complete(Unit);release.await();liveRooms++}
            override fun disconnect(){liveRooms=0;disconnects++}
        }
        val holder=NativeRoomLease(f,media,{})
        val result=async { runCatching{holder.connect(NativeRoomTicket(call,"room",origin,"fixture"))} }
        begin.await();f.logout();holder.close();release.complete(Unit)
        assertTrue(result.await().isFailure);assertEquals(0,liveRooms);assertTrue(disconnects>=2)
    }

    @Test fun queuedDisconnectCannotEndReplacementEvenForSameAccountAndCallID(){
        val previous=flow(s=CallStatus.ACCEPTED);val replacement=flow(s=CallStatus.ACCEPTED)
        previous.logout()
        assertNull(replacement.hangUpFor(previous))
        assertFalse(replacement.confirmationPending)
        val legitimate=assertNotNull(replacement.hangUpFor(replacement))
        assertEquals(CallStatus.ENDED,legitimate.desired);assertTrue(replacement.ownsPending(legitimate))
    }
    @Test fun oldBackgroundMutationCannotCloseReplacementMediaBeforeIdentityCheck(){
        val old=flow(s=CallStatus.ACCEPTED);val command=assertNotNull(old.hangUp())
        assertTrue(old.ownsPending(command));old.logout()
        val replacement=flow(s=CallStatus.ACCEPTED);val next=assertNotNull(replacement.hangUp())
        assertFalse(old.ownsPending(command));assertFalse(replacement.ownsPending(command));assertTrue(replacement.ownsPending(next))
        replacement.reconcile(next,row(CallStatus.ENDED),5000);assertFalse(replacement.ownsPending(next))
    }

    @Test fun replacingCallOrAccountStopsOldQueuedRoomEffects(){
        val old=flow(s=CallStatus.ACCEPTED);val backgroundCommand=assertNotNull(old.hangUp());old.logout()
        for ((who,nextCall) in listOf(a to call, a to call.copy(id=t,conversation=id), b to call.copy(id=t,caller=b,callee=a))){
            val next=NativeCallFlow(who,NativeCallRow(nextCall,CallStatus.ACCEPTED),2000)
            var roomCloses=0;var writes=0
            fun execute(m:CallMutation){if(next.ownsPending(m)){roomCloses++;writes++}}
            // Queued operations arrive after the old room has been detached.
            next.hangUpFor(old)?.let(::execute);execute(backgroundCommand)
            assertEquals(0,roomCloses);assertEquals(0,writes);assertEquals(CallPhase.ACCEPTED,next.phase)
            val valid=assertNotNull(next.hangUpFor(next));execute(valid)
            assertEquals(1,roomCloses);assertEquals(1,writes)
        }
    }
}
