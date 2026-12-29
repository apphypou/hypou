package app.hypou.comms

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.net.URL
import java.security.cert.Certificate
import javax.net.ssl.HttpsURLConnection

class AndroidMissedCallReaderTest {
    private val owner="00000000-0000-4000-8000-000000000001"
    private val callerA="00000000-0000-4000-8000-000000000002"
    private val callerB="00000000-0000-4000-8000-000000000003"
    private val foreign="00000000-0000-4000-8000-000000000004"
    private val idA="00000000-0000-4000-8000-000000000005"
    private val idB="00000000-0000-4000-8000-000000000006"
    private val idC="00000000-0000-4000-8000-000000000007"
    private val newer="2026-12-29T14:01:02.123456+00:00"
    private val older="2026-12-29T13:01:02Z"

    private fun row(id:String=idA,caller:String=callerA,callee:String=owner,kind:String="audio",
                    status:String="missed",stamp:String=newer)=
        """{"id":"$id","caller_id":"$caller","callee_id":"$callee","kind":"$kind","status":"$status","started_at":"$stamp"}"""
    private fun profile(id:String=callerA,name:String?="Ana")=
        "{\"user_id\":\"$id\",\"display_name\":"+(if(name==null)"null" else "\"$name\"")+"}"
    private data class Request(val path:String,val query:Map<String,String>,val limit:Int)

    @Test fun exactReadsOnlyCalleeMissedDeclinedAndUniquePublicNames()=runBlocking{
        val reqs=mutableListOf<Request>()
        val calls="["+row()+","+row(idB,callerA,kind="video",status="declined",stamp=older)+","+row(idC,callerB,stamp=older)+"]"
        val source=AndroidMissedCallReader(owner,AndroidMissedCallRead{path,q,limit->
            reqs+=Request(path,q,limit)
            if(path.endsWith("call_sessions"))calls else "["+profile()+"]"
        })
        val rows=source.load{true}
        assertEquals(listOf("Ana","Ana","Usuário"),rows.map{it.callerName})
        assertEquals(listOf("Áudio","Vídeo","Áudio"),rows.map{it.kindLabel})
        assertEquals(listOf("Perdida","Recusada","Perdida"),rows.map{it.statusLabel})
        assertEquals(listOf(idA,idB,idC),rows.map{it.id})
        assertEquals(listOf(
            Request("/rest/v1/call_sessions",mapOf("select" to "id,caller_id,callee_id,kind,status,started_at",
                "callee_id" to "eq.$owner","status" to "in.(missed,declined)","order" to "started_at.desc","limit" to "50"),65536),
            Request("/rest/v1/public_profiles",mapOf("select" to "user_id,display_name",
                "user_id" to "in.($callerA,$callerB)","limit" to "2"),32768)
        ),reqs)
    }

    @Test fun trulyEmptyCallsNeverFetchProfiles()=runBlocking{
        var requests=0
        val source=AndroidMissedCallReader(owner,AndroidMissedCallRead{path,_,_->
            requests++;assertEquals("/rest/v1/call_sessions",path);"[]"
        })
        assertTrue(source.load{true}.isEmpty());assertEquals(1,requests)
    }

    @Test fun nullOrBlankPublicNameIsGenericNotInvented()=runBlocking{
        for(name in listOf(null,"","   ")){
            val source=AndroidMissedCallReader(owner,AndroidMissedCallRead{path,_,_->
                if(path.endsWith("call_sessions"))"["+row()+"]" else "["+profile(name=name)+"]"
            })
            assertEquals("Usuário",source.load{true}.single().callerName)
        }
    }

    private suspend fun rejects(calls:String,profiles:String="[]",expectRequests:Int?=null){
        var requests=0;var rejected=false
        val source=AndroidMissedCallReader(owner,AndroidMissedCallRead{path,_,_->
            requests++;if(path.endsWith("call_sessions"))calls else profiles
        })
        try{source.load{true}}catch(_:Exception){rejected=true}
        assertTrue("Invalid history must be unavailable",rejected)
        if(expectRequests!=null)assertEquals(expectRequests,requests)
    }

