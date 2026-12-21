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
        var raw:String?=null;var owner="";var onboarded=false;var requests=0;var returnedOwner:String?=null
        override fun load()=raw;override fun store(session:String?) {raw=session}
        override fun nowEpochSeconds()=1000L
        override suspend fun clearPrivateData(previousUserId:String?) {}
        override suspend fun devicePushToken():String?=null
        override suspend fun forgetDevicePushToken(){}
        override suspend fun send(request:AccountRequest):AccountReply {
            requests++;check(request.path=="rest/v1/profiles")
            return AccountReply(200,"""[{"user_id":"${returnedOwner ?: owner}","display_name":"Fixture","onboarding_completed":$onboarded}]""")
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

    @Test fun sameIdentityCompletionIsVerifiedWithoutManualContinueAndNotForFailedOrUnchangedSteps() {
        assertFalse(HostAdmission.shouldRefresh(b,b,"INTERESTS","INTERESTS",false))
        assertFalse(HostAdmission.shouldRefresh(b,b,"INTERESTS","HOME",true))
        assertFalse(HostAdmission.shouldRefresh(b,b,"HOME","HOME",false))
        assertFalse(HostAdmission.shouldRefresh(null,null,"INTERESTS","HOME",false))
        assertTrue(HostAdmission.shouldRefresh(b,b,"INTERESTS","HOME",false)) // old owner-only notification missed this case
        assertTrue(HostAdmission.shouldRefresh(a,b,"HOME","EDIT_PROFILE",false))
        assertTrue(HostAdmission.dropMember(a,b)); assertTrue(HostAdmission.dropMember(a,null))
        assertFalse(HostAdmission.dropMember(a,a.uppercase())); assertFalse(HostAdmission.dropMember(null,b))
    }
    @Test fun replacingMemberWithNewIncompleteAccountAndColdRestoringItNeverCreatesMemberBeforeConfirmation()=runTest {
        val store=Memory()
        fun make():Pair<HostGraph,()->Int> {
            val ac=AccountService(store,store,store); var slots=0
            val g=HostGraph.injected(StagingConfig("https://offline.example","sb_publishable_synthetic"),ac,SessionGate(),CredentialSource(ac::tokenFor)) { provider ->
                requireNotNull(provider); slots++;ClientSlot(ApiTransport { ApiResponse(200,provider.accessToken().orEmpty()) },{})
            }
            return g to {slots}
        }
        val (warm,issued)=make()
        store.set(a);store.onboarded=true
        val old=assertNotNull(warm.refresh(a));assertEquals(1,issued())
        store.set(b);store.onboarded=false
        assertTrue(HostAdmission.dropMember(old.userID,b));old.close()
        assertFailsWith<InactiveSession>{old.accessToken()}
        assertNull(warm.refresh(b));assertEquals(1,issued())
        val (cold,afterRestart)=make()
        assertNull(cold.refresh(null));assertEquals(0,afterRestart())
        // A response for a previous user cannot satisfy the new user's onboarding gate.
        store.onboarded=true;store.returnedOwner=a
        assertFailsWith<AccountProblem>{cold.refresh(b)};assertEquals(0,afterRestart())
        store.returnedOwner=b
        val ready=assertNotNull(cold.refresh(b));assertEquals(b,ready.userID);assertEquals(1,afterRestart())
        ready.close()
    }

    @Test fun invalidProfileResponseAlsoRetiresPreviouslyGrantedSameIdentityLease()=runTest {
        val store=Memory().apply {set(a);onboarded=true};val ac=AccountService(store,store,store)
        val g=HostGraph.injected(StagingConfig("https://offline.example","sb_publishable_synthetic"),ac,SessionGate(),CredentialSource(ac::tokenFor)) { provider ->
            ClientSlot(ApiTransport { ApiResponse(200,requireNotNull(provider).accessToken().orEmpty()) },{})
        }
        val member=assertNotNull(g.refresh(a))
        store.returnedOwner=b
        assertFailsWith<AccountProblem>{g.refresh(a)}
        assertFailsWith<InactiveSession>{member.accessToken()}
        member.close()
    }
}
