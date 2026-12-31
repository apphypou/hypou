package app.hypou.account

import kotlinx.coroutines.*
import kotlinx.coroutines.test.runTest
import kotlin.test.*

class AndroidScheduledDeletionTest {
    private companion object{
        const val owner="00000000-0000-4000-8000-000000000001"
        const val foreign="00000000-0000-4000-8000-000000000002"
        const val manual="""{"success":true,"scheduled":true,"apple_revocation":"manual_required"}"""
        const val normal="""{"success":true,"scheduled":true,"apple_revocation":"not_applicable"}"""
        fun session(who:String=owner,provider:String="apple",access:String="fixture-access",expiry:Long=9000)=
            """{"access_token":"$access","refresh_token":"fixture-refresh","expires_at":$expiry,"user":{"id":"$who","email":"fixture@example.invalid","identities":[{"provider":"$provider"}]}}"""
        fun profile(who:String=owner)=
            """[{"user_id":"$who","display_name":"Synthetic","onboarding_completed":true}]"""
    }
    private class F:AccountVault,AccountWire,AccountLifecycle {
        var raw:String?=session();var reads=0;var writes=0;var forgotten=0
        val cleared=mutableListOf<String?>()
        val calls=mutableListOf<AccountRequest>()
        var response:suspend(AccountRequest)->AccountReply={req->
            when(req.path){
                "rest/v1/profiles"->AccountReply(200,profile())
                "functions/v1/delete-account"->AccountReply(200,manual)
                else->error("unexpected synthetic request")
            }
        }
        val svc=AccountService(this,this,this)
        val ui=AccountController(svc)
        override fun load():String?{reads++;return raw}
        override fun store(session:String?){writes++;raw=session}
        override fun nowEpochSeconds()=1000L
        override suspend fun clearPrivateData(previousUserId:String?){cleared+=previousUserId}
        override suspend fun devicePushToken():String?=null
        override suspend fun forgetDevicePushToken(){forgotten++}
        override suspend fun send(request:AccountRequest):AccountReply{
            calls+=request;return response(request)
        }
        fun assertNoClear(){assertEquals(0,forgotten);assertTrue(cleared.isEmpty());assertNotNull(raw)}
        fun exactDeletion(expectedBearer:String="fixture-access"){
            val delete=calls.filter{it.path=="functions/v1/delete-account"}.single()
            assertEquals("POST",delete.method);assertEquals("{}",delete.payload)
            assertEquals(emptyMap(),delete.query);assertEquals(expectedBearer,delete.bearer);assertNull(delete.prefer)
        }
        suspend fun enterDeletion(){
            assertEquals(AccountPage.HOME,ui.perform(AccountAction.RESTORE,AccountFields()).page)
            assertEquals(AccountPage.DELETE_CONFIRM,ui.performSettings(AccountAction.REQUEST_DELETE,owner).page)
        }
    }
    @Test fun appleAndroidSchedulesWithEmptyBodyAndManualGuidanceWithoutProvider()=runTest{
        val f=F()
        assertEquals(AndroidDeletionReceipt.SCHEDULED_APPLE_MANUAL,f.svc.scheduleAndroidAccountDeletion(owner,true){true})
        f.exactDeletion();assertEquals(1,f.calls.size)
        assertNull(f.raw);assertEquals(listOf<String?>(owner),f.cleared);assertEquals(1,f.forgotten)
        assertEquals(ANDROID_APPLE_DELETION_SCHEDULED,androidDeletionConfirmation(AndroidDeletionReceipt.SCHEDULED_APPLE_MANUAL))
    }
    @Test fun ordinaryAndroidRequiresNotApplicableScheduledReceipt()=runTest{
        val f=F();f.raw=session(provider="email")
        f.response={AccountReply(200,normal)}
        assertEquals(AndroidDeletionReceipt.SCHEDULED,f.svc.scheduleAndroidAccountDeletion(owner,true){true})
        f.exactDeletion();assertNull(f.raw);assertEquals(listOf<String?>(owner),f.cleared)
    }
    @Test fun fixedReceiptAcceptsReorderedWhitespaceButNeverDuplicatesForeignOrMalformed()=runTest{
        assertEquals(AndroidDeletionReceipt.SCHEDULED_APPLE_MANUAL,
            parseAndroidDeletionReceipt(" \n { \"apple_revocation\": \"manual_required\", \"scheduled\":true, \"success\":true }\r\n",true))
        val invalid=listOf("{}", "[]","null","",manual+" trailing", """{"success":true,"scheduled":true}""",
            """{"success":"true","scheduled":true,"apple_revocation":"manual_required"}""",
            """{"success":true,"scheduled":false,"apple_revocation":"manual_required"}""",
            """{"success":true,"scheduled":true,"apple_revocation":"manual_required","user_id":"$foreign"}""",
            """{"success":true,"success":true,"apple_revocation":"manual_required"}""",
            """{"success":true,"scheduled":true,"apple_revocation":"revoked"}""",normal,manual+" ".repeat(1024))
        for(body in invalid){
            assertNull(parseAndroidDeletionReceipt(body,true))
            val f=F();f.response={AccountReply(200,body)}
            assertFailsWith<AccountProblem>{f.svc.scheduleAndroidAccountDeletion(owner,true){true}}
            f.exactDeletion();f.assertNoClear();assertEquals(0,f.writes)
        }
        assertNull(parseAndroidDeletionReceipt(manual,false))
    }
    @Test fun non200AndUnconfirmedProviderStateNeverClearLocalSession()=runTest{
        for(status in listOf(201,202,204,302,401,403,429,503)){
            val f=F();f.response={AccountReply(status,manual)}
            assertFailsWith<AccountProblem>{f.svc.scheduleAndroidAccountDeletion(owner,true){true}}
            f.exactDeletion();assertEquals(1,f.calls.size);f.assertNoClear();assertEquals(0,f.writes)
        }
        val f=F();f.raw=session(provider="email");f.response={AccountReply(200,manual)}
        assertFailsWith<AccountProblem>{f.svc.scheduleAndroidAccountDeletion(owner,true){true}}
        f.assertNoClear()
    }
    @Test fun noConsentRetiredRouteAndForeignOwnerNeverDispatch()=runTest{
        val f=F()
        assertFailsWith<AccountProblem>{f.svc.scheduleAndroidAccountDeletion(owner,false){true}}
        assertFailsWith<AccountProblem>{f.svc.scheduleAndroidAccountDeletion(owner,true){false}}
        assertFailsWith<AccountProblem>{f.svc.scheduleAndroidAccountDeletion("bad",true){true}}
        assertEquals(0,f.reads);assertTrue(f.calls.isEmpty())
        assertFailsWith<AccountProblem>{f.svc.scheduleAndroidAccountDeletion(foreign,true){true}}
        assertTrue(f.calls.isEmpty());f.assertNoClear()
        f.raw=session().replace(",\"identities\":[{\"provider\":\"apple\"}]","")
        assertFailsWith<AccountProblem>{f.svc.scheduleAndroidAccountDeletion(owner,true){true}}
        assertTrue(f.calls.isEmpty());f.assertNoClear()
    }
    @Test fun routeLossAfterPermittedRefreshNeverDispatchesDeletion()=runTest{
        val f=F();f.raw=session(expiry=1050);var current=true
        f.response={req->
            assertEquals("auth/v1/token",req.path);current=false
            AccountReply(200,session(access="fresh-fixture"))
        }
        assertFailsWith<AccountProblem>{f.svc.scheduleAndroidAccountDeletion(owner,true){current}}
        assertEquals(listOf("auth/v1/token"),f.calls.map{it.path});f.assertNoClear()
    }
    @Test fun lateReceiptCannotRetireReplacementAccountOrRotatedSameOwnerSession()=runTest{
        for(replacement in listOf(session(who=foreign,access="foreign-fixture"),session(access="rotated-fixture"))){
            val f=F();val entered=CompletableDeferred<Unit>();val release=CompletableDeferred<Unit>()
            f.response={entered.complete(Unit);release.await();AccountReply(200,manual)}
            val deferred=async{runCatching{f.svc.scheduleAndroidAccountDeletion(owner,true){true}}}
            entered.await();f.raw=replacement;release.complete(Unit)
            assertTrue(deferred.await().exceptionOrNull() is AccountProblem)
            assertEquals(replacement,f.raw);assertEquals(0,f.writes)
            f.assertNoClear();f.exactDeletion()
        }
    }
    @Test fun lateSchedulingAfterUiRouteLossDoesNotClearOrClaimVerifiedReceipt()=runTest{
        val f=F();var current=true
        f.response={current=false;AccountReply(200,manual)}
        assertFailsWith<AccountProblem>{f.svc.scheduleAndroidAccountDeletion(owner,true){current}}
        assertEquals(0,f.writes);f.assertNoClear();f.exactDeletion()
    }
    @Test fun controllerRequiresExactPageOwnerConsentAndReportsScheduledNotDeleted()=runTest{
        val f=F()
        assertEquals(AccountPage.LOGIN,f.ui.confirmAndroidDeletion(owner,true){true}.page)
        assertTrue(f.calls.isEmpty())
        f.enterDeletion();val before=f.calls.size
        assertEquals(AccountPage.DELETE_CONFIRM,f.ui.confirmAndroidDeletion(foreign,true){true}.page)
        assertEquals(AccountPage.DELETE_CONFIRM,f.ui.confirmAndroidDeletion(owner,false){true}.page)
        assertEquals(AccountPage.DELETE_CONFIRM,f.ui.confirmAndroidDeletion(owner,true){false}.page)
        assertEquals(before,f.calls.size)
        val result=f.ui.confirmAndroidDeletion(owner,true){true}
        assertEquals(AccountPage.LOGIN,result.page);assertNull(result.userId)
        assertEquals(ANDROID_APPLE_DELETION_SCHEDULED,result.status)
        f.exactDeletion();assertNull(f.raw)
        f.ui.confirmAndroidDeletion(owner,true){true};assertEquals(before+1,f.calls.size)
    }
    @Test fun controllerUnconfirmedReceiptNeverEncouragesBlindRetry()=runTest{
        val f=F();f.enterDeletion()
        f.response={AccountReply(200,"""{"success":true}""")}
        val result=f.ui.confirmAndroidDeletion(owner,true){true}
        assertEquals(AccountPage.DELETE_CONFIRM,result.page)
        assertEquals(ANDROID_DELETION_UNCONFIRMED,result.status)
        f.assertNoClear();f.exactDeletion()
    }
    @Test fun cancelledDeletionDoesNotRetryOrClaimScheduling()=runTest{
        val f=F();val entered=CompletableDeferred<Unit>()
        f.response={entered.complete(Unit);awaitCancellation()}
        val pending=async{f.svc.scheduleAndroidAccountDeletion(owner,true){true}}
        entered.await();pending.cancel();assertFailsWith<CancellationException>{pending.await()}
        f.exactDeletion();assertEquals(1,f.calls.size);f.assertNoClear()
    }
    @Test fun legacyAppleDeletionStillRejectsAbsentCodeAndKeepsStrictPath()=runTest{
        val f=F()
        assertEquals(AccountIssue.NEED_APPLE,assertFailsWith<AccountProblem>{f.svc.deleteAccount(null,owner)}.issue)
        assertTrue(f.calls.isEmpty());f.assertNoClear()
        f.response={AccountReply(200,"""{"success":true}""")}
        f.svc.deleteAccount("synthetic-ios-code",owner)
        assertEquals("""{"apple_authorization_code":"synthetic-ios-code"}""",f.calls.single().payload)
        assertNull(f.raw)
    }
}
