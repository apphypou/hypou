package app.hypou.account

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.*

class ListingVideoNonRefreshAccountReadTest {
    private companion object {
        const val owner="00000000-0000-4000-8000-000000000001"
        const val item="00000000-0000-4000-8000-000000000002"
        const val foreign="00000000-0000-4000-8000-00000000000a"
        const val expectedBody="[]"
        val query=mapOf("id" to "eq."+item,"user_id" to "eq."+owner,
            "select" to "id,user_id,status,deleted_at,item_videos(id,user_id,item_id,video_url,thumbnail_url)",
            "deleted_at" to "is.null","status" to "neq.deleted")
        fun session(user:String=owner,access:String="fixture-access",expiry:Long=8000L)=
            """{"access_token":"$access","refresh_token":"fixture-never-refresh","expires_at":$expiry,"user":{"id":"$user","identities":[{"provider":"email"}]}}"""
    }
    private class Fixture:AccountWire,AccountVault,AccountLifecycle {
        var raw:String?=session()
        var epoch:Any?=Any()
        var route=true
        var clock=1000L
        var reads=0
        var writes=0
        var clears=0
        var device=0
        var failLoad=false
        var onLoad:(()->Unit)?=null
        var handler:suspend()->AccountReply={AccountReply(200,expectedBody)}
        val calls=mutableListOf<AccountRequest>()
        val service=AccountService(this,this,this)
        override fun load():String? {
            reads++
            if(failLoad)error("fixture access unavailable")
            onLoad?.invoke()
            return raw
        }
        override fun store(session:String?){writes++;epoch=null;raw=session;epoch=if(session==null)null else Any()}
        override fun nowEpochSeconds()=clock
        override suspend fun clearPrivateData(previousUserId:String?){clears++}
        override suspend fun devicePushToken():String?{device++;return null}
        override suspend fun forgetDevicePushToken(){device++}
        override suspend fun send(request:AccountRequest):AccountReply {
            calls+=request
            return handler()
        }
        suspend fun read(
            who:String=owner,listing:String=item,expected:Any=checkNotNull(epoch),
            live:()->Boolean={route}
        )=service.readOwnedListingVideoMetadataWithoutRefresh(who,listing,expected,{epoch},live)
        fun assertNoMutation(){assertEquals(0,writes);assertEquals(0,clears);assertEquals(0,device)}
        fun assertOnlyGet(count:Int=1){
            assertEquals(count,calls.size)
            for(c in calls){
                assertEquals("GET",c.method);assertEquals("rest/v1/items",c.path);assertEquals(query,c.query)
                assertNull(c.payload);assertNull(c.prefer);assertEquals("fixture-access",c.bearer)
            }
            assertNoMutation()
        }
    }

