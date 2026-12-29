package app.hypou.market

import app.hypou.shared.ApiRequest
import app.hypou.shared.ApiResponse
import app.hypou.shared.ApiTransport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlin.test.*

class PendingTradeConfirmationNoticeReaderTest {
    private fun id(n:Int)="00000000-0000-4000-8000-"+n.toString().padStart(12,'0')
    private val owner=id(1);private val peer=id(2);private val match=id(3);private val conversation=id(4)
    private val at="2026-12-29T18:00:00Z"
    private fun row(id:String=match,a:String=owner,b:String=peer,status:String="accepted",
        ca:String="false",cb:String="true")=
        """{"id":"$id","created_at":"$at","status":"$status","user_a_id":"$a","user_b_id":"$b","confirmed_by_a":$ca,"confirmed_by_b":$cb}"""
    private fun nested(a:String=owner,b:String=peer,status:String="accepted",ca:String="false",cb:String="true",
        matchId:String=match,foreign:String=match)=
        """[{"id":"$conversation","match_id":"$matchId","matches":{"id":"$foreign","status":"$status","user_a_id":"$a","user_b_id":"$b","confirmed_by_a":$ca,"confirmed_by_b":$cb}}]"""
    private class Sink(private val result:suspend (Int,ApiRequest)->ApiResponse):ApiTransport{
        val calls=mutableListOf<ApiRequest>()
        override suspend fun execute(request:ApiRequest):ApiResponse{
            calls+=request;return result(calls.size,request)
        }
    }
    private val listRequest=ApiRequest("GET",listOf("rest","v1","matches"),mapOf(
        "select" to "id,created_at,status,user_a_id,user_b_id,confirmed_by_a,confirmed_by_b",
        "status" to "eq.accepted",
        "or" to "(and(user_a_id.eq.$owner,confirmed_by_a.not.is.true,confirmed_by_b.is.true),and(user_b_id.eq.$owner,confirmed_by_b.not.is.true,confirmed_by_a.is.true))",
        "order" to "created_at.desc,id.desc","limit" to "20"),authenticated=true)
    private val openRequest=ApiRequest("GET",listOf("rest","v1","conversations"),mapOf(
        "select" to "id,match_id,matches:match_id(id,status,user_a_id,user_b_id,confirmed_by_a,confirmed_by_b)",
        "match_id" to "eq.$match","limit" to "2"),authenticated=true)

    @Test fun productionBilateralPredicateBothSidesAndNullableOwnFlag()=runBlocking {
        val sink=Sink{_,_->ApiResponse(200,"["+row()+","+row(id=id(5),a=peer,b=owner,ca="true",cb="null")+"]")}
        var checks=0
        val reader=PendingTradeConfirmationNoticeReader(owner,sink){checks++}
        val result=assertNotNull(reader.read{true})
        assertEquals(listOf(match,id(5)),result.map{it.match})
        assertTrue(result.all{it.owner==owner && it.counterpart==peer})
        assertEquals(listOf(listRequest),sink.calls)
        assertTrue(checks>=3)
    }

    @Test fun foreignMalformedInactiveOrAlreadyConfirmedRowsFailClosed()=runBlocking {
        val invalid=listOf(row(a=id(9),b=peer),row(a=owner,b=owner),row(status="completed"),
            row(ca="true",cb="true"),row(ca="false",cb="false"),row(ca="false",cb="null"),
            row(ca="\"false\"",cb="true"),row(ca="0",cb="true"),
            row().replace(",\"confirmed_by_a\":false",""),row().replace(at,"bad-time"))
        for(bad in invalid){
            val sink=Sink{_,_->ApiResponse(200,"[$bad]")}
            assertNull(PendingTradeConfirmationNoticeReader(owner,sink){}.read{true})
            assertEquals(listOf(listRequest),sink.calls)
        }
        val duplicate=Sink{_,_->ApiResponse(200,"["+row()+","+row()+"]")}
        assertNull(PendingTradeConfirmationNoticeReader(owner,duplicate){}.read{true})
        val overflow=Sink{_,_->ApiResponse(200,(1..21).joinToString(prefix="[",postfix="]"){row(id=id(20+it))})}
        assertNull(PendingTradeConfirmationNoticeReader(owner,overflow){}.read{true})
        val empty=Sink{_,_->ApiResponse(200,"[]")}
        assertEquals(emptyList(),PendingTradeConfirmationNoticeReader(owner,empty){}.read{true})
        val rejected=Sink{_,_->ApiResponse(403,"[]")}
        assertNull(PendingTradeConfirmationNoticeReader(owner,rejected){}.read{true})
    }

    @Test fun explicitOpenUsesFreshPrivateFkAndBilateralPredicateOnly()=runBlocking {
        val sink=Sink{n,_->if(n==1)ApiResponse(200,"["+row()+"]")else ApiResponse(200,nested())}
        val reader=PendingTradeConfirmationNoticeReader(owner,sink){}
        val notice=assertNotNull(reader.read{true}).single()
        assertEquals(listOf(listRequest),sink.calls)
        val receipt=assertNotNull(reader.open(notice){true})
        assertEquals(owner,receipt.owner);assertEquals(match,receipt.match);assertEquals(conversation,receipt.conversation)
        assertEquals(listOf(listRequest,openRequest),sink.calls)
    }

