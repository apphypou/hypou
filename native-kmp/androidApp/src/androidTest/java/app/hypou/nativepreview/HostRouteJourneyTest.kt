package app.hypou.nativepreview

import androidx.test.ext.junit.runners.AndroidJUnit4
import app.hypou.account.*
import app.hypou.bridge.*
import app.hypou.market.*
import app.hypou.explore.ExploreSurface
import app.hypou.explore.ExplorePhase
import app.hypou.explore.ProfileSavedCatalogReader
import app.hypou.shared.*
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Real shared host/owner leases and Market resolver over synthetic local request records.
 * No socket, provider, member fixture display, proposal, save or message mutation. */
@RunWith(AndroidJUnit4::class)
class HostRouteJourneyTest {
    private val a="00000000-0000-4000-8000-000000000001"
    private val b="00000000-0000-4000-8000-000000000002"
    private val item="00000000-0000-4000-8000-000000000003"
    private val trade="00000000-0000-4000-8000-000000000004"
    private val conversation="00000000-0000-4000-8000-000000000005"
    private class Memory:AccountVault,AccountLifecycle,AccountWire {
        var raw:String?=null
        var owner=""
        var onboarded=false
        var profileStarted:CompletableDeferred<Unit>?=null
        var profilePause:CompletableDeferred<Unit>?=null
        override fun load()=raw
        override fun store(session:String?) {raw=session}
        override fun nowEpochSeconds()=1000L
        override suspend fun clearPrivateData(previousUserId:String?) {}
        override suspend fun devicePushToken():String?=null
        override suspend fun forgetDevicePushToken(){}
        override suspend fun send(request:AccountRequest):AccountReply=when(request.path) {
            "auth/v1/token" -> AccountReply(200,"""{"access_token":"synthetic-$owner","refresh_token":"fixture","expires_at":9000,"user":{"id":"$owner","identities":[{"provider":"email"}]}}""")
            "rest/v1/profiles" -> {
                profileStarted?.complete(Unit);profilePause?.await()
                AccountReply(200,"""[{"user_id":"$owner","display_name":"Synthetic","onboarding_completed":$onboarded}]""")
            }
            else -> error("Unexpected local account route")
        }
    }
    private fun graph(memory:Memory,api:ApiTransport):HostGraph {
        val account=AccountService(memory,memory,memory)
        return HostGraph.injected(StagingConfig("https://fixture.example.invalid","sb_publishable_synthetic"),account,
            SessionGate(),CredentialSource(account::tokenFor)) { provider ->
            requireNotNull(provider)
            ClientSlot(ApiTransport { request ->
                check(provider.accessToken()!=null)
                api.execute(request)
            },{})
        }
    }
    private suspend fun admit(graph:HostGraph,j:AndroidHostJourney,owner:String):AndroidHostJourney {
        val starting=j.beginRefresh(owner)
        return starting.finishRefresh(starting.generation,graph.refresh(owner))
    }
    @Test fun pendingGuestRouteRequiresVerifiedHomeAndFreshScopedItemRead()=runBlocking {
        withContext(Dispatchers.Main.immediate) {
            assertFalse(BuildConfig.HYPOU_STAGING_ENABLED)
            val mem=Memory()
            val scoped=CompletableDeferred<ApiRequest>()
            val g=graph(mem,ApiTransport { q ->
                assertEquals("GET",q.method);assertTrue(q.authenticated)
                assertEquals(listOf("rest","v1","items"),q.path)
                assertEquals("eq.$item",q.query["id"])
                assertEquals("eq.active",q.query["status"])
                assertEquals("gt.0",q.query["available_quantity"])
                scoped.complete(q)
                ApiResponse(200,"[]") // deliberately unavailable, no fabricated listing
            })
            var j=AndroidHostJourney().enterGuest()
            try {
                val request=requireNotNull(PendingPublicItemAuth.create(item,AccountEntry.REGISTER))
                val otherRequest=requireNotNull(PendingPublicItemAuth.create(item,AccountEntry.REGISTER))
                var slot:GuestAuthContinuation?=GuestAuthContinuation(request)
                assertNull(j.pendingGuestItem(slot,request,j.generation,null))
                mem.owner=a
                g.account.login("fixture@example.invalid","Synthetic-password1")
                slot=slot?.observedOwner(a)
                j=admit(g,j,a)
                assertNull(j.member);assertNull(j.pendingGuestItem(slot,request,j.generation,null))
                mem.onboarded=true
                j=admit(g,j,a)
                val member=requireNotNull(j.member)
                val ticket=j.generation
                assertEquals(Tab.EXPLORE,j.tab)
                assertNull(j.pendingGuestItem(slot,request,ticket-1,member))
                assertNull(j.pendingGuestItem(slot,otherRequest,ticket,member))
                assertNull(j.pendingGuestItem(slot?.observedOwner(b),request,ticket,member))
                assertNull(j.pendingGuestItem(slot?.observedOwner(null),request,ticket,member))
                assertEquals(item,j.pendingGuestItem(slot,request,ticket,member))
                val id=requireNotNull(j.pendingGuestItem(slot,request,ticket,member))
                slot=null
                assertNull(j.pendingGuestItem(slot,request,ticket,member))
                j=j.resumeGuestItem(member,id)
                val observed=withTimeout(5000){scoped.await()}
                assertEquals("is.null",observed.query["deleted_at"])
                assertEquals(Tab.EXPLORE,j.tab);assertNull(j.offer);assertNull(j.chatConversation)
            } finally {j=j.clear();g.close()}
        }
    }
    @Test fun acceptedTradeUsesRealConversationAndRejectsStaleRouteAndRetiredMember()=runBlocking {
        withContext(Dispatchers.Main.immediate) {
            assertFalse(BuildConfig.HYPOU_STAGING_ENABLED)
            val mem=Memory().apply{owner=a;onboarded=true}
            var reads=0
            val g=graph(mem,ApiTransport{q->
                reads++
                assertEquals("GET",q.method);assertTrue(q.authenticated)
                assertEquals(listOf("rest","v1","conversations"),q.path)
                assertEquals("eq.$trade",q.query["match_id"])
                ApiResponse(200,"""[{"id":"$conversation","match_id":"$trade","matches":{"id":"$trade","user_a_id":"$a","user_b_id":"$b","status":"accepted"}}]""")
            })
            var j=AndroidHostJourney()
            try {
                g.account.login("fixture@example.invalid","Synthetic-password1")
                j=admit(g,j,a)
                val member=requireNotNull(j.member)
                val resolver=MarketTradeChatResolver(a,member.api){member.requireCallMember(a)}
                j=j.select(Tab.TRADES)
                val oldRoute=j.routeGeneration
                val receipt=requireNotNull(resolver.resolve(trade))
                assertEquals(conversation,receipt.conversation);assertNotEquals(trade,receipt.conversation)
                j=j.select(Tab.PROFILE).select(Tab.TRADES)
                assertSame(j,j.openMarketChat(member,oldRoute,receipt))
                val freshRoute=j.routeGeneration
                val fresh=requireNotNull(resolver.resolve(trade))
                j=j.openMarketChat(member,freshRoute,fresh)
                assertEquals(Tab.CHAT,j.tab);assertEquals(conversation,j.chatConversation);assertNull(j.offer)
                j=j.back()
                assertEquals(Tab.TRADES,j.tab);assertNull(j.chatConversation)
                assertSame(j,j.openMarketChat(member,freshRoute,fresh))
                // Host receives a confirmed safety callback from its feature. Actual lease
                // retirement, not a fabricated block write: old owner-scoped handles no longer work.
                assertTrue(g.retireAfterConfirmedBlock(member,b))
                j=j.clear();assertNull(j.chatConversation)
                assertTrue(runCatching{member.accessToken()}.exceptionOrNull() is InactiveSession)
                j=admit(g,j,a).select(Tab.TRADES)
                val replacement=requireNotNull(j.member)
                assertNotSame(member,replacement)
                assertSame(j,j.openMarketChat(member,j.routeGeneration,fresh))
                assertFalse(g.retireAfterConfirmedBlock(member,b))
                assertEquals("synthetic-$a",replacement.accessToken())
                g.invalidate()
                j=j.graphInvalidated()
                assertNull(j.member);assertFalse(j.browseGuest);assertNull(j.chatConversation)
                assertTrue(runCatching{replacement.accessToken()}.exceptionOrNull() is InactiveSession)
                assertEquals(2,reads)
            } finally {j=j.clear();g.close()}
        }
    }
    @Test fun chatTradeUsesExactConversationFkAndBackRestoresThatThreadOnlyForCurrentOwner()=runBlocking {
        withContext(Dispatchers.Main.immediate) {
            assertFalse(BuildConfig.HYPOU_STAGING_ENABLED)
            val mem=Memory().apply{owner=a;onboarded=true}
            var reads=0
            val g=graph(mem,ApiTransport{q->
                reads++;assertEquals("GET",q.method);assertTrue(q.authenticated)
                assertEquals(listOf("rest","v1","conversations"),q.path)
                assertTrue(q.query["id"]=="eq.$conversation" || q.query["match_id"]=="eq.$trade")
                ApiResponse(200,"""[{"id":"$conversation","match_id":"$trade","matches":{"id":"$trade","user_a_id":"$a","user_b_id":"$b","status":"accepted"}}]""")
            })
            var j=AndroidHostJourney()
            try {
                g.account.login("fixture@example.invalid","Synthetic-password1")
                j=admit(g,j,a).select(Tab.CHAT)
                val member=requireNotNull(j.member)
                val resolver=MarketConversationTradeResolver(a,member.api){member.requireCallMember(a)}
                val route=j.routeGeneration;val receipt=requireNotNull(resolver.resolve(conversation){true})
                assertEquals(conversation,receipt.conversation);assertEquals(trade,receipt.match);assertNotEquals(conversation,trade)
                j=j.select(Tab.PROFILE).select(Tab.CHAT)
                assertSame(j,j.openChatTrade(member,route,receipt))
                val current=j.routeGeneration
                j=j.openChatTrade(member,current,requireNotNull(resolver.resolve(conversation){true}))
                assertEquals(Tab.TRADES,j.tab);assertEquals(trade,j.chatTrade?.match);assertNull(j.offer)
                assertSame(j,j.closeChatTrade(member,current))
                j=j.closeChatTrade(member,j.routeGeneration)
                assertEquals(Tab.CHAT,j.tab);assertEquals(conversation,j.chatConversation);assertNull(j.chatTrade)
                j=j.openChatTrade(member,j.routeGeneration,receipt)
                j=j.select(Tab.CHAT)
                assertEquals(conversation,j.chatConversation);assertNull(j.chatTrade)
                j=j.openChatTrade(member,j.routeGeneration,receipt)
                val reverse=MarketTradeChatResolver(a,member.api){member.requireCallMember(a)}
                j=j.openMarketChat(member,j.routeGeneration,requireNotNull(reverse.resolve(trade)))
                assertEquals(Tab.CHAT,j.tab);assertEquals(conversation,j.chatConversation);assertNull(j.chatTrade)
                j=j.openChatTrade(member,j.routeGeneration,receipt)
                assertNotNull(j.chatTrade);j=j.clear();assertNull(j.chatTrade);assertNull(j.chatConversation)
                assertTrue(runCatching{resolver.resolve(conversation){true}}.isFailure)
                j=admit(g,j,a).select(Tab.CHAT)
                assertSame(j,j.openChatTrade(member,j.routeGeneration,receipt));assertEquals(3,reads)
            }finally{j=j.clear();g.close()}
        }
    }
    @Test fun ownerReminderSurvivesTabNavigationButOnlyFreshExactTargetCanResume()=runBlocking {
        withContext(Dispatchers.Main.immediate){
            val mem=Memory().apply{owner=a;onboarded=true}
            val g=graph(mem,ApiTransport{error("No feature request in host transitions")})
            var j=AndroidHostJourney()
            try{
                g.account.login("fixture@example.invalid","Synthetic-password1")
                j=admit(g,j,a);val member=requireNotNull(j.member)
                val ad=app.hypou.explore.ExploreAd(item,b,"Livro","Livros",2000)
                j=j.chooseOffer(member,j.routeGeneration,ad)
                val pending=checkNotNull(j.pendingReminder);assertEquals(Tab.TRADES,j.tab)
                j=j.select(Tab.EXPLORE);assertSame(pending,j.pendingReminder);assertNull(j.offer)
                fun fresh(buyer:String=a,seller:String=b,target:String=item)=MarketProposalContext(buyer,
                    MarketTarget(target,seller,"Atualizado",2000,10,15),emptyList(),true)
                assertSame(j,j.resumeReminder(member,j.routeGeneration-1,pending,fresh()))
                assertSame(j,j.resumeReminder(member,j.routeGeneration,pending,fresh(buyer=b)))
                assertSame(j,j.resumeReminder(member,j.routeGeneration,pending,fresh(seller=a)))
                assertSame(j,j.resumeReminder(member,j.routeGeneration,pending,fresh(target=trade)))
                j=j.resumeReminder(member,j.routeGeneration,pending,fresh());assertEquals(Tab.TRADES,j.tab)
                val route=j.routeGeneration
                assertSame(j,j.offerLifecycle(member,route-1,item,MarketOfferLifecycle.DISPATCHED))
                j=j.offerLifecycle(member,route,item,MarketOfferLifecycle.DISPATCHED)
                assertTrue(checkNotNull(j.pendingReminder).attempted)
                j=j.offerLifecycle(member,route,item,MarketOfferLifecycle.CONFIRMED);assertNull(j.pendingReminder)
                val retiredTradeRoute=j.routeGeneration
                j=j.select(Tab.EXPLORE)
                assertSame(j,j.chooseOffer(member,retiredTradeRoute,ad))
                j=j.chooseOffer(member,j.routeGeneration,ad)
                assertEquals(Tab.TRADES,j.tab)
                assertFalse(checkNotNull(j.pendingReminder).attempted)
                j=j.offerLifecycle(member,j.routeGeneration,item,MarketOfferLifecycle.DISPATCHED).select(Tab.EXPLORE)
                val awaiting=checkNotNull(j.pendingReminder)
                assertTrue(awaiting.attempted)
                assertSame(j,j.resumeReminder(member,j.routeGeneration,awaiting,fresh()))
                j=j.discardReminder(member,j.routeGeneration,awaiting);assertNull(j.pendingReminder)
                val restored=PendingProposalReminder(checkNotNull(ProposalTarget.checked(item,b,a)))
                j=j.restoreReminder(member,restored);assertSame(restored,j.pendingReminder)
                j=j.clearReminder(member);assertNull(j.pendingReminder)
                j=j.restoreReminder(member,restored);j=j.clear();assertNull(j.pendingReminder)
            }finally{j=j.clear();g.close()}
        }
    }
    @Test fun cancelAndExternalGuestLinkFenceSuspendedAdmissionAndOldAccountCallbacks()=runBlocking {
        withContext(Dispatchers.Main.immediate) {
            assertFalse(BuildConfig.HYPOU_STAGING_ENABLED)
            val mem=Memory().apply{owner=a;onboarded=true}
            val g=graph(mem,ApiTransport{error("No feature read expected")})
            var j=AndroidHostJourney()
            try {
                g.account.login("fixture@example.invalid","Synthetic-password1")
                val oldEntry=j.accountEntryGeneration
                assertTrue(j.acceptsAnonymousAccount(oldEntry))
                // An ordinary anonymous restore invalidation must not reject a valid later
                // account observation while still on the same surface.
                j=j.clear()
                assertTrue(j.acceptsAnonymousAccount(oldEntry))
                j=j.beginRefresh(a);val firstTicket=j.generation
                mem.profileStarted=CompletableDeferred();mem.profilePause=CompletableDeferred()
                val first=async(start=CoroutineStart.UNDISPATCHED){g.refresh(a)}
                withTimeout(5000){mem.profileStarted!!.await()}
                j=j.enterGuest() // actual Cancel/Explore transition before verification returns
                assertTrue(j.browseGuest);assertTrue(j.generation>firstTicket)
                assertFalse(j.acceptsAnonymousAccount(oldEntry))
                mem.profilePause!!.complete(Unit)
                val stale=requireNotNull(first.await())
                val cancelled=j
                j=j.finishRefresh(firstTicket,stale)
                assertSame(cancelled,j);assertNull(j.member);assertTrue(j.browseGuest)
                assertTrue(runCatching{stale.accessToken()}.exceptionOrNull() is InactiveSession)
                // A late account install/graph invalidation must not drag the user back
                // to login after their explicit guest cancellation.
                g.invalidate()
                assertSame(j,j.graphInvalidated())
                assertTrue(j.browseGuest)
                j=j.leaveGuest()
                val entry=j.accountEntryGeneration
                assertTrue(j.acceptsAnonymousAccount(entry))
                assertFalse(j.acceptsAnonymousAccount(oldEntry))
                j=j.beginRefresh(a);val secondTicket=j.generation
                mem.profileStarted=CompletableDeferred();mem.profilePause=CompletableDeferred()
                val second=async(start=CoroutineStart.UNDISPATCHED){g.refresh(a)}
                withTimeout(5000){mem.profileStarted!!.await()}
                val delivery=PublicItemDelivery(1,item)
                j=j.receive(delivery) // external public link replaces old auth route
                assertTrue(j.browseGuest);assertSame(delivery,j.guestDelivery)
                assertFalse(j.acceptsAnonymousAccount(entry))
                mem.profilePause!!.complete(Unit)
                val superseded=requireNotNull(second.await())
                val replaced=j
                j=j.finishRefresh(secondTicket,superseded)
                assertSame(replaced,j);assertNull(j.member);assertSame(delivery,j.guestDelivery)
                assertTrue(runCatching{superseded.accessToken()}.exceptionOrNull() is InactiveSession)
                g.invalidate()
                j=j.graphInvalidated()
                assertSame(replaced,j);assertSame(delivery,j.guestDelivery)
                j=j.leaveGuest()
                assertTrue(j.acceptsAnonymousAccount(j.accountEntryGeneration))
                assertFalse(j.acceptsAnonymousAccount(entry))
            } finally {mem.profilePause?.complete(Unit);j=j.clear();g.close()}
        }
    }

