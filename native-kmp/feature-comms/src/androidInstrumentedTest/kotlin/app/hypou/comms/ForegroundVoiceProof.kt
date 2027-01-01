package app.hypou.comms

import app.hypou.shared.*
import kotlinx.coroutines.*
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

/** Actual CallSignaling + NativeRoomLease, in-memory API and media test double.
 * No SDK, permission dialog, microphone, credential or provider activity. */
class ForegroundVoiceProof {
    private val a="00000000-0000-4000-8000-000000000001"
    private val b="00000000-0000-4000-8000-000000000002"
    private val id="00000000-0000-4000-8000-000000000003"
    private val thread="00000000-0000-4000-8000-000000000004"
    private fun row(status:String)="""[{"id":"$id","conversation_id":"$thread","caller_id":"$a","callee_id":"$b","kind":"audio","status":"$status"}]"""
    private val ticket="""{"call_session_id":"$id","conversation_id":"$thread","caller_id":"$a","callee_id":"$b","kind":"audio","room_name":"fixture-room","url":"wss://fixture.invalid","token":"synthetic-ticket"}"""
    private inner class Fixture(owner:String=a,enabled:Boolean=true){
        var visible=true;var mic=true;var ownerValid=true;var connects=0;var closes=0;var time=0L
        val calls=mutableListOf<ApiRequest>();val answers=ArrayDeque<ApiResponse>()
        var callback:((VoiceRoomEvent)->Unit)?=null
        var pending:CompletableDeferred<Unit>?=null
        val entered=CompletableDeferred<Unit>()
        var pendingSignal:CompletableDeferred<Unit>?=null
        val signalEntered=CompletableDeferred<Unit>()
        suspend fun verify(){check(ownerValid)}
        val signal=CallSignaling(owner,ApiTransport{request->
            calls+=request;val response=answers.removeFirst();pendingSignal?.let{signalEntered.complete(Unit);it.await()};response
        },"wss://fixture.invalid",{verify()},{true})
        val call=AndroidForegroundVoice(owner,signal,enabled,{visible},{mic},{time},{verify()},
            ForegroundVoiceMediaFactory{guard,event ->
                callback=event
                object:NativeCallMedia {
                    private var closed=false
                    override suspend fun connect(ticket:NativeRoomTicket) {
                        guard();connects++;entered.complete(Unit);pending?.await();guard()
                    }
                    override fun disconnect(){if(!closed){closes++;closed=true}}
                }
            })
        fun answer(body:String,status:Int=200){answers.add(ApiResponse(status,body))}
        fun payload()=Json.parseToJsonElement(calls.last().body!!).jsonObject
    }
    @Test fun disabledDeniedMicAndWrongOwnerNeverSignal()=runTest {
        val disabled=Fixture(enabled=false);disabled.call.start(thread);assertTrue(disabled.calls.isEmpty())
        val denied=Fixture();denied.mic=false;denied.call.start(thread);assertTrue(denied.calls.isEmpty())
        denied.mic=true;denied.ownerValid=false;denied.call.start(thread);assertTrue(denied.calls.isEmpty())
    }
    @Test fun localConnectionIsNotPeerAndExplicitEndCleansUp()=runTest {
        val f=Fixture();f.answer(ticket);f.call.start(thread)
        assertEquals(1,f.connects);assertEquals(CallPhase.RINGING,f.call.state.value.phase)
        f.callback!!(VoiceRoomEvent.Peer(a));assertEquals(CallPhase.RINGING,f.call.state.value.phase)
        f.callback!!(VoiceRoomEvent.Peer(b));assertEquals(CallPhase.CONNECTED,f.call.state.value.phase)
        f.answer(row("ended"));f.call.hangUp()
        assertEquals(1,f.closes);assertFalse(f.call.state.value.occupied)
        assertEquals("ended",f.payload()["status"]!!.jsonPrimitive.content)
    }
    @Test fun incomingRequiresCalleeAndExplicitConfirmedAcceptBeforeRoom()=runTest {
        val f=Fixture(owner=b);f.answer(row("ringing"));f.call.inspectIncoming(id,thread)
        assertEquals(0,f.connects);assertEquals(CallPhase.RINGING,f.call.state.value.phase)
        f.mic=false;f.call.accept();assertEquals(1,f.calls.size)
        f.mic=true;f.answer(row("accepted"));f.answer(ticket);f.call.accept()
        assertEquals(1,f.connects);assertEquals(CallPhase.ACCEPTED,f.call.state.value.phase)
        assertEquals("join",f.payload()["action"]!!.jsonPrimitive.content)
        f.call.background();assertEquals(1,f.closes)
    }
    @Test fun incomingWrongThreadOrCallerNeverOpensRoom()=runTest {
        val f=Fixture(owner=b);f.answer(row("ringing"));f.call.inspectIncoming(id,a)
        assertEquals(0,f.connects);assertFalse(f.call.state.value.occupied)
        val g=Fixture();g.answer(row("ringing"));g.call.inspectIncoming(id,thread)
        assertEquals(0,g.connects);assertFalse(g.call.state.value.occupied)
    }
    @Test fun ambiguousAcceptDoesNotRequestRoomOrRetry()=runTest {
        val f=Fixture(owner=b);f.answer(row("ringing"));f.call.inspectIncoming(id,thread)
        f.answer("[]");f.answer(row("accepted"));f.call.accept()
        assertEquals(0,f.connects);assertEquals(listOf("GET","PATCH","GET"),f.calls.map{it.method})
        assertFalse(f.call.state.value.occupied)
    }
    @Test fun backgroundDuringSuspendedConnectDropsLatePeerAndCloses()=runTest {
        val f=Fixture();f.pending=CompletableDeferred();f.answer(ticket)
        val job=async{runCatching{f.call.start(thread)}}
        f.entered.await();val old=f.callback!!
        f.visible=false;f.call.background();old(VoiceRoomEvent.Peer(b));f.pending!!.complete(Unit)
        assertTrue(job.await().isFailure);assertEquals(1,f.closes)
        assertFalse(f.call.state.value.occupied);assertNull(f.call.state.value.phase)
    }
    @Test fun staleMicPermissionDoesNotAcceptReplacementCall()=runTest {
        val f=Fixture(owner=b);f.mic=false;f.answer(row("ringing"));f.call.inspectIncoming(id,thread)
        val old=checkNotNull(f.call.permissionAttempt(thread,true))
        f.answer(row("ended"));f.call.refresh()
        val replacement="00000000-0000-4000-8000-000000000009"
        f.answer(row("ringing").replace(id,replacement));f.call.inspectIncoming(replacement,thread)
        f.mic=true;f.call.resumePermission(old)
        assertEquals(0,f.connects);assertEquals(listOf("GET","GET","GET"),f.calls.map{it.method})
        assertEquals(CallPhase.RINGING,f.call.state.value.phase)
        val accepted=checkNotNull(f.call.permissionAttempt(thread,true))
        f.answer(row("accepted").replace(id,replacement));f.answer(ticket.replace(id,replacement))
        f.call.resumePermission(accepted)
        assertEquals(1,f.connects);assertEquals("join",f.payload()["action"]!!.jsonPrimitive.content)
        f.call.resumePermission(accepted);assertEquals(1,f.connects)
        f.call.close()
    }
    @Test fun explicitEndBeforeStartReceiptCannotConnect()=runTest {
        val f=Fixture();f.pendingSignal=CompletableDeferred();f.answer(ticket)
        val work=async{runCatching{f.call.start(thread)}}
        f.signalEntered.await();assertTrue(f.call.state.value.occupied);assertNull(f.call.state.value.phase)
        f.call.hangUp();assertFalse(f.call.state.value.occupied)
        f.pendingSignal!!.complete(Unit);assertTrue(work.await().isFailure)
        assertEquals(0,f.connects);assertEquals(1,f.calls.size);assertNull(f.call.state.value.phase)
    }
    @Test fun foregroundPeerReentryAndLogoutRejectOldEvents()=runTest {
        val f=Fixture();f.answer(ticket);f.call.start(thread)
        val old=f.callback!!;f.call.background();f.answer(ticket);f.call.start(thread)
        old(VoiceRoomEvent.Peer(b));assertEquals(CallPhase.RINGING,f.call.state.value.phase)
        f.callback!!(VoiceRoomEvent.Peer(b));assertEquals(CallPhase.CONNECTED,f.call.state.value.phase)
        f.call.close();f.callback!!(VoiceRoomEvent.Peer(b));assertFalse(f.call.state.value.occupied)
        f.call.start(thread);assertEquals(2,f.calls.size);assertEquals(2,f.closes)
    }
    @Test fun incomingRingingLabelDeclinesThroughExactExistingHangUpWithoutConnecting()=runTest {
        val f=Fixture(owner=b);f.answer(row("ringing"));f.call.inspectIncoming(id,thread)
        assertEquals("Recusar",voiceTerminationLabel(f.call.state.value))
        assertEquals("Encerrar",voiceTerminationLabel(ForegroundVoiceState(CallPhase.RINGING,true,incoming=false)))
        assertEquals("Encerrar",voiceTerminationLabel(ForegroundVoiceState(CallPhase.ACCEPTED,true,incoming=true)))
        assertEquals("Encerrar",voiceTerminationLabel(ForegroundVoiceState(CallPhase.CONNECTED,true,incoming=true)))
        f.answer(row("declined"));f.call.hangUp()
        assertEquals("declined",f.payload()["status"]!!.jsonPrimitive.content)
        assertEquals(listOf("GET","PATCH"),f.calls.map{it.method})
        assertEquals(0,f.connects);assertEquals(0,f.closes);assertFalse(f.call.state.value.occupied)
    }
}
