package app.hypou.comms

import app.hypou.shared.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.*
import kotlin.test.*

class GlobalIncomingCallDiscoveryTest {
    private val owner="11111111-1111-4111-8111-111111111111"
    private val caller="22222222-2222-4222-8222-222222222222"
    private val thread="33333333-3333-4333-8333-333333333333"
    private val id="44444444-4444-4444-8444-444444444444"
    private val otherId="55555555-5555-4555-8555-555555555555"
    private val otherThread="66666666-6666-4666-8666-666666666666"
    private fun row(callId:String=id,c:String=caller,p:String=owner,t:String=thread,k:String="audio",s:String="ringing")=
        buildJsonObject{put("id",callId);put("conversation_id",t);put("caller_id",c);put("callee_id",p);put("kind",k);put("status",s)}
    private fun body(vararg r:JsonObject)=JsonArray(r.toList()).toString()
    private fun fixture(list:ApiResponse=ApiResponse(200,body(row())),
                        canonical:ApiResponse=ApiResponse(200,body(row())),
                        calls:MutableList<ApiRequest> = mutableListOf(),
                        verify:suspend ()->Unit={}) : GlobalIncomingCallRead {
        val wire=ApiTransport{r->calls+=r;if("id" in r.query)canonical else list}
        val signal=CallSignaling(owner,wire,"wss://fixture.example.invalid",verify,{error("Read must never check call terms or request media.")})
        return GlobalIncomingCallRead(owner,wire,verify,signal::fetch)
    }
    @Test fun globalOwnerReadAndCanonicalConfirmationUseOnlyExactAuthenticatedGet()=runTest{
        val calls=mutableListOf<ApiRequest>();var checks=0
        val result=fixture(calls=calls,verify={checks++}).discover{true}
        assertEquals(thread,(result as IncomingDiscoveryResult.Ringing).call.conversation)
        assertEquals(2,calls.size);assertTrue(checks>=6)
        assertTrue(calls.all{it.method=="GET" && it.path==listOf("rest","v1","call_sessions") && it.authenticated && it.body==null})
        val columns="id,conversation_id,caller_id,callee_id,kind,status"
        assertEquals(mapOf("callee_id" to "eq.$owner","kind" to "eq.audio","status" to "eq.ringing","select" to columns,"limit" to "2"),calls[0].query)
        assertEquals(mapOf("id" to "eq.$id","or" to "(caller_id.eq.$owner,callee_id.eq.$owner)","select" to columns),calls[1].query)
    }
    @Test fun noOrAmbiguousOrForeignOrMalformedGlobalHintNeverCanonicalFetches()=runTest{
        val cases=listOf(
            ApiResponse(200,"[]") to IncomingDiscoveryResult.None,
            ApiResponse(200,body(row(),row(otherId))) to IncomingDiscoveryResult.Unavailable,
            ApiResponse(200,body(row(p=caller))) to IncomingDiscoveryResult.Unavailable,
            ApiResponse(200,body(row(c=owner))) to IncomingDiscoveryResult.Unavailable,
            ApiResponse(200,body(row(k="video"))) to IncomingDiscoveryResult.Unavailable,
            ApiResponse(200,body(row(s="accepted"))) to IncomingDiscoveryResult.Unavailable,
            ApiResponse(200,body(row(callId="bad"))) to IncomingDiscoveryResult.Unavailable,
            ApiResponse(200,body(buildJsonObject{row().forEach{(k,v)->put(k,v)};put("room_name","unexpected")})) to IncomingDiscoveryResult.Unavailable,
            ApiResponse(200,"{}") to IncomingDiscoveryResult.Unavailable,
            ApiResponse(200,"["+" ".repeat(16384)+"]") to IncomingDiscoveryResult.Unavailable,
            ApiResponse(403,"[]") to IncomingDiscoveryResult.Unavailable
        )
        cases.forEach{(list,expected)->
            val calls=mutableListOf<ApiRequest>();assertSame(expected,fixture(list=list,calls=calls).discover{true})
            assertEquals(1,calls.size)
        }
    }
    @Test fun changedCanonicalStatusIdentityOrThreadNeverPublishesRinging()=runTest{
        for(reply in listOf(body(row(s="ended")),body(row(t=otherThread)),body(row(callId=otherId)),body(row(c=otherId)),body(row(k="video")))){
            val calls=mutableListOf<ApiRequest>()
            assertSame(IncomingDiscoveryResult.Unavailable,fixture(canonical=ApiResponse(200,reply),calls=calls).discover{true})
            assertEquals(2,calls.size)
        }
    }
    @Test fun ownerRetiredDuringHeldGlobalReadNeverConfirmsOrPublishes()=runTest{
        var admitted=true;val entered=CompletableDeferred<Unit>();val release=CompletableDeferred<Unit>();var canonicalCalls=0
        val wire=ApiTransport{entered.complete(Unit);release.await();ApiResponse(200,body(row()))}
        val read=GlobalIncomingCallRead(owner,wire,{}){canonicalCalls++;NativeCallRow(NativeCall(id,thread,caller,owner,CallKind.AUDIO),CallStatus.RINGING)}
        val controller=GlobalIncomingCallAlertController(read,{admitted},{true},{true})
        val job=async{controller.refresh()}
        entered.await();admitted=false;controller.close();release.complete(Unit)
        assertFailsWith<CancellationException>{job.await()}
        assertSame(GlobalIncomingAlertState.Idle,controller.state.value);assertEquals(0,canonicalCalls)
    }
    @Test fun replacementRefreshCannotBeClearedOrOverwrittenByOlderHeldCanonicalRead()=runTest{
        val entered=CompletableDeferred<Unit>();val release=CompletableDeferred<Unit>();var reads=0
        val wire=ApiTransport{reads++;ApiResponse(200,body(if(reads==1)row() else row(otherId,t=otherThread)))}
        val read=GlobalIncomingCallRead(owner,wire,{}){candidate->
            if(candidate==id){entered.complete(Unit);release.await();NativeCallRow(NativeCall(id,thread,caller,owner,CallKind.AUDIO),CallStatus.RINGING)}
            else NativeCallRow(NativeCall(otherId,otherThread,caller,owner,CallKind.AUDIO),CallStatus.RINGING)
        }
        val ctrl=GlobalIncomingCallAlertController(read,{true},{true},{true})
        val old=async{ctrl.refresh()};entered.await();ctrl.refresh()
        val fresh=assertIs<GlobalIncomingAlertState.Ringing>(ctrl.state.value)
        release.complete(Unit);assertFailsWith<CancellationException>{old.await()}
        assertSame(fresh,ctrl.state.value);assertEquals(otherThread,ctrl.inspect(fresh.notice))
    }
    @Test fun localDismissAndInspectRequireExactCurrentNoticeAndDoNotWrite()=runTest{
        val calls=mutableListOf<ApiRequest>();var foreground=true
        val ctrl=GlobalIncomingCallAlertController(fixture(calls=calls),{true},{foreground},{true})
        ctrl.refresh();val old=assertIs<GlobalIncomingAlertState.Ringing>(ctrl.state.value).notice
        ctrl.refresh();val next=assertIs<GlobalIncomingAlertState.Ringing>(ctrl.state.value).notice
        assertNull(ctrl.inspect(old));assertFalse(ctrl.dismiss(old));assertTrue(ctrl.dismiss(next));assertNull(ctrl.inspect(next))
        ctrl.refresh();val latest=assertIs<GlobalIncomingAlertState.Ringing>(ctrl.state.value).notice
        foreground=false;assertNull(ctrl.inspect(latest));assertSame(GlobalIncomingAlertState.Idle,ctrl.state.value)
        assertTrue(calls.all{it.method=="GET"});assertEquals(6,calls.size)
    }
    @Test fun reentrantCurrentnessRetirementCannotReleaseOldThreadAndClosedInstanceNeverRearms()=runTest{
        val calls=mutableListOf<ApiRequest>();var reenter=false
        lateinit var ctrl:GlobalIncomingCallAlertController
        ctrl=GlobalIncomingCallAlertController(fixture(calls=calls),{
            if(reenter)ctrl.close()
            true
        },{true},{true})
        ctrl.refresh();val old=assertIs<GlobalIncomingAlertState.Ringing>(ctrl.state.value).notice
        reenter=true;assertNull(ctrl.inspect(old));assertSame(GlobalIncomingAlertState.Idle,ctrl.state.value)
        reenter=false;ctrl.refresh();assertSame(GlobalIncomingAlertState.Idle,ctrl.state.value);assertEquals(2,calls.size)
    }
    @Test fun unavailableOrCanceledReadClearsPreviouslyPresentedCallWithoutNewAction()=runTest{
        var fail=false;var cancel=false;var requests=0
        val wire=ApiTransport{requests++;if(cancel)throw CancellationException("fixture");ApiResponse(if(fail)503 else 200,body(row()))}
        val signal=CallSignaling(owner,wire,"wss://fixture.example.invalid",{},{true})
        val ctrl=GlobalIncomingCallAlertController(GlobalIncomingCallRead(owner,wire,{},signal::fetch),{true},{true},{true})
        ctrl.refresh();assertIs<GlobalIncomingAlertState.Ringing>(ctrl.state.value)
        fail=true;ctrl.refresh();assertSame(GlobalIncomingAlertState.Unavailable,ctrl.state.value)
        cancel=true;assertFailsWith<CancellationException>{ctrl.refresh()};assertSame(GlobalIncomingAlertState.Idle,ctrl.state.value)
        assertEquals(4,requests)
    }
    @Test fun duplicateDecodedListKeysAndNestedValuesAreHeldBeforeCanonicalRead()=runTest{
        val canonicalRow=row().toString()
        val duplicate=canonicalRow.replace("{","{\"id\":\"$otherId\",")
        val escapedDuplicate=canonicalRow.replace("{","{\"\\u0069d\":\"$otherId\",")
        val nested=canonicalRow.replace("\"kind\":\"audio\"","\"kind\":{\"kind\":\"audio\"}")
        val trailing=canonicalRow.dropLast(1)+",}"
        val foreign=canonicalRow.replace("{","{\"extra\":\"value\",")
        for(raw in listOf(duplicate,escapedDuplicate,nested,trailing,foreign)){
            val calls=mutableListOf<ApiRequest>()
            assertSame(IncomingDiscoveryResult.Unavailable,fixture(list=ApiResponse(200,"[$raw]"),calls=calls).discover{true})
            assertEquals(1,calls.size)
        }
        val reordered=buildJsonObject{row().entries.reversed().forEach{(k,v)->put(k,v)}}.toString()
        val escaped=reordered.replace("\"id\"","\"\\u0069d\"")
        val calls=mutableListOf<ApiRequest>()
        assertIs<IncomingDiscoveryResult.Ringing>(fixture(list=ApiResponse(200," \n [ \t $escaped \r ] "),calls=calls).discover{true})
        assertEquals(2,calls.size)
    }
    @Test fun synchronousCancellationOfAnyInitialOrConsumedPredicateRetiresOnlyItsNotice()=runTest{
        for(predicate in 0..2)for(at in (if(predicate==2)1..4 else 1..2))for(dismiss in listOf(false,true)){
            var gesture=false;var hits=0
            fun permit(p:Int):Boolean {
                if(gesture && p==predicate && ++hits==at)throw CancellationException("fixture")
                return true
            }
            val calls=mutableListOf<ApiRequest>()
            val ctrl=GlobalIncomingCallAlertController(fixture(calls=calls),{permit(0)},{permit(1)},{permit(2)})
            ctrl.refresh()
            val notice=assertIs<GlobalIncomingAlertState.Ringing>(ctrl.state.value).notice
            gesture=true
            if(dismiss)assertFalse(ctrl.dismiss(notice)) else assertNull(ctrl.inspect(notice))
            assertSame(GlobalIncomingAlertState.Idle,ctrl.state.value)
            gesture=false
            assertNull(ctrl.inspect(notice));assertFalse(ctrl.dismiss(notice))
            assertEquals(2,calls.size)
        }
    }
    @Test fun cancellationAfterReentrantReplacementOrCloseNeverRetiresReplacement()=runTest{
        for(at in listOf(1,2)){
            var gesture=false;var hits=0
            val calls=mutableListOf<ApiRequest>()
            lateinit var ctrl:GlobalIncomingCallAlertController
            ctrl=GlobalIncomingCallAlertController(fixture(calls=calls),{
                if(gesture && ++hits==at){
                    gesture=false
                    launch(start=CoroutineStart.UNDISPATCHED){ctrl.refresh()}
                    throw CancellationException("old fixture")
                }
                true
            },{true},{true})
            ctrl.refresh()
            val old=assertIs<GlobalIncomingAlertState.Ringing>(ctrl.state.value).notice
            gesture=true;assertNull(ctrl.inspect(old))
            val fresh=assertIs<GlobalIncomingAlertState.Ringing>(ctrl.state.value).notice
            assertNotSame(old,fresh);assertEquals(thread,ctrl.inspect(fresh));assertEquals(4,calls.size)
        }
        var gesture=false
        lateinit var ctrl:GlobalIncomingCallAlertController
        ctrl=GlobalIncomingCallAlertController(fixture(),{if(gesture){ctrl.close();throw CancellationException("retired fixture")};true},{true},{true})
        ctrl.refresh();val old=assertIs<GlobalIncomingAlertState.Ringing>(ctrl.state.value).notice
        gesture=true;assertFalse(ctrl.dismiss(old));assertSame(GlobalIncomingAlertState.Idle,ctrl.state.value)
        gesture=false;ctrl.refresh();assertSame(GlobalIncomingAlertState.Idle,ctrl.state.value)
    }
    @Test fun liveEnabledLeaseDeniesGestureAndHeldRefreshWithoutAnotherRead()=runTest{
        var enabled=true
        val calls=mutableListOf<ApiRequest>()
        val ctrl=GlobalIncomingCallAlertController(fixture(calls=calls),{true},{true},{enabled})
        ctrl.refresh();val old=assertIs<GlobalIncomingAlertState.Ringing>(ctrl.state.value).notice
        enabled=false;assertNull(ctrl.inspect(old));assertSame(GlobalIncomingAlertState.Idle,ctrl.state.value)
        ctrl.refresh();assertSame(GlobalIncomingAlertState.Idle,ctrl.state.value);assertEquals(2,calls.size)
        val entered=CompletableDeferred<Unit>();val release=CompletableDeferred<Unit>();var confirms=0
        val wire=ApiTransport{entered.complete(Unit);release.await();ApiResponse(200,body(row()))}
        val read=GlobalIncomingCallRead(owner,wire,{}){confirms++;NativeCallRow(NativeCall(id,thread,caller,owner,CallKind.AUDIO),CallStatus.RINGING)}
        enabled=true;val held=GlobalIncomingCallAlertController(read,{true},{true},{enabled})
        val job=async{held.refresh()};entered.await();enabled=false;release.complete(Unit)
        assertFailsWith<CancellationException>{job.await()}
        assertSame(GlobalIncomingAlertState.Idle,held.state.value);assertEquals(0,confirms)
    }
    @Test fun readOnlyHostFactoryNeedsNoRoomConfigurationAndUsesCanonicalParticipantGet()=runTest{
        val requests=mutableListOf<ApiRequest>();var checks=0
        val wire=ApiTransport{q->requests+=q;ApiResponse(200,body(row()))}
        val ctrl=createGlobalIncomingCallAlertController(owner,wire,{checks++},{true},{true},{true})
        ctrl.refresh()
        val notice=assertIs<GlobalIncomingAlertState.Ringing>(ctrl.state.value).notice
        assertEquals(thread,ctrl.inspect(notice));assertTrue(checks>=6)
        assertEquals(2,requests.size);assertTrue(requests.all{it.method=="GET" && it.authenticated && it.body==null && it.path==listOf("rest","v1","call_sessions")})
        val columns="id,conversation_id,caller_id,callee_id,kind,status"
        assertEquals(mapOf("callee_id" to "eq.$owner","kind" to "eq.audio","status" to "eq.ringing","select" to columns,"limit" to "2"),requests[0].query)
        assertEquals(mapOf("id" to "eq.$id","or" to "(caller_id.eq.$owner,callee_id.eq.$owner)","select" to columns),requests[1].query)
    }
    @Test fun readOnlyHostFactoryRejectsMalformedCanonicalBeforeSharedDecoder()=runTest{
        val valid=body(row())
        val objectRow=row().toString()
        val malformed=listOf(
            "["+objectRow.replace("{","{\"id\":\"$otherId\",")+"]",
            "["+objectRow.replace("{","{\"\\u0069d\":\"$otherId\",")+"]",
            "["+objectRow.replace("{","{\"extra\":\"value\",")+"]",
            "["+objectRow+","+objectRow+"]",
            valid+" ".repeat(16385),
            "[]"
        )
        for(reply in malformed){
            val requests=mutableListOf<ApiRequest>()
            val wire=ApiTransport{q->requests+=q;ApiResponse(200,if("id" in q.query)reply else valid)}
            val ctrl=createGlobalIncomingCallAlertController(owner,wire,{},{true},{true},{true})
            ctrl.refresh();assertSame(GlobalIncomingAlertState.Unavailable,ctrl.state.value)
            assertEquals(2,requests.size);assertTrue(requests.all{it.method=="GET" && it.authenticated && it.body==null})
        }
    }
}
