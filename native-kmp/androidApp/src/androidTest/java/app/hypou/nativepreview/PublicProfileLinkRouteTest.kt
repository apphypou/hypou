package app.hypou.nativepreview

import androidx.test.ext.junit.runners.AndroidJUnit4
import app.hypou.account.*
import app.hypou.bridge.*
import app.hypou.explore.ExploreSurface
import app.hypou.explore.ExplorePhase
import app.hypou.shared.*
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Actual HostGraph/owner lease and existing ExploreReadPort over synthetic ApiTransport.
 * No external Intent, manifest expansion, real user, provider, socket, or write. */
@RunWith(AndroidJUnit4::class)
class PublicProfileLinkRouteTest {
    private val a="10000000-0000-4000-8000-000000000001"
    private val b="10000000-0000-4000-8000-000000000002"
    private val c="10000000-0000-4000-8000-000000000003"
    private fun link(id:String,sequence:Long=1)=checkNotNull(PublicProfileLink.delivery("https://app.hypou.app/usuario/$id",sequence))
    private class Memory(private val owner:String):AccountVault,AccountLifecycle,AccountWire {
        var raw:String?=null
        override fun load()=raw
        override fun store(session:String?){raw=session}
        override fun nowEpochSeconds()=1000L
        override suspend fun clearPrivateData(previousUserId:String?){}
        override suspend fun devicePushToken():String?=null
        override suspend fun forgetDevicePushToken(){}
        override suspend fun send(request:AccountRequest):AccountReply=when(request.path){
            "auth/v1/token"->AccountReply(200,"""{"access_token":"fixture-$owner","refresh_token":"fixture-r","expires_at":9000,"user":{"id":"$owner","identities":[{"provider":"email"}]}}""")
            "rest/v1/profiles"->AccountReply(200,"""[{"user_id":"$owner","display_name":"QA","onboarding_completed":true}]""")
            else->error("Unexpected account route")
        }
    }
    private fun graph(api:ApiTransport):HostGraph {
        val mem=Memory(a); val account=AccountService(mem,mem,mem)
        return HostGraph.injected(StagingConfig("https://fixture.example.invalid","sb_publishable_fixture_only"),account,
            SessionGate(),CredentialSource(account::tokenFor)){provider->
            val tokenProvider=requireNotNull(provider)
            ClientSlot(ApiTransport{r->check(tokenProvider.accessToken()=="fixture-$a");api.execute(r)},{})
        }
    }
    private suspend fun admit(g:HostGraph):AndroidHostJourney {
        g.account.login("fixture@example.invalid","Synthetic-password1")
        val j=AndroidHostJourney().beginRefresh(a)
        return j.finishRefresh(j.generation,g.refresh(a))
    }
    private suspend fun settled(m:HostMember,phase:ExplorePhase) = withTimeout(5_000) {
        while(m.explore.state.surfacePhase!=phase)delay(10)
    }
    @Test fun canonicalParserAndGuestPlanOnlyRequireSignIn(){
        val upper="A0000000-0000-4000-8000-000000000001"
        assertEquals(upper.lowercase(),PublicProfileLink.id("https://app.hypou.app/usuario/$upper"))
        for(raw in listOf(null,"","http://app.hypou.app/usuario/$a","hypou://usuario/$a",
            "https://hypou.app/usuario/$a","https://app.hypou.app:443/usuario/$a",
            "https://app.hypou.app/item/$a","https://app.hypou.app/usuario/$a/extra",
            "https://app.hypou.app/usuario/$a?token=fixture","https://app.hypou.app/usuario/$a#x",
            "https://user@app.hypou.app/usuario/$a"," https://app.hypou.app/usuario/$a",
            "https://app.hypou.app/usuario/%31"+a.substring(1)))assertNull(PublicProfileLink.id(raw))
        assertNull(PublicProfileLink.delivery("https://app.hypou.app/usuario/$a",0))
        val guest=AndroidHostJourney().enterGuest()
        val planned=guest.planPublicProfile(null,guest.routeGeneration,link(b))
        assertTrue(planned is PublicProfilePlan.SignInRequired)
        assertNull(guest.member);assertTrue(guest.browseGuest);assertNull(guest.guestDelivery)
        assertSame(PublicProfilePlan.Rejected,guest.planPublicProfile(null,guest.routeGeneration-1,link(b)))
        assertSame(PublicProfilePlan.Rejected,guest.planPublicProfile(null,guest.routeGeneration,PublicProfileDelivery(1,"wrong")))
    }
    @Test fun exactAdmittedSelfRoutesToExistingProfileWithoutNetworkAndOldRouteRejected()=runBlocking{
        withContext(Dispatchers.Main.immediate){
            assertFalse(BuildConfig.HYPOU_STAGING_ENABLED)
            val g=graph(ApiTransport{error("Own profile route must not read Explore API")});var journey=AndroidHostJourney()
            try{
                journey=admit(g);val m=checkNotNull(journey.member)
                val stale=journey.routeGeneration;journey=journey.select(Tab.CHAT)
                assertSame(PublicProfilePlan.Rejected,journey.planPublicProfile(m,stale,link(a)))
                val planned=journey.planPublicProfile(m,journey.routeGeneration,link(a)) as PublicProfilePlan.MemberRoute
                assertTrue(planned.own);assertEquals(Tab.PROFILE,planned.journey.tab);assertFalse(planned.open{journey})
                journey=planned.journey
                assertTrue(planned.open{journey});assertFalse(planned.open{journey})
                assertSame(m,journey.member)
            }finally{journey=journey.clear();g.close()}
        }
    }
    @Test fun exactOtherProfileUsesBlockScopedPublicReadAndBlockedNeverReachesProfile()=runBlocking{
        withContext(Dispatchers.Main.immediate){
            assertFalse(BuildConfig.HYPOU_STAGING_ENABLED)
            val requests=mutableListOf<ApiRequest>();var blocked:String?=null
            val g=graph(ApiTransport{q->
                requests+=q;assertTrue(q.authenticated);assertEquals("GET",q.method)
                when(q.path){
                    listOf("rest","v1","blocked_users")->{
                        assertEquals(mapOf("select" to "blocked_id","blocker_id" to "eq.$a"),q.query)
                        ApiResponse(200,blocked?.let{"""[{"blocked_id":"$it"}]"""} ?: "[]")
                    }
                    listOf("rest","v1","public_profiles")->{
                        assertEquals(mapOf("select" to "user_id,display_name,location,bio","user_id" to "eq.$b","limit" to "1"),q.query)
                        ApiResponse(200,"""[{"user_id":"$b","display_name":"Pessoa QA","location":"Cidade QA","bio":"Bio QA"}]""")
                    }
                    else->error("Unexpected route from public profile")
                }
            });var journey=AndroidHostJourney()
            try{
                journey=admit(g);val m=checkNotNull(journey.member)
                val first=journey.planPublicProfile(m,journey.routeGeneration,link(b)) as PublicProfilePlan.MemberRoute
                assertFalse(first.own);journey=first.journey
                assertTrue(first.open{journey});settled(m,ExplorePhase.READY)
                assertEquals(b,m.explore.state.seller?.id);assertNull(m.explore.state.active)
                assertFalse(m.explore.canManageSeller(b));assertEquals(listOf("blocked_users","public_profiles"),requests.map{it.path.last()})
                blocked=c
                val second=journey.planPublicProfile(m,journey.routeGeneration,link(c,2)) as PublicProfilePlan.MemberRoute
                journey=second.journey;assertTrue(second.open{journey});settled(m,ExplorePhase.MISSING)
                first.retire() // old reference cannot clear new direct profile
                assertEquals(ExplorePhase.MISSING,m.explore.state.surfacePhase);assertNull(m.explore.state.seller)
                assertEquals(listOf("blocked_users","public_profiles","blocked_users"),requests.map{it.path.last()})
                second.retire();assertEquals(ExploreSurface.FEED,m.explore.state.surface)
            }finally{journey=journey.clear();g.close()}
        }
    }
    @Test fun heldRealPortReadCannotPublishAfterHostRouteRetired()=runBlocking{
        withContext(Dispatchers.Main.immediate){
            assertFalse(BuildConfig.HYPOU_STAGING_ENABLED)
            val entered=CompletableDeferred<Unit>();val release=CompletableDeferred<Unit>()
            val g=graph(ApiTransport{q->
                assertTrue(q.authenticated);assertEquals("GET",q.method)
                when(q.path){
                    listOf("rest","v1","blocked_users")->ApiResponse(200,"[]")
                    listOf("rest","v1","public_profiles")->{
                        assertEquals("eq.$b",q.query["user_id"]);entered.complete(Unit);release.await()
                        ApiResponse(200,"""[{"user_id":"$b","display_name":"Pessoa QA","location":"","bio":""}]""")
                    }
                    else->error("Unexpected route from direct profile")
                }
            });var journey=AndroidHostJourney()
            try{
                journey=admit(g);val m=checkNotNull(journey.member)
                val planned=journey.planPublicProfile(m,journey.routeGeneration,link(b)) as PublicProfilePlan.MemberRoute
                journey=planned.journey;assertTrue(planned.open{journey})
                withTimeout(5_000){entered.await()}
                journey=journey.select(Tab.TRADES).select(Tab.EXPLORE) // same owner, newer route generation
                release.complete(Unit)
                settled(m,ExplorePhase.IDLE)
                assertEquals(ExploreSurface.FEED,m.explore.state.surface);assertNull(m.explore.state.seller)
                assertFalse(planned.open{journey})
            }finally{release.complete(Unit);journey=journey.clear();g.close()}
        }
    }