    @Test fun pendingConfirmationNoticeOpensFreshContractAndBackReturnsExplore()=runBlocking {
        withContext(Dispatchers.Main.immediate){
            assertFalse(BuildConfig.HYPOU_STAGING_ENABLED)
            val mem=Memory().apply{owner=a;onboarded=true}
            var reads=0
            val g=graph(mem,ApiTransport{q->
                reads++;assertEquals("GET",q.method);assertTrue(q.authenticated)
                when(q.path){
                    listOf("rest","v1","matches")-> {
                        assertEquals("eq.accepted",q.query["status"])
                        ApiResponse(200,"""[{"id":"$trade","created_at":"2026-12-29T18:00:00Z","status":"accepted","user_a_id":"$a","user_b_id":"$b","confirmed_by_a":false,"confirmed_by_b":true}]""")
                    }
                    listOf("rest","v1","conversations")-> {
                        assertEquals("eq.$trade",q.query["match_id"])
                        ApiResponse(200,"""[{"id":"$conversation","match_id":"$trade","matches":{"id":"$trade","status":"accepted","user_a_id":"$a","user_b_id":"$b","confirmed_by_a":false,"confirmed_by_b":true}}]""")
                    }
                    else->error("Unexpected notice route")
                }
            })
            var j=AndroidHostJourney()
            try{
                g.account.login("fixture@example.invalid","Synthetic-password1")
                j=admit(g,j,a)
                val member=requireNotNull(j.member);val route=j.routeGeneration
                val reader=PendingTradeConfirmationNoticeReader(a,member.api){member.requireCallMember(a)}
                val notice=requireNotNull(reader.read{j.member===member && j.routeGeneration==route}).single()
                val receipt=requireNotNull(reader.open(notice){j.member===member && j.routeGeneration==route})
                assertEquals(Tab.EXPLORE,j.tab);assertNull(j.chatTrade)
                j=j.openPendingTradeNotice(member,route,receipt)
                assertEquals(Tab.TRADES,j.tab);assertEquals(trade,j.chatTrade?.match)
                assertEquals(conversation,j.chatTrade?.conversation);assertNull(j.chatConversation);assertNull(j.offer)
                assertSame(j,j.openPendingTradeNotice(member,route,receipt))
                assertSame(j,j.closeChatTrade(member,route))
                val inbox=j.select(Tab.CHAT)
                assertEquals(Tab.CHAT,inbox.tab)
                assertEquals(j.routeGeneration+1,inbox.routeGeneration)
                assertNull(inbox.chatConversation);assertNull(inbox.chatTrade);assertNull(inbox.offer)
                // Ordinary Back remains a separate transition to the original Explore root.
                j=j.closeChatTrade(member,j.routeGeneration)
                assertEquals(Tab.EXPLORE,j.tab);assertNull(j.chatTrade);assertNull(j.chatConversation)
                assertSame(j,j.openPendingTradeNotice(member,route,receipt))
                assertEquals(2,reads)
            }finally{j=j.clear();g.close()}
        }
    }

