package app.hypou.account

import kotlin.test.*
import kotlin.coroutines.*
import kotlinx.serialization.json.*

class AccountTest {
    private val a="00000000-0000-4000-8000-000000000001";private val b="00000000-0000-4000-8000-000000000002"
    private val email="pessoa@example.com";private val pw="fixture_password123"
    private fun session(id:String=a,expiry:Long=9000,provider:String="email")="""{"access_token":"fixture-access","refresh_token":"fixture-refresh","expires_at":$expiry,"user":{"id":"$id","email":"$email","identities":[{"provider":"$provider"}]}}"""
    private fun profile(id:String=a,done:Boolean=true) = """[{"user_id":"$id","display_name":"Lia","location":"MG","bio":"Teste","onboarding_completed":$done}]"""
    private class Fixture:AccountVault,AccountWire,AccountLifecycle {
        val calls=mutableListOf<AccountRequest>();val replies=ArrayDeque<AccountReply>();val clears=mutableListOf<String?>()
        var raw:String?=null;var push:String?=null
        override fun store(session:String?){raw=session};override fun load()=raw
        override suspend fun send(request:AccountRequest):AccountReply {calls+=request;return replies.removeFirst()}
        override fun nowEpochSeconds()=1000L;override suspend fun clearPrivateData(previousUserId:String?){clears+=previousUserId}
        override suspend fun devicePushToken()=push;override suspend fun forgetDevicePushToken(){push=null}
        fun reply(json:String="{}",status:Int=200){replies+=AccountReply(status,json)}
        val svc=AccountService(this,this,this)
    }
    // Fixtures are immediate; fail, rather than silently pass, if an assertion chain suspends or is skipped.
    private fun testNow(run:suspend()->Unit) {
        var completed=false;var failure:Throwable?=null
        run.startCoroutine(object:Continuation<Unit>{override val context=EmptyCoroutineContext;override fun resumeWith(result:Result<Unit>){completed=true;failure=result.exceptionOrNull()}})
        assertTrue(completed,"Fixture failed to complete");failure?.let{throw it}
    }
    @Test fun localCredentialComparisonNeverRefreshesOrReturnsForeignSession()=testNow {
        val f=Fixture()
        assertFalse(f.svc.matchesLocalCredential(a,"fixture-access"))
        f.raw=session(a,expiry=1001L) // active() would refresh near expiry; local check must not.
        assertTrue(f.svc.matchesLocalCredential(a,"fixture-access"))
        assertFalse(f.svc.matchesLocalCredential(b,"fixture-access"))
        assertFalse(f.svc.matchesLocalCredential(a,"different-bearer"))
        f.raw=session(a).replace("fixture-access","replacement-access")
        assertFalse(f.svc.matchesLocalCredential(a,"fixture-access"))
        assertTrue(f.svc.matchesLocalCredential(a,"replacement-access"))
        f.raw=session(a,expiry=1000L)
        assertFalse(f.svc.matchesLocalCredential(a,"fixture-access"))
        f.raw="malformed"
        assertFalse(f.svc.matchesLocalCredential(a,"fixture-access"))
        assertTrue(f.calls.isEmpty())
    }
    private class PushSlot:AccountVault {
        var raw:String?=null
        override fun load()=raw
        override fun store(session:String?){raw=session}
    }
    @Test fun pushOptInRefusesInvalidInputOrMissingSecureSlot()=testNow {
        val f=Fixture();f.raw=session()
        assertFailsWith<AccountProblem>{f.svc.registerNativePush(a,"aabb")}
        val slot=PushSlot();f.svc.configurePushJournal(slot)
        for(bad in listOf("","a","AA","a:b","01".repeat(129)))assertFailsWith<AccountProblem>{f.svc.registerNativePush(a,bad)}
        assertFailsWith<AccountProblem>{f.svc.registerNativePush(b,"aabb")}
        assertNull(slot.raw);assertTrue(f.calls.isEmpty())
    }
    @Test fun pushRetryStoresBeforeRpcAndLogoutRemovesFirst()=testNow {
        val f=Fixture();val slot=PushSlot();f.raw=session();f.svc.configurePushJournal(slot)
        f.reply("{}",503)
        assertFailsWith<AccountProblem>{f.svc.registerNativePush(a,"00af")}
        assertEquals("$a:00af",slot.raw)
        val registration=f.calls.single()
        assertEquals("rest/v1/rpc/register_device_token",registration.path)
        assertEquals(mapOf("p_platform" to "ios","p_token" to "00af"),Json.parseToJsonElement(registration.payload!!).jsonObject.mapValues{it.value.jsonPrimitive.content})
        assertEquals("fixture-access",registration.bearer)
        f.reply("null");f.svc.registerNativePush(a,"00af")
        f.reply("",204);f.reply();f.svc.logout()
        assertEquals(listOf("rest/v1/rpc/unregister_device_token","auth/v1/logout"),f.calls.takeLast(2).map{it.path})
        assertNull(slot.raw);assertNull(f.raw)
    }
    @Test fun pushRotationRejectsInconclusiveReceiptAndPreservesOldSlot()=testNow {
        val f=Fixture();val slot=PushSlot();f.raw=session();slot.raw="$a:aa";f.svc.configurePushJournal(slot)
        f.reply("{}");assertFailsWith<AccountProblem>{f.svc.registerNativePush(a,"bb")}
        assertEquals("$a:aa",slot.raw);assertEquals(1,f.calls.size)
        f.reply("");f.reply("");f.svc.registerNativePush(a,"bb")
        assertEquals("$a:bb",slot.raw)
        assertEquals(listOf("rest/v1/rpc/unregister_device_token","rest/v1/rpc/register_device_token"),f.calls.takeLast(2).map{it.path})
        f.reply("",503);assertFailsWith<AccountProblem>{f.svc.logout()}
        assertNotNull(f.raw);assertEquals("$a:bb",slot.raw);assertTrue(f.calls.none{it.path=="auth/v1/logout"})
    }
    @Test fun pushJournalNeverReboundOrClearedByForeignMember()=testNow{
        val f=Fixture();val slot=PushSlot();f.raw=session(b);slot.raw="$a:aa";f.svc.configurePushJournal(slot)
        assertFailsWith<AccountProblem>{f.svc.registerNativePush(b,"bb")}
        f.svc.disableNativePush(b);assertEquals("$a:aa",slot.raw);assertTrue(f.calls.isEmpty())
        f.reply();f.svc.logout();assertEquals("$a:aa",slot.raw)
        assertEquals(listOf("auth/v1/logout"),f.calls.map{it.path})
    }
    @Test fun pushMalformedStoredRecordFailsBeforeAnyRequest()=testNow{
        val f=Fixture();val slot=PushSlot();f.raw=session();slot.raw="bad";f.svc.configurePushJournal(slot)
        assertFailsWith<AccountProblem>{f.svc.registerNativePush(a,"aa")}
        assertFailsWith<AccountProblem>{f.svc.logout()}
        assertNotNull(f.raw);assertEquals("bad",slot.raw);assertTrue(f.calls.isEmpty())
    }
    @Test fun passwordRulesAndOtpMatchSource() { assertFailsWith<AccountProblem>{AccountRules.password("letterswithoutdigits")};AccountRules.password("abcdefghijk1");assertFailsWith<AccountProblem>{AccountRules.code("１２３４５６")};AccountRules.code("012345") }
    @Test fun signupReservedDomainsMatchLegacyAndNeverTouchTransport()=testNow {val f=Fixture();for(domain in listOf("test","EXAMPLE","invalid","localhost")){assertEquals(AccountIssue.INVALID_EMAIL,assertFailsWith<AccountProblem>{f.svc.signup("fixture@sub."+domain,pw,true)}.issue)};assertTrue(f.calls.isEmpty())}
    @Test fun resendAcknowledgementIsNotSetOnFailureOrUnrelatedActions()=testNow {
        val f=Fixture();val c=AccountController(f.svc);assertFalse(c.perform(AccountAction.RECOVER,AccountFields()).resendConfirmed)
        f.reply("{}");assertEquals(AccountPage.RECOVERY_CODE,c.perform(AccountAction.SUBMIT,AccountFields(email=email)).page)
        f.reply("{}",503);assertFalse(c.perform(AccountAction.RESEND,AccountFields()).resendConfirmed)
        f.reply("{}");assertTrue(c.perform(AccountAction.RESEND,AccountFields()).resendConfirmed)
        assertFalse(c.perform(AccountAction.BACK,AccountFields()).resendConfirmed)
    }
    @Test fun badSignupMakesNoRequests()=testNow{val f=Fixture();assertEquals(AccountIssue.TERMS,assertFailsWith<AccountProblem>{f.svc.signup(email,pw,false)}.issue);assertTrue(f.calls.isEmpty())}
    @Test fun duplicateSignupHasNoSessionOrResend()=testNow{val f=Fixture();f.reply("""{"id":"$a","identities":[]}""");assertEquals(AccountIssue.DUPLICATE,assertFailsWith<AccountProblem>{f.svc.signup(email,pw,true)}.issue);assertNull(f.raw);assertEquals(1,f.calls.size)}
    @Test fun signupReceiptRequiresCode()=testNow{val f=Fixture();f.reply("""{"id":"$a","identities":[{"provider":"email"}]}""");assertNull(f.svc.signup(email,pw,true));assertNull(f.raw);val req=f.calls.single();assertNull(req.query["redirect_to"]);assertEquals(true,Json.parseToJsonElement(req.payload!!).jsonObject.getValue("data").jsonObject.getValue("terms_accepted").jsonPrimitive.boolean)}
    @Test fun switchClearsPreviousIdentityAndRefreshesOnlySameUser()=testNow{val f=Fixture();f.raw=session(a);f.reply(session(b));assertEquals(b,f.svc.login(" $email ",pw).userId);assertEquals(listOf<String?>(a),f.clears);assertEquals("password",f.calls.single().query["grant_type"]);assertEquals(email,Json.parseToJsonElement(f.calls.single().payload!!).jsonObject.getValue("email").jsonPrimitive.content)}
    @Test fun refreshRejectsIdentityChange()=testNow{val f=Fixture();f.raw=session(a,1030);f.reply(session(b));assertEquals(AccountIssue.UNAUTHORIZED,assertFailsWith<AccountProblem>{f.svc.accessToken()}.issue);assertNull(f.raw);assertEquals(listOf<String?>(a),f.clears)}
    @Test fun transientRefreshFailurePreservesSession()=testNow{val f=Fixture();f.raw=session(a,1030);f.reply("{}",503);assertFailsWith<AccountProblem>{f.svc.accessToken()};assertNotNull(f.raw);assertTrue(f.clears.isEmpty())}
    @Test fun recoveryTokenNeverAuthenticatesBeforePasswordReceipt()=testNow{val f=Fixture();f.reply(session());assertNull(f.svc.verify(email,"123456",CodePurpose.RECOVERY));assertNull(f.svc.accessToken());f.reply("""{"id":"$b"}""");assertFailsWith<AccountProblem>{f.svc.updatePassword(pw,true)};assertNull(f.raw);f.reply("""{"id":"$a"}""");assertEquals(a,f.svc.updatePassword(pw,true).userId);assertEquals("fixture-access",f.svc.accessToken());assertFailsWith<AccountProblem>{f.svc.updatePassword(pw,true)}}
    @Test fun profileEditorCopyTracksConfirmedProfileNotNavigationCallback()=testNow {
        for((rows,onboarding) in listOf(profile() to false,profile(done=false) to true,"[]" to true)) {
            val f=Fixture();f.raw=session();f.reply(rows)
            val bridge=AccountBridge(AccountController(f.svc))
            suspend fun step(action:String)=bridge.submit(action,"","","","",false,"","","",emptyList(),null)
            val restored=step("RESTORE")
            val editor=if(onboarding) restored else {
                assertEquals("HOME",restored.page);assertFalse(restored.onboardingProfileEditor)
                step("EDIT")
            }
            assertEquals("EDIT_PROFILE",editor.page)
            assertEquals(onboarding,editor.onboardingProfileEditor)
            assertEquals(listOf("rest/v1/profiles"),f.calls.map{it.path})
        }
    }
    @Test fun signupVerificationUsesExactPurpose()=testNow{val f=Fixture();f.reply(session());assertEquals(a,f.svc.verify(email,"123456",CodePurpose.SIGNUP)?.userId);assertEquals("signup",Json.parseToJsonElement(f.calls.single().payload!!).jsonObject.getValue("type").jsonPrimitive.content)}
    @Test fun failedDeviceDetachRetainsSessionAndDoesNotRevoke()=testNow{val f=Fixture();f.raw=session();f.push="fixture-device";f.reply("{}",503);assertFailsWith<AccountProblem>{f.svc.logout()};assertNotNull(f.raw);assertEquals("fixture-device",f.push);assertEquals(listOf("rest/v1/rpc/unregister_device_token"),f.calls.map{it.path})}
    @Test fun logoutDetachesBeforeRevokingThenClears()=testNow{val f=Fixture();f.raw=session();f.push="fixture-device";f.reply();f.reply();f.svc.logout();assertNull(f.raw);assertNull(f.push);assertEquals(listOf("rest/v1/rpc/unregister_device_token","auth/v1/logout"),f.calls.map{it.path});assertEquals(listOf<String?>(a),f.clears)}
    @Test fun deletionRequiresAppleCodeAndSuccessReceipt()=testNow{val f=Fixture();f.raw=session(provider="apple");assertEquals(AccountIssue.NEED_APPLE,assertFailsWith<AccountProblem>{f.svc.deleteAccount(null,a)}.issue);f.reply("""{"success":false}""");assertFailsWith<AccountProblem>{f.svc.deleteAccount("test-code",a)};assertNotNull(f.raw);f.reply("""{"success":true}""");f.svc.deleteAccount("test-code",a);assertNull(f.raw)}
    @Test fun appleDeletionReceiptIsBoundToOwnerPageAndExplicitConsent()=testNow {
        val f=Fixture();f.raw=session(a,provider="apple");f.reply(profile());val ui=AccountController(f.svc);val bridge=AccountBridge(ui)
        ui.perform(AccountAction.RESTORE,AccountFields());val before=f.calls.size
        assertEquals("HOME",bridge.confirmDeletion(a,true,"fixture-code").page)
        ui.performSettings(AccountAction.REQUEST_DELETE,a)
        assertEquals("DELETE_CONFIRM",bridge.confirmDeletion(b,true,"fixture-code").page)
        assertEquals("DELETE_CONFIRM",bridge.confirmDeletion(a,false,"fixture-code").page)
        assertEquals("DELETE_CONFIRM",bridge.confirmDeletion(a,true,null).page)
        assertEquals(before,f.calls.size)
        f.reply("""{"success":true}""");assertEquals("LOGIN",bridge.confirmDeletion(a,true,"fixture-code").page)
        assertEquals(1,f.calls.size-before);assertEquals("functions/v1/delete-account",f.calls.last().path)
    }
    @Test fun lateAppleReceiptCannotDeleteAnotherOwnersPendingAccount()=testNow {
        val f=Fixture();val ui=AccountController(f.svc);val bridge=AccountBridge(ui)
        for(id in listOf(a,b)){f.raw=session(id,provider="apple");f.reply(profile(id));ui.perform(AccountAction.RESTORE,AccountFields());ui.performSettings(AccountAction.REQUEST_DELETE,id)}
        val before=f.calls.size;val state=bridge.confirmDeletion(a,true,"old-code")
        assertEquals("DELETE_CONFIRM",state.page);assertEquals(b,state.userId);assertEquals(before,f.calls.size)
    }
    @Test fun foreignProfileFailsClosed()=testNow{val f=Fixture();f.raw=session();f.reply(profile(b));assertFailsWith<AccountProblem>{f.svc.profile()}}
    @Test fun onboardingDoesNotCompleteAfterInterestFailure()=testNow{val f=Fixture();f.raw=session();f.reply("{}",503);assertFailsWith<AccountProblem>{f.svc.onboard(listOf("Moda"))};assertEquals("rest/v1/rpc/replace_user_categories",f.calls.single().path)}
    @Test fun completeOnboardingChecksConfirmedProfileReceipt()=testNow{val f=Fixture();f.raw=session();f.reply();f.reply(profile());f.svc.onboard(listOf("Moda","Moda"));assertEquals(2,f.calls.size);assertEquals("eq."+a,f.calls.last().query["user_id"]);assertEquals(listOf("Moda"),Json.parseToJsonElement(f.calls.first().payload!!).jsonObject["p_categories"]!!.jsonArray.map{it.jsonPrimitive.content})}
    @Test fun stringSuccessDoesNotDeleteAccountLocally()=testNow {val f=Fixture();f.raw=session();f.reply("""{"success":"true"}""");assertFailsWith<AccountProblem>{f.svc.deleteAccount(null,a)};assertNotNull(f.raw)}
    @Test fun providerTokensInBackendReceiptAreNeverKeptInAccountVault()=testNow {val f=Fixture();val response=Json.parseToJsonElement(session(provider="apple")).jsonObject.toMutableMap();response["provider_token"]=JsonPrimitive("fixture-private-provider");response["provider_refresh_token"]=JsonPrimitive("fixture-private-refresh");f.reply(JsonObject(response).toString());f.svc.social(SocialProvider.APPLE,"id","nonce",null);val stored=Json.parseToJsonElement(f.raw!!).jsonObject;assertEquals(setOf("user","access_token","refresh_token","expires_at"),stored.keys);assertTrue(f.svc.restore()!!.appleLinked)}
    @Test fun nativeGoogleRejectsMissingNonceBeforeExchange()=testNow {val f=Fixture();assertEquals(AccountIssue.INVALID_CREDENTIALS,assertFailsWith<AccountProblem>{f.svc.social(SocialProvider.GOOGLE,"fixture-id",null,null)}.issue);assertTrue(f.calls.isEmpty())}
    @Test fun nativeGoogleSendsRawNonceAndOptionalAccessNotAuthCode()=testNow {val f=Fixture();f.reply(session());f.svc.social(SocialProvider.GOOGLE,"fixture-id","fixture-nonce","fixture-access");val r=f.calls.single();assertEquals("auth/v1/token",r.path);assertEquals("POST",r.method);assertEquals(mapOf("grant_type" to "id_token"),r.query);val b=Json.parseToJsonElement(r.payload!!).jsonObject;assertEquals(setOf("provider","id_token","nonce","access_token"),b.keys);assertEquals("google",b.getValue("provider").jsonPrimitive.content);assertEquals("fixture-nonce",b.getValue("nonce").jsonPrimitive.content)}
    @Test fun completedNativeProviderCannotReplaceAnotherSignedInIdentity()=testNow {val f=Fixture();f.raw=session(a);f.reply(session(b));assertEquals(AccountIssue.UNAUTHORIZED,assertFailsWith<AccountProblem>{f.svc.social(SocialProvider.APPLE,"fixture-id","fixture-nonce",null)}.issue);assertEquals(a,f.svc.restore()?.userId);assertEquals(1,f.calls.size)}
    @Test fun appleNativeDoesNotForwardGoogleAccessOrPersistProviderReceipts()=testNow {val f=Fixture();f.reply(session(provider="apple"));f.svc.social(SocialProvider.APPLE,"fixture-id","fixture-nonce","irrelevant-google-provider-access");val payload=Json.parseToJsonElement(f.calls.single().payload!!).jsonObject;assertFalse("access_token" in payload);assertFalse(f.raw!!.contains("fixture-nonce"));assertFalse(f.raw!!.contains("irrelevant-google-provider-access"))}
    @Test fun nativeProviderExchangeChecksNonceAndForwardsRawNonce()=testNow {val f=Fixture();assertFailsWith<AccountProblem>{f.svc.social(SocialProvider.APPLE,"synthetic",null,null)};assertTrue(f.calls.isEmpty());f.reply(session(provider="apple"));assertTrue(f.svc.social(SocialProvider.APPLE,"synthetic","fixture-nonce",null).appleLinked);val payload=Json.parseToJsonElement(f.calls.single().payload!!).jsonObject;assertEquals("fixture-nonce",payload.getValue("nonce").jsonPrimitive.content);assertEquals("id_token",f.calls.single().query["grant_type"])}
    @Test fun invalidatedRestoreClearsStaleProfileFromController()=testNow {val f=Fixture();f.raw=session();f.reply(profile());val u=AccountController(f.svc);assertEquals(AccountPage.HOME,u.perform(AccountAction.RESTORE,AccountFields()).page);f.raw=session(a,1030);f.reply("""{"error_code":"refresh_token_not_found"}""",400);val r=u.perform(AccountAction.RESTORE,AccountFields());assertEquals(AccountPage.LOGIN,r.page);assertNull(r.profile);assertNull(r.userId)}
    @Test fun tokenForRejectsStaleOwnerWithoutRefreshingTheirReplacement()=testNow {val f=Fixture();assertNull(f.svc.tokenFor(a));f.raw=session(a);assertEquals("fixture-access",f.svc.tokenFor(a));f.reply(session(b));f.svc.login(email,pw);assertNull(f.svc.tokenFor(a));assertEquals("fixture-access",f.svc.tokenFor(b));assertEquals(1,f.calls.size)}
    @Test fun staleOwnerCannotDeleteCurrentUser()=testNow {val f=Fixture();f.raw=session(b);assertEquals(AccountIssue.UNAUTHORIZED,assertFailsWith<AccountProblem>{f.svc.deleteAccount(null,a)}.issue);assertTrue(f.calls.isEmpty());assertNotNull(f.raw)}
    @Test fun signupLoginProfileLogoutSharedWorkflow()=testNow{
        val f=Fixture();val ui=AccountController(f.svc)
        assertEquals(AccountPage.LOGIN,ui.perform(AccountAction.RESTORE,AccountFields()).page)
        ui.perform(AccountAction.REGISTER,AccountFields());f.reply("""{"id":"$a","identities":[{}]}""")
        assertEquals(AccountPage.SIGNUP_CODE,ui.perform(AccountAction.SUBMIT,AccountFields(email=email,password=pw,confirm=pw,accepted=true)).page)
        f.reply(session());f.reply("[]");assertEquals(AccountPage.EDIT_PROFILE,ui.perform(AccountAction.SUBMIT,AccountFields(code="012345")).page)
        f.reply(profile(done=false));assertEquals(AccountPage.INTERESTS,ui.perform(AccountAction.SUBMIT,AccountFields(name="Lia",location="MG",bio="Teste")).page)
        f.reply();f.reply(profile());f.reply(profile());assertEquals(AccountPage.HOME,ui.perform(AccountAction.SUBMIT,AccountFields(interests=listOf("Moda"))).page)
        f.reply();val end=ui.perform(AccountAction.LOGOUT,AccountFields());assertNull(end.userId);assertNull(end.profile);assertEquals(AccountPage.LOGIN,end.page)
    }
}
