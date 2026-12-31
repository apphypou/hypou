package app.hypou.account

import io.ktor.client.engine.mock.*
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.*
import io.ktor.http.content.OutgoingContent
import io.ktor.utils.io.*
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.ProtocolException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException
import kotlinx.coroutines.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.*
import kotlinx.serialization.json.*
import kotlin.test.*

/** Android JVM-only tests with actual Ktor MockEngine, no device/provider network. */
class AndroidLogoutParityTest {
    private companion object{
        const val owner="00000000-0000-4000-8000-000000000001"
        const val foreign="00000000-0000-4000-8000-000000000002"
        const val apns="00af"
        const val fcm="fixture-fcm-token-only"
        const val legacy="fixture-legacy-token"
        const val key="sb_publishable_fixture_only"
        const val origin="https://fixture.example.invalid"
        fun session(who:String=owner,bearer:String="fixture-access",expiry:Long=9000)=
            """{"access_token":"$bearer","refresh_token":"fixture-refresh","expires_at":$expiry,"user":{"id":"$who","identities":[{"provider":"email"}]}}"""
        fun profile()="""[{"user_id":"$owner","display_name":"Synthetic","onboarding_completed":true}]"""
    }
    private class Slot(var value:String?=null):AccountVault{
        override fun load()=value
        override fun store(session:String?){value=session}
    }
    private class Memory:AccountVault,AccountLifecycle{
        var raw:String?=session();var token:String?=null;var writes=0;var forgets=0
        var clearBarrier:CompletableDeferred<Unit>?=null;var clearFailure:Exception?=null;val clearEntered=CompletableDeferred<Unit>()
        val clears=mutableListOf<String?>()
        override fun load()=raw
        override fun store(session:String?){writes++;raw=session}
        override fun nowEpochSeconds()=1000L
        override suspend fun clearPrivateData(previousUserId:String?){clears+=previousUserId;clearEntered.complete(Unit);clearBarrier?.await();clearFailure?.let{throw it}}
        override suspend fun devicePushToken()=token
        override suspend fun forgetDevicePushToken(){forgets++;token=null}
    }
    private class Fixture(val memory:Memory,val apnsSlot:Slot,val fcmSlot:Slot,val engine:MockEngine,val http:AccountHttp,
                          val svc:AccountService,val calls:MutableList<HttpRequestData>,val detached:MutableList<String>){
        val ui=AccountController(svc)
        suspend fun logout(live:()->Boolean={true})=svc.logoutAndroidFor(owner,live,::isRetryableAndroidLogoutNetworkFailure)
        fun close(){http.close();engine.close()}
        fun assertRetained(){assertNotNull(memory.raw);assertEquals(0,memory.writes);assertTrue(memory.clears.isEmpty())}
        fun revokeCount()=calls.count{it.url.encodedPath=="/auth/v1/logout"}
        fun exactRevoke(){
            val req=calls.single{it.url.encodedPath=="/auth/v1/logout"}
            assertEquals(HttpMethod.Post,req.method)
            assertEquals(setOf("scope"),req.url.parameters.names())
            assertEquals(listOf("global"),req.url.parameters.getAll("scope"))
            assertEquals(listOf("Bearer fixture-access"),req.headers.getAll(HttpHeaders.Authorization))
            assertTrue(req.body is OutgoingContent.NoContent)
        }
    }
    private suspend fun TestScope.make(
        withPush:Boolean=false,
        handler:suspend MockRequestHandleScope.(HttpRequestData)->HttpResponseData
    ):Fixture {
        val mem=Memory();val ap=Slot();val fc=Slot()
        if(withPush){ap.value="$owner:$apns";fc.value="$owner:$fcm";mem.token=legacy}
        val calls=mutableListOf<HttpRequestData>();val detaches=mutableListOf<String>()
        val engine=MockEngine(MockEngineConfig().apply{
            dispatcher=StandardTestDispatcher(testScheduler)
            addHandler{r->
                calls+=r
                check(r.url.protocol==URLProtocol.HTTPS && r.url.host=="fixture.example.invalid")
                check(r.headers.getAll(HttpHeaders.Authorization)==if(r.url.encodedPath=="/auth/v1/token")null else listOf("Bearer fixture-access"))
                check(r.headers.getAll("apikey")==listOf(key))
                if(r.url.encodedPath=="/rest/v1/rpc/unregister_device_token"){
                    check(r.method==HttpMethod.Post && r.url.parameters.isEmpty())
                    val json=Json.parseToJsonElement((r.body as OutgoingContent.ByteArrayContent).bytes().decodeToString()).jsonObject
                    check(json.keys==setOf("p_token"))
                    detaches+=json.getValue("p_token").jsonPrimitive.content
                }
                handler(r)
            }
        })
        val http=AccountHttp(engine,origin,key);val svc=AccountService(http,mem,mem,fc,true)
        svc.configurePushJournal(ap)
        return Fixture(mem,ap,fc,engine,http,svc,calls,detaches)
    }
    private fun MockRequestHandleScope.empty204()=
        respond(ByteReadChannel.Empty,HttpStatusCode.NoContent,Headers.Empty)
    private fun MockRequestHandleScope.voidDetach()=
        respond(ByteReadChannel("null".encodeToByteArray()),HttpStatusCode.OK,headersOf(HttpHeaders.ContentType,"application/json"))