    @Test fun freshExactLocalSessionMakesOneFixedMetadataGetOnly()=runBlocking {
        val f=Fixture();val original=f.raw
        val response=assertNotNull(f.read())
        assertEquals(200,response.status);assertEquals(expectedBody,response.body);assertNull(response.exactCount)
        assertEquals(original,f.raw);f.assertOnlyGet()
    }
    @Test fun noncanonicalIdentityAndForeignAccountCannotAcquireOrDispatch()=runBlocking {
        val f=Fixture()
        assertNull(f.read(who=foreign.uppercase()));assertNull(f.read(listing=foreign.uppercase()))
        assertNull(f.read(who="invalid"));assertNull(f.read(listing="bad"));assertEquals(0,f.reads)
        assertNull(f.read(who=foreign));f.assertOnlyGet(0)
    }
    @Test fun missingDeniedMalformedBlankOrControlCredentialCannotDispatch()=runBlocking {
        val f=Fixture()
        for(value in listOf(null,"not-json","{}",session(access=" "),session(access="fixture\\ncontrol"))){
            f.raw=value;assertNull(f.read())
        }
        f.raw=session();f.failLoad=true;assertNull(f.read());f.assertOnlyGet(0)
    }
    @Test fun expiredNearExpiryAndInvalidClockNeverRefreshOrDispatch()=runBlocking {
        val f=Fixture()
        for(expiry in listOf(900L,1000L,1060L)){
            f.raw=session(expiry=expiry);assertNull(f.read())
        }
        f.raw=session();f.clock=-1L;assertNull(f.read())
        f.clock=Long.MAX_VALUE;assertNull(f.read());f.assertOnlyGet(0)
    }
    @Test fun staleEpochAndRetiredRouteCannotReadVaultOrWire()=runBlocking {
        val f=Fixture();val old=checkNotNull(f.epoch)
        f.epoch=Any();assertNull(f.read(expected=old));f.route=false;assertNull(f.read())
        assertEquals(0,f.reads);f.assertOnlyGet(0)
    }
    @Test fun epochChangeDuringCapturePreventsDispatch()=runBlocking {
        val f=Fixture();val old=checkNotNull(f.epoch)
        f.onLoad={if(f.reads==2)f.epoch=Any()}
        assertNull(f.read(expected=old));f.assertOnlyGet(0)
    }
    @Test fun sameOwnerRotatedCredentialDuringReadNeverPublishes()=runBlocking {
        val f=Fixture();val old=checkNotNull(f.epoch)
        f.handler={f.raw=session(access="rotated-fixture");f.epoch=Any();AccountReply(200,expectedBody)}
        assertNull(f.read(expected=old));assertNull(f.read(expected=old));f.assertOnlyGet()
    }
    @Test fun rawReplacementWithoutEpochUpdateStillCannotPublish()=runBlocking {
        val f=Fixture()
        f.handler={f.raw=session(access="different-fixture");AccountReply(200,expectedBody)}
        assertNull(f.read());f.assertOnlyGet()
    }
    @Test fun sameRawRestoredAfterEpochRetirementCannotRearm()=runBlocking {
        val f=Fixture();val old=checkNotNull(f.epoch);val raw=f.raw
        f.handler={f.epoch=null;f.raw=null;f.raw=raw;f.epoch=Any();AccountReply(200,expectedBody)}
        assertNull(f.read(expected=old));assertEquals(raw,f.raw);assertNull(f.read(expected=old));f.assertOnlyGet()
    }
    @Test fun routeRetirementEvenWithImmediateReentryCannotReturnOldObservation()=runBlocking {
        val f=Fixture();val admitted=Any();var routeIdentity=admitted
        f.handler={routeIdentity=Any();AccountReply(200,expectedBody)}
        assertNull(f.read(live={routeIdentity===admitted}));f.assertOnlyGet()
    }
    @Test fun expiryCrossingDuringReadNeverPublishesOrRefreshes()=runBlocking {
        val f=Fixture();f.raw=session(expiry=1061)
        f.handler={f.clock=1001;AccountReply(200,expectedBody)}
        assertNull(f.read());f.assertOnlyGet()
    }
    @Test fun redirectDeniedAndServerFailureNeverRetryRefreshOrClear()=runBlocking {
        for(code in listOf(301,302,401,403,429,503)){
            val f=Fixture();f.handler={AccountReply(code,"fixture failure")}
            assertNull(f.read());f.assertOnlyGet()
        }
    }
    @Test fun excessOrBlankSuccessResultIsUnknownWithoutReplay()=runBlocking {
        for(payload in listOf("","  ", "x".repeat(65537))){
            val f=Fixture();f.handler={AccountReply(200,payload)}
            assertNull(f.read());f.assertOnlyGet()
        }
    }
    @Test fun wireExceptionIsUnknownWithoutReplacementOrSecretError()=runBlocking {
        val f=Fixture();f.handler={error("synthetic private exception")}
        assertNull(f.read());f.assertOnlyGet()
    }
    @Test fun wireCancellationIsTransparentAndNeverRetries()=runBlocking {
        val f=Fixture();f.handler={throw CancellationException("fixture cancellation")}
        assertFailsWith<CancellationException>{f.read()};f.assertOnlyGet()
    }
    @Test fun accountMutexIsNotHeldDuringMetadataWireSuspension()=runBlocking {
        val f=Fixture();val entered=CompletableDeferred<Unit>();val release=CompletableDeferred<Unit>()
        f.handler={entered.complete(Unit);release.await();AccountReply(200,expectedBody)}
        val result=async{f.read()}
        try {
            withTimeout(5000){entered.await()}
            // This exact non-refresh comparator takes the AccountService mutex.
            // It must complete before the in-flight wire is released.
            assertTrue(withTimeout(5000){f.service.matchesLocalCredential(owner,"fixture-access")})
            f.route=false
        } finally {release.complete(Unit)}
        assertNull(withTimeout(5000){result.await()});f.assertOnlyGet()
    }
}
