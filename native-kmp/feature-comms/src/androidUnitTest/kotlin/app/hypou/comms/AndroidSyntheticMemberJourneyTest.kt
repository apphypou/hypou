package app.hypou.comms

import app.hypou.account.*
import app.hypou.bridge.*
import app.hypou.market.*
import app.hypou.comms.JourneyFixture.Companion.A
import app.hypou.comms.JourneyFixture.Companion.B
import app.hypou.comms.JourneyFixture.Companion.ITEM
import app.hypou.comms.JourneyFixture.Companion.MATCH
import app.hypou.comms.JourneyFixture.Companion.THREAD
import app.hypou.comms.JourneyFixture.Companion.REQUEST
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Before
import org.junit.Test
import kotlin.test.*

@OptIn(ExperimentalCoroutinesApi::class)
class AndroidSyntheticMemberJourneyTest {
    @Before fun setMain(){Dispatchers.setMain(StandardTestDispatcher())}
    @After fun resetMain(){Dispatchers.resetMain()}

    /** Independent synthetic clients; no real secure storage, push or device permission. */
    private class Store:AccountVault,AccountLifecycle,MarketPhotoVault,MarketJournalStorage {
        private var session:String?=null
        private val photos=mutableMapOf<Pair<String,String>,ByteArray>()
        private val journal=mutableMapOf<Pair<String,String>,String>()
        override fun load()=session
        override fun store(session:String?){this.session=session}
        override fun nowEpochSeconds()=1000L
        override suspend fun clearPrivateData(previousUserId:String?){photos.keys.removeAll{it.first==previousUserId};journal.keys.removeAll{it.first==previousUserId}}
        override suspend fun devicePushToken():String?=null
        override suspend fun forgetDevicePushToken()=Unit
        override fun stage(owner:String,id:String,jpeg:ByteArray){val k=owner to id;val old=photos[k];require(old==null || old.contentEquals(jpeg));photos[k]=jpeg.copyOf()}
        override fun load(owner:String,id:String)=photos[owner to id]?.copyOf()
        override fun remove(owner:String,id:String){photos.remove(owner to id)?.fill(0)}
        override fun read(owner:String,key:String)=journal[owner to key]
        override fun keys(owner:String)=journal.keys.filter{it.first==owner}.map{it.second}
        override fun replace(owner:String,key:String,expected:String?,next:String?):Boolean{
            val k=owner to key;if(journal[k]!=expected)return false;if(next==null)journal.remove(k) else journal[k]=next;return true
        }
    }
    private class Client(val server:JourneyFixture,val owner:String,dispatcher:kotlinx.coroutines.CoroutineDispatcher){
        val memory=Store()
        val engine=server.engine(dispatcher)
        val graph=HostGraph.create(StagingConfig(JourneyFixture.ORIGIN,JourneyFixture.KEY),engine,memory,memory){s->CredentialSource{s.tokenFor(it)}}
        lateinit var member:HostMember
        lateinit var market:MarketConnection
        val repo get()=market.repository
        suspend fun admit(){
            assertNull(memory.load())
            val a=graph.account.login(JourneyFixture.email(owner),"synthetic-pass-1234")
            assertEquals(owner,a.userId)
            member=assertNotNull(graph.refresh(a.userId))
            assertEquals(owner,member.userID)
            market=MarketConnection(member.userID,graph.config.origin,graph.config.publishableKey,member.scopedTokens(),engine,memory,memory)
        }
        fun resolver():MarketTradeChatResolver {
            val bound=member
            return MarketTradeChatResolver(bound.userID,bound.api){bound.requireCallMember(bound.userID)}
        }
        fun gateway():AndroidCommsGateway {
            val bound=member
            return AndroidCommsGateway(graph.config.origin,graph.config.publishableKey,bound.userID,
                {ChatIdentity(bound.userID,bound.accessToken())},
                {_,_->throw AssertionError("Realtime not in this contract")},server::open)
        }
        fun closeMember(){if(::market.isInitialized)market.close();if(::member.isInitialized)member.close()}
        suspend fun close(){closeMember();graph.close();engine.close()}
    }
    private class Journey(val mode:JourneyFixture.Mode,dispatcher:kotlinx.coroutines.CoroutineDispatcher) {
        val s=JourneyFixture().also{it.mode=mode}
        val a=Client(s,A,dispatcher);val b=Client(s,B,dispatcher)
        suspend fun setup(){a.admit();b.admit()}
        suspend fun listing(consent:Boolean=true):MarketModeration {
            b.repo.stagePhoto(JourneyFixture.PHOTO,JourneyFixture.jpeg)
            return b.repo.save(MarketListing(ITEM,"Violão","Acústico","Instrumentos","used","MG",200,1,
                listOf(MarketPhoto(JourneyFixture.PHOTO,false,JourneyFixture.jpeg.size)),consent))
        }
        suspend fun offer():String {
            val context=a.repo.reviewedTarget(ITEM,B)
            val o=MarketOffer(JourneyFixture.OFFER,ITEM,emptyList(),200)
            assertTrue(context.assess(o.lines,o.cash).enabled)
            return a.repo.confirmProposal(context,o)
        }
        suspend fun accept(id:String){
            val trade=b.repo.trades().single()
            assertEquals(id,trade.id);assertFalse(trade.sideA);assertTrue(MarketAction.ACCEPT in trade.actions())
            val outgoing=a.repo.trades().single()
            assertEquals(id,outgoing.id);assertTrue(outgoing.sideA);assertFalse(MarketAction.ACCEPT in outgoing.actions())
            b.repo.act(MarketAction.ACCEPT,trade)
            assertEquals("accepted",b.repo.trades().single().status)
        }
        suspend fun beforeChat():String{setup();assertEquals("approved",listing().state);val id=offer();assertEquals(MATCH,id);accept(id);return id}
        fun count(name:String)=s.events.count{it==name}
        suspend fun close(){try{a.close()}finally{b.close()}}
    }
    private suspend fun TestScope.scenario(mode:JourneyFixture.Mode=JourneyFixture.Mode.NORMAL,work:suspend Journey.()->Unit){
        val j=Journey(mode,StandardTestDispatcher(testScheduler));try{j.work()}finally{j.close()}
    }
    @Test fun happyTwoMembersListingAcceptedTradeAndText()=runTest {
        scenario {
            val match=beforeChat();val route=assertNotNull(a.resolver().resolve(match))
            assertEquals(match,route.match);assertEquals(A,route.owner);assertEquals(THREAD,route.conversation);assertNotEquals(route.match,route.conversation)
            val chat=CommsSession(a.member.userID);assertTrue(chat.open(route.conversation))
            val gateway=a.gateway();chat.setTerms(gateway.acceptedTerms())
            val attempt=assertNotNull(chat.prepareSend("Oi",REQUEST));val row=gateway.send(attempt)
            assertTrue(chat.confirm(attempt,row));assertEquals(JourneyFixture.MSG,row.id);assertEquals(A,row.sender)
            assertEquals(REQUEST,row.request);assertEquals(route.conversation,row.thread)
            assertEquals(row,b.gateway().messages(route.conversation,null).single())
            for (event in listOf("listing","upload","imageLink","moderation","proposal","accept","resolve","chatConversation","chatMatch","text","read"))assertEquals(1,count(event),event)
        }
    }
    @Test fun foreignProfileNeverOpensMarket()=runTest {
        scenario(JourneyFixture.Mode.FOREIGN_PROFILE){
            val ex=assertFailsWith<AccountProblem>{a.admit()};assertEquals(AccountIssue.UNCONFIRMED_WRITE,ex.issue)
            assertEquals(listOf("login","profile"),s.events)
        }
    }
    @Test fun missingConsentNeverWritesListing()=runTest {
        scenario{setup();val start=s.events.toList();assertFailsWith<IllegalArgumentException>{listing(false)}
            assertEquals(start,s.events);assertEquals(0,count("listing"))}
    }
    @Test fun lostProposalReplyRecoversSameReceiptWithoutSecondCreate()=runTest{
        scenario(JourneyFixture.Mode.LOST_PROPOSAL){setup();listing();assertEquals(MATCH,offer())
            assertEquals(1,count("proposal"));assertEquals(1,count("proposalReceipt"));assertEquals(0,count("accept"))}
    }
    @Test fun queuedModerationMakesNoAutomaticApprovalOrOffer()=runTest{
        scenario(JourneyFixture.Mode.QUEUED){setup();assertEquals("queued",listing().state)
            val ex=assertFailsWith<IllegalStateException>{offer()};assertEquals("Este anúncio não está mais disponível para propostas.",ex.message)
            assertEquals(1,count("moderation"));assertEquals(0,count("proposal"));assertEquals(0,count("text"))}
    }
    @Test fun pendingOrForeignMatchNeverOpensChat()=runTest{
        scenario(JourneyFixture.Mode.FOREIGN_MATCH){setup();listing();val match=offer()
            assertNull(a.resolver().resolve(match));accept(match);assertNull(a.resolver().resolve(match))
            assertEquals(2,count("resolve"));assertEquals(0,count("text"));assertEquals(0,count("chatConversation"))}
    }
    @Test fun missingTermsOrClosedAuthorityNeverDispatchesText()=runTest{
        scenario(JourneyFixture.Mode.NO_TERMS){val match=beforeChat();val route=assertNotNull(a.resolver().resolve(match));val g=a.gateway()
            assertFalse(g.acceptedTerms());val before=count("terms")
            val e=assertFailsWith<IllegalStateException>{g.send(PendingSend(A,route.conversation,REQUEST,"Oi"))}
            assertEquals("Check failed.",e.message);assertEquals(before+1,count("terms"));assertEquals(0,count("chatConversation"));assertEquals(0,count("text"))}
        scenario(JourneyFixture.Mode.RETIRED_AFTER_ROUTE){val match=beforeChat();val route=assertNotNull(a.resolver().resolve(match))
            assertFailsWith<ChatWriteUnavailable>{a.gateway().send(PendingSend(A,route.conversation,REQUEST,"Oi"))};assertEquals(1,count("chatConversation"));assertEquals(1,count("chatMatch"));assertEquals(0,count("text"))}
    }
    @Test fun logoutRetiresOldMemberBeforeChatDispatch()=runTest{
        scenario{
            val match=beforeChat();val route=assertNotNull(a.resolver().resolve(match));val old=a.gateway()
            a.graph.account.logout();assertNull(a.memory.load());a.closeMember()
            val attempt=PendingSend(A,route.conversation,REQUEST,"Oi")
            val baseline=s.events.toList();assertFailsWith<InactiveSession>{old.send(attempt)};assertEquals(baseline,s.events)
            a.admit();val after=s.events.toList();assertFailsWith<InactiveSession>{old.send(attempt)};assertEquals(after,s.events)
            assertEquals(THREAD,assertNotNull(b.resolver().resolve(match)).conversation);assertEquals(0,count("text"))
        }
    }
}
