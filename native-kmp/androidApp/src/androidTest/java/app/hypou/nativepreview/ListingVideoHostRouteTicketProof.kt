package app.hypou.nativepreview

import androidx.test.ext.junit.runners.AndroidJUnit4
import app.hypou.account.*
import app.hypou.bridge.*
import app.hypou.shared.*
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ListingVideoHostRouteTicketProof {
    private val a="00000000-0000-4000-8000-000000000001"
    private val b="00000000-0000-4000-8000-000000000002"
    private class Memory:AccountVault,AccountLifecycle,AccountWire{
        var raw:String?=null
        var owner=""
        override fun load()=raw
        override fun store(session:String?){raw=session}
        override fun nowEpochSeconds()=1000L
        override suspend fun clearPrivateData(previousUserId:String?){}
        override suspend fun devicePushToken():String?=null
        override suspend fun forgetDevicePushToken(){}
        override suspend fun send(request:AccountRequest):AccountReply=when(request.path){
            "auth/v1/token"->AccountReply(200,"""{"access_token":"fixture-$owner","refresh_token":"fixture","expires_at":9000,"user":{"id":"$owner","identities":[{"provider":"email"}]}}""")
            "rest/v1/profiles"->AccountReply(200,"""[{"user_id":"$owner","display_name":"Synthetic","onboarding_completed":true}]""")
            else->error("Unexpected fixture route")
        }
    }
    private fun graph(memory:Memory):HostGraph{
        val account=AccountService(memory,memory,memory)
        return HostGraph.injected(StagingConfig("https://fixture.example.invalid","sb_publishable_fixture_only"),account,
            SessionGate(),CredentialSource(account::tokenFor)){provider->
            checkNotNull(provider)
            ClientSlot(ApiTransport{error("No actual market read")},{})
        }
    }
    private suspend fun admit(g:HostGraph,j:AndroidHostJourney,owner:String):AndroidHostJourney{
        val start=j.beginRefresh(owner)
        return start.finishRefresh(start.generation,g.refresh(owner))
    }
    @Test fun exactMemberRouteTicketRetiresBeforePublicationAndCannotRearmOnImmediateReturn()=runBlocking{
        withContext(Dispatchers.Main.immediate){
            assertFalse(BuildConfig.HYPOU_ANDROID_LISTING_VIDEO_STATUS)
            val mem=Memory().apply{owner=a};val g=graph(mem)
            try{
                g.account.login("fixture@example.invalid","Synthetic-password1")
                val state=AvatarHostJourneyState(admit(g,AndroidHostJourney(),a),listingVideoEnabled=true)
                var journey by state
                val member=checkNotNull(journey.member)
                assertNull(state.captureListingVideo(member,journey.routeGeneration))
                journey=journey.select(Tab.TRADES)
                val first=checkNotNull(state.captureListingVideo(member,journey.routeGeneration))
                val original=journey;var retired=0
                first.lifetime.observeRetirement{assertSame(original,journey);retired++}
                journey=journey.select(Tab.PROFILE)
                assertFalse(first.lifetime.current());assertEquals(1,retired)
                journey=journey.select(Tab.TRADES)
                val second=checkNotNull(state.captureListingVideo(member,journey.routeGeneration))
                assertNotSame(first,second);assertFalse(first.lifetime.current())
                journey=journey.clear()
                assertFalse(second.lifetime.current())
                mem.owner=b
                g.account.login("fixture@example.invalid","Synthetic-password1")
                journey=admit(g,journey,b).select(Tab.TRADES)
                assertNull(state.captureListingVideo(member,journey.routeGeneration))
                val fresh=checkNotNull(state.captureListingVideo(checkNotNull(journey.member),journey.routeGeneration))
                assertTrue(fresh.lifetime.current());state.retire();assertFalse(fresh.lifetime.current())
            }finally{g.close()}
        }
    }
    @Test fun onlyExactProfileItemsRouteAndExplicitHostFlagAdmits(){
        runBlocking{withContext(Dispatchers.Main.immediate){
            val mem=Memory().apply{owner=a};val g=graph(mem)
            try{
                g.account.login("fixture@example.invalid","Synthetic-password1")
                val admitted=admit(g,AndroidHostJourney(),a).select(Tab.PROFILE)
                val member=checkNotNull(admitted.member)
                val disabled=AvatarHostJourneyState(admitted.select(Tab.TRADES))
                assertNull(disabled.captureListingVideo(member,admitted.select(Tab.TRADES).routeGeneration))
                val state=AvatarHostJourneyState(admitted,listingVideoEnabled=true)
                var journey by state
                journey=journey.openProfileCommerce(member,journey.routeGeneration,a,ProfileCommerceDestination.CREATE)
                assertNull(state.captureListingVideo(member,journey.routeGeneration))
                journey=journey.closeProfileCommerce(member,journey.routeGeneration)
                journey=journey.openProfileCommerce(member,journey.routeGeneration,a,ProfileCommerceDestination.ITEMS)
                val ticket=checkNotNull(state.captureListingVideo(member,journey.routeGeneration))
                assertEquals("PROFILE_ITEMS",ticket.kind)
                journey=journey.closeProfileCommerce(member,journey.routeGeneration)
                assertFalse(ticket.lifetime.current())
                journey=journey.openProfileCommerce(member,journey.routeGeneration,a,ProfileCommerceDestination.WISHES)
                assertNull(state.captureListingVideo(member,journey.routeGeneration))
            }finally{g.close()}
        }}
    }
    @Test fun foregroundTicketRetirementIsStickyAcrossImmediateNewTicket(){
        val old=ListingVideoRetirementTicket();var retired=0
        old.observeRetirement{retired++};old.retire()
        val next=ListingVideoRetirementTicket()
        old.observeRetirement{retired++};old.retire()
        assertFalse(old.current());assertTrue(next.current());assertEquals(2,retired)
    }
}