    @Test fun pendingConfirmationNoticeExplicitOpenChatUsesExactFreshConversation()=runBlocking {
        withContext(Dispatchers.Main.immediate){
            assertFalse(BuildConfig.HYPOU_STAGING_ENABLED)
            val mem=Memory().apply{owner=a;onboarded=true}
            val otherConversation="00000000-0000-4000-8000-000000000006"
            var servedConversation=conversation
            var reads=0
            val g=graph(mem,ApiTransport{q->
                reads++;assertEquals("GET",q.method);assertTrue(q.authenticated)
                when(q.path){
                    listOf("rest","v1","matches")-> {
                        assertEquals("eq.accepted",q.query["status"])
                        ApiResponse(200,"""[{"id":"$trade","created_at":"2026-12-29T18:00:00Z","status":"accepted","user_a_id":"$a","user_b_id":"$b","confirmed_by_a":false,"confirmed_by_b":true}]""")
                    }
                    listOf("rest","v1","conversations")-> {
                        assertEquals("eq.$trade",q.query["match_id"])
                        assertEquals("2",q.query["limit"])
                        assertEquals(setOf("select","match_id","limit"),q.query.keys)
                        // The notice reader and the existing reverse CTA request different
                        // exact projections. Return only the keys actually requested.
                        when(q.query["select"]){
                            "id,match_id,matches:match_id(id,status,user_a_id,user_b_id,confirmed_by_a,confirmed_by_b)"->
                                ApiResponse(200,"""[{"id":"$servedConversation","match_id":"$trade","matches":{"id":"$trade","status":"accepted","user_a_id":"$a","user_b_id":"$b","confirmed_by_a":false,"confirmed_by_b":true}}]""")
                            "id,match_id,matches:match_id(id,user_a_id,user_b_id,status)"->
                                ApiResponse(200,"""[{"id":"$servedConversation","match_id":"$trade","matches":{"id":"$trade","status":"accepted","user_a_id":"$a","user_b_id":"$b"}}]""")
                            else->error("Unexpected conversation projection")
                        }
                    }
                    else->error("Unexpected notice route")
                }
            })
            var j=AndroidHostJourney()
            try{
                g.account.login("fixture@example.invalid","Synthetic-password1")
                j=admit(g,j,a)
                val member=requireNotNull(j.member);val exploreRoute=j.routeGeneration
                val reader=PendingTradeConfirmationNoticeReader(a,member.api){member.requireCallMember(a)}
                val notice=requireNotNull(reader.read{j.member===member && j.routeGeneration==exploreRoute}).single()
                val receipt=requireNotNull(reader.open(notice){j.member===member && j.routeGeneration==exploreRoute})
                j=j.openPendingTradeNotice(member,exploreRoute,receipt)
                assertEquals(Tab.TRADES,j.tab);assertEquals(conversation,j.chatTrade?.conversation)
                val route=j.routeGeneration
                val reverse=MarketTradeChatResolver(a,member.api){member.requireCallMember(a)}
                servedConversation=otherConversation
                val wrong=requireNotNull(reverse.resolve(trade))
                assertEquals(otherConversation,wrong.conversation)
                assertSame(j,j.openMarketChat(member,route,wrong))
                servedConversation=conversation
                val fresh=requireNotNull(reverse.resolve(trade))
                assertSame(j,j.openMarketChat(member,exploreRoute,fresh))
                j=j.openMarketChat(member,route,fresh)
                assertEquals(Tab.CHAT,j.tab);assertEquals(conversation,j.chatConversation)
                assertNull(j.chatTrade);assertNull(j.offer)
                assertSame(j,j.openMarketChat(member,route,fresh))
                assertEquals(4,reads)
            }finally{j=j.clear();g.close()}
        }
    }