    @Test fun foreignOutgoingOrLiveRowsNeverReturnOrFetchPublicProfiles()=runBlocking{
        for(c in listOf(row(callee=foreign),row(caller=owner),row(status="ringing"),row(status="accepted"),
            row(status="ended"),row(kind="voice"),row(caller="fake"),row(id="bad"),row(stamp="not a timestamp"),
            row(stamp="2026-02-30T00:00:00Z"),row().dropLast(1)+",\"room_name\":\"private\"}")){
            rejects("[$c]",expectRequests=1)
        }
    }

    @Test fun duplicateUnorderedMalformedOrOverLimitCallsFailClosed()=runBlocking{
        rejects("["+row()+","+row()+"]",expectRequests=1)
        rejects("["+row(stamp=older)+","+row(idB,stamp=newer)+"]",expectRequests=1)
        rejects("["+List(51){row()}.joinToString(",")+"]",expectRequests=1)
        rejects("{}",expectRequests=1)
        rejects("["+row()+"]garbage",expectRequests=1)
    }

    @Test fun profileForeignDuplicateOrMalformedRowsFailClosed()=runBlocking{
        val calls="["+row()+","+row(idB,callerB,stamp=older)+"]"
        rejects(calls,"["+profile(foreign)+"]",2)
        rejects(calls,"["+profile()+","+profile()+"]",2)
        rejects(calls,"["+profile().dropLast(1)+",\"avatar_url\":\"https://bad\"}]",2)
        rejects(calls,"[{\"user_id\":\"$callerA\",\"display_name\":123}]",2)
        rejects(calls,"{}",2)
    }

    @Test fun retiredRouteNeverDispatchesOrPublishesStaleRows()=runBlocking{
        var active=false;var requests=0
        val source=AndroidMissedCallReader(owner,AndroidMissedCallRead{_,_,_->
            requests++;active=false;"["+row()+"]"
        })
        try{source.load{active};fail("should cancel")}catch(_:CancellationException){}
        assertEquals(0,requests)
        active=true
        try{source.load{active};fail("should cancel")}catch(_:CancellationException){}
        assertEquals(1,requests)
    }

    @Test fun transportFailureCannotMasqueradeAsEmptyHistory()=runBlocking{
        val source=AndroidMissedCallReader(owner,AndroidMissedCallRead{_,_,_->throw IllegalStateException("offline")})
        var rejected=false
        try{source.load{true}}catch(_:IllegalStateException){rejected=true}
        assertTrue(rejected)
    }

    @Test fun boundedUtf8AndActualTimeOrdering() {
        assertEquals("[]",readMissedCallUtf8(ByteArrayInputStream("[]".toByteArray()),2))
        var rejected=0
        for(bytes in listOf(byteArrayOf(0xC3.toByte(),0x28),"[[]]".toByteArray())){
            try{readMissedCallUtf8(ByteArrayInputStream(bytes),2)}catch(_:Exception){rejected++}
        }
        assertEquals(2,rejected)
        assertEquals(missedCallMicros("2026-12-29T14:01:02.123456Z"),missedCallMicros("2026-12-29T11:01:02.123456-03:00"))
        assertEquals(1L,missedCallMicros(newer)-missedCallMicros("2026-12-29T14:01:02.123455Z"))
        assertEquals("Há 1 minuto",missedCallWhen(missedCallMicros(newer),missedCallMicros(newer)/1000+60_000))
    }

