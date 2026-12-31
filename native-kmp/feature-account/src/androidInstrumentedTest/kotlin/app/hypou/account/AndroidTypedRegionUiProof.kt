package app.hypou.account

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import androidx.test.platform.app.InstrumentationRegistry
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** Actual account Compose routes; injected synthetic-only search and AccountWire. */
class AndroidTypedRegionUiProof {
    @get:Rule val ui=createAndroidComposeRule<ComponentActivity>()
    private companion object{
        const val owner="00000000-0000-4000-8000-000000000001"
        const val session="""{"access_token":"fixture-access","refresh_token":"fixture-refresh","expires_at":9000,"user":{"id":"00000000-0000-4000-8000-000000000001","identities":[{"provider":"email"}]}}"""
        const val resultLabel="Bairro Sintético, Cidade Exemplo, MG"
        const val suggestions="""{"features":[{"properties":{"countrycode":"BR","osm_key":"place","osm_value":"neighbourhood","name":"Bairro Sintético","city":"Cidade Exemplo","state":"MG"},"geometry":{"type":"Point","coordinates":[-42.944,-17.9551]}}]}"""
    }
    private class Fixture(val established:Boolean=true,var exists:Boolean=true):AccountVault,AccountLifecycle,AccountWire {
        @Volatile var raw:String?=session;val calls=ConcurrentLinkedQueue<AccountRequest>()
        var name="Nome";var bio="Bio";var label="Cidade anterior";var latitude:JsonElement=JsonPrimitive(-10.0);var longitude:JsonElement=JsonPrimitive(-40.0)
        val controller=AccountController(AccountService(this,this,this))
        override fun load()=raw
        override fun store(session:String?){raw=session}
        override fun nowEpochSeconds()=1000L
        override suspend fun clearPrivateData(previousUserId:String?){}
        override suspend fun devicePushToken():String?=null
        override suspend fun forgetDevicePushToken(){}
        private fun row(coords:Boolean)=if(!exists)"[]" else buildJsonArray{add(buildJsonObject{
            put("user_id",owner);put("display_name",name);put("bio",bio);put("location",label);put("onboarding_completed",established)
            if(coords){put("latitude",latitude);put("longitude",longitude)}
        })}.toString()
        override suspend fun send(request:AccountRequest):AccountReply{
            calls+=request;check(request.path=="rest/v1/profiles" && request.bearer=="fixture-access")
            val coords=request.query["select"]?.contains("latitude")==true
            if(request.method=="GET"){check(request.query["user_id"]=="eq.$owner");return AccountReply(200,row(coords))}
            val body=Json.parseToJsonElement(checkNotNull(request.payload)).jsonObject
            if(request.method=="PATCH"){
                check(exists && request.query["user_id"]=="eq.$owner" && request.query["onboarding_completed"]=="eq.$established")
                check(request.prefer=="return=representation")
            }else{
                check(request.method=="POST" && !exists && request.query.keys==setOf("select") && request.prefer=="return=representation")
                check(body["user_id"]==JsonPrimitive(owner))
            }
            name=body.getValue("display_name").jsonPrimitive.content;bio=body.getValue("bio").jsonPrimitive.content
            body["location"]?.let{label=it.jsonPrimitive.content};body["latitude"]?.let{latitude=it};body["longitude"]?.let{longitude=it}
            exists=true
            return AccountReply(if(request.method=="POST")201 else 200,row(coords))
        }
        fun writes()=calls.filter{it.method!="GET"}
        fun body()=Json.parseToJsonElement(checkNotNull(writes().single().payload)).jsonObject
    }
    private class Lookup(private val held:Boolean=false):AndroidRegionLookupPort{
        val requests=AtomicInteger();val started=CompletableDeferred<Unit>();val retired=CompletableDeferred<Unit>()
        val release=CompletableDeferred<Unit>()
        override suspend fun searchCityOrNeighborhood(query:String):String{
            check(query=="Bairro");check(requests.incrementAndGet()==1);started.complete(Unit)
            if(held){
                // A deliberately uncooperative synthetic provider returns an
                // old result after cancellation. UI must still discard it.
                try{release.await()}catch(_:CancellationException){retired.complete(Unit)}
            }
            return suggestions
        }
    }
    private fun mount(f:Fixture,lookup:Lookup?){
        ui.setContent{
            MaterialTheme{
                CompositionLocalProvider(LocalAndroidRegionLookup provides lookup){
                    AccountScreen(controller=f.controller,onAndroidProfileEditCurrent={true})
                }
            }
        }
        ui.waitForIdle()
        if(f.established){ui.onNodeWithText("Editar perfil").performScrollTo().performClick();ui.waitForIdle()}
        ui.onNodeWithText("Seu perfil").assertExists()
    }
    private fun type(query:String){ui.onNodeWithTag("account.region.text").performScrollTo().performTextReplacement(query)}
    private fun select(lookup:Lookup){
        type("Bairro");assertEquals(0,lookup.requests.get())
        ui.onNodeWithTag("account.region.search").performScrollTo().performClick()
        ui.waitUntil(5000){ui.onAllNodesWithText(resultLabel).fetchSemanticsNodes().isNotEmpty()}
        ui.onNodeWithText(resultLabel).performScrollTo().performClick()
        ui.onNodeWithTag("account.region.selected").performScrollTo().assertExists()
        assertEquals(1,lookup.requests.get())
    }
    private fun submit(){ui.onNodeWithTag("account.submit").performScrollTo().assertIsEnabled().performClick();ui.waitForIdle()}
    @Test fun providerOffManualProfileHasNoSearchAndClearsChangedPair(){
        val f=Fixture();mount(f,null)
        ui.onNodeWithTag("account.region.search").assertDoesNotExist()
        type("Outra cidade");submit()
        ui.onNodeWithText("Minha conta").assertExists()
        assertEquals(JsonNull,f.body()["latitude"]);assertEquals(JsonNull,f.body()["longitude"])
        assertEquals(1,f.writes().size)
    }
    @Test fun establishedUserExplicitSearchAndSelectionOnlyWritesRoundedPair(){
        val f=Fixture();val lookup=Lookup();mount(f,lookup)
        select(lookup);assertTrue(f.writes().isEmpty());submit()
        ui.onNodeWithText("Minha conta").assertExists()
        assertEquals(resultLabel,f.label);assertEquals(JsonPrimitive(-18.0),f.body()["latitude"])
        assertEquals(JsonPrimitive(-42.9),f.body()["longitude"])
        assertEquals("PATCH",f.writes().single().method);assertEquals(1,lookup.requests.get())
    }
    @Test fun newOnboardingSelectionUsesPlainInsertAndMovesToInterests(){
        val f=Fixture(established=false,exists=false);val lookup=Lookup();mount(f,lookup)
        ui.onNodeWithTag("account.name").performScrollTo().performTextReplacement("Nome")
        select(lookup);submit()
        ui.onNodeWithText("Seus interesses").assertExists()
        assertEquals("POST",f.writes().single().method)
        assertEquals("return=representation",f.writes().single().prefer)
        assertEquals(JsonPrimitive(-18.0),f.body()["latitude"]);assertEquals(JsonPrimitive(-42.9),f.body()["longitude"])
    }
    @Test fun editingManualTextAfterSuggestionRetiresCoordinatesBeforeSave(){
        val f=Fixture();val lookup=Lookup();mount(f,lookup);select(lookup)
        type("Outra região");ui.onNodeWithTag("account.region.selected").assertDoesNotExist();submit()
        ui.onNodeWithText("Minha conta").assertExists()
        assertEquals("Outra região",f.label)
        assertEquals(JsonNull,f.body()["latitude"]);assertEquals(JsonNull,f.body()["longitude"])
        assertEquals(1,lookup.requests.get())
    }
    @Test fun oldSearchCannotPopulateAfterPauseResumeOrDispatchProfileWrite(){
        val f=Fixture();val lookup=Lookup(held=true);mount(f,lookup)
        try{
            type("Bairro");ui.onNodeWithTag("account.region.search").performScrollTo().performClick()
            runBlocking{withTimeout(5000){lookup.started.await()}}
            ui.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
            ui.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
            runBlocking{withTimeout(5000){lookup.retired.await()}}
            lookup.release.complete(Unit)
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();ui.waitForIdle()
            ui.onNodeWithText(resultLabel).assertDoesNotExist()
            ui.onNodeWithTag("account.region.selected").assertDoesNotExist()
            assertTrue(f.writes().isEmpty());assertEquals(1,lookup.requests.get())
        }finally{lookup.release.complete(Unit);ui.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)}
    }
    @Test fun replacingLookupPortRetiresOldResultAndDoesNotCallNewPortWithoutTap(){
        val f=Fixture();val old=Lookup(held=true);val next=Lookup()
        val selectedPort=mutableStateOf<Lookup?>(old)
        ui.setContent{MaterialTheme{CompositionLocalProvider(LocalAndroidRegionLookup provides selectedPort.value){
            AccountScreen(controller=f.controller,onAndroidProfileEditCurrent={true})
        }}}
        ui.waitForIdle();ui.onNodeWithText("Editar perfil").performScrollTo().performClick();ui.waitForIdle()
        try{
            type("Bairro");ui.onNodeWithTag("account.region.search").performScrollTo().performClick()
            ui.waitUntil(5000){old.started.isCompleted}
            ui.runOnIdle{selectedPort.value=next}
            // Drive Compose's recomposition/frame until the exact old port
            // cancellation witness arrives; blocking the test thread alone
            // does not advance the Compose test clock.
            ui.waitUntil(5000){old.retired.isCompleted}
            old.release.complete(Unit);InstrumentationRegistry.getInstrumentation().waitForIdleSync();ui.waitForIdle()
            ui.onNodeWithText(resultLabel).assertDoesNotExist()
            ui.onNodeWithTag("account.region.selected").assertDoesNotExist()
            assertEquals(0,next.requests.get());assertTrue(f.writes().isEmpty())
        }finally{old.release.complete(Unit)}
    }

}