    @Test fun internalHostGuestAndSelfKeepNoPendingProfileOrNetworkReplay()=runBlocking{
        withContext(Dispatchers.Main.immediate){
            assertFalse(BuildConfig.HYPOU_STAGING_ENABLED)
            val guestHolder=AvatarHostJourneyState(AndroidHostJourney().enterGuest())
            var guest by guestHolder
            val guestBefore=guest
            assertTrue(guestHolder.openInternalPublicProfile(null,guest.routeGeneration,b) is PublicProfilePlan.SignInRequired)
            assertSame(guestBefore,guest);assertNull(guest.guestDelivery);assertNull(guest.member)
            assertSame(PublicProfilePlan.Rejected,guestHolder.openInternalPublicProfile(null,guest.routeGeneration-1,b))
            assertSame(PublicProfilePlan.Rejected,guestHolder.openInternalPublicProfile(null,guest.routeGeneration,"wrong"))
            guestHolder.retire()
            val g=graph(ApiTransport{error("Self must not read Explore")})
            val holder=AvatarHostJourneyState(admit(g));var journey by holder
            try{
                val m=checkNotNull(journey.member);val old=journey.routeGeneration
                val opened=holder.openInternalPublicProfile(m,old,a) as PublicProfilePlan.MemberRoute
                assertTrue(opened.own);assertEquals(Tab.PROFILE,journey.tab);assertSame(m,journey.member)
                assertSame(PublicProfilePlan.Rejected,holder.openInternalPublicProfile(m,old,b))
                assertFalse(holder.closeInternalPublicProfile(m,journey.routeGeneration))
            }finally{holder.retire();g.close()}
        }
    }
    @Test fun internalHostForeignAndBlockedCloseRetiresExactTicketAndOldRoute()=runBlocking{
        withContext(Dispatchers.Main.immediate){
            assertFalse(BuildConfig.HYPOU_STAGING_ENABLED)
            val requests=mutableListOf<ApiRequest>();var blocked:String?=null
            val g=graph(ApiTransport{q->
                requests+=q;assertTrue(q.authenticated);assertEquals("GET",q.method)
                when(q.path){
                    listOf("rest","v1","blocked_users")->ApiResponse(200,blocked?.let{"""[{"blocked_id":"$it"}]"""}?:"[]")
                    listOf("rest","v1","public_profiles")->{
                        assertEquals("eq.$b",q.query["user_id"])
                        ApiResponse(200,"""[{"user_id":"$b","display_name":"Pessoa QA","location":"Cidade QA","bio":"Bio QA"}]""")
                    }
                    else->error("Unexpected profile capability")
                }
            })
            val holder=AvatarHostJourneyState(admit(g));var journey by holder
            try{
                val m=checkNotNull(journey.member)
                val first=holder.openInternalPublicProfile(m,journey.routeGeneration,b) as PublicProfilePlan.MemberRoute
                assertFalse(first.own);settled(m,ExplorePhase.READY)
                val route=journey.routeGeneration
                assertEquals(b,m.explore.state.seller?.id);assertNull(m.explore.state.active)
                assertFalse(m.explore.canManageSeller(b))
                assertTrue(holder.closeInternalPublicProfile(m,route));assertEquals(route+1,journey.routeGeneration)
                assertEquals(ExploreSurface.FEED,m.explore.state.surface)
                assertFalse(holder.closeInternalPublicProfile(m,route))
                assertSame(PublicProfilePlan.Rejected,holder.openInternalPublicProfile(m,route,b))
                blocked=c
                val second=holder.openInternalPublicProfile(m,journey.routeGeneration,c) as PublicProfilePlan.MemberRoute
                settled(m,ExplorePhase.MISSING);first.retire()
                assertNull(m.explore.state.seller);assertEquals(ExplorePhase.MISSING,m.explore.state.surfacePhase)
                assertEquals(listOf("blocked_users","public_profiles","blocked_users"),requests.map{it.path.last()})
                assertTrue(holder.closeInternalPublicProfile(m,journey.routeGeneration));second.retire()
                assertEquals(ExploreSurface.FEED,m.explore.state.surface)
            }finally{holder.retire();g.close()}
        }
    }
    @Test fun internalHostHeldReadRetiresSynchronouslyOnRouteReplacement()=runBlocking{
        withContext(Dispatchers.Main.immediate){
            assertFalse(BuildConfig.HYPOU_STAGING_ENABLED)
            val entered=CompletableDeferred<Unit>();val release=CompletableDeferred<Unit>()
            val g=graph(ApiTransport{q->
                assertTrue(q.authenticated);assertEquals("GET",q.method)
                when(q.path){
                    listOf("rest","v1","blocked_users")->ApiResponse(200,"[]")
                    listOf("rest","v1","public_profiles")->{
                        assertEquals("eq.$b",q.query["user_id"]);entered.complete(Unit);release.await()
                        ApiResponse(200,"""[{"user_id":"$b","display_name":"Tarde QA","location":"","bio":""}]""")
                    }
                    else->error("Unexpected route")
                }
            })
            val holder=AvatarHostJourneyState(admit(g));var journey by holder
            try{
                val m=checkNotNull(journey.member)
                val first=holder.openInternalPublicProfile(m,journey.routeGeneration,b) as PublicProfilePlan.MemberRoute
                val old=journey.routeGeneration;withTimeout(5_000){entered.await()}
                journey=journey.select(Tab.TRADES)
                assertEquals(ExploreSurface.FEED,m.explore.state.surface);assertNull(m.explore.state.seller)
                journey=journey.select(Tab.EXPLORE)
                assertFalse(holder.closeInternalPublicProfile(m,old))
                assertFalse(first.open{journey});release.complete(Unit)
                yield()
                assertEquals(ExploreSurface.FEED,m.explore.state.surface);assertNull(m.explore.state.seller)
            }finally{release.complete(Unit);holder.retire();g.close()}
        }
    }

