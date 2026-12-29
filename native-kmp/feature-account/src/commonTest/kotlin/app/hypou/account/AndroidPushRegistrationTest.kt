package app.hypou.account

import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.serialization.json.*
import kotlin.test.*

/** Real AccountService, synthetic wire only: no Firebase SDK, token retrieval or delivery. */
class AndroidPushRegistrationTest {
    private val a="00000000-0000-4000-8000-000000000001"
    private val b="00000000-0000-4000-8000-000000000002"
    private val token="fixture:opaque_FCM-token-1"
    private val nextToken="fixture:opaque_FCM-token-2"
    private fun session(id:String)="""{"access_token":"fixture-$id","refresh_token":"fixture-refresh","expires_at":9000,"user":{"id":"$id","identities":[],"email":"qa@example.invalid"}}"""
    private class Slot(var raw:String?=null):AccountVault {
        override fun load()=raw
        override fun store(session:String?){raw=session}
    }
    private inner class Fixture(enabled:Boolean=true):AccountWire,AccountLifecycle {
        val account=Slot(session(a));val journal=Slot()
        val calls=mutableListOf<AccountRequest>();val replies=ArrayDeque<AccountReply>()
        val service=AccountService(this,account,this,journal,enabled)
        override fun nowEpochSeconds()=1000L
        override suspend fun clearPrivateData(previousUserId:String?){}
        override suspend fun devicePushToken():String?=null
        override suspend fun forgetDevicePushToken(){}
        override suspend fun send(request:AccountRequest):AccountReply {
            calls+=request
            return replies.removeFirst()
        }
        fun reply(body:String="",status:Int=200){replies.add(AccountReply(status,body))}
        fun payload()=Json.parseToJsonElement(calls.last().payload!!).jsonObject.mapValues{it.value.jsonPrimitive.content}
    }
    @Test fun disabledOrWrongOwnerAndInvalidTokenNeverCallBackend()=runTest {
        val disabled=Fixture(false)
        assertFailsWith<AccountProblem>{disabled.service.registerAndroidPush(a,token)}
        assertTrue(disabled.calls.isEmpty());assertNull(disabled.journal.raw)
        val f=Fixture()
        for(bad in listOf("", "short", "x".repeat(4097), "token with whitespace", "token\nwith-control", "fixture-é-token-invalid")){
            assertFailsWith<AccountProblem>{f.service.registerAndroidPush(a,bad)}
        }
        assertFailsWith<AccountProblem>{f.service.registerAndroidPush(b,token)}
        assertTrue(f.calls.isEmpty());assertNull(f.journal.raw)
    }
    @Test fun opaqueAndroidTokenUsesExactRpcAndReceipt()=runTest {
        val f=Fixture();f.reply("null")
        f.service.registerAndroidPush(a,token)
        assertEquals(mapOf("p_token" to token,"p_platform" to "android"),f.payload())
        assertEquals("fixture-$a",f.calls.single().bearer)
        assertEquals("POST",f.calls.single().method)
        assertEquals("rest/v1/rpc/register_device_token",f.calls.single().path)
        assertEquals("$a:$token",f.journal.raw)
    }
    @Test fun ambiguousRegistrationRetainsRecordAndLogoutRevokesBeforeSession()=runTest {
        val f=Fixture();f.reply("{}",503)
        assertFailsWith<AccountProblem>{f.service.registerAndroidPush(a,token)}
        assertEquals("$a:$token",f.journal.raw)
        f.reply("true");assertFailsWith<AccountProblem>{f.service.registerAndroidPush(a,token)}
        f.reply("",204);f.service.registerAndroidPush(a,token)
        f.reply("",204);f.reply()
        f.service.logout()
        assertEquals(listOf("rest/v1/rpc/unregister_device_token","auth/v1/logout"),f.calls.takeLast(2).map{it.path})
        assertEquals(token,Json.parseToJsonElement(f.calls[f.calls.size-2].payload!!).jsonObject["p_token"]!!.jsonPrimitive.content)
        assertNull(f.account.raw);assertNull(f.journal.raw)
    }
    @Test fun confirmedDetachRequiredBeforeRotationAndAccountSwitch()=runTest {
        val f=Fixture();f.reply();f.service.registerAndroidPush(a,token)
        f.reply("{}",200);assertFailsWith<AccountProblem>{f.service.registerAndroidPush(a,nextToken)}
        assertEquals("$a:$token",f.journal.raw)
        f.reply("",204);f.reply("null");f.service.registerAndroidPush(a,nextToken)
        assertEquals("$a:$nextToken",f.journal.raw)
        f.reply(session(b));f.reply("{}",503)
        assertFailsWith<AccountProblem>{f.service.login("qa@example.invalid","fixturePass123")}
        assertEquals(session(a),f.account.raw)
        assertEquals("$a:$nextToken",f.journal.raw)
        f.reply(session(b));f.reply("",204);f.service.login("qa@example.invalid","fixturePass123")
        assertEquals(b,f.service.restore()!!.userId)
        assertEquals("fixture-$a",f.calls.last().bearer)
        assertNull(f.journal.raw)
    }
    @Test fun foreignOwnerJournalCannotBeReboundOrUnregistered()=runTest {
        val f=Fixture();f.account.raw=session(b);f.journal.raw="$a:$token"
        assertFailsWith<AccountProblem>{f.service.registerAndroidPush(b,nextToken)}
        f.service.disableAndroidPush(b)
        assertTrue(f.calls.isEmpty());assertEquals("$a:$token",f.journal.raw)
        f.reply();f.service.logout()
        assertEquals("auth/v1/logout",f.calls.single().path)
        assertEquals("$a:$token",f.journal.raw)
    }
    @Test fun disabledRestartStillRevokesExistingOwnerBeforeLogout()=runTest {
        val f=Fixture(false);f.journal.raw="$a:$token"
        f.reply("{}",503);assertFailsWith<AccountProblem>{f.service.logout()}
        assertNotNull(f.account.raw);assertEquals("$a:$token",f.journal.raw)
        f.reply("",204);f.reply();f.service.logout()
        assertNull(f.account.raw);assertNull(f.journal.raw)
    }
    @Test fun lateRegistrationReceiptCannotConfirmReplacementSession()=runTest {
        val auth=Slot(session(a));val journal=Slot()
        val entered=CompletableDeferred<Unit>();val resume=CompletableDeferred<Unit>()
        val remote=object:AccountWire,AccountLifecycle {
            override fun nowEpochSeconds()=1000L
            override suspend fun clearPrivateData(previousUserId:String?){}
            override suspend fun devicePushToken():String?=null
            override suspend fun forgetDevicePushToken(){}
            override suspend fun send(request:AccountRequest):AccountReply {
                entered.complete(Unit);resume.await();return AccountReply(204,"")
            }
        }
        val service=AccountService(remote,auth,remote,journal,true)
        val call=async{runCatching{service.registerAndroidPush(a,token)}}
        entered.await();assertEquals("$a:$token",journal.raw)
        auth.raw=session(b);resume.complete(Unit)
        assertTrue(call.await().isFailure);assertEquals("$a:$token",journal.raw)
        assertEquals(b,service.restore()!!.userId)
    }
    @Test fun confirmedDeletionClearsOnlyOwnedJournal()=runTest {
        val f=Fixture();f.journal.raw="$a:$token";f.reply("""{"success":true}""")
        f.service.deleteAccount(null,a)
        assertNull(f.journal.raw);assertNull(f.account.raw)
    }
}
