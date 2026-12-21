package app.hypou.bridge
import app.hypou.shared.*
import kotlinx.coroutines.*
import kotlinx.coroutines.test.runTest
import kotlin.test.*

class SessionIsolationTest {
    private val a="4f000000-0000-4000-8000-000000000001"
    private val b="4f000000-0000-4000-8000-000000000002"
    @Test fun stagingOnlyPublicConfig() {
        val key="sb_publishable_syntheticonly"; assertEquals("https://stage.example",StagingConfig("https://stage.example/",key).origin)
        for (s in listOf("http://stage.example","https://u@stage.example","https://stage.example/evil","https://stage.example?q","https://stage..example","")) assertFailsWith<IllegalArgumentException> { StagingConfig(s,key) }
        for(k in listOf("service_role","sb_secret_not_public","", "eyJhbGciOiJub25lIn0.payload")) assertFailsWith<IllegalArgumentException> { StagingConfig("https://stage.example",k) }
    }
    @Test fun signedOutSessionDoesNotReviveAfterSameOwnerLogin()=runTest {
        val g=SessionGate()
        val l=assertNotNull(g.bindVerified(a));g.invalidate();val next=assertNotNull(g.bindVerified(a))
        assertNotSame(l,next);assertFalse(g.isCurrent(l));assertTrue(g.isCurrent(next))
    }
    @Test fun switchedOwnerCannotAcquireTokens()=runTest {
        val g=SessionGate();val l=assertNotNull(g.bindVerified(a));val entered=CompletableDeferred<Unit>();val release=CompletableDeferred<Unit>()
        val p=g.tokenSource(l,CredentialSource { expected -> assertEquals(a,expected);entered.complete(Unit);release.await();"fixture-A" })
        val request=async { runCatching { p.accessToken() } };entered.await();g.bindVerified(b);release.complete(Unit)
        assertIs<InactiveSession>(request.await().exceptionOrNull())
    }
    @Test fun staleApiResponseIsDiscardedAndRevokedRequestNeverSends()=runTest {
        val g=SessionGate();val l=assertNotNull(g.bindVerified(a));val entered=CompletableDeferred<Unit>();val release=CompletableDeferred<Unit>();var sends=0
        val scoped=g.guardTransport(l,ApiTransport { sends++;entered.complete(Unit);release.await();ApiResponse(200,"private-A") })
        val request=async { runCatching {scoped.execute(ApiRequest("GET",listOf("test")))} }
        entered.await();g.invalidate();release.complete(Unit)
        assertIs<InactiveSession>(request.await().exceptionOrNull())
        assertFailsWith<InactiveSession> {scoped.execute(ApiRequest("GET",listOf("test")))};assertEquals(1,sends)
    }
    @Test fun identityLookupInFlightCannotBindAfterClear()=runTest {
        val g=SessionGate();val old=g.beginCheck();g.invalidate()
        assertNull(g.bindIfCurrent(old,a)); val fresh=g.beginCheck();assertNotNull(g.bindIfCurrent(fresh,b))
    }
    @Test fun invalidOwnerFailsClosed()=runTest {
        val g=SessionGate();assertFailsWith<IllegalArgumentException> {g.bindVerified("not-an-owner")}
        assertNull(g.bindVerified(null))
    }
}
