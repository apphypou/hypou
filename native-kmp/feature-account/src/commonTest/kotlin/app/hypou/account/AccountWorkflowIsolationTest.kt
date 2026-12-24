package app.hypou.account

import kotlinx.coroutines.test.runTest
import kotlin.test.*

class AccountWorkflowIsolationTest {
    private val a="11111111-1111-4111-8111-111111111111"
    private val b="22222222-2222-4222-8222-222222222222"
    private fun token(id:String,exp:Int=9999)="""{"user":{"id":"$id","email":"qa@example.invalid","identities":[]},"access_token":"fixture","refresh_token":"fixture-refresh","expires_at":$exp}"""
    private fun profile(id:String,done:Boolean=true)="""[{"user_id":"$id","display_name":"QA","bio":"","location":"","onboarding_completed":$done}]"""
    private class Vault(var raw:String?=null):AccountVault {override fun load()=raw;override fun store(session:String?){raw=session}}
    private class Fx:AccountWire,AccountLifecycle {
        val vault=Vault();val pkce=Vault();val api=AccountService(this,vault,this);val ui=AccountController(api)
        val replies=ArrayDeque<String>();val calls=mutableListOf<AccountRequest>()
        override suspend fun send(request:AccountRequest):AccountReply {calls+=request;return AccountReply(200,replies.removeFirst())}
        override fun nowEpochSeconds()=1000L;override suspend fun clearPrivateData(previousUserId:String?){};override suspend fun devicePushToken():String?=null;override suspend fun forgetDevicePushToken(){}
    }
    @Test fun settingsRequestDeleteRequiresCurrentHomeAndNeverDeletes()=runTest {
        val f=Fx();f.vault.raw=token(a);f.replies+=profile(a);f.ui.perform(AccountAction.RESTORE,AccountFields());val prior=f.calls.size
        assertEquals(AccountPage.HOME,f.ui.performSettings(AccountAction.SUBMIT,a).page)
        assertEquals(AccountPage.HOME,f.ui.performSettings(AccountAction.REQUEST_DELETE,b).page)
        assertEquals(AccountPage.DELETE_CONFIRM,f.ui.performSettings(AccountAction.REQUEST_DELETE,a).page)
        assertEquals(AccountPage.DELETE_CONFIRM,f.ui.performSettings(AccountAction.LOGOUT,a).page)
        assertEquals(prior,f.calls.size)
    }
    @Test fun staleSettingsCannotLogOutReplacementOrRestoreFromItsCallback()=runTest {
        val f=Fx();f.vault.raw=token(a);f.replies+=profile(a);f.ui.perform(AccountAction.RESTORE,AccountFields())
        f.replies+=token(b);f.api.login("b@example.invalid","fixture");val prior=f.calls.size
        val stale=f.ui.performSettings(AccountAction.LOGOUT,a);assertNull(stale.userId);assertEquals(prior,f.calls.size)
        f.replies+=profile(b);assertEquals(b,f.ui.perform(AccountAction.RESTORE,AccountFields()).userId)
        val second=f.calls.size;val rejected=f.ui.performSettings(AccountAction.LOGOUT,a)
        assertEquals(b,rejected.userId);assertEquals(AccountPage.HOME,rejected.page);assertEquals(second,f.calls.size)
    }
    @Test fun settingsPasswordOnlyMovesCurrentOwnerToPasswordPage()=runTest {
        val f=Fx();f.vault.raw=token(a);f.replies+=profile(a);f.ui.perform(AccountAction.RESTORE,AccountFields());val prior=f.calls.size
        assertEquals(AccountPage.CHANGE_PASSWORD,f.ui.performSettings(AccountAction.CHANGE_PASSWORD,a).page)
        assertEquals(AccountPage.CHANGE_PASSWORD,f.ui.performSettings(AccountAction.REQUEST_DELETE,a).page)
        assertEquals(prior,f.calls.size)
    }
    @Test fun oldProfileScreenCannotLogOutNewOwner()=runTest {
        val f=Fx();f.vault.raw=token(a);f.replies+=profile(a)
        assertEquals(a,f.ui.perform(AccountAction.RESTORE,AccountFields()).userId)
        f.replies+=token(b);f.api.login("b@example.invalid","fixture");val prior=f.calls.size
        f.replies+="{}";val r=f.ui.perform(AccountAction.LOGOUT,AccountFields())
        assertEquals(prior,f.calls.size);assertEquals(b,f.api.restore()?.userId);assertNull(r.userId);assertNull(r.profile)
    }
    @Test fun oldPasswordScreenSendsNoPasswordForNewOwner()=runTest {
        val f=Fx();f.vault.raw=token(a);f.replies+=profile(a);f.ui.perform(AccountAction.RESTORE,AccountFields())
        f.ui.perform(AccountAction.CHANGE_PASSWORD,AccountFields())
        f.replies+=token(b);f.api.login("b@example.invalid","fixture");val prior=f.calls.size
        f.replies+="""{"id":"$b"}""";val r=f.ui.perform(AccountAction.SUBMIT,AccountFields(password="fixturepass123",confirm="fixturepass123"))
        assertEquals(prior,f.calls.size);assertNull(r.userId);assertEquals(b,f.api.restore()?.userId)
    }
    @Test fun oldEditorCannotOverwriteProfileAfterIdentitySwitch()=runTest {
        val f=Fx();f.vault.raw=token(a);f.replies+=profile(a);f.ui.perform(AccountAction.RESTORE,AccountFields());f.ui.perform(AccountAction.EDIT,AccountFields())
        f.replies+=token(b);f.api.login("b@example.invalid","fixture");val prior=f.calls.size
        f.replies+=profile(b);val r=f.ui.perform(AccountAction.SUBMIT,AccountFields(name="QA"));assertEquals(prior,f.calls.size);assertNull(r.profile)
    }
    @Test fun sameOwnerRefreshDoesNotEraseActiveRecoveryLink()=runTest {
        val f=Fx();f.vault.raw=token(a,1030);f.api.configureEmailLinks(AccountEmailLinks(f.pkce,AccountPKCEFactory{AccountPKCE("v".repeat(43),"c".repeat(43))}))
        f.replies+="{}";f.api.sendCode("qa@example.invalid",CodePurpose.RECOVERY);val pending=assertNotNull(f.pkce.raw)
        f.replies+=token(a);assertNotNull(f.api.tokenFor(a));assertEquals(pending,f.pkce.raw)
        f.replies+=token(a);assertEquals(CodePurpose.RECOVERY,f.api.consumeAuthCallback("app.hypou.nativepreview://auth-callback/reset-password?code=fixture"))
    }
    @Test fun recoveryOwnerChangeRequiresNewProof()=runTest {
        val f=Fx();f.replies+=token(a);f.api.verify("qa@example.invalid","123456",CodePurpose.RECOVERY)
        f.vault.raw=token(b);val prior=f.calls.size;f.replies+="""{"id":"$a"}"""
        assertFailsWith<AccountProblem>{f.api.updatePassword("fixturepass123",true)};assertEquals(prior,f.calls.size);assertEquals(b,f.api.restore()?.userId)
    }
}
