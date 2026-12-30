package app.hypou.account

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.*
import kotlin.test.*

/** Exact synthetic owner receipts. Never use real account data or a provider. */
class AndroidOnboardingSplitTest {
    private val owner="00000000-0000-4000-8000-000000000001"
    private val other="00000000-0000-4000-8000-000000000002"
    private val desired=listOf("Celulares","Livros")
    private fun session(id:String=owner,token:String="fixture-access")="""{"access_token":"$token","refresh_token":"fixture-refresh","expires_at":9000,"user":{"id":"$id","email":"fixture@example.com","identities":[{"provider":"email"}]}}"""
    private inner class Port:AccountWire,AccountVault,AccountLifecycle{
        var raw:String?=session()
        var categories=emptySet<String>()
        var done=false
        var categoryStatus=200;var categoryCommits=true;var categoryTransportLoss=false
        var finalStatus=200;var finalCommits=true;var finalTransportLoss=false
        var categoryReadOverride:String?=null;var patchOverride:String?=null;var profileReadOverride:String?=null
        var afterProfileGet:(()->Unit)?=null
        val calls=mutableListOf<AccountRequest>()
        val service=AccountService(this,this,this)
        override fun load()=raw
        override fun store(session:String?){raw=session}
        override fun nowEpochSeconds()=1000L
        override suspend fun clearPrivateData(previousUserId:String?){}
        override suspend fun devicePushToken():String?=null
        override suspend fun forgetDevicePushToken(){}
        private fun profile(id:String=owner,value:Boolean=done)="""[{"user_id":"$id","display_name":"Lia","location":"MG","bio":"Teste","onboarding_completed":$value}]"""
        override suspend fun send(request:AccountRequest):AccountReply {
            calls+=request
            if(request.path=="auth/v1/token"){
                check(request.method=="POST" && request.bearer==null && request.query["grant_type"]=="password")
                return AccountReply(200,session(token="fixture-new-session"))
            }
            check(request.bearer==Json.parseToJsonElement(checkNotNull(raw)).jsonObject.getValue("access_token").jsonPrimitive.content)
            when(request.path){
                "rest/v1/profiles"->{
                    when(request.method){
                        "GET"->{
                            check(request.query["user_id"]=="eq.$owner")
                            afterProfileGet?.invoke()
                            return AccountReply(200,profileReadOverride ?:profile())
                        }
                        "POST"->return AccountReply(201,profile())
                        "PATCH"->{
                            check(request.query["user_id"]=="eq.$owner")
                            check(request.prefer=="return=representation")
                            if(request.query["select"]!=null)check(request.query["onboarding_completed"]=="eq.false")
                            check(Json.parseToJsonElement(checkNotNull(request.payload)).jsonObject==buildJsonObject{put("onboarding_completed",true)})
                            if(finalCommits)done=true
                            if(finalTransportLoss)error("synthetic response loss")
                            return AccountReply(finalStatus,patchOverride ?:if(finalStatus in 200..299)profile() else "")
                        }
                        else->error("Unexpected profile method")
                    }
                }
                "rest/v1/rpc/replace_user_categories"->{
                    check(request.method=="POST")
                    val body=Json.parseToJsonElement(checkNotNull(request.payload)).jsonObject
                    check(body["p_user_id"]==JsonPrimitive(owner))
                    val requested=body.getValue("p_categories").jsonArray.map{it.jsonPrimitive.content}.toSet()
                    if(categoryCommits)categories=requested
                    if(categoryTransportLoss)error("synthetic category response loss")
                    return AccountReply(categoryStatus,if(categoryStatus in 200..299)"null" else "")
                }
                "rest/v1/user_categories"->{
                    check(request.method=="GET" && request.query==mapOf("select" to "user_id,category","user_id" to "eq.$owner"))
                    val rows=buildJsonArray{categories.sorted().forEach{category->add(buildJsonObject{put("user_id",owner);put("category",category)})}}
                    return AccountReply(200,categoryReadOverride ?: rows.toString())
                }
                else->error("Unexpected route")
            }
        }
        fun patches()=calls.count{it.method=="PATCH"}
        fun categoryWrites()=calls.count{it.path.endsWith("replace_user_categories")}
    }