    @Test fun pendingConfirmationNoticeRejectsReminderWrongRouteAndRetiredOwner()=runBlocking {
        withContext(Dispatchers.Main.immediate){
            val mem=Memory().apply{owner=a;onboarded=true}
            val g=graph(mem,ApiTransport{q->
                assertEquals("GET",q.method)
                if(q.path.last()=="matches")
                    ApiResponse(200,"""[{"id":"$trade","created_at":"2026-12-29T18:00:00Z","status":"accepted","user_a_id":"$a","user_b_id":"$b","confirmed_by_a":false,"confirmed_by_b":true}]""")
                else ApiResponse(200,"""[{"id":"$conversation","match_id":"$trade","matches":{"id":"$trade","status":"accepted","user_a_id":"$a","user_b_id":"$b","confirmed_by_a":false,"confirmed_by_b":true}}]""")
            })
            var j=AndroidHostJourney()
            try{
                g.account.login("fixture@example.invalid","Synthetic-password1")
                j=admit(g,j,a);val member=requireNotNull(j.member);val route=j.routeGeneration
                val reader=PendingTradeConfirmationNoticeReader(a,member.api){member.requireCallMember(a)}
                val notice=requireNotNull(reader.read{true}).single()
                val receipt=requireNotNull(reader.open(notice){true})
                val reminder=PendingProposalReminder(checkNotNull(ProposalTarget.checked(item,b,a)))
                j=j.restoreReminder(member,reminder)
                assertSame(j,j.openPendingTradeNotice(member,j.routeGeneration,receipt))
                j=j.clearReminder(member)
                assertSame(j,j.openPendingTradeNotice(member,route-1,receipt))
                val wrongTab=j.select(Tab.PROFILE)
                assertSame(wrongTab,wrongTab.openPendingTradeNotice(member,wrongTab.routeGeneration,receipt))
                j=j.clear().enterGuest()
                assertSame(j,j.openPendingTradeNotice(member,j.routeGeneration,receipt))
                mem.owner=b
                g.account.login("fixture-b@example.invalid","Synthetic-password1")
                j=admit(g,j,b)
                val replacement=requireNotNull(j.member)
                assertSame(j,j.openPendingTradeNotice(member,j.routeGeneration,receipt))
                assertSame(j,j.openPendingTradeNotice(replacement,j.routeGeneration,receipt))
            }finally{j=j.clear();g.close()}
        }
    }


