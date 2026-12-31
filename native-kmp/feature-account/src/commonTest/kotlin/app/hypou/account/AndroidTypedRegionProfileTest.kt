package app.hypou.account

import kotlinx.coroutines.*
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.*
import kotlin.test.*

/** Only local synthetic region/provider/owner data. No real geocoder or project. */
class AndroidTypedRegionProfileTest {
    private companion object{
        const val owner="00000000-0000-4000-8000-000000000001"
        const val foreign="00000000-0000-4000-8000-000000000002"
        fun session(id:String=owner,access:String="fixture-access",expiry:Long=9000)=
            """{"access_token":"$access","refresh_token":"fixture-refresh","expires_at":$expiry,"user":{"id":"$id","identities":[{"provider":"email"}]}}"""
        fun feature(name:String="Bairro Sintético",city:String="Cidade Exemplo",state:String="MG",
                    key:String="place",kind:String="neighbourhood",country:String="BR",lat:String="-17.9551",lng:String="-42.944"):String{
            return """{"properties":{"countrycode":"$country","osm_key":"$key","osm_value":"$kind","name":"$name","city":"$city","state":"$state"},"geometry":{"type":"Point","coordinates":[$lng,$lat]}}"""
        }
        fun raw(vararg items:String)="{\"features\":["+items.joinToString(",")+"]}"
        fun region()=AndroidRegionSuggestions.decode(raw(feature())).single()
    }
    private class Port(var established:Boolean=true,var exists:Boolean=true):AccountWire,AccountVault,AccountLifecycle {
        var raw:String?=session()
        var label="Cidade anterior, MG";var name="Nome";var bio="Bio";var lat:JsonElement=JsonPrimitive(-10.0);var lng:JsonElement=JsonPrimitive(-40.0)
        var responseOverride:String?=null;var getOverride:String?=null;var writeStatus:Int?=null;var commit=true
        var afterWrite:(()->Unit)?=null;var refresh:suspend ()->AccountReply={error("unexpected refresh")}
        val calls=mutableListOf<AccountRequest>()
        val service=AccountService(this,this,this);val controller=AccountController(service)
        override fun load()=raw;override fun store(session:String?){raw=session};override fun nowEpochSeconds()=1000L
        override suspend fun clearPrivateData(previousUserId:String?){}
        override suspend fun devicePushToken():String?=null
        override suspend fun forgetDevicePushToken(){}
        fun row(coords:Boolean=true,id:String=owner):String=if(!exists)"[]" else buildJsonArray{add(buildJsonObject{
            put("user_id",id);put("display_name",name);put("location",label);put("bio",bio);put("onboarding_completed",established)
            if(coords){put("latitude",lat);put("longitude",lng)}
        })}.toString()
        override suspend fun send(request:AccountRequest):AccountReply{
            calls+=request
            if(request.path=="auth/v1/token"){check(request.query==mapOf("grant_type" to "refresh_token"));return refresh()}
            check(request.path=="rest/v1/profiles" && request.bearer=="fixture-access")
            val coords=request.query["select"]?.contains("latitude")==true
            if(request.method=="GET"){
                check(request.query["user_id"]=="eq.$owner")
                if(request.query["onboarding_completed"]?.let{it!="eq.$established"}==true)return AccountReply(200,"[]")
                return AccountReply(200,getOverride ?:row(coords))
            }
            val body=Json.parseToJsonElement(checkNotNull(request.payload)).jsonObject
            if(request.method=="POST"){
                check(coords && request.query.keys==setOf("select") && request.prefer=="return=representation")
                check(body["user_id"]==JsonPrimitive(owner))
                if(exists)return AccountReply(409,"{}")
            }else if(request.method=="PATCH"){
                check(request.query["user_id"]=="eq.$owner")
                check(request.query.keys==setOf("user_id","onboarding_completed","select") && request.prefer=="return=representation")
                check("user_id" !in body)
                if(!exists || request.query["onboarding_completed"]!="eq.$established")return AccountReply(200,"[]")
            }else error("unexpected manual profile route")
            if(commit){
                exists=true;name=body.getValue("display_name").jsonPrimitive.content;bio=body.getValue("bio").jsonPrimitive.content
                body["location"]?.let{label=it.jsonPrimitive.content}
                body["latitude"]?.let{lat=it};body["longitude"]?.let{lng=it}
            }
            afterWrite?.invoke()
            return AccountReply(writeStatus ?:if(request.method=="POST" && coords)201 else 200,responseOverride ?:row(coords))
        }
        suspend fun open(){
            assertEquals(if(established)AccountPage.HOME else AccountPage.EDIT_PROFILE,controller.perform(AccountAction.RESTORE,AccountFields()).page)
            if(established)assertEquals(AccountPage.EDIT_PROFILE,controller.perform(AccountAction.EDIT,AccountFields()).page)
        }
        fun writes()=calls.filter{it.path=="rest/v1/profiles"&&it.method!="GET"}
        fun body()=Json.parseToJsonElement(checkNotNull(writes().single().payload)).jsonObject
        suspend fun select(r:AndroidApproximateRegion=region(),live:()->Boolean={true}):AccountSnapshot{
            val fields=AccountFields(name="Nome",bio="Bio nova",location=r.label)
            return if(established)controller.saveAndroidRegionProfileEdit(owner,fields,r,live)
                else controller.saveAndroidInitialProfile(owner,fields,r,live)
        }
    }
    @Test fun brazilCityNeighborhoodOnlyRoundedBeforeRetainingAndDeduplicated(){
        val result=AndroidRegionSuggestions.decode(raw(feature(),feature(lat="-17.956",lng="-42.943"),
            feature(name="Cidade Exemplo",kind="city"),feature(name="POI",key="shop"),feature(key="highway"),
            feature(country="AR"),feature(kind="house"),feature(lat="90.1"),feature(lng="\"-42.9\"")))
        assertEquals(listOf("Bairro Sintético, Cidade Exemplo, MG","Cidade Exemplo, MG"),result.map{it.label})
        assertEquals(-18.0,result[0].latitude);assertEquals(-42.9,result[0].longitude)
        assertEquals(-180,result[1].latitudeTenths)
        assertEquals(-17.9,AndroidApproximateRegion.fromFeature("Cidade",-17.95,-42.95)?.latitude)
        assertEquals(-42.9,AndroidApproximateRegion.fromFeature("Cidade",-17.95,-42.95)?.longitude)
        assertNull(AndroidApproximateRegion.fromFeature("Cidade",Double.NaN,0.0))
    }
    @Test fun malformedExcessiveDuplicateEscapedKeysNeverBecomeSuggestions(){
        val item=feature()
        val invalid=listOf("","{}","[]",raw(item).replace("\"countrycode\":\"BR\"","\"countrycode\":\"AR\",\"countrycode\":\"BR\""),
            raw(item).replace("\"countrycode\":\"BR\"","\"countrycode\":\"BR\",\"countrycod\\u0065\":\"BR\""),
            raw(item).replace("\"coordinates\":[","\"coordinates\":[0,0],\"coordinates\":["),
            raw(*Array(16){item}),raw(item)+"x",raw(item).replace("\"Point\"","\"LineString\""),"[".repeat(9)+"]".repeat(9),
            raw(item).replace("Bairro Sintético","X".repeat(101)),raw(item).replace("Bairro Sintético","bad\\u0001"),
            raw(item)+" ".repeat(32768))
        for((i,value) in invalid.withIndex())assertTrue(AndroidRegionSuggestions.decode(value).isEmpty(),"case $i")
    }
    @Test fun suggestionsCappedAndQueryGenerationCannotRearm(){
        val r=AndroidRegionSuggestions.decode(raw(*Array(15){feature(name="Região "+it)}))
        assertEquals(10,r.size)
        val f=AndroidRegionQueryFence();val a=f.advance();val b=f.advance()
        assertFalse(f.current(a));assertTrue(f.current(b));f.retire();assertFalse(f.current(b));assertFalse(f.current(f.advance()))
    }
    @Test fun establishedTypedSelectionSavesOnlyExactApproximatePair()=runTest{
        val p=Port();p.open();val result=p.select()
        assertEquals(AccountPage.HOME,result.page);assertEquals(region().label,result.profile?.location)
        assertEquals(setOf("display_name","bio","location","latitude","longitude"),p.body().keys)
        assertEquals(JsonPrimitive(-18.0),p.body()["latitude"]);assertEquals(JsonPrimitive(-42.9),p.body()["longitude"])
        assertEquals("PATCH",p.writes().single().method)
    }
    @Test fun initialExistingUsesFalseScopedPatchAndNewUsesPlainInsertNeverMerge()=runTest{
        for(exists in listOf(true,false)){
            val p=Port(established=false,exists=exists);p.open()
            val result=p.select()
            assertEquals(AccountPage.INTERESTS,result.page);assertFalse(checkNotNull(result.profile).onboarded)
            val req=p.writes().single();assertEquals(if(exists)"PATCH" else "POST",req.method)
            assertEquals(if(exists)null else JsonPrimitive(owner),p.body()["user_id"])
            assertEquals("return=representation",req.prefer)
            assertEquals(JsonPrimitive(-18.0),p.body()["latitude"]);assertEquals(JsonPrimitive(-42.9),p.body()["longitude"])
        }
    }
    @Test fun changedManualIncompleteLocationClearsBothAndUnchangedOmitsExistingPair()=runTest{
        val changed=Port(false);changed.open()
        val result=changed.controller.saveAndroidInitialProfile(owner,AccountFields(name="Nome",bio="Bio",location="Outra cidade"),null){true}
        assertEquals(AccountPage.INTERESTS,result.page);assertEquals(JsonNull,changed.body()["latitude"]);assertEquals(JsonNull,changed.body()["longitude"])
        assertEquals("PATCH",changed.writes().single().method)
        val same=Port(false);same.open()
        val unchanged=same.controller.saveAndroidInitialProfile(owner,AccountFields(name="Nome",bio="Bio",location=same.label),null){true}
        assertEquals(AccountPage.INTERESTS,unchanged.page);assertEquals("PATCH",same.writes().single().method)
        assertEquals(setOf("display_name","bio"),same.body().keys)
        assertEquals(JsonPrimitive(-10.0),same.lat)
    }
    @Test fun manualInitialKnownAbsentPlainInsertAndStaleEstablishedProfileNeverOverwritten()=runTest{
        val new=Port(established=false,exists=false);new.open()
        val fields=AccountFields(name="Nome",bio="Bio nova",location="Cidade")
        assertEquals(AccountPage.INTERESTS,new.controller.saveAndroidInitialProfile(owner,fields,null){true}.page)
        assertEquals("POST",new.writes().single().method);assertEquals(mapOf("select" to "user_id,display_name,location,bio,onboarding_completed,latitude,longitude"),new.writes().single().query)
        assertEquals(JsonPrimitive(owner),new.body()["user_id"]);assertEquals(JsonNull,new.body()["latitude"]);assertEquals(JsonNull,new.body()["longitude"])
        for(initiallyExists in listOf(true,false)){
            val stale=Port(established=false,exists=initiallyExists);stale.open()
            // Another client completes the account after the local snapshot.
            stale.established=true;stale.exists=true
            val oldLabel=stale.label;val oldBio=stale.bio
            val denied=stale.controller.saveAndroidInitialProfile(owner,fields,null){true}
            assertEquals(AccountPage.EDIT_PROFILE,denied.page)
            assertEquals(oldLabel,stale.label);assertEquals(oldBio,stale.bio)
            assertEquals(1,stale.writes().size)
            val req=stale.writes().single()
            assertEquals(if(initiallyExists)"PATCH" else "POST",req.method)
            assertEquals("return=representation",req.prefer)
            if(initiallyExists)assertEquals("eq.false",req.query["onboarding_completed"])
            else assertFalse("on_conflict" in req.query)
        }
    }
    @Test fun malformedForeignExactCoordinatesOrCompletedOnboardingReceiptNeverAdmitted()=runTest{
        for(kind in 0..5){
            val p=Port(false);p.open();p.commit=false
            val r=region();p.label=r.label;p.bio="Bio nova";p.lat=JsonPrimitive(r.latitude);p.lng=JsonPrimitive(r.longitude)
            val valid=p.row()
            val bad=when(kind){
                0->valid.replace(owner,foreign)
                1->valid.replace("\"latitude\":-18.0","\"latitude\":-17.9551")
                2->valid.replace("\"longitude\":-42.9","\"longitude\":\"-42.9\"")
                3->valid.replace("\"longitude\":-42.9","\"longitude\":-42.9,\"longitud\\u0065\":-42.9")
                4->valid.replace("\"onboarding_completed\":false","\"onboarding_completed\":true")
                else->valid.replace(",\"longitude\":-42.9","")
            }
            p.responseOverride=bad;p.getOverride=bad
            assertEquals(AccountPage.EDIT_PROFILE,p.select().page,"kind $kind")
            assertEquals(1,p.writes().size)
        }
    }
    @Test fun lostReceiptSameIntentOnlyReadbackAndManualOrChangedSelectionCannotSupersede()=runTest{
        val p=Port(false);p.open();p.writeStatus=503;p.commit=false;p.getOverride="[]"
        val selected=region();assertEquals(AccountPage.EDIT_PROFILE,p.select(selected).page)
        val calls=p.calls.size
        assertEquals(AccountPage.EDIT_PROFILE,p.controller.saveAndroidInitialProfile(owner,AccountFields(name="Nome",bio="Bio nova",location="Manual"),null){true}.page)
        assertEquals(AccountPage.EDIT_PROFILE,p.select(AndroidApproximateRegion.fromFeature("Outra",1.0,2.0)!!).page)
        assertEquals(calls,p.calls.size)
        assertEquals(AccountPage.EDIT_PROFILE,p.select(selected).page);assertEquals(1,p.writes().size)
        p.getOverride=null;p.label=selected.label;p.bio="Bio nova";p.lat=JsonPrimitive(selected.latitude);p.lng=JsonPrimitive(selected.longitude)
        assertEquals(AccountPage.INTERESTS,p.select(selected).page);assertEquals(1,p.writes().size)
        assertEquals("GET",p.calls.last().method);assertEquals("2",p.calls.last().query["limit"])
    }
    @Test fun retiredRouteOrReplacementCannotDispatchOrPublishTypedWrite()=runTest{
        val p=Port();p.open()
        assertEquals(AccountPage.EDIT_PROFILE,p.select(live={false}).page);assertTrue(p.writes().isEmpty())
        var live=true;p.afterWrite={live=false}
        assertEquals(AccountPage.EDIT_PROFILE,p.select(live={live}).page);assertEquals(1,p.writes().size)
        val other=Port();other.open();other.afterWrite={other.raw=session(foreign,"replacement")}
        assertNotEquals(AccountPage.HOME,other.select().page);assertEquals(1,other.writes().size)
    }
    @Test fun retiredRefreshCannotMutateVaultOrDispatchTypedProfile()=runTest{
        val p=Port();p.open();p.raw=session(expiry=1010);val exact=p.raw
        val entered=CompletableDeferred<Unit>();val resume=CompletableDeferred<Unit>();var live=true
        p.refresh={entered.complete(Unit);resume.await();AccountReply(200,session(access="refreshed"))}
        val pending=async{p.select(live={live})};entered.await();live=false;resume.complete(Unit)
        assertEquals(AccountPage.EDIT_PROFILE,pending.await().page)
        assertEquals(exact,p.raw);assertTrue(p.writes().isEmpty())
    }
}
