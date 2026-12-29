package app.hypou.comms

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.URL
import java.security.cert.Certificate
import javax.net.ssl.HttpsURLConnection

class AndroidBulkArchiveTest {
    private val owner="00000000-0000-4000-8000-000000000001"
    private val a="00000000-0000-4000-8000-000000000002"
    private val b="00000000-0000-4000-8000-000000000003"
    private val c="00000000-0000-4000-8000-000000000004"
    private fun receipt(id:String,account:String=owner)="""[{"user_id":"$account","conversation_id":"$id"}]"""

    @Test fun selectsUniqueVisibleIdsAndBoundsSelection(){
        assertEquals(listOf(b),AndroidArchiveSelection.eligible(listOf(a,a,b,"not-id")))
        assertEquals(50,AndroidArchiveSelection.eligible((1..60).map{"00000000-0000-4000-8000-%012d".format(it)}).size)
        for(ids in listOf(emptyList(),listOf(a,a),listOf("invalid"),List(51){a})){
            var rejected=false
            try{AndroidArchiveSelection.checked(ids)}catch(_:IllegalArgumentException){rejected=true}
            assertTrue(rejected)
        }
    }

    @Test fun oneWritePerUnarchivedRowAndNoWriteForExistingReceipt()=runBlocking{
        val archived=mutableSetOf(a);val calls=mutableListOf<String>()
        val batch=AndroidArchiveBatch(owner,{id,_->calls+="read:$id";if(id in archived)receipt(id) else "[]"},
            {id,_->calls+="write:$id";archived+=id})
        val result=batch.submit(listOf(a,b)){true}
        assertEquals(AndroidArchiveBatchResult(2,2),result)
        assertEquals(listOf("read:$a","read:$b","write:$b","read:$b"),calls)
    }

    @Test fun lostReceiptOnlyReadsAndConfirmsNeverReplays()=runBlocking{
        var archived=false;var writes=0
        val batch=AndroidArchiveBatch(owner,{id,_->if(archived)receipt(id) else "[]"},
            {_,_->writes++;archived=true;error("lost response")})
        assertEquals(AndroidArchiveBatchResult(1,1),batch.submit(listOf(a)){true})
        assertEquals(AndroidArchiveBatchResult(1,1),batch.submit(listOf(a)){true})
        assertEquals(1,writes)
    }

    @Test fun ambiguousReceiptStopsRemainderWithConfirmedCount()=runBlocking{
        val calls=mutableListOf<String>();val archived=mutableSetOf<String>()
        val batch=AndroidArchiveBatch(owner,{id,_->calls+="read:$id";if(id in archived)receipt(id) else "[]"},
            {id,_->calls+="write:$id";if(id==a)archived+=id else error("unconfirmed")})
        assertEquals(AndroidArchiveBatchResult(1,3),batch.submit(listOf(a,b,c)){true})
        assertEquals(listOf("read:$a","write:$a","read:$a","read:$b","write:$b","read:$b"),calls)
    }

    @Test fun deniedWriteNeverUsesReadAsSuccessOrTouchesFollowingRows()=runBlocking{
        var reads=0;var writes=0
        val batch=AndroidArchiveBatch(owner,{_,_->reads++;"[]"},{_,_->writes++;throw ChatReadDenied()})
        assertEquals(AndroidArchiveBatchResult(0,2),batch.submit(listOf(a,b)){true})
        assertEquals(1,reads);assertEquals(1,writes)
    }

    @Test fun malformedOrForeignReceiptNeverDispatchesWrite()=runBlocking{
        val valid=receipt(a)
        for(body in listOf(receipt(a,b),receipt(b),valid.replace("\"user_id\"","user_id"),
            valid.replace("\"user_id\"","\"\\u0075ser_id\""),
            valid.replace("}]",",\"user_id\":\"$owner\"}]"),valid.replace("}]",",\"extra\":null}]"),
            "["+valid.drop(1).dropLast(1)+","+valid.drop(1).dropLast(1)+"]")){
            var writes=0
            val batch=AndroidArchiveBatch(owner,{_,_->body},{_,_->writes++})
            assertEquals(AndroidArchiveBatchResult(0,1),batch.submit(listOf(a)){true})
            assertEquals(0,writes)
        }
    }

    @Test fun routeRetirementAfterWriteStopsReadAndFurtherWrites()=runBlocking{
        var active=true;var reads=0;var writes=0
        val batch=AndroidArchiveBatch(owner,{_,_->reads++;"[]"},{_,_->writes++;active=false})
        var cancelled=false
        try{batch.submit(listOf(a,b)){active}}catch(_:CancellationException){cancelled=true}
        assertTrue(cancelled);assertEquals(1,reads);assertEquals(1,writes)
    }

    private class Connection(url:URL,val status:Int,val raw:String):HttpsURLConnection(url){
        val body=ByteArrayOutputStream()
        override fun connect()=Unit
        override fun disconnect()=Unit
        override fun usingProxy()=false
        override fun getResponseCode()=status
        override fun getInputStream()=ByteArrayInputStream(raw.toByteArray())
        override fun getOutputStream()=body
        override fun getCipherSuite()="fixture-only"
        override fun getLocalCertificates():Array<Certificate>?=null
        override fun getServerCertificates():Array<Certificate> = emptyArray()
    }

    @Test fun actualGatewayScopeAndReceiptThroughSyntheticTransport()=runBlocking{
        val requests=mutableListOf<Connection>()
        val gateway=AndroidCommsGateway("https://fixture.example.invalid","fixture-public",owner,
            {ChatIdentity(owner,"fixture-token")},{_,_->CommsSubscription{}},{url->
                val pair= when(requests.size){0->200 to "[]";1->201 to "";else->200 to receipt(a)}
                Connection(url,pair.first,pair.second).also{requests+=it}
            })
        assertEquals(AndroidArchiveBatchResult(1,1),gateway.archiveSelected(listOf(a)){true})
        assertEquals(listOf("GET","POST","GET"),requests.map{it.requestMethod})
        assertTrue(requests.all{it.url.path=="/rest/v1/conversation_archives"})
        for(i in listOf(0,2)){
            val q=java.net.URLDecoder.decode(requests[i].url.query,"UTF-8")
            assertEquals(setOf("user_id=eq.$owner","conversation_id=eq.$a","select=user_id,conversation_id","limit=2"),
                q.split("&").toSet())
        }
        val payload=org.json.JSONObject(requests[1].body.toString("UTF-8"))
        assertEquals(2,payload.length());assertEquals(owner,payload.getString("user_id"));assertEquals(a,payload.getString("conversation_id"))
        assertEquals("on_conflict=user_id,conversation_id",java.net.URLDecoder.decode(requests[1].url.query,"UTF-8"))
    }

    @Test fun partialHttpReadNeverWrites()=runBlocking{
        val requests=mutableListOf<Connection>()
        val gateway=AndroidCommsGateway("https://fixture.example.invalid","fixture-public",owner,
            {ChatIdentity(owner,"fixture-token")},{_,_->CommsSubscription{}},{url->
                Connection(url,206,"[]").also{requests+=it}
            })
        assertEquals(AndroidArchiveBatchResult(0,1),gateway.archiveSelected(listOf(a)){true})
        assertEquals(listOf("GET"),requests.map{it.requestMethod})
    }
}