    @Test fun strictGrammarRejectsLenientDuplicateAndEscapedEquivalentFields()=runBlocking{
        val valid=row()
        for(bad in listOf(
            valid.replace("\"id\"","id"),
            valid.replace('"','\''),
            valid.dropLast(1)+",\"id\":\"$idA\"}",
            valid.dropLast(1)+",\"\\u0069d\":\"$idA\"}",
            valid.replace("\"id\"","\"\\u0069d\""),
            valid.dropLast(1)+",}",
            valid.replace("\"audio\"","true"),
            valid.replace("\"audio\"","null"),
            valid.replace("\"audio\"","\"aud\\qio\""),
            valid.replace("\"audio\"","\"aud\\u00xxio\"")
        ))rejects("[$bad]",expectRequests=1)
        rejects("["+valid+",]",expectRequests=1)
        rejects("/*comment*/["+valid+"]",expectRequests=1)
        val calls="["+row()+"]"
        rejects(calls,"[{\"user_id\":\"$callerA\",\"display_name\":null,\"display_name\":\"Ana\"}]",2)
        rejects(calls,"[{\"user_id\":\"$callerA\",\"display_name\":\"\\uD800\"}]",2)
        rejects(calls,"[{\"user_id\":\"$callerA\",\"\\u0064isplay_name\":\"Ana\"}]",2)
    }

    @Test fun validJsonEscapedNamesAndWhitespaceStillWork()=runBlocking{
        val source=AndroidMissedCallReader(owner,AndroidMissedCallRead{path,_,_->
            if(path.endsWith("call_sessions"))" [ \n"+row()+" \t ] "
            else "[{\"user_id\":\"$callerA\",\"display_name\":\"Ana \\u00e9 \\\"A\\\" \\uD83D\\uDE00\"}]"
        })
        assertEquals("Ana é \"A\" 😀",source.load{true}.single().callerName)
    }

    private class FakeConnection(url:URL,private val status:Int,private val raw:String):HttpsURLConnection(url){
        var reads=0
        override fun connect()=Unit
        override fun disconnect()=Unit
        override fun usingProxy()=false
        override fun getResponseCode()=status
        override fun getInputStream()=ByteArrayInputStream(raw.toByteArray()).also{reads++}
        override fun getCipherSuite()="fixture-only"
        override fun getLocalCertificates():Array<Certificate>?=null
        override fun getServerCertificates():Array<Certificate> = emptyArray()
    }

    @Test fun gatewayRequiresHttp200BeforeReadingHistoryBody()=runBlocking{
        for(status in listOf(201,204,206,401,403,500)){
            val opened=mutableListOf<FakeConnection>()
            val gateway=AndroidCommsGateway("https://fixture.example.invalid","fixture-public",owner,
                {ChatIdentity(owner,"fixture-only-token")},{_,_->CommsSubscription{}},
                {url->FakeConnection(url,status,"[]").also{opened+=it}})
            var rejected=false
            try{gateway.missedCallHistory{true}}catch(_:Exception){rejected=true}
            assertTrue(rejected);assertEquals(1,opened.size);assertEquals(0,opened.single().reads)
        }
        val opened=mutableListOf<FakeConnection>()
        val gateway=AndroidCommsGateway("https://fixture.example.invalid","fixture-public",owner,
            {ChatIdentity(owner,"fixture-only-token")},{_,_->CommsSubscription{}},
            {url->FakeConnection(url,200,"[]").also{opened+=it}})
        assertTrue(gateway.missedCallHistory{true}.isEmpty())
        assertEquals(1,opened.size);assertEquals(1,opened.single().reads)
    }

    @Test fun partialProfileLookupDoesNotPublishCallsOrInventNames()=runBlocking{
        val opened=mutableListOf<FakeConnection>()
        val gateway=AndroidCommsGateway("https://fixture.example.invalid","fixture-public",owner,
            {ChatIdentity(owner,"fixture-only-token")},{_,_->CommsSubscription{}},
            {url->FakeConnection(url,if(url.path.endsWith("call_sessions"))200 else 206,
                if(url.path.endsWith("call_sessions"))"["+row()+"]" else "["+profile()+"]").also{opened+=it}})
        var rejected=false
        try{gateway.missedCallHistory{true}}catch(_:Exception){rejected=true}
        assertTrue(rejected);assertEquals(2,opened.size)
        assertEquals(1,opened[0].reads);assertEquals(0,opened[1].reads)
    }
}