    @Test fun finalChoiceOnlyAfterVerifiedCategoriesAndLegacyControllerRemainsHomeCompatible():Unit=runTest {
        val p=Port()
        val c=AccountController(p.service)
        assertEquals(AccountPage.EDIT_PROFILE,c.perform(AccountAction.RESTORE,AccountFields()).page)
        assertEquals(AccountPage.INTERESTS,c.perform(AccountAction.SUBMIT,AccountFields(name="Lia",bio="Teste",location="MG")).page)
        val prepared=c.prepareAndroidOnboarding(owner,desired){true}
        assertEquals(AccountPage.INTERESTS,prepared.snapshot.page);assertFalse(prepared.snapshot.profile!!.onboarded)
        assertEquals(desired.toSet(),p.categories);assertEquals(1,p.categoryWrites());assertEquals(0,p.patches())
        val result=c.finishAndroidOnboarding(assertNotNull(prepared.preparation),AndroidOnboardingChoice.FIRST_LISTING,owner){true}
        assertEquals(AccountPage.HOME,result.snapshot.page);assertTrue(result.snapshot.profile!!.onboarded)
        assertEquals(owner,result.completion?.owner);assertEquals(AndroidOnboardingChoice.FIRST_LISTING,result.completion?.choice)
        assertEquals(1,p.patches())
        // The old controller method used by iOS still completes its original two-step flow.
        val legacy=Port();val old=AccountController(legacy.service)
        old.perform(AccountAction.RESTORE,AccountFields())
        old.perform(AccountAction.SUBMIT,AccountFields(name="Lia",bio="Teste",location="MG"))
        assertEquals(AccountPage.HOME,old.perform(AccountAction.SUBMIT,AccountFields(interests=desired)).page)
        assertEquals(1,legacy.categoryWrites());assertEquals(1,legacy.patches())
    }

    @Test fun uncertainCategoryWriteRequiresExactOwnerSetAndDoesNotFinish():Unit=runTest {
        val p=Port().apply{categoryStatus=503}
        val prepared=p.service.prepareAndroidOnboardingFor(desired,owner){true}
        assertEquals(owner,prepared.owner);assertEquals(desired.sorted(),prepared.categories)
        assertEquals(1,p.categoryWrites());assertEquals(0,p.patches())
        val loss=Port().apply{categoryTransportLoss=true}
        assertNotNull(loss.service.prepareAndroidOnboardingFor(desired,owner){true})
        assertEquals(0,loss.patches())
        val invalid=listOf(
            """[{"user_id":"$other","category":"Celulares"},{"user_id":"$owner","category":"Livros"}]""",
            """[{"user_id":"$owner","category":"Celulares"},{"user_id":"$owner","category":"Celulares"}]""",
            """[{"user_id":"$owner","category":"Celulares"}]""",
            """[{"user_id":"$other","user_id":"$owner","category":"Celulares"},{"user_id":"$owner","category":"Livros"}]""",
            """[{"user_id":"$owner","category":"Outros","categ\u006fry":"Celulares"},{"user_id":"$owner","category":"Livros"}]"""
        )
        for(body in invalid){
            val bad=Port().apply{categoryStatus=503;categoryReadOverride=body}
            assertFailsWith<AccountProblem>{bad.service.prepareAndroidOnboardingFor(desired,owner){true}}
            assertEquals(1,bad.categoryWrites());assertEquals(0,bad.patches())
        }
        val rejected=Port().apply{categoryStatus=403;categoryCommits=false}
        assertFailsWith<AccountProblem>{rejected.service.prepareAndroidOnboardingFor(desired,owner){true}}
        assertEquals(0,rejected.calls.count{it.path=="rest/v1/user_categories"});assertEquals(0,rejected.patches())
    }

    @Test fun uncertainCompletionReadsBackAndNeverAutomaticallyResends():Unit=runTest {
        val committed=Port().apply{finalStatus=503}
        val r=committed.service.prepareAndroidOnboardingFor(desired,owner){true}
        val result=committed.service.completeAndroidOnboardingFor(r,AndroidOnboardingChoice.EXPLORE,owner){true}
        assertTrue(result.onboarded);assertEquals(1,committed.patches())
        val held=Port().apply{finalTransportLoss=true;finalCommits=false}
        val pending=held.service.prepareAndroidOnboardingFor(desired,owner){true}
        assertFailsWith<AccountProblem>{held.service.completeAndroidOnboardingFor(pending,AndroidOnboardingChoice.EXPLORE,owner){true}}
        assertFailsWith<AccountProblem>{held.service.completeAndroidOnboardingFor(pending,AndroidOnboardingChoice.EXPLORE,owner){true}}
        assertFailsWith<AccountProblem>{held.service.completeAndroidOnboardingFor(pending,AndroidOnboardingChoice.FIRST_LISTING,owner){true}}
        assertEquals(1,held.patches())
        held.done=true // later actual read can confirm the original explicit choice
        assertTrue(held.service.completeAndroidOnboardingFor(pending,AndroidOnboardingChoice.EXPLORE,owner){true}.onboarded)
        assertEquals(1,held.patches())
    }

