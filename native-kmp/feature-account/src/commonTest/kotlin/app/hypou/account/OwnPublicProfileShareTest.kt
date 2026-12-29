package app.hypou.account

import kotlin.test.*
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest

class OwnPublicProfileShareTest {
    private val a="00000000-0000-4000-8000-000000000001"
    private val b="00000000-0000-4000-8000-000000000002"
    private fun session(owner:String,expiry:Long=9000)="""{"user":{"id":"$owner","email":"private@example.invalid","identities":[]},"access_token":"fixture-$owner","refresh_token":"fixture-refresh","expires_at":$expiry}"""
    private fun privateRow(owner:String=a)="""[{"user_id":"$owner","display_name":"Nome privado","location":"local privado","bio":"bio privada","onboarding_completed":true}]"""
    private fun publicRow(owner:String=a)="""[{"user_id":"$owner","display_name":"Nome público"}]"""
    private inner class Fixture:AccountWire,AccountVault,AccountLifecycle {
        var raw:String?=session(a)
        val calls=mutableListOf<AccountRequest>()
        var profileResponse:suspend()->AccountReply={AccountReply(200,publicRow())}
        override suspend fun send(request:AccountRequest):AccountReply {
            calls+=request
            return when(request.path) {
                "rest/v1/profiles"->AccountReply(200,privateRow())
                "rest/v1/public_profiles"->profileResponse()
                "auth/v1/token"->AccountReply(200,session(a))
                else->error("Unexpected wire operation")
            }
        }
        override fun load()=raw
        override fun store(session:String?){raw=session}
        override fun nowEpochSeconds()=1000L
        override suspend fun clearPrivateData(previousUserId:String?){}
        override suspend fun devicePushToken():String?=null
        override suspend fun forgetDevicePushToken(){}
        val controller=AccountController(AccountService(this,this,this))
        suspend fun ready(){assertEquals(AccountPage.HOME,controller.perform(AccountAction.RESTORE,AccountFields()).page)}
    }

    @Test fun explicitReadUsesExactPublicProjectionAndEmitsOnlyCurrentPublicNameAndCanonicalLink()=runTest {
        val f=Fixture();f.ready();assertEquals(listOf("rest/v1/profiles"),f.calls.map{it.path})
        val received=mutableListOf<OwnPublicProfileShare>()
        assertTrue(f.controller.shareOwnPublicProfile(a,{true},{received+=it}))
        val request=f.calls.last()
        assertEquals("GET",request.method);assertEquals("rest/v1/public_profiles",request.path)
        assertEquals(mapOf("select" to "user_id,display_name","user_id" to "eq."+a,"limit" to "2"),request.query)
        assertEquals("fixture-"+a,request.bearer);assertNull(request.payload);assertNull(request.prefer)
        assertEquals(OwnPublicProfileShare(a,"Nome público — HYPOU","Veja meu perfil e meus itens no HYPOU.",
            "https://app.hypou.app/usuario/"+a),received.single())
    }

    @Test fun deniedMissingWrongOwnerMalformedOrUnsafePublicRowsNeverFallbackToPrivateProfile()=runTest {
        val invalid=listOf(
            AccountReply(401,publicRow()),AccountReply(403,publicRow()),AccountReply(503,publicRow()),
            AccountReply(204,publicRow()),AccountReply(200,"[]"),AccountReply(200,publicRow(b)),
            AccountReply(200,"{}"),AccountReply(200,"broken"),
            AccountReply(200,"[{\"user_id\":\"$a\",\"display_name\":null}]"),
            AccountReply(200,"[{\"user_id\":\"$a\",\"display_name\":123}]"),
            AccountReply(200,"[{\"user_id\":\"$a\",\"display_name\":\"   \"}]"),
            AccountReply(200,"[{\"user_id\":\"$a\",\"display_name\":\"x\\ny\"}]"),
            AccountReply(200,"[{\"user_id\":\"$a\",\"display_name\":\"https://bad.invalid?token=secret\"}]"),
            AccountReply(200,"[{\"user_id\":\"$a\",\"display_name\":\""+"x".repeat(81)+"\"}]"),
            AccountReply(200,"[{\"user_id\":\"$a\",\"display_name\":\"Nome\",\"email\":\"private@example.invalid\"}]"),
            AccountReply(200,publicRow().dropLast(1)+","+publicRow().drop(1))
        )
        for(reply in invalid){
            val f=Fixture();f.ready();f.profileResponse={reply};var delivered=0
            assertFalse(f.controller.shareOwnPublicProfile(a,{true},{delivered++}),reply.json.take(24))
            assertEquals(0,delivered)
            assertEquals(listOf("rest/v1/profiles","rest/v1/public_profiles"),f.calls.map{it.path})
        }
    }

