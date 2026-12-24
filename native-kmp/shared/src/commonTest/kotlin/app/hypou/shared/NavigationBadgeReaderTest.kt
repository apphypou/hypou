package app.hypou.shared

import io.ktor.client.engine.mock.*
import io.ktor.http.*
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.test.*

class NavigationBadgeReaderTest {
    private val owner="aaaaaaaa-0000-0000-0000-000000000001"
    private val other="bbbbbbbb-0000-0000-0000-000000000002"
    @Test fun exactChatAndHeadRespectExistingReactContract()=runTest{withContext(Dispatchers.Default){
        var calls=0
        val eng=MockEngine { r ->
            calls++
            assertEquals("Bearer fixture",r.headers["Authorization"])
            if(r.method==HttpMethod.Post) {
                assertEquals("/rest/v1/rpc/my_unread_count",r.url.encodedPath)
                assertTrue(r.url.parameters.isEmpty())
                respond("2",HttpStatusCode.OK)
            } else {
                assertEquals(HttpMethod.Head,r.method);assertEquals("/rest/v1/matches",r.url.encodedPath)
                assertEquals("count=exact",r.headers["Prefer"])
                assertEquals(setOf("select","or"),r.url.parameters.names());assertEquals("id",r.url.parameters["select"])
                assertEquals("(and(status.eq.proposal,user_b_id.eq.$owner,user_a_id.neq.$owner),and(status.eq.accepted,user_a_id.eq.$owner,confirmed_by_a.not.is.true,confirmed_by_b.is.true),and(status.eq.accepted,user_b_id.eq.$owner,user_a_id.neq.$owner,confirmed_by_b.not.is.true,confirmed_by_a.is.true))",r.url.parameters["or"])
                respond("",HttpStatusCode.OK,headersOf("Content-Range","0-29/105"))
            }
        }
        val transport=KtorApiTransport("https://badge.example.invalid",null,AccessTokenProvider{"fixture"},eng)
        try {
            val reader=NavigationBadgeReader(owner,transport)
            assertEquals(2L,reader.unreadMessages(owner).count);assertEquals(105L,reader.pendingTrades(owner).count)
            assertFailsWith<IllegalArgumentException>{reader.unreadMessages(other)}
            assertFailsWith<IllegalArgumentException>{reader.pendingTrades(other)}
            assertEquals(2,calls)
        } finally{transport.close();eng.close()}
    }}
    @Test fun countZeroIsVerifiedAndErrorsAreNotZero()=runTest{
        for(valid in listOf(0L,2L,100L,Long.MAX_VALUE)){
            val reader=NavigationBadgeReader(owner,ApiTransport {if(it.method=="HEAD")ApiResponse(200,"",valid) else ApiResponse(200,valid.toString())})
            assertEquals(valid,reader.pendingTrades(owner).count);assertEquals(valid,reader.unreadMessages(owner).count)
        }
        for(body in listOf("","null","true","{}","[]","\"2\"","-1","2.5","1e2","9223372036854775808")){
            val reader=NavigationBadgeReader(owner,ApiTransport{ApiResponse(200,body)})
            assertFails{reader.unreadMessages(owner)}
        }
        for(reply in listOf(ApiResponse(403,""),ApiResponse(503,""),ApiResponse(200,""),ApiResponse(200,"",-1),ApiResponse(200,"[]",2))){
            assertFails{NavigationBadgeReader(owner,ApiTransport{reply}).pendingTrades(owner)}
        }
        for(status in listOf(401,403,503)){
            assertFails{NavigationBadgeReader(owner,ApiTransport{ApiResponse(status,"2")}).unreadMessages(owner)}
        }
    }
    @Test fun onlyExactPendingFilterAndAuthenticatedReadAreAllowed() {
        val request=ApiRequest("HEAD",listOf("rest","v1","matches"),mapOf("select" to "id","or" to pendingTradeFilter(owner)),headers=mapOf("Prefer" to "count=exact"))
        requireValidRequest(request);assertTrue(isExactMatchCountForOwner(request,owner));assertFalse(isExactMatchCountForOwner(request,other))
        for(bad in listOf(request.copy(method="GET"),request.copy(authenticated=false),request.copy(query=request.query+("status" to "eq.completed")),
            request.copy(query=request.query+("or" to pendingTradeFilter(owner).replaceFirst(owner,other))),
            request.copy(query=request.query+("or" to pendingTradeFilter(owner).replace("confirmed_by_b.is.true","confirmed_by_b.not.is.true"))),
            request.copy(query=request.query+("limit" to "100"))))assertFailsWith<IllegalArgumentException>{requireValidRequest(bad)}
        val chat=navigationUnreadCountRequest();requireValidRequest(chat)
        for(bad in listOf(chat.copy(authenticated=false),chat.copy(method="GET",body=null),chat.copy(query=mapOf("user_id" to other)),chat.copy(body="{\"user_id\":\"$other\"}")))
            assertFailsWith<IllegalArgumentException>{requireValidRequest(bad)}
    }
}
