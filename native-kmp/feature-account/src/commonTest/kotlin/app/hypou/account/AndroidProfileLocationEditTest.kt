package app.hypou.account

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.*
import kotlin.test.*

/** Native Android authenticated Profile edit only; no geocoder, real user or provider. */
class AndroidProfileLocationEditTest {
    private val owner="00000000-0000-4000-8000-000000000001"
    private val other="00000000-0000-4000-8000-000000000002"
    private fun session(id:String=owner,token:String="fixture-access")="""{"access_token":"$token","refresh_token":"fixture-refresh","expires_at":9000,"user":{"id":"$id","email":"fixture@example.com","identities":[{"provider":"email"}]}}"""
    private inner class Port:AccountWire,AccountVault,AccountLifecycle {
        var raw:String?=session()
        var label="Itamarandiba, MG";var name="Lia";var bio="Teste";var latitude:JsonElement=JsonPrimitive(-17.9);var longitude:JsonElement=JsonPrimitive(-42.9)
        var responseOverride:String?=null;var getOverride:String?=null;var patchStatus=200;var commit=true
        var afterPatch:(()->Unit)?=null
        val calls=mutableListOf<AccountRequest>()
        val service=AccountService(this,this,this)
        val controller=AccountController(service)
        override fun load()=raw
        override fun store(session:String?){raw=session}
        override fun nowEpochSeconds()=1000L
        override suspend fun clearPrivateData(previousUserId:String?){}
        override suspend fun devicePushToken():String?=null
        override suspend fun forgetDevicePushToken(){}
        fun profile(coords:Boolean=false,id:String=owner):String=buildJsonArray{add(buildJsonObject{
            put("user_id",id);put("display_name",name);put("location",label);put("bio",bio);put("onboarding_completed",true)
            if(coords){put("latitude",latitude);put("longitude",longitude)}
        })}.toString()
        override suspend fun send(request:AccountRequest):AccountReply{
            calls+=request
            if(request.path=="auth/v1/token"){
                check(request.method=="POST" && request.bearer==null && request.query["grant_type"]=="password")
                return AccountReply(200,session(token="fixture-new-session"))
            }
            if(request.path=="auth/v1/logout"){
                check(request.method=="POST" && request.query["scope"]=="global")
                return AccountReply(204,"")
            }
            check(request.bearer==Json.parseToJsonElement(checkNotNull(raw)).jsonObject.getValue("access_token").jsonPrimitive.content)
            check(request.path=="rest/v1/profiles")
            val coords=request.query["select"]?.contains("latitude")==true
            if(request.method=="GET"){
                check(request.query["user_id"]=="eq.$owner")
                return AccountReply(200,getOverride ?:profile(coords))
            }
            val body=Json.parseToJsonElement(checkNotNull(request.payload)).jsonObject
            if(request.method=="POST"){ // legacy control, not exercised by native branch
                check(body["user_id"]==JsonPrimitive(owner))
                return AccountReply(201,profile())
            }
            check(request.method=="PATCH" && request.prefer=="return=representation" &&
                request.query["user_id"]=="eq.$owner" && request.query["onboarding_completed"]=="eq.true")
            if(commit){
                name=body.getValue("display_name").jsonPrimitive.content;bio=body.getValue("bio").jsonPrimitive.content
                body["location"]?.let{label=it.jsonPrimitive.content}
                body["latitude"]?.let{latitude=it};body["longitude"]?.let{longitude=it}
            }
            afterPatch?.invoke()
            return AccountReply(patchStatus,responseOverride ?:profile(coords))
        }
        suspend fun edit(){
            assertEquals(AccountPage.HOME,controller.perform(AccountAction.RESTORE,AccountFields()).page)
            assertEquals(AccountPage.EDIT_PROFILE,controller.perform(AccountAction.EDIT,AccountFields()).page)
        }
        fun writes()=calls.filter{it.path=="rest/v1/profiles" && it.method!="GET"}
        fun lastBody()=Json.parseToJsonElement(checkNotNull(writes().single().payload)).jsonObject
    }