    @Test fun openRejectsChangedMembershipConfirmsStatusOrMissingFk()=runBlocking {
        val bad=listOf(nested(a=id(9),b=peer),nested(a=owner,b=id(9)),nested(status="completed"),
            nested(ca="true",cb="true"),nested(cb="false"),nested(matchId=id(9)),
            nested(foreign=id(9)),"[]",nested().replace(",\"confirmed_by_b\":true",""))
        for(body in bad){
            val sink=Sink{n,_->if(n==1)ApiResponse(200,"["+row()+"]")else ApiResponse(200,body)}
            val reader=PendingTradeConfirmationNoticeReader(owner,sink){}
            val notice=assertNotNull(reader.read{true}).single()
            assertNull(reader.open(notice){true})
            assertEquals(listOf(listRequest,openRequest),sink.calls)
        }
    }

    @Test fun duplicateKeysIncludingEscapedAliasesAndNestedFkAreRejected()=runBlocking {
        // A lossy JSON object parser would keep the last, valid value.
        val badLists=listOf(
            row().replace("\"user_a_id\":","\"user_a_id\":\"${id(9)}\",\"user_a_id\":"),
            row().replace("\"confirmed_by_b\":","\"confirmed_by_b\":false,\"confirmed_by_b\":"),
            row().replace("\"confirmed_by_a\":","\"confirmed_by_a\":true,\"confirmed_by_\\u0061\":"),
            row().replace("\"id\":","\"id\":\"${id(9)}\",\"\\u0069d\":")
        )
        for(bad in badLists){
            val sink=Sink{_,_->ApiResponse(200,"[$bad]")}
            assertNull(PendingTradeConfirmationNoticeReader(owner,sink){}.read{true})
            assertEquals(listOf(listRequest),sink.calls)
        }
        val badOpens=listOf(
            nested().replace("\"id\":\"$conversation\"","\"id\":\"${id(9)}\",\"id\":\"$conversation\""),
            nested().replace("\"match_id\":","\"match_id\":\"${id(9)}\",\"match_\\u0069d\":"),
            nested().replace("\"matches\":","\"matches\":null,\"matches\":"),
            nested().replace("\"user_a_id\":","\"user_a_id\":\"${id(9)}\",\"user_a_id\":"),
            nested().replace("\"confirmed_by_b\":","\"confirmed_by_b\":false,\"confirmed_by_b\":"),
            nested().replace("\"confirmed_by_a\":","\"confirmed_by_a\":true,\"confirmed_by_\\u0061\":")
        )
        for(bad in badOpens){
            val sink=Sink{n,_->if(n==1)ApiResponse(200,"["+row()+"]")else ApiResponse(200,bad)}
            val reader=PendingTradeConfirmationNoticeReader(owner,sink){}
            val notice=assertNotNull(reader.read{true}).single()
            assertNull(reader.open(notice){true})
            assertEquals(listOf(listRequest,openRequest),sink.calls)
        }
        // One escaped key alone is valid; this is semantic duplicate detection,
        // not a prohibition on JSON escapes or whitespace.
        val escaped=Sink{_,_->ApiResponse(200," \n ["+row().replace("\"id\":","\"\\u0069d\":")+"] \t")}
        assertEquals(match,assertNotNull(PendingTradeConfirmationNoticeReader(owner,escaped){}.read{true}).single().match)
    }

    @Test fun rawNoticeBoundaryRejectsOversizeAndMalformedTokens()=runBlocking {
        val malformed=listOf(" ".repeat(32_769)+"[]","["+row()+",]","["+row().replace("\"id\":","\"id\":0,\"id\":")+"]",
            "["+row().replace("\"status\":\"accepted\"","\"status\":truefalse")+"]",
            "["+row().replace("\"accepted\"","\"\\u00ZZ\"")+"]",
            "["+row().replace("\"accepted\"","\"a\nb\"")+"]","[[[[[[]]]]]]")
        for(body in malformed){
            val sink=Sink{_,_->ApiResponse(200,body)}
            assertNull(PendingTradeConfirmationNoticeReader(owner,sink){}.read{true})
            assertEquals(listOf(listRequest),sink.calls)
        }
    }

    @Test fun staleRouteOrOwnerChangeCannotDeliverOrDispatchFurtherReads()=runBlocking {
        var current=true
        val sink=Sink{n,_->if(n==1)ApiResponse(200,"["+row()+"]")else {
            current=false;ApiResponse(200,nested())
        }}
        val reader=PendingTradeConfirmationNoticeReader(owner,sink){}
        val notice=assertNotNull(reader.read{current}).single()
        assertFailsWith<CancellationException>{reader.open(notice){current}}
        assertFailsWith<CancellationException>{reader.read{current}}
        assertEquals(listOf(listRequest,openRequest),sink.calls)
        val held=Sink{_,_->error("No authorized read")}
        assertFailsWith<IllegalStateException>{
            PendingTradeConfirmationNoticeReader(owner,held){error("Owner retired")}.read{true}
        }
        assertTrue(held.calls.isEmpty())
    }
}
