package app.hypou.bridge

import app.hypou.account.*
import app.hypou.shared.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import kotlin.test.*

@OptIn(ExperimentalCoroutinesApi::class)
class AuthenticatedCompositionTest {
    @BeforeTest fun prepareMain() { Dispatchers.setMain(StandardTestDispatcher()) }
    @AfterTest fun releaseMain() { Dispatchers.resetMain() }
    private val a="00000000-0000-4000-8000-000000000001"
    private val b="00000000-0000-4000-8000-000000000002"
    private class Memory:AccountVault,AccountLifecycle,AccountWire {
        var raw:String?=null;var owner="";var onboarded=false;var requests=0
        override fun load()=raw;override fun store(session:String?) {raw=session}
        override fun nowEpochSeconds()=1000L
        override suspend fun clearPrivateData(previousUserId:String?) {}
        override suspend fun devicePushToken():String?=null
        override suspend fun forgetDevicePushToken(){}
        override suspend fun send(request:AccountRequest):AccountReply {
            requests++;check(request.path=="rest/v1/profiles")
            return AccountReply(200,"""[{"user_id":"$owner","display_name":"Fixture","onboarding_completed":$onboarded}]""")
        }
        fun set(id:String) { owner=id;raw="""{"access_token":"token-$id","refresh_token":"synthetic","expires_at":9000,"user":{"id":"$id","identities":[{"provider":"email"}]}}""" }
    }
    @Test fun verifiedSessionOnlyAndAuthorizedServiceRecreation()=runTest {
        val store=Memory();val acct=AccountService(store,store,store);val gate=SessionGate()
        var slots=0;var closes=0
        val graph=HostGraph.injected(StagingConfig("https://test.example","sb_publishable_synthetic"),acct,gate,CredentialSource(acct::tokenFor)) {
            provider -> slots++;ClientSlot(ApiTransport { ApiResponse(200,provider?.accessToken().orEmpty()) },{closes++})
        }
        assertNull(graph.refresh(null));assertEquals(0,store.requests)
        store.set(a);assertNull(graph.refresh(b));assertEquals(0,slots)
        assertNull(graph.refresh(a));assertEquals(0,slots) // incomplete onboarding
        store.onboarded=true
        val first=assertNotNull(graph.refresh(a));assertEquals(a,first.userID)
        val request=ApiRequest("GET",listOf("rest","v1","items"))
        assertEquals("token-"+a,first.api.execute(request).body)
        graph.invalidate();store.set(b)
        val next=assertNotNull(graph.refresh(b));assertEquals("token-"+b,next.api.execute(request).body)
        assertFailsWith<InactiveSession> {first.api.execute(request)}
        assertFailsWith<InactiveSession> {first.accessToken()}
        first.close();first.close();next.close();assertEquals(2,closes)
        assertFailsWith<InactiveSession> {next.accessToken()};assertFailsWith<InactiveSession> {next.api.execute(request)}
    }
}
