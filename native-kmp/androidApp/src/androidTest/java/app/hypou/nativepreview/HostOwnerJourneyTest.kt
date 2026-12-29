package app.hypou.nativepreview

import androidx.test.ext.junit.runners.AndroidJUnit4
import app.hypou.account.*
import app.hypou.bridge.*
import app.hypou.explore.ExploreAd
import app.hypou.shared.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Real AccountService and HostGraph over a deterministic, local-only wire. No HTTP engine or
 * backend, no production data, no Compose/Market/Chat renderer readiness claim. */
@RunWith(AndroidJUnit4::class)
class HostOwnerJourneyTest {
    private val a="00000000-0000-4000-8000-000000000001"
    private val b="00000000-0000-4000-8000-000000000002"
    private val item="00000000-0000-4000-8000-000000000003"
    private class Memory:AccountVault,AccountLifecycle,AccountWire {
        var raw:String?=null
        var owner=""
        var onboarded=false
        var profileReads=0
        var logins=0
        var logouts=0
        var onClear:suspend ()->Unit={}
        override fun load()=raw
        override fun store(session:String?) { raw=session }
        override fun nowEpochSeconds()=1000L
        override suspend fun clearPrivateData(previousUserId:String?) { onClear() }
        override suspend fun devicePushToken():String?=null
        override suspend fun forgetDevicePushToken() {}
        override suspend fun send(request:AccountRequest):AccountReply = when(request.path) {
            "auth/v1/token" -> {
                assertEquals("POST",request.method);assertEquals("password",request.query["grant_type"]);logins++
                AccountReply(200,"""{"access_token":"token-$owner","refresh_token":"synthetic","expires_at":9000,"user":{"id":"$owner","email":"fixture@example.invalid","identities":[{"provider":"email"}]}}""")
            }
            "auth/v1/logout" -> {
                assertEquals("POST",request.method);assertEquals("global",request.query["scope"]);assertEquals("token-$owner",request.bearer);logouts++
                AccountReply(204,"")
            }
            "rest/v1/profiles" -> {
                assertEquals("GET",request.method);assertEquals("eq.$owner",request.query["user_id"]);profileReads++
                AccountReply(200,"""[{"user_id":"$owner","display_name":"Fixture","onboarding_completed":$onboarded}]""")
            }
            else -> error("Unexpected local route")
        }
    }
    @Test fun verifiedOwnerJourneyDropsOfferAndLateCallbacksAcrossLogoutAndReplacement()= runBlocking {
        withContext(Dispatchers.Main.immediate) {
            assertFalse(BuildConfig.HYPOU_STAGING_ENABLED)
            val mem=Memory();val account=AccountService(mem,mem,mem)
            val gate=SessionGate();mem.onClear={gate.invalidate()}
            var opens=0;var closes=0
            val graph=HostGraph.injected(StagingConfig("https://fixture.example.invalid","sb_publishable_synthetic"),account,gate,CredentialSource(account::tokenFor)){
                    provider ->
                requireNotNull(provider)
                opens++;ClientSlot(ApiTransport { ApiResponse(200,requireNotNull(provider.accessToken())) },{closes++})
            }
            var j=AndroidHostJourney()
            suspend fun refresh(hint:String?) {
                j=j.beginRefresh(hint)
                val ticket=j.generation
                val next=graph.refresh(hint)
                j=j.finishRefresh(ticket,next)
            }
            try {
                refresh(null);assertNull(j.member);assertEquals(Tab.PROFILE,j.tab)
                j=j.receive(PublicItemDelivery(1,item))
                assertTrue(j.browseGuest);assertNotNull(j.guestDelivery)
                mem.owner=a
                assertEquals(a,account.login("fixture-a@example.invalid","Synthetic-Password1").userId)
                refresh(a);assertNull(j.member);assertEquals(0,opens) // incomplete verified profile
                mem.onboarded=true
                refresh(a);val first=requireNotNull(j.member)
                assertEquals(a,first.userID);assertEquals(Tab.EXPLORE,j.tab);assertNull(j.guestDelivery)
                assertEquals("token-$a",first.accessToken())
                val ad=ExploreAd(item,b,"Livro","Livros",2000)
                j=j.chooseOffer(first,j.routeGeneration,ad)
                assertEquals(Tab.TRADES,j.tab);assertEquals(item,j.offer?.listingID);assertEquals(b,j.offer?.sellerID)
                j=j.select(Tab.EXPLORE)
                val obsoleteRoute=j.routeGeneration
                j=j.select(Tab.PROFILE)
                assertNull(j.offer)
                val leftExplore=j
                assertSame(leftExplore,j.chooseOffer(first,obsoleteRoute,ad))
                j=j.select(Tab.EXPLORE)
                val returned=j
                assertSame(returned,j.chooseOffer(first,obsoleteRoute,ad)) // same member, same tab, old route
                // Navigating back also invalidates the earlier Explore route.
                val prior=j.routeGeneration
                j=j.select(Tab.TRADES).back()
                assertEquals(Tab.EXPLORE,j.tab)
                assertSame(j,j.chooseOffer(first,prior,ad))
                j=j.chooseOffer(first,j.routeGeneration,ad)
                assertNotNull(j.offer)
                // Suspend a legitimate same-owner verification result, then close original journey.
                j=j.beginRefresh(a);val oldTicket=j.generation
                val oldCandidate=requireNotNull(graph.refresh(a))
                account.logout();assertNull(mem.load());assertEquals(1,mem.logouts)
                j=j.beginRefresh(null)
                assertNull(j.member);assertNull(j.offer);assertEquals(Tab.PROFILE,j.tab)
                assertNull(TabTrail.previous(j.trail))
                assertTrue(runCatching{first.accessToken()}.exceptionOrNull() is InactiveSession)
                mem.owner=b;mem.onboarded=true
                assertEquals(b,account.login("fixture-b@example.invalid","Synthetic-Password2").userId)
                refresh(b);val second=requireNotNull(j.member)
                assertEquals(b,second.userID);assertEquals(Tab.EXPLORE,j.tab)
                assertNull(j.offer);assertNull(TabTrail.previous(j.trail))
                assertEquals("token-$b",second.accessToken())
                val newJourney=j
                j=j.finishRefresh(oldTicket,oldCandidate)
                assertSame(newJourney,j);assertSame(second,j.member)
                assertTrue(runCatching{oldCandidate.accessToken()}.exceptionOrNull() is InactiveSession)
                assertSame(j,j.chooseOffer(first,j.routeGeneration,ad))
                assertSame(j,j.chooseOffer(second,j.routeGeneration,ad)) // B cannot propose to their own listing
                val newer=ExploreAd(item,a,"Câmera","Eletrônicos",4000)
                j=j.chooseOffer(second,j.routeGeneration,newer)
                assertEquals(a,j.offer?.sellerID)
                j=j.clear()
                assertNull(j.member);assertNull(j.offer)
                assertEquals(opens,closes)
                assertEquals(2,mem.logins);assertEquals(1,mem.logouts)
                assertTrue(mem.profileReads>=4)
            } finally {
                j=j.clear();graph.close()
            }
        }
    }
}