    @Test fun profileCommerceRouteRequiresCurrentAdmittedOwnerAndReturnsToProfile()=runBlocking {
        withContext(Dispatchers.Main.immediate){
            assertFalse(BuildConfig.HYPOU_STAGING_ENABLED)
            val mem=Memory().apply{owner=a;onboarded=true}
            val g=graph(mem,ApiTransport{error("Profile navigation must not read or mutate Market")})
            var j=AndroidHostJourney()
            try{
                g.account.login("fixture@example.invalid","Synthetic-password1")
                j=admit(g,j,a).select(Tab.PROFILE)
                val member=requireNotNull(j.member)
                val firstRoute=j.routeGeneration
                for(entry in ProfileCommerceDestination.entries){
                    val root=j
                    assertSame(root,root.openProfileCommerce(member,root.routeGeneration,b,entry))
                    j=root.openProfileCommerce(member,root.routeGeneration,a,entry)
                    assertEquals(Tab.PROFILE,j.tab);assertEquals(root.trail,j.trail)
                    assertSame(member,j.member);assertEquals(entry,j.profileCommerce)
                    assertSame(j,j.openProfileCommerce(member,root.routeGeneration,a,entry))
                    assertSame(j,j.closeProfileCommerce(member,root.routeGeneration))
                    val occupied=j
                    j=j.closeProfileCommerce(member,j.routeGeneration)
                    assertEquals(Tab.PROFILE,j.tab);assertNull(j.profileCommerce);assertSame(member,j.member)
                    assertSame(j,j.openProfileCommerce(member,occupied.routeGeneration,a,entry))
                }
                assertSame(j,j.openProfileCommerce(member,firstRoute,a,ProfileCommerceDestination.CREATE))
                j=j.openProfileCommerce(member,j.routeGeneration,a,ProfileCommerceDestination.ITEMS)
                val hardwareBack=j.back()
                assertEquals(Tab.PROFILE,hardwareBack.tab);assertNull(hardwareBack.profileCommerce)
                val switched=j.select(Tab.EXPLORE)
                assertNull(switched.profileCommerce)
                assertSame(switched,switched.openProfileCommerce(member,switched.routeGeneration,a,ProfileCommerceDestination.WISHES))
                j=j.clear().enterGuest()
                assertNull(j.profileCommerce)
                assertSame(j,j.openProfileCommerce(member,j.routeGeneration,a,ProfileCommerceDestination.ITEMS))
                mem.owner=b
                g.account.login("fixture-b@example.invalid","Synthetic-password1")
                j=admit(g,j,b).select(Tab.PROFILE)
                assertSame(j,j.openProfileCommerce(member,j.routeGeneration,a,ProfileCommerceDestination.CREATE))
                val replacement=requireNotNull(j.member)
                assertSame(j,j.openProfileCommerce(replacement,j.routeGeneration,a,ProfileCommerceDestination.CREATE))
            }finally{j=j.clear();g.close()}
        }
    }