    @Test fun reentrantHolderDisposalDuringLoadingNeverDispatchesAdvertiserOrRetainsReader()=runBlocking{
        withContext(Dispatchers.Main.immediate){
            assertFalse(BuildConfig.HYPOU_STAGING_ENABLED)
            var requests=0
            val g=graph(ApiTransport{requests++;error("Disposed before advertiser admission")})
            val holder=AvatarHostJourneyState(admit(g));var journey by holder
            val m=checkNotNull(journey.member);var disposedInLoading=false
            try{
                m.explore.attach{snapshot->
                    if(!disposedInLoading && snapshot.surface==ExploreSurface.SELLER &&
                        snapshot.surfacePhase==ExplorePhase.LOADING){
                        disposedInLoading=true
                        holder.retire()
                    }
                }
                assertSame(PublicProfilePlan.Rejected,holder.openInternalPublicProfile(m,journey.routeGeneration,b))
                assertTrue(disposedInLoading);yield();assertEquals(0,requests)
                assertEquals(ExploreSurface.FEED,m.explore.state.surface);assertNull(m.explore.state.seller)
                assertSame(PublicProfilePlan.Rejected,holder.openInternalPublicProfile(m,journey.routeGeneration,b))
                assertFalse(holder.closeInternalPublicProfile(m,journey.routeGeneration))
            }finally{m.explore.detach();holder.retire();g.close()}
        }
    }
}
