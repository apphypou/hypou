package app.hypou.market

import app.hypou.shared.ApiResponse
import app.hypou.shared.ApiTransport
import kotlin.test.*
import kotlinx.coroutines.runBlocking

class MarketPartnerNameTest {
    private val base=MarketTest();private val owner=base.owner;private val partner=base.target;private val other=base.attempt
    private fun id(i:Int)="10000000-0000-4000-8000-"+i.toString().padStart(12,'0')
    private fun row(i:Int,a:String=owner,b:String=partner)=mapOf("id" to id(i),"status" to "proposal","created_at" to "2026-11-01T12:00:00Z","user_a_id" to a,"user_b_id" to b)
    private fun profile(id:String,name:String?)=mapOf("user_id" to id,"display_name" to name)
    @Test fun bothSidesAndDuplicateParticipantsAreQueriedOnce()=runBlocking {
        val calls=mutableListOf<MarketRequest>();val api=RemoteMarketplace(owner,"https://market.invalid",MarketTransport {r->calls+=r
            when(r.path){"rest/v1/matches"->MarketReply(200,listOf(row(1),row(2,partner,owner),row(3,owner,other)))
                "rest/v1/public_profiles"->{assertEquals(mapOf("select" to "user_id,display_name","user_id" to "in.($partner,$other)"),r.query);MarketReply(200,listOf(profile(other,"  Exemplo B "),profile(partner,"Exemplo A")))}
                "rest/v1/match_items"->MarketReply(200);else->error("unexpected")}
        });val result=api.trades();assertEquals(listOf("Exemplo A","Exemplo A","Exemplo B"),result.map{it.otherDisplayName})
        assertEquals(listOf(true,false,true),result.map{it.sideA});assertEquals(3,calls.size);assertTrue(calls.all{it.method=="GET" && it.body.isEmpty()})
    }
    @Test fun malformedOrNonMemberRowsNeverQueryNamesOrDetail()=runBlocking {
        for(bad in listOf(row(1,partner,other),row(1,owner,owner),row(1,owner,"not UUID"))){
            var calls=0;val api=RemoteMarketplace(owner,"https://market.invalid",MarketTransport{r->calls++;assertEquals("rest/v1/matches",r.path);MarketReply(200,listOf(row(2),bad))})
            assertFails{api.trades()};assertEquals(1,calls)
        }
    }
    @Test fun missingBlankMalformedAndUnexpectedNamesDoNotInventIdentity()=runBlocking {
        val replies=listOf(MarketReply(503),MarketReply(200),MarketReply(200,listOf(profile(partner,"  "))),MarketReply(200,listOf(profile(partner,null))),MarketReply(200,listOf(profile(partner,"x\ny"))),MarketReply(200,listOf(profile(partner,"A"),profile(partner,"B"))),MarketReply(200,listOf(profile(other,"Stranger"))),MarketReply(200,listOf(profile(owner,"Wrong owner"))),MarketReply(200,listOf(profile("invalid","Bad"))))
        for(reply in replies){val api=RemoteMarketplace(owner,"https://market.invalid",MarketTransport{r->when(r.path){"rest/v1/matches"->MarketReply(200,listOf(row(1)));"rest/v1/public_profiles"->reply;"rest/v1/match_items"->MarketReply(200);else->error("unexpected")}})
            val t=api.trades().single();assertNull(t.otherDisplayName);assertEquals(id(1),t.id)}
    }
    @Test fun lookaheadDoesNotReadPartnerOfUnshownThirtyFirstRow()=runBlocking {
        var names=0;val api=RemoteMarketplace(owner,"https://market.invalid",MarketTransport {r->when(r.path){"rest/v1/matches"->MarketReply(200,(31 downTo 2).map{row(it)}+row(1,owner,other));"rest/v1/public_profiles"->{names++;assertEquals("in.($partner)",r.query["user_id"]);MarketReply(200,listOf(profile(partner,"A")))};"rest/v1/match_items"->MarketReply(200);else->error("unexpected")}})
        val page=api.tradePage(null,MarketScope.ALL);assertEquals(30,page.trades.size);assertNotNull(page.next);assertEquals(1,names)
    }
    @Test fun closeSessionWhileNamesInFlightDiscardsPageAndNoNamesPersist()=runBlocking {
        lateinit var session:DurableMarketplace
        val requests=mutableListOf<String>();val api=RemoteMarketplace(owner,"https://market.invalid",MarketTransport{r->requests+=r.path
            when(r.path){"rest/v1/matches"->MarketReply(200,listOf(row(1)));"rest/v1/public_profiles"->{session.closeProposalSession();MarketReply(200,listOf(profile(partner,"Pessoa A")))};"rest/v1/match_items"->MarketReply(200);else->error("unexpected")}})
        val disk=object:MarketJournalStorage,MarketPhotoVault {
            override fun read(owner:String,key:String):String?=error("no persistent names")
            override fun keys(owner:String):List<String> = error("no persistent names")
            override fun replace(owner:String,key:String,expected:String?,next:String?):Boolean=error("no persistent names")
            override fun stage(owner:String,id:String,jpeg:ByteArray)=error("no media")
            override fun load(owner:String,id:String):ByteArray?=error("no media")
            override fun remove(owner:String,id:String)=error("no media")
        }
        session=DurableMarketplace(owner,api,api,disk,disk)
        assertEquals("Sua sessão mudou. Reabra o Mercado.",assertFailsWith<IllegalStateException>{session.trades()}.message)
        assertEquals(listOf("rest/v1/matches","rest/v1/public_profiles","rest/v1/match_items"),requests)
        val before=requests.toList()
        assertEquals("Sua sessão mudou. Reabra o Mercado.",assertFailsWith<IllegalStateException>{session.trades()}.message)
        assertEquals(before,requests)
    }
    @Test fun authorizationDenialAbortsPageBeforeRelatedQuery()=runBlocking {
        for(status in listOf(401,403)) {
            val calls=mutableListOf<String>();var denied=false
            val api=RemoteMarketplace(owner,"https://market.invalid",MarketTransport{r->calls+=r.path;when(r.path){"rest/v1/matches"->MarketReply(200,listOf(row(1)));"rest/v1/public_profiles"->if(denied)MarketReply(status,listOf(profile(partner,"Never returned")))else MarketReply(200,listOf(profile(partner,"Earlier name")));"rest/v1/match_items"->{assertFalse(denied);MarketReply(200)};else->error("unexpected")}})
            assertEquals("Earlier name",api.trades().single().otherDisplayName);calls.clear();denied=true
            assertContains(assertFailsWith<IllegalStateException>{api.trades()}.message.orEmpty(),"HTTP $status")
            assertEquals(listOf("rest/v1/matches","rest/v1/public_profiles"),calls)
        }
    }
    @Test fun transportOnlyAllowsExactReadOnlyNameProjection()=runBlocking {
        var calls=0;val api=A1MarketTransport(owner,ApiTransport{r->calls++;assertTrue(r.authenticated);assertEquals("GET",r.method);assertEquals(listOf("rest","v1","public_profiles"),r.path);ApiResponse(200,"[]")},MarketBinaryGateway{error("no media")})
        val good=MarketRequest("GET","rest/v1/public_profiles",mapOf("select" to "user_id,display_name","user_id" to "in.($partner,$other)"));api.send(good);assertEquals(1,calls)
        for(bad in listOf(good.copy(method="POST"),good.copy(query=good.query+("select" to "user_id,display_name,bio")),good.copy(query=good.query+("user_id" to "in.($owner)")),good.copy(query=good.query+("user_id" to "in.($partner,$partner)")),good.copy(query=good.query+("user_id" to "in.(bad)")),good.copy(query=good.query+("user_id" to "in.("+(1..31).joinToString(","){id(it)}+")")),good.copy(body=mapOf("display_name" to "No"))))assertFails{api.send(bad)}
        assertEquals(1,calls)
    }
}