    @Test fun profileSavedCatalogUsesOwnReadAndFreshDetailBackReturnsExactProfile()=runBlocking {
        withContext(Dispatchers.Main.immediate){
            assertFalse(BuildConfig.HYPOU_STAGING_ENABLED)
            val mem=Memory().apply{owner=a;onboarded=true}
            val detailStarted=CompletableDeferred<Unit>()
            val detailRelease=CompletableDeferred<Unit>()
            val firstDetailProfile=CompletableDeferred<Unit>()
            val savedRow="""{"id":"$item","user_id":"$b","name":"Item salvo","category":"Livros","market_value":2000,"item_images":[]}"""
            var catalogReads=0;var detailReads=0
            val g=graph(mem,ApiTransport{q->
                assertEquals("GET",q.method);assertTrue(q.authenticated)
                when(q.path.last()){
                    "blocked_users"->{assertEquals("eq.$a",q.query["blocker_id"]);ApiResponse(200,"[]")}
                    "favorites"->{
                        catalogReads++
                        assertEquals("eq.$a",q.query["user_id"]);assertEquals("eq.active",q.query["items.status"])
                        assertEquals("gt.0",q.query["items.available_quantity"]);assertEquals("is.null",q.query["items.deleted_at"])
                        ApiResponse(200,"""[{"id":"$trade","user_id":"$a","created_at":"2026-12-29T09:00:00Z","items":$savedRow}]""")
                    }
                    "public_profiles"-> {
                        assertTrue(q.query["user_id"]=="in.($b)" || q.query["user_id"]=="eq.$b")
                        if(q.query["user_id"]=="eq.$b" && detailReads==1)firstDetailProfile.complete(Unit)
                        ApiResponse(200,"""[{"user_id":"$b"}]""")
                    }
                    "items"->{
                        assertEquals("eq.$item",q.query["id"])
                        assertEquals("eq.active",q.query["status"]);assertEquals("gt.0",q.query["available_quantity"])
                        assertEquals("is.null",q.query["deleted_at"])
                        detailReads++
                        if(detailReads==1){detailStarted.complete(Unit);detailRelease.await()}
                        ApiResponse(200,"[$savedRow]")
                    }
                    else->error("Unexpected Profile saved request: "+q.path.last())
                }
            })
            var j=AndroidHostJourney()
            try{
                g.account.login("fixture@example.invalid","Synthetic-password1")
                j=admit(g,j,a).select(Tab.PROFILE)
                val member=requireNotNull(j.member)
                val profileTrail=j.trail
                j=j.openProfileCommerce(member,j.routeGeneration,a,ProfileCommerceDestination.SAVED)
                val first=j.routeGeneration
                val reader=ProfileSavedCatalogReader(a,first){member.profileSavedCatalog(a)}
                val receipt=reader.rows{j.member===member && j.routeGeneration==first}.single().receipt
                assertEquals(1,catalogReads);assertEquals(0,detailReads)
                assertSame(j,j.openProfileSavedItem(member,first-1,receipt))
                j=j.openProfileSavedItem(member,first,receipt)
                assertEquals(Tab.EXPLORE,j.tab);assertEquals(item,j.profileSavedDetail);assertNull(j.profileCommerce)
                val detailRoute=j.routeGeneration
                withTimeout(5000){detailStarted.await()}
                assertEquals(ExploreSurface.DETAIL,member.explore.state.surface)
                assertEquals(ExplorePhase.LOADING,member.explore.state.surfacePhase)
                assertSame(j,j.closeProfileSavedDetail(member,first))
                j=j.closeProfileSavedDetail(member,detailRoute)
                assertEquals(Tab.PROFILE,j.tab);assertEquals(profileTrail,j.trail)
                assertEquals(ProfileCommerceDestination.SAVED,j.profileCommerce);assertNull(j.profileSavedDetail)
                assertEquals(ExploreSurface.FEED,member.explore.state.surface)
                detailRelease.complete(Unit)
                withTimeout(5000){firstDetailProfile.await()}
                yield()
                assertEquals(ExploreSurface.FEED,member.explore.state.surface)
                assertSame(j,j.openProfileSavedItem(member,j.routeGeneration,receipt))

                val second=j.routeGeneration
                val fresh=ProfileSavedCatalogReader(a,second){member.profileSavedCatalog(a)}
                    .rows{j.member===member && j.routeGeneration==second}.single().receipt
                j=j.openProfileSavedItem(member,second,fresh)
                withTimeout(5000){while(member.explore.state.surfacePhase!=ExplorePhase.READY)yield()}
                assertEquals(item,member.explore.state.active?.id);assertEquals(2,detailReads);assertEquals(2,catalogReads)
                j=j.back()
                assertEquals(Tab.PROFILE,j.tab);assertEquals(profileTrail,j.trail)
                assertEquals(ProfileCommerceDestination.SAVED,j.profileCommerce)
                j=j.closeProfileCommerce(member,j.routeGeneration)
                assertNull(j.profileCommerce);assertEquals(Tab.PROFILE,j.tab)
                j=j.clear()
                mem.owner=b
                g.account.login("fixture-b@example.invalid","Synthetic-password1")
                j=admit(g,j,b).select(Tab.PROFILE)
                val replacement=requireNotNull(j.member)
                j=j.openProfileCommerce(replacement,j.routeGeneration,b,ProfileCommerceDestination.SAVED)
                assertSame(j,j.openProfileSavedItem(member,j.routeGeneration,fresh))
                assertSame(j,j.openProfileSavedItem(replacement,j.routeGeneration,fresh))
                assertEquals(2,catalogReads);assertEquals(2,detailReads)
            }finally{detailRelease.complete(Unit);j=j.clear();g.close()}
        }
    }



