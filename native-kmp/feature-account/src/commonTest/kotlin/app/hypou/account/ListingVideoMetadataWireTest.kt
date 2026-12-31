package app.hypou.account

import io.ktor.client.engine.mock.*
import io.ktor.client.request.HttpRequestData
import io.ktor.http.*
import io.ktor.http.content.OutgoingContent
import io.ktor.utils.io.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.*

class ListingVideoMetadataWireTest {
    private companion object {
        const val owner="00000000-0000-4000-8000-000000000001"
        const val item="00000000-0000-4000-8000-00000000000a"
        const val origin="https://fixture.example.invalid"
        const val key="sb_publishable_fixture_only"
        const val bearer="fixture-bearer"
        const val max=LISTING_VIDEO_METADATA_MAX_BYTES
        fun headers(type:String?="application/json; charset=utf-8",encoding:String?=null,length:String?=null)=
            Headers.build {
                type?.let{append(HttpHeaders.ContentType,it)}
                encoding?.let{append(HttpHeaders.ContentEncoding,it)}
                length?.let{append(HttpHeaders.ContentLength,it)}
            }
    }
    private class Fixture(engine:MockEngine) {
        val mock=engine
        val http=AccountHttp(mock,origin,key)
        val wire:ListingVideoMetadataWire=http
        suspend fun read(who:String=owner,listing:String=item,credential:String=bearer)=
            wire.readOwnedListingVideoMetadata(who,listing,credential)
        fun close(){http.close();mock.close()}
        fun oneRequest():HttpRequestData=mock.requestHistory.single()
    }
    private fun TestScope.mock(handler:MockRequestHandler):MockEngine = MockEngine(MockEngineConfig().apply{
        dispatcher=StandardTestDispatcher(testScheduler)
        addHandler(handler)
    })
    private fun TestScope.fixed(content:ByteArray,status:HttpStatusCode=HttpStatusCode.OK,h:Headers=headers()):Fixture =
        Fixture(mock{respond(ByteReadChannel(content),status,h)})
    private fun assertExact(request:HttpRequestData) {
        assertEquals(HttpMethod.Get,request.method)
        assertEquals(URLProtocol.HTTPS,request.url.protocol)
        assertEquals("fixture.example.invalid",request.url.host)
        assertEquals("/rest/v1/items",request.url.encodedPath)
        assertEquals(setOf("id","user_id","select","deleted_at","status"),request.url.parameters.names())
        assertEquals(listOf("eq."+item),request.url.parameters.getAll("id"))
        assertEquals(listOf("eq."+owner),request.url.parameters.getAll("user_id"))
        assertEquals(listOf("id,user_id,status,deleted_at,item_videos(id,user_id,item_id,video_url,thumbnail_url)"),request.url.parameters.getAll("select"))
        assertEquals(listOf("is.null"),request.url.parameters.getAll("deleted_at"))
        assertEquals(listOf("neq.deleted"),request.url.parameters.getAll("status"))
        assertEquals(listOf("Bearer "+bearer),request.headers.getAll(HttpHeaders.Authorization))
        assertEquals(listOf(key),request.headers.getAll("apikey"))
        assertEquals(listOf("no-store"),request.headers.getAll(HttpHeaders.CacheControl))
        assertEquals(listOf("identity"),request.headers.getAll(HttpHeaders.AcceptEncoding))
        assertEquals(listOf("application/json"),request.headers.getAll(HttpHeaders.Accept))
        assertNull(request.headers["Prefer"])
        assertTrue(request.body is OutgoingContent.NoContent)
    }