    @Test fun malformedOrForeignFinalReceiptCannotExposeHome():Unit=runTest {
        val malformed=listOf(
            """[{"user_id":"$owner","display_name":"Lia","location":"MG","bio":"Teste","onboarding_completed":false,"onboarding_completed":true}]""",
            """[{"user_id":"$owner","display_name":"Lia","location":"MG","bio":"Teste","onboarding_completed":"true"}]""",
            """[{"user_id":"$other","display_name":"Lia","location":"MG","bio":"Teste","onboarding_completed":true}]""",
            "[]"
        )
        for(body in malformed){
            val p=Port().apply{patchOverride=body}
            val c=AccountController(p.service)
            c.perform(AccountAction.RESTORE,AccountFields())
            c.perform(AccountAction.SUBMIT,AccountFields(name="Lia",location="MG",bio="Teste"))
            val ready=assertNotNull(c.prepareAndroidOnboarding(owner,desired){true}.preparation)
            val denied=c.finishAndroidOnboarding(ready,AndroidOnboardingChoice.EXPLORE,owner){true}
            assertEquals(AccountPage.INTERESTS,denied.snapshot.page);assertNull(denied.completion)
            assertEquals(1,p.patches())
            // An exact independent read on a deliberate same-choice check can establish actual state.
            val checked=c.finishAndroidOnboarding(ready,AndroidOnboardingChoice.EXPLORE,owner){true}
            assertEquals(AccountPage.HOME,checked.snapshot.page);assertEquals(owner,checked.completion?.owner)
            assertEquals(1,p.patches())
        }
    }

    @Test fun changedSessionCategoryOrRetiredRouteCannotDispatchCompletion():Unit=runTest {
        val replaced=Port()
        val stale=replaced.service.prepareAndroidOnboardingFor(desired,owner){true}
        replaced.raw=session(token="new-session")
        assertFailsWith<AccountProblem>{replaced.service.completeAndroidOnboardingFor(stale,AndroidOnboardingChoice.EXPLORE,owner){true}}
        assertEquals(0,replaced.patches())
        val changed=Port()
        val old=changed.service.prepareAndroidOnboardingFor(desired,owner){true}
        changed.categories=setOf("Outros")
        assertFailsWith<AccountProblem>{changed.service.completeAndroidOnboardingFor(old,AndroidOnboardingChoice.EXPLORE,owner){true}}
        assertEquals(0,changed.patches())
        val retired=Port();var current=true
        val ready=retired.service.prepareAndroidOnboardingFor(desired,owner){current}
        retired.afterProfileGet={current=false}
        assertFailsWith<AccountProblem>{retired.service.completeAndroidOnboardingFor(ready,AndroidOnboardingChoice.EXPLORE,owner){current}}
        assertEquals(0,retired.patches())
        val discarded=Port()
        val discardedReceipt=discarded.service.prepareAndroidOnboardingFor(desired,owner){true}
        assertTrue(discarded.service.discardAndroidOnboarding(discardedReceipt))
        assertFailsWith<AccountProblem>{discarded.service.completeAndroidOnboardingFor(discardedReceipt,AndroidOnboardingChoice.EXPLORE,owner){true}}
        assertEquals(0,discarded.patches())
    }