    @Test fun changedTextClearsBothCoordinatesWithExactOwnerAndReceipt():Unit=runTest{
        val p=Port();p.edit()
        val result=p.controller.saveAndroidProfileEdit(owner,AccountFields(name="Lia",bio="Nova",location="Diamantina, MG")){true}
        assertEquals(AccountPage.HOME,result.page);assertEquals("Diamantina, MG",result.profile?.location)
        assertEquals(buildJsonObject{put("display_name","Lia");put("bio","Nova");put("location","Diamantina, MG");put("latitude",JsonNull);put("longitude",JsonNull)},p.lastBody())
        assertEquals(JsonNull,p.latitude);assertEquals(JsonNull,p.longitude)
    }

    @Test fun unchangedTextDoesNotWriteOrReadCoordinatesAndPreservesExistingPair():Unit=runTest{
        val p=Port();p.edit()
        val result=p.controller.saveAndroidProfileEdit(owner,AccountFields(name="Lia",bio="Nova",location=p.label)){true}
        assertEquals(AccountPage.HOME,result.page);assertEquals(setOf("display_name","bio"),p.lastBody().keys)
        assertEquals(JsonPrimitive(-17.9),p.latitude);assertEquals(JsonPrimitive(-42.9),p.longitude)
        assertTrue(p.calls.none{it.query["select"]?.contains("latitude")==true})
    }

    @Test fun malformedOrForeignCoordinateEvidenceNeverExposesHome():Unit=runTest{
        for(kind in listOf("foreign","missing","wrong","duplicate")){
            val p=Port();p.edit();p.commit=false
            val malformed=buildJsonArray{add(buildJsonObject{
                put("user_id",if(kind=="foreign")other else owner);put("display_name","Lia");put("bio","Nova")
                put("location","Diamantina");put("onboarding_completed",true)
                if(kind!="missing")put("latitude",if(kind=="wrong")JsonPrimitive(-17.9) else JsonNull)
                put("longitude",JsonNull)
            })}.toString().let{if(kind=="duplicate")it.replace("\"longitude\":null","\"longitude\":null,\"longitude\":null") else it}
            p.responseOverride=malformed;p.getOverride=malformed
            val result=p.controller.saveAndroidProfileEdit(owner,AccountFields(name="Lia",bio="Nova",location="Diamantina")){true}
            assertEquals(AccountPage.EDIT_PROFILE,result.page,kind);assertTrue(result.status.isNotEmpty(),kind);assertEquals(1,p.writes().size)
        }
    }

    @Test fun lostWriteReceiptUsesReadOnlyVerificationNeverASecondPatch():Unit=runTest{
        val p=Port();p.edit();p.patchStatus=503
        val result=p.controller.saveAndroidProfileEdit(owner,AccountFields(name="Lia",bio="Nova",location="Diamantina")){true}
        assertEquals(AccountPage.HOME,result.page);assertEquals(1,p.writes().size)
        assertEquals("GET",p.calls.last().method);assertEquals("2",p.calls.last().query["limit"])
    }

    @Test fun staleRouteOrReplacedSessionCannotDispatchOrAdmitResult():Unit=runTest{
        val p=Port();p.edit()
        val fields=AccountFields(name="Lia",bio="Nova",location="Diamantina")
        assertEquals(AccountPage.EDIT_PROFILE,p.controller.saveAndroidProfileEdit(owner,fields){false}.page)
        assertEquals(AccountPage.EDIT_PROFILE,p.controller.saveAndroidProfileEdit(other,fields){true}.page)
        assertTrue(p.writes().isEmpty())
        var originalVisible=true
        var currentRoute:()->Boolean={originalVisible}
        val tappedRoute=currentRoute
        p.afterPatch={originalVisible=false;currentRoute={true}}
        assertNotEquals(AccountPage.HOME,p.controller.saveAndroidProfileEdit(owner,fields,tappedRoute).page)
        assertTrue(currentRoute()) // a newer same-owner route cannot inherit old admission
        assertFalse(tappedRoute())
        assertEquals(1,p.writes().size)
        val retired=Port();retired.edit();retired.afterPatch={retired.raw=session(other)}
        assertNotEquals(AccountPage.HOME,retired.controller.saveAndroidProfileEdit(owner,fields){true}.page)
        assertEquals(1,retired.writes().size)
    }