    @Test fun exactGlobal204OnlyAfterEveryKnownPushDetach()=runTest{
        val f=make(withPush=true){r->if(r.url.encodedPath=="/auth/v1/logout")empty204() else voidDetach()}
        try{
            assertEquals(AndroidLogoutReceipt.GLOBAL_CONFIRMED,f.logout())
            assertEquals(listOf(apns,fcm,legacy),f.detached);f.exactRevoke()
            assertEquals(listOf("/rest/v1/rpc/unregister_device_token","/rest/v1/rpc/unregister_device_token",
                "/rest/v1/rpc/unregister_device_token","/auth/v1/logout"),f.calls.map{it.url.encodedPath})
            assertNull(f.apnsSlot.value);assertNull(f.fcmSlot.value);assertNull(f.memory.token)
            assertNull(f.memory.raw);assertEquals(listOf<String?>(owner),f.memory.clears)
        }finally{f.close()}
    }
    @Test fun actualPreHeaderNetworkFailureFallsBackLocallyOnlyAfterDetach()=runTest{
        for(problem in listOf(UnknownHostException("fixture DNS"),ConnectException("fixture connect"),SocketTimeoutException("fixture timeout"))){
            val f=make(withPush=true){r->if(r.url.encodedPath=="/auth/v1/logout")throw problem else voidDetach()}
            try{
                assertEquals(AndroidLogoutReceipt.LOCAL_ONLY,f.logout())
                assertEquals(listOf(apns,fcm,legacy),f.detached);f.exactRevoke()
                assertNull(f.apnsSlot.value);assertNull(f.fcmSlot.value);assertNull(f.memory.token)
                assertNull(f.memory.raw);assertEquals(listOf<String?>(owner),f.memory.clears)
                assertEquals(ANDROID_LOGOUT_LOCAL_ONLY,androidLogoutConfirmation(AndroidLogoutReceipt.LOCAL_ONLY))
            }finally{f.close()}
        }
    }
    @Test fun everyNon204HttpResponseRetainsSessionAndNeverFallsBack()=runTest{
        for(status in listOf(200,201,202,301,400,401,403,429,500,502,503,504)){
            val f=make{respond(ByteReadChannel.Empty,HttpStatusCode.fromValue(status),Headers.Empty)}
            try{
                assertFailsWith<AccountProblem>{f.logout()}
                f.exactRevoke();f.assertRetained();assertEquals(1,f.revokeCount())
            }finally{f.close()}
        }
    }
    @Test fun unconfirmedDetachNeverAllowsFallbackAndRetainsJournal()=runTest{
        for(status in listOf(200,202,403,503)){
            val f=make(withPush=true){r->
                assertEquals("/rest/v1/rpc/unregister_device_token",r.url.encodedPath)
                respond(ByteReadChannel((if(status==200)"{}" else "null").encodeToByteArray()),HttpStatusCode.fromValue(status),Headers.Empty)
            }
            try{
                assertFailsWith<AccountProblem>{f.logout()};assertEquals(0,f.revokeCount())
                assertEquals("$owner:$apns",f.apnsSlot.value);assertEquals("$owner:$fcm",f.fcmSlot.value)
                assertEquals(legacy,f.memory.token);f.assertRetained()
            }finally{f.close()}
        }
        val f=make(withPush=true){throw UnknownHostException("fixture detach")}
        try{
            assertFailsWith<Exception>{f.logout()};assertEquals(0,f.revokeCount())
            assertEquals("$owner:$apns",f.apnsSlot.value);f.assertRetained()
        }finally{f.close()}
    }
    @Test fun httpDenialWithBrokenChannelAndMalformed204HeadersNeverFallback()=runTest{
        // HTTP 204 has no body by definition and Ktor may replace the engine's
        // channel with Empty. Do not claim to observe a discarded 204 body.
        // A received denial with a broken channel remains a denied HTTP response.
        val broken=ByteChannel();broken.cancel(SocketException("fixture post-header"))
        val denied=make{respond(broken,HttpStatusCode.ServiceUnavailable,Headers.Empty)}
        try{
            assertFailsWith<AccountProblem>{denied.logout()};denied.assertRetained();denied.exactRevoke()
        }finally{denied.close()}
        val cases=listOf(
            headersOf(HttpHeaders.ContentLength,"1"),
            headersOf(HttpHeaders.TransferEncoding,"chunked"),
            Headers.build{append(HttpHeaders.ContentLength,"0");append(HttpHeaders.ContentLength,"0")})
        for((index,headers) in cases.withIndex()){
            val f=make{respond(ByteReadChannel.Empty,HttpStatusCode.NoContent,headers)}
            try{
                assertFailsWith<AccountProblem>("Malformed 204 header case $index"){f.logout()}
                f.assertRetained();f.exactRevoke()
            }finally{f.close()}
        }
    }
    @Test fun tlsProtocolGenericIoAndSecurityErrorsNeverFallback()=runTest{
        val nested=ConnectException("fixture nested").apply{initCause(SSLException("fixture TLS"))}
        for(e in listOf(SSLException("fixture TLS"),ProtocolException("fixture protocol"),
            IOException("fixture generic"),SecurityException("fixture security"),nested)){
            val f=make{throw e}
            try{assertFailsWith<AccountProblem>{f.logout()};f.assertRetained();f.exactRevoke()}
            finally{f.close()}
        }
        assertTrue(isRetryableAndroidLogoutNetworkFailure(NoRouteToHostException("fixture route")))
        assertFalse(isRetryableAndroidLogoutNetworkFailure(IllegalArgumentException("fixture invalid")))
    }
    @Test fun cancellationDuringGlobalRequestPropagatesAndNeverClears()=runTest{
        val entered=CompletableDeferred<Unit>()
        val f=make{entered.complete(Unit);awaitCancellation()}
        try{
            val pending=async{f.logout()};entered.await();pending.cancel()
            assertFailsWith<CancellationException>{pending.await()};f.exactRevoke();f.assertRetained()
        }finally{f.close()}
    }
    @Test fun lateNetworkFailureCannotClearForeignOrSameOwnerReplacementSession()=runTest{
        for(replacement in listOf(session(foreign,"foreign-token"),session(owner,"rotated-token"))){
            val entered=CompletableDeferred<Unit>();val release=CompletableDeferred<Unit>()
            val f=make{entered.complete(Unit);release.await();throw ConnectException("fixture lost response")}
            try{
                val pending=async{runCatching{f.logout()}};entered.await()
                f.memory.raw=replacement;release.complete(Unit)
                assertTrue(pending.await().exceptionOrNull() is AccountProblem);assertEquals(replacement,f.memory.raw)
                f.assertRetained();f.exactRevoke()
            }finally{release.complete(Unit);f.close()}
        }
    }
    @Test fun exactRouteRetirementAndOldLeaseNeverRearmDuringResponse()=runTest{
        val entered=CompletableDeferred<Unit>();val release=CompletableDeferred<Unit>()
        val f=make{entered.complete(Unit);release.await();throw SocketException("fixture lost response")}
        try{
            val lease=AndroidAccountActionFormLease();val old=lease.capture()
            val pending=async{runCatching{f.logout{lease.current(old)}}};entered.await()
            lease.advance();assertNotSame(old,lease.capture());assertFalse(lease.current(old))
            release.complete(Unit);assertTrue(pending.await().exceptionOrNull() is AccountProblem)
            f.assertRetained();f.exactRevoke()
        }finally{release.complete(Unit);f.close()}
    }
    @Test fun routeRetiredOrForeignOwnerCannotStartPushOrRemoteRequest()=runTest{
        val f=make(withPush=true){error("must not dispatch")}
        try{
            assertFailsWith<AccountProblem>{f.logout{false}}
            assertFailsWith<AccountProblem>{f.svc.logoutAndroidFor(foreign,{true},::isRetryableAndroidLogoutNetworkFailure)}
            assertTrue(f.calls.isEmpty());assertEquals("$owner:$apns",f.apnsSlot.value)
            f.assertRetained()
        }finally{f.close()}
    }
    @Test fun controllerActualLocalOnlyReceiptDoesNotClaimOtherDevicesRevoked()=runTest{
        val f=make{r->
            if(r.url.encodedPath=="/rest/v1/profiles")
                respond(ByteReadChannel(profile().encodeToByteArray()),HttpStatusCode.OK,headersOf(HttpHeaders.ContentType,"application/json"))
            else throw UnknownHostException("fixture revoke")
        }
        try{
            assertEquals(AccountPage.HOME,f.ui.perform(AccountAction.RESTORE,AccountFields()).page)
            val s=f.ui.confirmAndroidLogout(owner,AccountPage.HOME,{true},::isRetryableAndroidLogoutNetworkFailure)
            assertEquals(AccountPage.LOGIN,s.page);assertNull(s.userId);assertEquals(ANDROID_LOGOUT_LOCAL_ONLY,s.status)
            assertNull(f.memory.raw);f.exactRevoke()
        }finally{f.close()}
    }
    @Test fun incompleteAccountCanLocallyLogoutOnlyFromItsExactVisiblePage()=runTest{
        val f=make{r->
            if(r.url.encodedPath=="/rest/v1/profiles")
                respond(ByteReadChannel(profile().replace("true","false").encodeToByteArray()),HttpStatusCode.OK,headersOf(HttpHeaders.ContentType,"application/json"))
            else throw UnknownHostException("fixture incomplete owner revoke")
        }
        try{
            assertEquals(AccountPage.EDIT_PROFILE,f.ui.perform(AccountAction.RESTORE,AccountFields()).page)
            val stale=f.ui.confirmAndroidLogout(owner,AccountPage.HOME,{true},::isRetryableAndroidLogoutNetworkFailure)
            assertEquals(AccountPage.EDIT_PROFILE,stale.page);assertEquals(0,f.revokeCount());f.assertRetained()
            val s=f.ui.confirmAndroidLogout(owner,AccountPage.EDIT_PROFILE,{true},::isRetryableAndroidLogoutNetworkFailure)
            assertEquals(AccountPage.LOGIN,s.page);assertEquals(ANDROID_LOGOUT_LOCAL_ONLY,s.status)
            assertNull(f.memory.raw);f.exactRevoke()
        }finally{f.close()}
    }
    @Test fun secondOrLegacyDetachFailureRetainsUnconfirmedRecordAndNeverRevokes()=runTest{
        for(failed in listOf(fcm,legacy)){
            val f=make(withPush=true){r->
                check(r.url.encodedPath=="/rest/v1/rpc/unregister_device_token")
                val token=Json.parseToJsonElement((r.body as OutgoingContent.ByteArrayContent).bytes().decodeToString()).jsonObject.getValue("p_token").jsonPrimitive.content
                if(token==failed)respond(ByteReadChannel("{}".encodeToByteArray()),HttpStatusCode.OK,Headers.Empty)
                else voidDetach()
            }
            try{
                assertFailsWith<AccountProblem>{f.logout()};assertEquals(0,f.revokeCount());f.assertRetained()
                assertNull(f.apnsSlot.value)
                if(failed==fcm)assertEquals("$owner:$fcm",f.fcmSlot.value) else assertNull(f.fcmSlot.value)
                assertEquals(legacy,f.memory.token)
            }finally{f.close()}
        }
    }
    @Test fun foreignPushJournalsAreNeverDetachedOrClearedByLocalFallback()=runTest{
        val f=make{throw UnknownHostException("fixture network")}
        f.apnsSlot.value="$foreign:$apns";f.fcmSlot.value="$foreign:$fcm"
        try{
            assertEquals(AndroidLogoutReceipt.LOCAL_ONLY,f.logout());assertTrue(f.detached.isEmpty())
            assertEquals("$foreign:$apns",f.apnsSlot.value);assertEquals("$foreign:$fcm",f.fcmSlot.value)
            assertNull(f.memory.raw);f.exactRevoke()
        }finally{f.close()}
    }
    @Test fun retiredRefreshSuccessCannotChangeVaultOrDispatchSecurityAction()=runTest{
        for(deletion in listOf(false,true)){
            val entered=CompletableDeferred<Unit>();val release=CompletableDeferred<Unit>()
            val f=make{r->
                check(r.url.encodedPath=="/auth/v1/token" && r.method==HttpMethod.Post &&
                    r.url.parameters.names()==setOf("grant_type") && r.url.parameters.getAll("grant_type")==listOf("refresh_token"))
                entered.complete(Unit);release.await()
                respond(ByteReadChannel(session(bearer="fresh-fixture-token").encodeToByteArray()),HttpStatusCode.OK,
                    headersOf(HttpHeaders.ContentType,"application/json"))
            }
            val old=session(expiry=1010);f.memory.raw=old
            try{
                val lease=AndroidAccountActionFormLease();val ticket=lease.capture()
                val pending=async{runCatching{
                    if(deletion)f.svc.scheduleAndroidAccountDeletion(owner,true){lease.current(ticket)}
                    else f.logout{lease.current(ticket)}
                }}
                entered.await();lease.advance();release.complete(Unit)
                assertTrue(pending.await().exceptionOrNull() is AccountProblem)
                assertEquals(old,f.memory.raw);f.assertRetained()
                assertEquals(listOf("/auth/v1/token"),f.calls.map{it.url.encodedPath})
            }finally{release.complete(Unit);f.close()}
        }
    }
    @Test fun retiredRefreshUnauthorizedCannotClearVaultOrDispatchSecurityAction()=runTest{
        for(deletion in listOf(false,true)){
            val entered=CompletableDeferred<Unit>();val release=CompletableDeferred<Unit>()
            val f=make{r->
                check(r.url.encodedPath=="/auth/v1/token")
                entered.complete(Unit);release.await()
                respond(ByteReadChannel.Empty,HttpStatusCode.Unauthorized,Headers.Empty)
            }
            val old=session(expiry=1010);f.memory.raw=old
            try{
                val lease=AndroidAccountActionFormLease();val ticket=lease.capture()
                val pending=async{runCatching{
                    if(deletion)f.svc.scheduleAndroidAccountDeletion(owner,true){lease.current(ticket)}
                    else f.logout{lease.current(ticket)}
                }}
                entered.await();lease.advance();release.complete(Unit)
                assertTrue(pending.await().exceptionOrNull() is AccountProblem)
                assertEquals(old,f.memory.raw);f.assertRetained()
                assertEquals(listOf("/auth/v1/token"),f.calls.map{it.url.encodedPath})
            }finally{release.complete(Unit);f.close()}
        }
    }
    @Test fun committedLocalClearAfterRetirementReconcilesWithoutOldReceiptOrReplacementMutation()=runTest{
        val f=make{r->
            if(r.url.encodedPath=="/rest/v1/profiles")
                respond(ByteReadChannel(profile().encodeToByteArray()),HttpStatusCode.OK,headersOf(HttpHeaders.ContentType,"application/json"))
            else throw UnknownHostException("fixture revoke")
        }
        val release=CompletableDeferred<Unit>();f.memory.clearBarrier=release
        try{
            assertEquals(AccountPage.HOME,f.ui.perform(AccountAction.RESTORE,AccountFields()).page)
            val lease=AndroidAccountActionFormLease();val ticket=lease.capture()
            val pending=async{f.ui.confirmAndroidLogout(owner,AccountPage.HOME,{lease.current(ticket)},::isRetryableAndroidLogoutNetworkFailure)}
            f.memory.clearEntered.await();assertNull(f.memory.raw)
            lease.advance();release.complete(Unit);pending.await()
            assertFalse(lease.current(ticket))
            val reconciled=assertNotNull(f.ui.reconcileAndroidLocalClear(owner))
            assertEquals(AccountPage.LOGIN,reconciled.page);assertNull(reconciled.userId);assertEquals("",reconciled.status)
            f.memory.raw=session(foreign,"replacement-owner-token")
            assertNull(f.ui.reconcileAndroidLocalClear(owner));assertEquals(session(foreign,"replacement-owner-token"),f.memory.raw)
            f.exactRevoke()
        }finally{release.complete(Unit);f.close()}
    }
    @Test fun currentCleanupFailureAfterCommittedClearNeverLeavesPrivateScreenOrClaimsSuccess()=runTest{
        for(deletion in listOf(false,true))for(problem in listOf(IOException("fixture cleanup failure"),AccountProblem(AccountIssue.UNAVAILABLE))){
            val f=make{r->when(r.url.encodedPath){
                "/rest/v1/profiles"->respond(ByteReadChannel(profile().encodeToByteArray()),HttpStatusCode.OK,headersOf(HttpHeaders.ContentType,"application/json"))
                "/functions/v1/delete-account"->{
                    check(deletion)
                    respond(ByteReadChannel("""{"success":true,"scheduled":true,"apple_revocation":"not_applicable"}""".encodeToByteArray()),
                        HttpStatusCode.OK,headersOf(HttpHeaders.ContentType,"application/json"))
                }
                "/auth/v1/logout"->{check(!deletion);empty204()}
                else->error("unexpected synthetic request")
            }}
            try{
                assertEquals(AccountPage.HOME,f.ui.perform(AccountAction.RESTORE,AccountFields()).page)
                f.memory.clearFailure=problem
                val result=if(deletion){
                    assertEquals(AccountPage.DELETE_CONFIRM,f.ui.performSettings(AccountAction.REQUEST_DELETE,owner).page)
                    f.ui.confirmAndroidDeletion(owner,true){true}
                }else f.ui.confirmAndroidLogout(owner,AccountPage.HOME,{true},::isRetryableAndroidLogoutNetworkFailure)
                assertNull(f.memory.raw);assertEquals(listOf<String?>(owner),f.memory.clears)
                assertEquals(AccountPage.LOGIN,result.page);assertNull(result.userId);assertNull(result.profile)
                assertEquals(AccountController.ANDROID_LOCAL_CLEAR_UNCONFIRMED,result.status)
                assertEquals(2,f.calls.size)
            }finally{f.close()}
        }
    }
    @Test fun legacyGenericWireNetworkFailureCannotFallbackEvenWithPermissiveClassifier()=runTest{
        val mem=Memory();var calls=0
        val wire=object:AccountWire{override suspend fun send(request:AccountRequest):AccountReply{
            calls++;assertEquals("auth/v1/logout",request.path);throw ConnectException("generic fixture")
        }}
        val account=AccountService(wire,mem,mem)
        assertFailsWith<ConnectException>{account.logoutAndroidFor(owner,{true},{true})}
        assertNotNull(mem.raw);assertEquals(1,calls)
        assertFailsWith<ConnectException>{account.logoutFor(owner)}
        assertNotNull(mem.raw);assertEquals(2,calls);assertTrue(mem.clears.isEmpty())
    }
}