    @Test fun guestWrongOwnerEditPageOrRetiredRouteNeverRequestsPublicView()=runTest {
        val f=Fixture();var delivered=0
        assertFalse(f.controller.shareOwnPublicProfile(a,{true},{delivered++}))
        assertTrue(f.calls.isEmpty());f.ready()
        assertFalse(f.controller.shareOwnPublicProfile(b,{true},{delivered++}))
        assertFalse(f.controller.shareOwnPublicProfile(a,{false},{delivered++}))
        f.controller.perform(AccountAction.EDIT,AccountFields())
        assertFalse(f.controller.shareOwnPublicProfile(a,{true},{delivered++}))
        assertEquals(listOf("rest/v1/profiles"),f.calls.map{it.path})
        assertEquals(0,delivered)
    }

    @Test fun latePublicResponseAfterRouteRetirementOrVaultReplacementCannotDeliver()=runTest {
        for(replaceOwner in listOf(false,true)){
            val f=Fixture();f.ready();var visible=true;var delivered=0
            val entered=CompletableDeferred<Unit>();val resume=CompletableDeferred<Unit>()
            f.profileResponse={entered.complete(Unit);resume.await();AccountReply(200,publicRow())}
            val reading=async{f.controller.shareOwnPublicProfile(a,{visible},{delivered++})}
            entered.await()
            if(replaceOwner)f.raw=session(b) else visible=false
            resume.complete(Unit)
            assertFalse(reading.await());assertEquals(0,delivered)
            val previous=f.calls.size
            assertFalse(f.controller.shareOwnPublicProfile(a,{visible},{delivered++}))
            assertEquals(previous,f.calls.size);assertEquals(0,delivered)
        }
    }
    @Test fun strictPublicReceiptRejectsDuplicateKeysIncludingEscapedEquivalentAndObviousDomainNames() {
        val good="""[{"display_name":"Nome público","user_id":"$a"}]"""
        assertNotNull(parseOwnPublicProfileShare(a,AccountReply(200,good)))
        val duplicate=listOf(
            """[{"user_id":"$a","user_id":"$a","display_name":"Nome"}]""",
            """[{"user_id":"$a","display_name":"Nome","display_name":"Outro"}]""",
            """[{"user_id":"$a","user_\u0069d":"$a"}]""",
            """[{"display_name":"Nome","display_\u006eame":"Outro"}]""",
            """[{"user_id":"$a","display_name":"www.example.invalid"}]""",
            """[{"user_id":"$a","display_name":"example.com/path"}]"""
        )
        for(body in duplicate)assertNull(parseOwnPublicProfileShare(a,AccountReply(200,body)),body)
        val escapedGood="""[{"user_\u0069d":"$a","display_name":"Nome público"}]"""
        assertNotNull(parseOwnPublicProfileShare(a,AccountReply(200,escapedGood)))
    }

    @Test fun expiringCurrentSessionMayRefreshThenReadPublicViewButNeverMutatesProfile()=runTest {
        val f=Fixture();f.ready();f.raw=session(a,1020)
        var delivered=0
        assertTrue(f.controller.shareOwnPublicProfile(a,{true},{delivered++}))
        assertEquals(1,delivered)
        assertEquals(listOf("rest/v1/profiles","auth/v1/token","rest/v1/public_profiles"),f.calls.map{it.path})
        assertEquals(listOf("GET","POST","GET"),f.calls.map{it.method})
        assertEquals(mapOf("grant_type" to "refresh_token"),f.calls[1].query)
    }

}