    @Test fun onboardingFirstListingRequiresFreshAdmissionAndBackReturnsExploreWithoutGuestReplay()=runBlocking {
        withContext(Dispatchers.Main.immediate){
            assertFalse(BuildConfig.HYPOU_STAGING_ENABLED)
            val mem=Memory().apply{owner=a}
            val g=graph(mem,ApiTransport{error("Opening first listing must not issue a Market or guest item request")})
            var j=AndroidHostJourney()
            try{
                g.account.login("fixture@example.invalid","Synthetic-password1")
                j=admit(g,j,a)
                assertNull(j.member)
                val request=requireNotNull(PendingPublicItemAuth.create(item,AccountEntry.REGISTER))
                val guest=GuestAuthContinuation(request).observedOwner(a)
                val entry=j.accountEntryGeneration
                assertTrue(j.acceptsAnonymousAccount(entry))
                // The independent graph still has to verify this exact profile.
                mem.onboarded=true
                j=j.beginRefresh(a)
                val ticket=j.generation
                val admitted=requireNotNull(g.refresh(a))
                j=j.finishRefresh(ticket,admitted)
                assertSame(admitted,j.member);assertEquals(Tab.EXPLORE,j.tab)
                val route=j.routeGeneration
                assertSame(j,j.openOnboardingFirstListing(admitted,ticket-1,entry,route,a,AndroidOnboardingChoice.FIRST_LISTING))
                assertSame(j,j.openOnboardingFirstListing(admitted,ticket,entry-1,route,a,AndroidOnboardingChoice.FIRST_LISTING))
                assertSame(j,j.openOnboardingFirstListing(admitted,ticket,entry,route-1,a,AndroidOnboardingChoice.FIRST_LISTING))
                assertSame(j,j.openOnboardingFirstListing(admitted,ticket,entry,route,b,AndroidOnboardingChoice.FIRST_LISTING))
                assertSame(j,j.openOnboardingFirstListing(admitted,ticket,entry,route,a,AndroidOnboardingChoice.EXPLORE))
                assertEquals(item,j.pendingGuestItem(guest,request,ticket,admitted))
                j=j.openOnboardingFirstListing(admitted,ticket,entry,route,a,AndroidOnboardingChoice.FIRST_LISTING)
                assertTrue(j.onboardingFirstListing);assertSame(admitted,j.member);assertEquals(Tab.EXPLORE,j.tab)
                assertNull(j.pendingGuestItem(guest,request,ticket,admitted))
                assertSame(j,j.resumeGuestItem(admitted,item))
                assertSame(j,j.closeOnboardingFirstListing(admitted,route))
                val opened=j.routeGeneration
                j=j.closeOnboardingFirstListing(admitted,opened)
                assertFalse(j.onboardingFirstListing);assertEquals(Tab.EXPLORE,j.tab);assertSame(admitted,j.member)
                assertSame(j,j.openOnboardingFirstListing(admitted,ticket,entry,route,a,AndroidOnboardingChoice.FIRST_LISTING))
                j=j.clear()
                mem.owner=b
                g.account.login("fixture-b@example.invalid","Synthetic-password1")
                j=admit(g,j,b)
                val replacement=requireNotNull(j.member)
                assertSame(j,j.openOnboardingFirstListing(admitted,j.generation,j.accountEntryGeneration-1,j.routeGeneration,a,AndroidOnboardingChoice.FIRST_LISTING))
                assertSame(j,j.openOnboardingFirstListing(replacement,j.generation,j.accountEntryGeneration-1,j.routeGeneration,a,AndroidOnboardingChoice.FIRST_LISTING))
            }finally{j=j.clear();g.close()}
        }
    }