    @Test fun unconfirmedCategoryDispatchCanOnlyBeReadBackNeverReplacedAgain():Unit=runTest {
        val p=Port().apply{categoryStatus=503;categoryReadOverride="[]"}
        assertFailsWith<AccountProblem>{p.service.prepareAndroidOnboardingFor(desired,owner){true}}
        assertEquals(1,p.categoryWrites());assertEquals(0,p.patches())
        // Same explicit retry uses a read only. A different category choice is
        // blocked until the original uncertain attempt is reconciled.
        assertFailsWith<AccountProblem>{p.service.prepareAndroidOnboardingFor(desired,owner){true}}
        assertFailsWith<AccountProblem>{p.service.prepareAndroidOnboardingFor(listOf("Outros"),owner){true}}
        assertEquals(1,p.categoryWrites());assertEquals(0,p.patches())
        p.categoryReadOverride=null
        val receipt=p.service.prepareAndroidOnboardingFor(desired,owner){true}
        assertEquals(desired.sorted(),receipt.categories);assertEquals(1,p.categoryWrites());assertEquals(0,p.patches())
        assertTrue(p.service.completeAndroidOnboardingFor(receipt,AndroidOnboardingChoice.EXPLORE,owner){true}.onboarded)
        assertEquals(1,p.categoryWrites());assertEquals(1,p.patches())
        val retired=Port().apply{categoryStatus=503;categoryReadOverride="[]"}
        assertFailsWith<AccountProblem>{retired.service.prepareAndroidOnboardingFor(desired,owner){true}}
        retired.raw=session(token="externally-replaced")
        assertFailsWith<AccountProblem>{retired.service.prepareAndroidOnboardingFor(desired,owner){true}}
        assertEquals(1,retired.categoryWrites())
        // A new explicit authentication install, not a silent token change,
        // retires the old held lane.
        retired.service.login("fixture@example.com","fixture_password123")
        retired.categoryReadOverride=null
        assertNotNull(retired.service.prepareAndroidOnboardingFor(desired,owner){true})
        assertEquals(2,retired.categoryWrites());assertEquals(0,retired.patches())
    }

    @Test fun dispatchedFinalHoldRejectsBackAndReprepareUntilSameChoiceReadback():Unit=runTest {
        val p=Port().apply{finalTransportLoss=true;finalCommits=false}
        val c=AccountController(p.service)
        c.perform(AccountAction.RESTORE,AccountFields())
        c.perform(AccountAction.SUBMIT,AccountFields(name="Lia",location="MG",bio="Teste"))
        val receipt=assertNotNull(c.prepareAndroidOnboarding(owner,desired){true}.preparation)
        val failed=c.finishAndroidOnboarding(receipt,AndroidOnboardingChoice.FIRST_LISTING,owner){true}
        assertNull(failed.completion);assertEquals(AccountPage.INTERESTS,failed.snapshot.page)
        assertEquals(1,p.patches());assertEquals(1,p.categoryWrites())
        assertFalse(p.service.discardAndroidOnboarding(receipt))
        assertTrue(c.discardAndroidOnboarding(receipt).status.isNotBlank())
        assertNull(c.prepareAndroidOnboarding(owner,desired){true}.preparation)
        assertNull(c.prepareAndroidOnboarding(owner,listOf("Outros")){true}.preparation)
        assertNull(c.finishAndroidOnboarding(receipt,AndroidOnboardingChoice.FIRST_LISTING,owner){true}.completion)
        assertEquals(1,p.patches());assertEquals(1,p.categoryWrites())
        p.done=true
        val confirmed=c.finishAndroidOnboarding(receipt,AndroidOnboardingChoice.FIRST_LISTING,owner){true}
        assertEquals(AndroidOnboardingChoice.FIRST_LISTING,confirmed.completion?.choice)
        assertEquals(AccountPage.HOME,confirmed.snapshot.page)
        assertEquals(1,p.patches());assertEquals(1,p.categoryWrites())
        val fresh=Port().apply{finalTransportLoss=true;finalCommits=false}
        val old=fresh.service.prepareAndroidOnboardingFor(desired,owner){true}
        assertFailsWith<AccountProblem>{fresh.service.completeAndroidOnboardingFor(old,AndroidOnboardingChoice.EXPLORE,owner){true}}
        assertFalse(fresh.service.discardAndroidOnboarding(old))
        fresh.service.login("fixture@example.com","fixture_password123")
        val next=fresh.service.prepareAndroidOnboardingFor(desired,owner){true}
        assertFailsWith<AccountProblem>{fresh.service.completeAndroidOnboardingFor(old,AndroidOnboardingChoice.EXPLORE,owner){true}}
        assertEquals(1,fresh.patches())
        fresh.finalTransportLoss=false;fresh.finalCommits=true
        assertTrue(fresh.service.completeAndroidOnboardingFor(next,AndroidOnboardingChoice.FIRST_LISTING,owner){true}.onboarded)
        assertEquals(2,fresh.patches());assertEquals(2,fresh.categoryWrites())
    }


}
