package app.hypou.shared

import io.ktor.client.engine.mock.*
import io.ktor.http.*
import kotlinx.coroutines.test.runTest
import kotlin.test.*

class FoundationTest {
    @Test fun resumeOnlySameLoginJourney() {
        val n=Navigator(); val target=Route(Destination.CONVERSATION,"a-2")
        n.open(target); assertEquals(Destination.PROFILE,n.route.destination); assertEquals(target,n.pending)
        n.setUser("A"); assertEquals(target,n.route)
        n.setUser("B"); assertEquals(Route(Destination.EXPLORE),n.route); assertNull(n.pending)
        assertFailsWith<IllegalArgumentException> { Route(Destination.ITEM,"/%2f") }
    }
    @Test fun oldLeaseCannotWriteAfterSignIn() = runTest {
        val c=PrivateCache<Int>(1); val a=assertNotNull(c.setUser("A"))
        assertTrue(c.put("old",1,a)); c.put("new",2,a); assertNull(c.read("old",a))
        c.setUser(null); val b=assertNotNull(c.setUser("A")); assertFalse(c.put("leaked",3,a))
        assertNull(c.read("leaked",b)); assertNull(c.read("new",a))
    }
    @Test fun transportForwardsOnlyExpectedHeadersAndEncodedQuery() = runTest {
        val engine=MockEngine { r ->
            assertEquals("api.example",r.url.host); assertEquals("/rest/v1/items",r.url.encodedPath)
            assertEquals("eu & você",r.url.parameters["q"]); assertEquals("Bearer fixture",r.headers[HttpHeaders.Authorization])
            assertEquals("return=representation",r.headers["Prefer"]); assertEquals("fake-key",r.headers["apikey"])
            respond("[]",HttpStatusCode.OK)
        }
        val client=KtorApiTransport("https://api.example/","fake-key",AccessTokenProvider{"fixture"},engine)
        try {
            val r=client.execute(ApiRequest("GET",listOf("rest","v1","items"),mapOf("q" to "eu & você"),headers=mapOf("Prefer" to "return=representation")))
            assertEquals(ApiResponse(200,"[]"),r)
        } finally { client.close(); engine.close() }
    }
    @Test fun invalidRequestsDoNotReachEngine() = runTest {
        var count=0
        val engine=MockEngine { count++; respond("denied",HttpStatusCode.Forbidden) }
        val client=KtorApiTransport("https://api.example",null,null,engine)
        try {
            assertFailsWith<SignInRequired> { client.execute(ApiRequest("GET",listOf("items"))) }
            for(p in listOf("", "..","x/y","%2Ffoo","x?q")) {
                assertFailsWith<IllegalArgumentException> { client.execute(ApiRequest("GET",listOf(p))) }
            }
            assertFailsWith<IllegalArgumentException> { client.execute(ApiRequest("GET",listOf("items"),headers=mapOf("Authorization" to "pass"))) }
            assertEquals(0,count)
            val e=assertFailsWith<ApiHttpException> { client.execute(ApiRequest("GET",listOf("items"),authenticated=false)) }
            assertEquals(403,e.status); assertEquals(1,count)
        } finally { client.close(); engine.close() }
    }
    @Test fun redirectMustNotFollowWithBearer() = runTest {
        val engine=MockEngine { respond("",HttpStatusCode.Found,headersOf(HttpHeaders.Location,"https://untrusted.example/")) }
        val c=KtorApiTransport("https://api.example",null,AccessTokenProvider{"fixture"},engine)
        try { assertEquals(302,assertFailsWith<ApiHttpException> { c.execute(ApiRequest("GET",listOf("items"))) }.status)
              assertEquals(1,engine.requestHistory.size) }
        finally { c.close(); engine.close() }
    }
}
