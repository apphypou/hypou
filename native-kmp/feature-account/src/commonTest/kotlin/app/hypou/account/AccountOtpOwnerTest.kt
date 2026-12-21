package app.hypou.account

import kotlinx.coroutines.test.runTest
import kotlin.test.*

class AccountOtpOwnerTest {
    private val a="11111111-1111-4111-8111-111111111111"
    private val b="22222222-2222-4222-8222-222222222222"
    private fun session(id:String)="""{"user":{"id":"$id","email":"owner@example.invalid","identities":[]},"access_token":"fixture-$id","refresh_token":"fixture-r","expires_at":9000}"""
    private class Fx(initial:String):AccountWire,AccountVault,AccountLifecycle {
        val calls=mutableListOf<AccountRequest>()
        val replies=ArrayDeque<String>();var raw:String?=initial
        override suspend fun send(request:AccountRequest):AccountReply {calls+=request;return AccountReply(200,replies.removeFirst())}
        override fun load()=raw;override fun store(session:String?){raw=session}
        override fun nowEpochSeconds()=1000L;override suspend fun clearPrivateData(previousUserId:String?){};override suspend fun devicePushToken():String?=null;override suspend fun forgetDevicePushToken(){}
        val service=AccountService(this,this,this)
    }
    @Test fun signedInRecoveryOtpCannotStageAnotherIdentity()=runTest {
        val f=Fx(session(a));f.replies+=session(b)
        assertEquals(AccountIssue.UNAUTHORIZED,assertFailsWith<AccountProblem>{
            f.service.verify("other@example.invalid","123456",CodePurpose.RECOVERY)
        }.issue)
        val calls=f.calls.size
        assertEquals(AccountIssue.UNAUTHORIZED,assertFailsWith<AccountProblem>{f.service.updatePassword("fixturepass123",true)}.issue)
        assertEquals(calls,f.calls.size);assertEquals(a,f.service.restore()?.userId)
    }
    @Test fun signedInSignupOtpCannotReplaceExistingOwner()=runTest {
        val f=Fx(session(a));f.replies+=session(b)
        assertEquals(AccountIssue.UNAUTHORIZED,assertFailsWith<AccountProblem>{
            f.service.verify("other@example.invalid","123456",CodePurpose.SIGNUP)
        }.issue)
        assertEquals(a,f.service.restore()?.userId);assertEquals(1,f.calls.size)
    }
    @Test fun signedInRecoveryOtpForOwnAccountStillWorks()=runTest {
        val f=Fx(session(a));f.replies+=session(a)
        assertNull(f.service.verify("owner@example.invalid","123456",CodePurpose.RECOVERY))
        f.replies+="""{"id":"$a"}""";assertEquals(a,f.service.updatePassword("fixturepass123",true).userId)
    }
}