    @Test fun exactFixedGetUsesTrustedOriginNoOtherRequestOrPayload()=runTest {
        val f=fixed("[]".encodeToByteArray(),h=headers(length="2"))
        try {
            val result=assertNotNull(f.read());assertEquals(200,result.status);assertEquals("[]",result.json)
            assertExact(f.oneRequest())
        } finally{f.close()}
    }
    @Test fun invalidNoncanonicalIdentityAndCredentialNeverReachEngine()=runTest {
        val f=fixed("[]".encodeToByteArray())
        try {
            assertNull(f.read(who="not-an-owner"));assertNull(f.read(listing=item.uppercase()))
            assertNull(f.read(listing="../item"));assertNull(f.read(credential=""));assertNull(f.read(credential="x y"))
            assertNull(f.read(credential="x\r\nheader"));assertTrue(f.mock.requestHistory.isEmpty())
        } finally{f.close()}
    }
    @Test fun redirectNeverForwardsBearerOrIssuesSecondCall()=runTest {
        val channel=ByteReadChannel("redirect".encodeToByteArray())
        val h=Headers.build{append(HttpHeaders.Location,"https://foreign.example.invalid/capture")}
        val f=Fixture(mock{respond(channel,HttpStatusCode.Found,h)})
        try{assertNull(f.read());assertExact(f.oneRequest());assertTrue(channel.closedCause!=null || channel.isClosedForRead)}
        finally{f.close()}
    }
    @Test fun deniedOrServerErrorNeverReadsOrReturnsErrorBody()=runTest {
        for(status in listOf(HttpStatusCode.Unauthorized,HttpStatusCode.Forbidden,HttpStatusCode.TooManyRequests,HttpStatusCode.InternalServerError)){
            val channel=ByteReadChannel("synthetic-private-error".encodeToByteArray())
            val f=Fixture(mock{respond(channel,status,headers())})
            try{assertNull(f.read());assertExact(f.oneRequest());assertTrue(channel.closedCause!=null || channel.isClosedForRead)}
            finally{f.close()}
        }
    }
    @Test fun exactCapUtf8BytesAcceptedWithoutCharacterCountConfusion()=runTest {
        val text="\""+"á".repeat((max-2)/2)+"\""
        val data=text.encodeToByteArray();assertEquals(max,data.size)
        val f=fixed(data,h=headers(length=max.toString()))
        try{val result=assertNotNull(f.read());assertEquals(text,result.json);assertExact(f.oneRequest())}
        finally{f.close()}
    }
    @Test fun capPlusOneUndeclaredBodyIsRejectedAndClosed()=runTest {
        val channel=ByteReadChannel(ByteArray(max+1){'x'.code.toByte()})
        val f=Fixture(mock{respond(channel,HttpStatusCode.OK,headers())})
        try{assertNull(f.read());assertExact(f.oneRequest());assertTrue(channel.closedCause!=null || channel.isClosedForRead)}
        finally{f.close()}
    }
    @Test fun oversizedDeclarationRejectedBeforeConsumingStream()=runTest {
        val channel=ByteReadChannel("small".encodeToByteArray())
        val f=Fixture(mock{respond(channel,HttpStatusCode.OK,headers(length=(max+1).toString()))})
        try{assertNull(f.read());assertExact(f.oneRequest());assertTrue(channel.closedCause!=null || channel.isClosedForRead)}
        finally{f.close()}
    }
    @Test fun mismatchedDuplicateOrInvalidLengthNeverAccepted()=runTest {
        val options=listOf(headers(length="3"),headers(length="0"),headers(length="-2"),headers(length="02"),
            Headers.build{append(HttpHeaders.ContentType,"application/json");append(HttpHeaders.ContentLength,"2");append(HttpHeaders.ContentLength,"2")})
        for(h in options){
            val f=fixed("[]".encodeToByteArray(),h=h)
            try{assertNull(f.read());assertExact(f.oneRequest())}finally{f.close()}
        }
    }
    @Test fun contentTypeCharsetAndEncodingAreExactFailClosed()=runTest {
        val options=listOf(headers(type=null),headers(type="text/html"),headers(type="application/json; charset=iso-8859-1"),
            headers(type="application/json; charset=utf-8; ignored=1"),headers(encoding="gzip"),headers(encoding="br"),
            Headers.build{append(HttpHeaders.ContentType,"application/json");append(HttpHeaders.ContentType,"application/json")},
            Headers.build{append(HttpHeaders.ContentType,"application/json");append(HttpHeaders.ContentEncoding,"identity");append(HttpHeaders.ContentEncoding,"identity")})
        for(h in options){
            val f=fixed("[]".encodeToByteArray(),h=h)
            try{assertNull(f.read());assertExact(f.oneRequest())}finally{f.close()}
        }
        val f=fixed("[]".encodeToByteArray(),h=headers(encoding="identity"))
        try{assertEquals("[]",assertNotNull(f.read()).json);assertExact(f.oneRequest())}finally{f.close()}
    }
    @Test fun malformedUtf8BlankAndEmptyNeverMaterializeObservation()=runTest {
        for(data in listOf(byteArrayOf(0xC3.toByte(),0x28),"  ".encodeToByteArray(),byteArrayOf())){
            val f=fixed(data)
            try{assertNull(f.read());assertExact(f.oneRequest())}finally{f.close()}
        }
    }
    @Test fun channelFailureDiscardsPartialReceipt()=runTest {
        val channel=ByteChannel()
        channel.cancel(IllegalStateException("synthetic stream failure"))
        val f=Fixture(mock{respond(channel,HttpStatusCode.OK,headers())})
        try{assertNull(f.read());assertExact(f.oneRequest())}finally{f.close()}
    }
    @Test fun ownDeadlineReturnsUnknownWithoutRetry()=runTest {
        var entered=0
        val e=MockEngine(MockEngineConfig().apply{
            dispatcher=StandardTestDispatcher(testScheduler)
            addHandler{entered++;awaitCancellation()}
        })
        val f=Fixture(e)
        try{assertNull(f.read());assertEquals(1,entered)}
        finally{f.close()}
    }
    @Test fun callerCancellationTransparentAndNeverRetries()=runTest {
        val entered=CompletableDeferred<Unit>()
        var calls=0
        val e=MockEngine(MockEngineConfig().apply{
            dispatcher=StandardTestDispatcher(testScheduler)
            addHandler{calls++;entered.complete(Unit);awaitCancellation()}
        })
        val f=Fixture(e)
        try{
            val result=async{f.read()};entered.await();result.cancel()
            assertFailsWith<CancellationException>{result.await()}
            assertEquals(1,calls)
        } finally{f.close()}
    }
}
