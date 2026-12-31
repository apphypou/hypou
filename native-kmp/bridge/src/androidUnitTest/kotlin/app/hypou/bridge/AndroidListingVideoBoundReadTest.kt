package app.hypou.bridge

import app.hypou.account.*
import app.hypou.shared.*
import io.ktor.client.engine.mock.*
import io.ktor.http.*
import io.ktor.utils.io.ByteReadChannel
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import kotlin.test.*

@OptIn(ExperimentalCoroutinesApi::class)
class AndroidListingVideoBoundReadTest {
    private companion object {
        const val owner="00000000-0000-4000-8000-000000000001"
        const val item="00000000-0000-4000-8000-00000000000a"
        const val origin="https://fixture.example.invalid"
        const val key="sb_publishable_fixture_only"
        const val session="""{"access_token":"fixture-access","refresh_token":"fixture-never-refresh","expires_at":9000,"user":{"id":"00000000-0000-4000-8000-000000000001","identities":[{"provider":"email"}]}}"""
    }
    private class Memory:AccountVault,AccountLifecycle {
        var raw:String?=session;var reads=0;var writes=0;var clears=0;var device=0
        override fun load():String? {reads++;return raw}
        override fun store(session:String?){writes++;raw=session}
        override fun nowEpochSeconds()=1000L
        override suspend fun clearPrivateData(previousUserId:String?){clears++}
        override suspend fun devicePushToken():String? {device++;return null}
        override suspend fun forgetDevicePushToken(){device++}
    }
    private class Fixture(
        val memory:Memory,val opened:AndroidListingVideoCredentialVaults.Opened,
        val engine:MockEngine,val http:AccountHttp,val graph:HostGraph,val installation:InstalledHost,
        val member:HostMember,val tokenAndApiCalls:()->Int,private val releaseMain:()->Unit,
    ){
        val epoch=checkNotNull(opened.revision?.value)
        var route:Any=Any()
        suspend fun read(
            host:InstalledHost=installation,member:HostMember=this.member,expected:Any=epoch,
            listing:String=item,live:()->Boolean={true}
        )=host.readBoundListingVideoMetadata(member,listing,expected,live)
        fun assertNoMutation(expectedWrites:Int=0){
            assertEquals(expectedWrites,memory.writes);assertEquals(0,memory.clears)
            assertEquals(0,memory.device);assertEquals(0,tokenAndApiCalls())
        }
        suspend fun close(){try {member.close();http.close();installation.close()}finally{releaseMain()}}
    }
    private suspend fun TestScope.fixture(
        observed:Boolean=true, beforeResponse:suspend ()->Unit={}
    ):Fixture {
        val main=StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(main)
        val memory=Memory()
        val opened=AndroidListingVideoCredentialVaults().open("fixture-local-private-scope",memory,true)
        val engine=MockEngine(MockEngineConfig().apply {
            dispatcher=main
            addHandler { request ->
                assertEquals(HttpMethod.Get,request.method)
                assertEquals(origin,request.url.protocol.name+"://"+request.url.host)
                assertEquals("/rest/v1/items",request.url.encodedPath)
                assertEquals(setOf("id","user_id","select","deleted_at","status"),request.url.parameters.names())
                assertEquals(listOf("id,user_id,status,deleted_at,item_videos(id,user_id,item_id,video_url,thumbnail_url)"),request.url.parameters.getAll("select"))
                assertEquals(listOf("is.null"),request.url.parameters.getAll("deleted_at"))
                assertEquals(listOf("neq.deleted"),request.url.parameters.getAll("status"))
                assertEquals(listOf("eq."+owner),request.url.parameters.getAll("user_id"))
                assertEquals(listOf("eq."+item),request.url.parameters.getAll("id"))
                assertEquals(listOf("Bearer fixture-access"),request.headers.getAll(HttpHeaders.Authorization))
                assertEquals(listOf("identity"),request.headers.getAll(HttpHeaders.AcceptEncoding))
                beforeResponse()
                respond(ByteReadChannel("[]".encodeToByteArray()),HttpStatusCode.OK,headersOf(HttpHeaders.ContentType,"application/json"))
            }
        })
        val http=AccountHttp(engine,origin,key)
        val account=AccountService(http,opened.vault,memory)
        val config=StagingConfig(origin,key);val gate=SessionGate()
        var ordinaryCalls=0
        val graph=HostGraph.injected(config,account,gate,CredentialSource{ordinaryCalls++;error("generic credential forbidden")}) {
            ClientSlot(ApiTransport{ordinaryCalls++;error("generic transport forbidden")},{})
        }
        val lease=checkNotNull(gate.bindVerified(owner))
        val member=HostMember(lease,AccessTokenProvider{ordinaryCalls++;error("member token forbidden")},
            ApiTransport{ordinaryCalls++;error("member API forbidden")},{},config)
        val installation=InstalledHost(graph,engine,androidListingVideoCredentialRevision=if(observed)opened.revision else null)
        return Fixture(memory,opened,engine,http,graph,installation,member,{ordinaryCalls},{Dispatchers.resetMain()})
    }
    @Test fun validExactInstallationPerformsOneBoundedReadWithoutOrdinaryAccess()=runTest {
        val f=fixture()
        try{
            assertEquals(0,f.memory.reads);assertTrue(f.engine.requestHistory.isEmpty())
            val receipt=assertNotNull(f.read());assertEquals(200,receipt.status);assertEquals("[]",receipt.body)
            assertEquals(1,f.engine.requestHistory.size);assertTrue(f.memory.reads>0);f.assertNoMutation()
        }finally{f.close()}
    }
    @Test fun absentObservedSlotStaleEpochAndBadItemCannotReadPrivateVault()=runTest {
        val f=fixture(observed=false)
        try {
            var calls=0
            assertNull(f.read(live={calls++;true}));assertEquals(0,calls)
            val host=InstalledHost(f.graph,f.engine,androidListingVideoCredentialRevision=f.opened.revision)
            assertNull(f.read(host=host,expected=Any(),live={calls++;true}))
            assertNull(f.read(host=host,listing=item.uppercase(),live={calls++;true}))
            assertNull(f.read(host=host,listing="../item",live={calls++;true}))
            assertEquals(0,calls);assertEquals(0,f.memory.reads);assertTrue(f.engine.requestHistory.isEmpty());f.assertNoMutation()
        }finally{f.close()}
    }
    @Test fun foreignConfigAndSameOwnerForeignGraphLeaseCannotReadVault()=runTest {
        val f=fixture()
        try{
            val foreignGate=SessionGate();val lease=checkNotNull(foreignGate.bindVerified(owner))
            val sameConfig=HostMember(lease,AccessTokenProvider{error("not used")},ApiTransport{error("not used")},{},f.graph.config)
            val otherConfig=HostMember(checkNotNull(f.graph.gate.bindVerified(owner)),AccessTokenProvider{error("not used")},
                ApiTransport{error("not used")},{},StagingConfig(origin,key))
            try{
                assertNull(f.read(member=sameConfig));assertNull(f.read(member=otherConfig))
                assertEquals(0,f.memory.reads);assertTrue(f.engine.requestHistory.isEmpty());f.assertNoMutation()
            }finally{sameConfig.close();otherConfig.close()}
        }finally{f.close()}
    }
    @Test fun closedMemberInactiveGraphAndRetiredRouteCannotReadVault()=runTest {
        val f=fixture()
        try{
            assertNull(f.read(live={false}));assertNull(f.read(live={error("fixture retired")}))
            // Member closure is checked independently of the still-current graph lease.
            assertTrue(f.graph.gate.isCurrent(f.member.lease))
            f.member.close();assertTrue(f.graph.gate.isCurrent(f.member.lease));assertNull(f.read())
            f.graph.invalidate();assertNull(f.read())
            assertEquals(0,f.memory.reads);assertTrue(f.engine.requestHistory.isEmpty());f.assertNoMutation()
        }finally{f.close()}
    }
    @Test fun sameRawRestoredAfterObservedEpochRetirementDiscardsLateReply()=runTest {
        val entered=CompletableDeferred<Unit>();val release=CompletableDeferred<Unit>()
        val f=fixture{entered.complete(Unit);release.await()}
        try{
            val pending=async{f.read()};entered.await()
            val exact=f.memory.raw;f.opened.vault.store(null);f.opened.vault.store(exact)
            release.complete(Unit);assertNull(pending.await());assertNull(f.read())
            assertEquals(exact,f.memory.raw);assertEquals(1,f.engine.requestHistory.size);f.assertNoMutation(2)
        }finally{release.complete(Unit);f.close()}
    }
    @Test fun routeIdentityRetirementAndImmediateReentryCannotPublishLateReply()=runTest {
        val entered=CompletableDeferred<Unit>();val release=CompletableDeferred<Unit>()
        val f=fixture{entered.complete(Unit);release.await()}
        try{
            val initial=f.route
            val result=async{f.read(live={f.route===initial})}
            entered.await();f.route=Any()
            release.complete(Unit);assertNull(result.await());assertNull(f.read(live={f.route===initial}))
            assertEquals(1,f.engine.requestHistory.size);f.assertNoMutation()
        }finally{release.complete(Unit);f.close()}
    }
    @Test fun graphRetirementSameOwnerRebindAndCancellationNeverPublishOldReply()=runTest {
        val entered=CompletableDeferred<Unit>();val release=CompletableDeferred<Unit>()
        val f=fixture{entered.complete(Unit);release.await()}
        try{
            val result=async{f.read()};entered.await()
            f.graph.invalidate();f.graph.gate.bindVerified(owner)
            release.complete(Unit);assertNull(result.await());assertNull(f.read())
            assertEquals(1,f.engine.requestHistory.size);f.assertNoMutation()
        }finally{release.complete(Unit);f.close()}
        val blocked=CompletableDeferred<Unit>();var calls=0
        val g=fixture{calls++;blocked.complete(Unit);awaitCancellation()}
        try{
            val result=async{g.read()};blocked.await();result.cancel()
            assertFailsWith<CancellationException>{result.await()};assertEquals(1,calls);g.assertNoMutation()
        }finally{g.close()}
    }
}
