package app.hypou.account

import kotlin.test.*
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.*

class SettingsLinksTest {
    private val a="10000000-0000-4000-8000-000000000001";private val b="10000000-0000-4000-8000-000000000002"
    private val email="qa@example.invalid"
    private fun session(id:String=a)="""{"access_token":"fixture-a","refresh_token":"fixture-r","expires_at":300000,"user":{"id":"$id","email":"$email","identities":[]}}"""
    private class Vault(var value:String?=null):AccountVault {override fun load()=value;override fun store(session:String?){value=session}}
    private class Fixture:AccountWire,AccountLifecycle,AccountPreferences,AvatarPort,AccountAuthorizationURL {
        val stored=Vault();val pending=Vault();val svc=AccountService(this,stored,this);val settings=AccountSettings(svc,this,this,this)
        var now=1000L;var disabled=false;var pendingProposal=true;var uploadCount=0
        var beforeReply:((AccountRequest)->Unit)?=null
        val q=ArrayDeque<AccountReply>();val requests=mutableListOf<AccountRequest>()
        override suspend fun send(request:AccountRequest):AccountReply{requests+=request;beforeReply?.invoke(request);return q.removeFirst()}
        fun reply(raw:String="{}",status:Int=200){q+=AccountReply(status,raw)}
        override fun nowEpochSeconds()=now;override suspend fun clearPrivateData(previousUserId:String?){};override suspend fun devicePushToken():String?=null;override suspend fun forgetDevicePushToken(){}
        override fun reminderDisabled()=disabled;override fun setReminderDisabled(disabled:Boolean){this.disabled=disabled};override fun clearPendingProposal(){pendingProposal=false}
        override suspend fun upload(owner:String,id:String,jpeg:ByteArray,token:String):String{uploadCount++;return "https://storage.example.invalid/avatars/"+owner+"/"+id}
        override fun authorizationURL(provider:SocialProvider,challenge:String)="https://sandbox.example.invalid/?challenge="+challenge
        suspend fun links(){svc.configureEmailLinks(AccountEmailLinks(pending,AccountPKCEFactory{AccountPKCE("v".repeat(43),"c".repeat(43))}))}
    }
    @Test fun settingsReadIsIdentityScopedAndPrefMatchesDevice()=runTest{
        val f=Fixture();f.stored.value=session();assertFailsWith<AccountProblem>{f.settings.load(b)};assertTrue(f.requests.isEmpty())
        f.reply("""[{"category":"Moda"}]""");f.reply("""[{"user_id":"$b","display_name":"Marcela"}]""")
        val r=f.settings.load(a);assertEquals(listOf("Moda"),r.interests);assertEquals("Marcela",r.blocked.single().name);assertTrue(r.reminderEnabled)
        assertEquals("eq."+a,f.requests.first().query["user_id"]);assertEquals("rest/v1/rpc/get_my_blocked_users",f.requests[1].path)
        f.settings.setReminder(a,false);assertTrue(f.disabled);assertFalse(f.pendingProposal)
    }
    @Test fun localReminderSurvivesRemoteFailureAndSavesWithoutTransport()=runTest{
        val f=Fixture();f.stored.value=session();val bridge=SettingsBridge(f.settings)
        f.reply(status=503);assertFalse(bridge.load(a).ready);val count=f.requests.size
        val loaded=bridge.deviceReminder(a);assertTrue(loaded.ready && loaded.enabled)
        val off=bridge.updateDeviceReminder(a,false);assertTrue(off.ready);assertFalse(off.enabled)
        assertFalse(f.pendingProposal);assertFalse(bridge.deviceReminder(a).enabled)
        assertEquals(count,f.requests.size)
    }
    @Test fun staleAndForeignSessionsCannotTouchReminderOrRenewToken()=runTest{
        val f=Fixture();f.stored.value=session();val bridge=SettingsBridge(f.settings)
        assertFalse(bridge.updateDeviceReminder(b,false).ready)
        f.now=300000L;assertFalse(bridge.deviceReminder(a).ready);assertFalse(bridge.updateDeviceReminder(a,false).ready)
        assertFalse(f.disabled);assertTrue(f.pendingProposal);assertTrue(f.requests.isEmpty())
    }
    @Test fun editingInterestsDoesNotFetchPrivateBlockedPeople()=runTest {
        val f=Fixture();f.stored.value=session();val bridge=SettingsBridge(f.settings)
        f.reply("""[{"category":"Moda"}]""");assertEquals(listOf("Moda"),bridge.interestSelection(a).interests)
        f.reply();f.reply("[]");assertTrue(bridge.updateInterestSelection(a,emptyList()).ready)
        assertEquals(listOf("rest/v1/user_categories","rest/v1/rpc/replace_user_categories","rest/v1/user_categories"),f.requests.map{it.path})
        f.reply();f.reply("[]");assertFalse(bridge.updateInterestSelection(a,listOf("Moda")).ready)
    }
    @Test fun privateBlockedListOnlyOnRequestAndNeverReportedGoneIfStillPresent()=runTest {
        val f=Fixture();f.stored.value=session();val bridge=SettingsBridge(f.settings)
        val row="""[{"user_id":"$b","display_name":"Fixture"}]"""
        f.reply(status=503);assertFalse(bridge.interestSelection(a).ready)
        f.reply(row);assertEquals(b,bridge.blockedPeople(a).blocked.single().id)
        f.reply(status=204);f.reply(row);assertFalse(bridge.confirmUnblock(a,b).ready)
        f.reply(status=204);f.reply("[]");assertTrue(bridge.confirmUnblock(a,b).ready)
        val n=f.requests.size;f.stored.value=session(b)
        assertFalse(bridge.blockedPeople(a).ready);assertFalse(bridge.confirmUnblock(a,b).ready)
        assertFalse(bridge.interestSelection(a).ready);assertEquals(n,f.requests.size)
    }
    @Test fun interestDraftSurvivesLostReplyAndVerifiesBeforeExplicitRetry()=runTest {
        val f=Fixture();f.stored.value=session();val api=SettingsBridge(f.settings)
        val old="""[{"category":"Moda"}]""";val both="""[{"category":"Moda"},{"category":"Livros"}]"""
        f.reply(old);val draft=api.openInterestDraft(a).toggle("Livros");assertEquals("DIRTY",draft.phase)
        f.reply(old);f.reply(status=503);f.reply(status=503)
        val awaiting=api.commitInterestDraft(a,draft);assertEquals("VERIFY",awaiting.phase);assertEquals(listOf("Livros","Moda"),awaiting.selected)
        assertSame(awaiting,awaiting.toggle("Esportes"))
        val writes={ f.requests.count{it.method=="POST"} };assertEquals(1,writes())
        f.reply(status=503);val offline=api.commitInterestDraft(a,awaiting);assertEquals("VERIFY",offline.phase);assertEquals(draft.selected,offline.selected)
        f.reply(old);val differs=api.commitInterestDraft(a,offline);assertEquals("DIRTY",differs.phase);assertEquals(draft.selected,differs.selected);assertEquals(1,writes())
        f.reply(old);f.reply();f.reply(both);assertEquals("CLEAN",api.commitInterestDraft(a,differs).phase);assertEquals(2,writes())
    }
    @Test fun lostReceiptAlreadySavedUsesGetOnlyAndAccountSwitchDropsDraft()=runTest {
        val f=Fixture();f.stored.value=session();val api=SettingsBridge(f.settings);val selected="""[{"category":"Moda"}]"""
        f.reply("[]");val draft=api.openInterestDraft(a).toggle("Moda")
        f.reply("[]");f.reply(status=503);f.reply(status=503);val uncertain=api.commitInterestDraft(a,draft);val n=f.requests.size
        f.reply(selected);val ok=api.commitInterestDraft(a,uncertain);assertEquals("CLEAN",ok.phase);assertEquals(listOf("GET"),f.requests.drop(n).map{it.method})
        f.stored.value=session(b);val m=f.requests.size
        for(who in listOf(a,b)){ val result=api.commitInterestDraft(who,uncertain);assertEquals("LOAD",result.phase);assertTrue(result.selected.isEmpty()) }
        assertEquals(m,f.requests.size);f.reply("[]");assertTrue(api.openInterestDraft(b).selected.isEmpty())
    }
    @Test fun ownerChangedDuringInterestReadDiscardsOldDraftEvenOnTransportFailure()=runTest {
        for(status in listOf(200,503)){
            val f=Fixture();f.stored.value=session(a);val bridge=SettingsBridge(f.settings)
            f.reply("[]");val draft=bridge.openInterestDraft(a).toggle("Moda")
            f.beforeReply={f.stored.value=session(b)}
            f.reply("""[{"category":"Moda"}]""",status)
            val result=bridge.commitInterestDraft(a,draft)
            assertEquals("LOAD",result.phase);assertTrue(result.selected.isEmpty());assertEquals(session(b),f.stored.value)
            assertEquals(listOf("GET","GET"),f.requests.map{it.method})
        }
    }
    @Test fun staleProfileBlockedAndAvatarDoNotReturnOldDataOrReplay()=runTest {
        val f=Fixture();f.stored.value=session();f.beforeReply={f.stored.value=session(b)}
        f.reply("""[{"user_id":"$a","display_name":"A","onboarding_completed":true}]""")
        assertFailsWith<AccountProblem>{f.svc.profileFor(a)};assertEquals(session(b),f.stored.value)
        f.stored.value=session();f.reply("""[{"user_id":"$b","display_name":"Old private name"}]""")
        val people=SettingsBridge(f.settings).blockedPeople(a);assertFalse(people.ready);assertTrue(people.blocked.isEmpty())
        f.stored.value=session();f.reply(status=503)
        val avatar=SettingsBridge(f.settings).updateAvatarOnly(a,b,byteArrayOf(-1,-40,-1,-39))
        assertFalse(avatar.ready);assertEquals(3,f.requests.size);assertEquals(session(b),f.stored.value)
    }
    @Test fun refreshLogoutAndAccountDeletionDoNotOverwriteNewVaultOnLateReplies()=runTest {
        for(status in listOf(200,401)){
            val f=Fixture();f.stored.value=session();f.now=300010
            f.beforeReply={f.stored.value=session(b)}
            f.reply(session(a).replace("300000","600000"),status)
            assertFailsWith<AccountProblem>{f.svc.tokenFor(a)}
            assertEquals(session(b),f.stored.value);assertEquals(1,f.requests.size)
        }
        for(delete in listOf(false,true)){
            val f=Fixture();f.stored.value=session();f.beforeReply={f.stored.value=session(b)}
            f.reply("""{"success":true}""")
            assertFailsWith<AccountProblem>{if(delete)f.svc.deleteAccount(null,a) else f.svc.logoutFor(a)}
            assertEquals(session(b),f.stored.value);assertEquals(1,f.requests.size)
        }
    }
    @Test fun allowsClearingSettingsInterestsButNotOnboarding()=runTest{
        val f=Fixture();f.stored.value=session();f.reply();f.settings.saveInterests(a,emptyList());assertTrue(Json.parseToJsonElement(f.requests.single().payload!!).jsonObject.getValue("p_categories").jsonArray.isEmpty())
        assertFailsWith<AccountProblem>{f.svc.onboard(emptyList())};assertEquals(1,f.requests.size)
    }
    @Test fun lostInterestReceiptRequiresExactSet()=runTest{
        val f=Fixture();f.stored.value=session();f.reply(status=503);f.reply("""[{"category":"Moda"}]""");f.settings.saveInterests(a,listOf("Moda"))
        f.reply(status=503);f.reply("[]");assertFailsWith<AccountProblem>{f.settings.saveInterests(a,listOf("Moda"))}
    }
    @Test fun unblockRequiresBothFiltersAndAbsentReadback()=runTest{
        val f=Fixture();f.stored.value=session();f.reply(status=503);f.reply("[]");f.settings.unblock(a,b)
        assertEquals("eq."+a,f.requests.first().query["blocker_id"]);assertEquals("eq."+b,f.requests.first().query["blocked_id"])
        f.reply(status=503);f.reply("""[{"blocked_id":"$b"}]""");assertFailsWith<AccountProblem>{f.settings.unblock(a,b)}
    }
    @Test fun invalidAvatarCannotUploadAndWrongOwnerReceiptFails()=runTest{
        val f=Fixture();f.stored.value=session();val image=byteArrayOf(-1,-40,-1,-39)
        assertFailsWith<IllegalArgumentException>{f.settings.saveAvatar(a,b,byteArrayOf(1))};assertEquals(0,f.uploadCount)
        f.reply("""[{"user_id":"$b","avatar_url":"https://storage.example.invalid/avatars/$a/$b"}]""");f.reply("[]")
        assertFailsWith<AccountProblem>{f.settings.saveAvatar(a,b,image)};assertEquals(1,f.uploadCount)
    }
    @Test fun avatarReadbackAcceptsOnlyExactOwnerAndUrl()=runTest{
        val f=Fixture();f.stored.value=session();val url="https://storage.example.invalid/avatars/$a/$b"
        f.reply(status=503);f.reply("""[{"user_id":"$a","avatar_url":"$url"}]""");assertEquals(url,f.settings.saveAvatar(a,b,byteArrayOf(-1,-40,-1,-39)))
        assertEquals("eq."+a,f.requests[0].query["user_id"])
    }
    @Test fun recreatedNativeBridgeConsumesPersistedRecoveryOnlyOnceWithoutOpeningSession()=runTest {
        val f=Fixture();f.links();f.reply();f.svc.sendCode(email,CodePurpose.RECOVERY)
        val reopened=AccountService(f,f.stored,f)
        reopened.configureEmailLinks(AccountEmailLinks(f.pending,AccountPKCEFactory{error("must reuse pending verifier")}))
        val bridge=AccountBridge(AccountController(reopened))
        val link="app.hypou.nativepreview://auth-callback/reset-password?code=fixture-cold"
        assertTrue(bridge.acceptsCallback(link));f.reply(session())
        val first=bridge.callback(link);assertEquals("RESET_PASSWORD",first.page);assertNull(first.userId)
        assertNull(reopened.accessToken());assertNull(f.pending.value)
        val count=f.requests.size;assertTrue(bridge.callback(link).status.isNotBlank());assertEquals(count,f.requests.size)
    }
    @Test fun offlineProfileReadCanRetryWithoutMisrepresentingOnboardingOrSigningOut()=runTest {
        val f=Fixture();f.stored.value=session(a);f.reply("{}",503)
        val controller=AccountController(f.svc)
        val failed=controller.perform(AccountAction.RESTORE,AccountFields())
        assertEquals(AccountPage.LOAD_PROFILE,failed.page);assertNull(failed.profile);assertEquals(a,failed.userId)
        f.reply("""[{"user_id":"$a","display_name":"Fixture","location":"","bio":"","onboarding_completed":true}]""")
        val retried=controller.perform(AccountAction.SUBMIT,AccountFields())
        assertEquals(AccountPage.HOME,retried.page);assertEquals("Fixture",retried.profile?.name);assertEquals(a,retried.userId)
        assertTrue(f.requests.all{it.method=="GET" && it.query["user_id"]=="eq."+a})
    }
    @Test fun recoveryLinkConsumesVerifierOnceAndKeepsRecoveryIsolated()=runTest{
        val f=Fixture();f.links();f.reply();f.svc.sendCode(email,CodePurpose.RECOVERY)
        val body=Json.parseToJsonElement(f.requests.single().payload!!).jsonObject
        assertEquals("c".repeat(43),body.getValue("code_challenge").jsonPrimitive.content);assertFalse(body.toString().contains("v".repeat(43)))
        val url="app.hypou.nativepreview://auth-callback/reset-password?code=fixture-code";f.reply(session())
        assertEquals(CodePurpose.RECOVERY,f.svc.consumeAuthCallback(url));assertNull(f.svc.accessToken());assertNull(f.pending.value)
        assertEquals("v".repeat(43),Json.parseToJsonElement(f.requests.last().payload!!).jsonObject.getValue("code_verifier").jsonPrimitive.content)
        assertFailsWith<AccountProblem>{f.svc.consumeAuthCallback(url)};assertEquals(2,f.requests.size)
    }
    @Test fun invalidLinkAndRoutingMixupsDoNotExchange()=runTest {
        val f=Fixture();f.links();f.reply();f.svc.sendCode(email,CodePurpose.RECOVERY)
        listOf("https://other.example.invalid/?code=x","app.hypou.nativepreview://auth-callback/reset-password?code=x&code=y","app.hypou.nativepreview://auth-callback/reset-password?code=x#error",
               "app.hypou.nativepreview://auth-callback/explorar?code=x","app.hypou.nativepreview://auth-callback/reset-password?code=x&redirect_to=https://other.example.invalid")
            .forEach {assertFailsWith<AccountProblem>{f.svc.consumeAuthCallback(it)}}
        assertEquals(1,f.requests.size)
    }
    @Test fun expiredAndSwappedOwnerCallbacksFailBeforeAnyExchange()=runTest{
        val f=Fixture();f.links();f.reply();f.svc.sendCode(email,CodePurpose.RECOVERY);val url="app.hypou.nativepreview://auth-callback/reset-password?code=x"
        f.stored.value=session(b);assertFailsWith<AccountProblem>{f.svc.consumeAuthCallback(url)};f.stored.value=null
        f.now+=24*60*60+1;assertFailsWith<AccountProblem>{f.svc.consumeAuthCallback(url)};assertNull(f.pending.value);assertEquals(1,f.requests.size)
    }
    @Test fun coldStartRestoreCannotEraseVerifiedRecoveryRoute()=runTest {
        val f=Fixture();f.links();f.reply();f.svc.sendCode(email,CodePurpose.RECOVERY);val c=AccountController(f.svc);f.reply(session())
        assertEquals(AccountPage.RESET_PASSWORD,c.callback("app.hypou.nativepreview://auth-callback/reset-password?code=fixture").page)
        assertEquals(AccountPage.RESET_PASSWORD,c.perform(AccountAction.RESTORE,AccountFields()).page);assertNull(f.svc.accessToken())
    }
    @Test fun verifiedOtpDisarmsPendingEmailLink()=runTest {
        val f=Fixture();f.links();f.reply();f.svc.sendCode(email,CodePurpose.RECOVERY);f.reply(session())
        f.svc.verify(email,"123456",CodePurpose.RECOVERY);assertNull(f.pending.value)
        assertFailsWith<AccountProblem>{f.svc.consumeAuthCallback("app.hypou.nativepreview://auth-callback/reset-password?code=fixture")}
    }
    @Test fun previewRejectsExistingAppSchemeWithoutConsumingVerifier()=runTest {
        val f=Fixture();f.links();f.reply();f.svc.sendCode(email,CodePurpose.RECOVERY);val pending=assertNotNull(f.pending.value)
        assertEquals("app.hypou.nativepreview://auth-callback/reset-password",f.requests.single().query["redirect_to"])
        val invalid=listOf("hypou://auth-callback/reset-password?code=x","app.hypou.nativepreview://auth-callback.evil/reset-password?code=x","APP.HYPOU.NATIVEPREVIEW://auth-callback/reset-password?code=x","app.hypou.nativepreview://auth-callback:443/reset-password?code=x")
        invalid.forEach {assertFalse(NativePreviewRedirect.accepts(it));assertFailsWith<AccountProblem>{f.svc.consumeAuthCallback(it)}}
        assertEquals(pending,f.pending.value);assertEquals(1,f.requests.size)
    }
    @Test fun existingSessionCannotBeReplacedByOtherOwnerFromCallback()=runTest{
        val f=Fixture();f.stored.value=session(a);f.links();f.svc.beginOAuth(SocialProvider.GOOGLE);f.reply(session(b))
        assertEquals(AccountIssue.UNAUTHORIZED,assertFailsWith<AccountProblem>{f.svc.consumeAuthCallback("app.hypou.nativepreview://auth-callback/explorar?code=x")}.issue)
        assertEquals(a,f.svc.restore()?.userId);assertNull(f.pending.value)
    }
    @Test fun signedInRecoveryRefusesDifferentAccountReceiptBeforeOpeningPasswordFlow()=runTest{
        val f=Fixture();f.stored.value=session(a);f.links();f.reply();f.svc.sendCode(email,CodePurpose.RECOVERY);f.reply(session(b))
        assertFailsWith<AccountProblem>{f.svc.consumeAuthCallback("app.hypou.nativepreview://auth-callback/reset-password?code=x")}
        val calls=f.requests.size;assertFailsWith<AccountProblem>{f.svc.updatePassword("fixturepass123",true)}
        assertEquals(calls,f.requests.size);assertEquals(a,f.svc.restore()?.userId)
    }
    @Test fun matchingSignedInOwnerCanFinishOwnRecovery()=runTest{
        val f=Fixture();f.stored.value=session(a);f.links();f.reply();f.svc.sendCode(email,CodePurpose.RECOVERY);f.reply(session(a))
        assertEquals(CodePurpose.RECOVERY,f.svc.consumeAuthCallback("app.hypou.nativepreview://auth-callback/reset-password?code=x"))
        f.reply("""{"id":"$a"}""");assertEquals(a,f.svc.updatePassword("fixturepass123",true).userId)
    }
    @Test fun bareOtpModeDoesNotAdvertiseAppCallback()=runTest{
        val f=Fixture();f.reply();f.svc.sendCode(email,CodePurpose.RECOVERY)
        assertFalse(f.requests.single().query.containsKey("redirect_to"));assertFalse(f.requests.single().payload!!.contains("code_challenge"))
    }
    @Test fun oauthNeedsInitiatedFlowAndBoundRoute()=runTest{
        val f=Fixture();f.links();val url="app.hypou.nativepreview://auth-callback/explorar?code=fixture"
        assertFailsWith<AccountProblem>{f.svc.consumeAuthCallback(url)}
        assertTrue(f.svc.beginOAuth(SocialProvider.GOOGLE).startsWith("https://sandbox.example.invalid/"))
        assertFailsWith<AccountProblem>{f.svc.consumeAuthCallback("app.hypou.nativepreview://auth-callback/onboarding?code=fixture")}
        f.reply(session());f.svc.consumeAuthCallback(url);assertEquals(a,f.svc.restore()?.userId)
    }
}