    @Test fun repeatedUnconfirmedEditOnlyReadsSameIntentAndBlocksChangedDraft():Unit=runTest{
        val p=Port();p.edit();p.patchStatus=503;p.commit=false;p.getOverride="[]"
        val fields=AccountFields(name="Lia",bio="Nova",location="Diamantina")
        assertEquals(AccountPage.EDIT_PROFILE,p.controller.saveAndroidProfileEdit(owner,fields){true}.page)
        assertEquals(1,p.writes().size)
        val readCount=p.calls.count{it.method=="GET"}
        repeat(2){
            assertEquals(AccountPage.EDIT_PROFILE,p.controller.saveAndroidProfileEdit(owner,fields){true}.page)
        }
        assertEquals(1,p.writes().size);assertEquals(readCount+2,p.calls.count{it.method=="GET"})
        val heldCalls=p.calls.size
        assertEquals(AccountPage.EDIT_PROFILE,p.controller.saveAndroidProfileEdit(owner,AccountFields(name="Lia",bio="Nova",location="Turmalina")){true}.page)
        assertEquals(heldCalls,p.calls.size);assertEquals(1,p.writes().size)
        // A later remote read with non-null coordinates is not the original
        // clear-pair receipt. Never re-clear the newer coordinates by PATCH.
        p.getOverride=null;p.label="Diamantina";p.bio="Nova"
        assertEquals(AccountPage.EDIT_PROFILE,p.controller.saveAndroidProfileEdit(owner,fields){true}.page)
        assertEquals(1,p.writes().size);assertEquals(JsonPrimitive(-17.9),p.latitude)
        p.latitude=JsonNull;p.longitude=JsonNull
        assertEquals(AccountPage.HOME,p.controller.saveAndroidProfileEdit(owner,fields){true}.page)
        assertEquals(1,p.writes().size)
    }

    @Test fun silentSessionReplacementCannotRetireHoldButExplicitLogoutAndLoginCan():Unit=runTest{
        val p=Port();p.edit();p.patchStatus=503;p.commit=false;p.getOverride="[]"
        val fields=AccountFields(name="Lia",bio="Nova",location="Diamantina")
        assertEquals(AccountPage.EDIT_PROFILE,p.controller.saveAndroidProfileEdit(owner,fields){true}.page)
        val calls=p.calls.size;p.raw=session(token="silent-replacement")
        assertEquals(AccountPage.EDIT_PROFILE,p.controller.saveAndroidProfileEdit(owner,fields){true}.page)
        assertEquals(calls,p.calls.size);assertEquals(1,p.writes().size)
        assertEquals(AccountPage.LOGIN,p.controller.perform(AccountAction.LOGOUT,AccountFields()).page)
        p.getOverride=null;p.commit=true;p.patchStatus=200
        assertEquals(AccountPage.HOME,p.controller.perform(AccountAction.SUBMIT,AccountFields(email="fixture@example.com",password="fixturepass123")).page)
        assertEquals(AccountPage.EDIT_PROFILE,p.controller.perform(AccountAction.EDIT,AccountFields()).page)
        assertEquals(AccountPage.HOME,p.controller.saveAndroidProfileEdit(owner,AccountFields(name="Lia",bio="Nova",location="Turmalina")){true}.page)
        assertEquals(2,p.writes().size)
    }

}