    @Test fun avatarReadTicketCannotCrossHostRouteOrExactMemberRetirement():Unit=runBlocking {
        withContext(Dispatchers.Main.immediate){
            val mem=Memory();mem.owner=a;mem.onboarded=true
            var featureCalls=0
            val g=graph(mem,ApiTransport{featureCalls++;error("No feature request in admission test")})
            g.account.login("fixture@example.invalid","Synthetic-password1")
            val host=AvatarHostJourneyState(admit(g,AndroidHostJourney(),a))
            var j by host
            val member=checkNotNull(j.member)
            try{
                assertNull(host.capture(member,j.routeGeneration))
                j=j.select(Tab.PROFILE)
                val first=checkNotNull(host.capture(member,j.routeGeneration))
                assertTrue(first());assertTrue(g.isCurrentAvatarReadMember(member,a))
                assertFalse(g.isCurrentAvatarReadMember(member,b))
                j=j.select(Tab.TRADES)
                assertFalse(first())
                j=j.select(Tab.PROFILE)
                val second=checkNotNull(host.capture(member,j.routeGeneration))
                assertTrue(second());assertFalse(first())
                j=j.openProfileCommerce(member,j.routeGeneration,a,ProfileCommerceDestination.SAVED)
                assertFalse(second());assertNull(host.capture(member,j.routeGeneration))
                j=j.back()
                val third=checkNotNull(host.capture(member,j.routeGeneration))
                assertTrue(third())
                // Gate retirement may precede the UI transition; public media's
                // separate exact member check cannot admit the old lease.
                g.invalidate()
                assertFalse(g.isCurrentAvatarReadMember(member,a))
                val replacement=checkNotNull(g.refresh(a))
                try{
                    assertNotSame(member,replacement)
                    assertTrue(g.isCurrentAvatarReadMember(replacement,a))
                    assertFalse(g.isCurrentAvatarReadMember(member,a)) // same owner cannot rebind the old lease
                    j=j.copy(member=replacement)
                    assertFalse(third())
                    assertTrue(checkNotNull(host.capture(replacement,j.routeGeneration))())
                }finally{replacement.close()}
                host.retire()
                assertFalse(third());assertNull(host.capture(member,j.routeGeneration))
                j=j.copy(generation=j.generation+1)
                assertNull(host.capture(member,j.routeGeneration))
                assertEquals(0,featureCalls)
            }finally{host.retire();member.close();g.close()}
        }
    }


    @Test fun confirmedEmptyDiscoveryRequiresExactMemberRouteAndReturnsToOrigin():Unit=runBlocking{
        withContext(Dispatchers.Main.immediate){
            val mem=Memory();mem.owner=a;mem.onboarded=true
            var featureReads=0
            val g=graph(mem,ApiTransport{featureReads++;error("No feature request from navigation")})
            g.account.login("fixture@example.invalid","Synthetic-password1")
            val initial=admit(g,AndroidHostJourney(),a)
            val member=checkNotNull(initial.member)
            try{
                val chat=initial.select(Tab.CHAT)
                val route=chat.routeGeneration
                fun current()=g.isCurrentAvatarReadMember(member,a)
                assertSame(chat,chat.openConfirmedEmptyDiscovery(member,route-1,Tab.CHAT,::current))
                assertSame(chat,chat.openConfirmedEmptyDiscovery(member,route,Tab.TRADES,::current))
                assertSame(chat,chat.openConfirmedEmptyDiscovery(member,route,Tab.CHAT){false})
                val explore=chat.openConfirmedEmptyDiscovery(member,route,Tab.CHAT,::current)
                assertEquals(Tab.EXPLORE,explore.tab)
                assertEquals(Tab.CHAT,explore.back().tab)
                assertSame(explore,explore.openConfirmedEmptyDiscovery(member,route,Tab.CHAT,::current))
                val trades=explore.select(Tab.TRADES)
                val fromTrades=trades.openConfirmedEmptyDiscovery(member,trades.routeGeneration,Tab.TRADES,::current)
                assertEquals(Tab.EXPLORE,fromTrades.tab);assertEquals(Tab.TRADES,fromTrades.back().tab)
                assertTrue(trades.exposesEmptyDiscovery(member,trades.routeGeneration,Tab.TRADES))
                assertFalse(trades.exposesEmptyDiscovery(member,trades.routeGeneration-1,Tab.TRADES))
                assertFalse(trades.exposesEmptyDiscovery(member,trades.routeGeneration,Tab.CHAT))
                // Chat's incoming hint is not the actual local thread; the renderer
                // separately proves its current empty inbox after explicit Back.
                assertTrue(chat.copy(chatConversation=conversation).exposesEmptyDiscovery(member,route,Tab.CHAT))
                val target=checkNotNull(ProposalTarget.checked(item,b,a))
                val nested=trades.copy(offer=target,pendingReminder=PendingProposalReminder(target))
                assertFalse(nested.exposesEmptyDiscovery(member,nested.routeGeneration,Tab.TRADES))
                assertSame(nested,nested.openConfirmedEmptyDiscovery(member,nested.routeGeneration,Tab.TRADES,::current))
                val closed=nested.offerLifecycle(member,nested.routeGeneration,target.listingID,MarketOfferLifecycle.CLOSED)
                assertNull(closed.pendingReminder);assertSame(target,closed.offer)
                assertFalse(closed.exposesEmptyDiscovery(member,closed.routeGeneration,Tab.TRADES))
                assertSame(closed,closed.openConfirmedEmptyDiscovery(member,closed.routeGeneration,Tab.TRADES,::current))
                // Explicit tab navigation (including returning to Trades) retires
                // the hint; no invented offer-close mutation or host bypass.
                val clean=closed.select(Tab.EXPLORE).select(Tab.TRADES)
                assertNull(clean.offer)
                assertTrue(clean.exposesEmptyDiscovery(member,clean.routeGeneration,Tab.TRADES))
                assertEquals(Tab.EXPLORE,clean.openConfirmedEmptyDiscovery(member,clean.routeGeneration,Tab.TRADES,::current).tab)
                g.invalidate()
                assertFalse(current())
                assertSame(trades,trades.openConfirmedEmptyDiscovery(member,trades.routeGeneration,Tab.TRADES,::current))
                val replacement=checkNotNull(g.refresh(a))
                try{
                    val sameOwner=trades.copy(member=replacement)
                    assertSame(sameOwner,sameOwner.openConfirmedEmptyDiscovery(member,sameOwner.routeGeneration,Tab.TRADES){true})
                }finally{replacement.close()}
                assertEquals(0,featureReads)
            }finally{member.close();g.close()}
        }
    }

}
