package app.hypou.account

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import java.util.concurrent.ConcurrentLinkedQueue
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** Device-only UI tests: real Compose forms + shared controller; no network, account or persisted secret. */
class NativeAccountFlowTest {
    @get:Rule val ui=createComposeRule()
    private val a="11111111-1111-4111-8111-111111111111";private val b="22222222-2222-4222-8222-222222222222"
    private fun token(id:String)="""{"user":{"id":"$id","email":"qa@example.invalid","identities":[]},"access_token":"fixture","refresh_token":"fixture-r","expires_at":9000}"""
    private fun profile(id:String,done:Boolean=true)="""[{"user_id":"$id","display_name":"QA","location":"","bio":"","onboarding_completed":$done}]"""
    private class F:AccountWire,AccountVault,AccountLifecycle {
        @Volatile var raw:String?=null;val responses=ConcurrentLinkedQueue<String>();val requests=ConcurrentLinkedQueue<AccountRequest>()
        override suspend fun send(request:AccountRequest):AccountReply {
            requests+=request;val body=checkNotNull(responses.poll())
            if(request.path=="auth/v1/logout"){check(body.isEmpty());return AccountReply(204,body)}
            if(request.path=="rest/v1/profiles" && request.method=="PATCH"){
                val payload=kotlinx.serialization.json.Json.parseToJsonElement(checkNotNull(request.payload)) as kotlinx.serialization.json.JsonObject
                if("display_name" in payload){
                    check(payload.keys==setOf("display_name","bio") && request.query["onboarding_completed"]=="eq.false" &&
                        request.query.keys==setOf("user_id","onboarding_completed","select") && request.prefer=="return=representation")
                }
            }
            return AccountReply(200,body)
        }
        override fun load()=raw;override fun store(session:String?){raw=session};override fun nowEpochSeconds()=1000L
        override suspend fun devicePushToken():String?=null;override suspend fun forgetDevicePushToken(){};override suspend fun clearPrivateData(previousUserId:String?){}
        val svc=AccountService(this,this,this);val controller=AccountController(svc)
    }
    private fun start(f:F,observe:(String?)->Unit={}){ui.setContent{MaterialTheme {AccountScreen(controller=f.controller,onIdentityChanged=observe)}};ui.waitForIdle()}
    private fun text(tag:String, value:String){ui.onNodeWithTag("account."+tag).performScrollTo().performTextInput(value)}
    private fun click(label:String){ui.onNodeWithText(label).performScrollTo().performClick();ui.waitForIdle()}
    private fun submit(){ui.onNodeWithTag("account.submit").performScrollTo().assertIsEnabled().performClick();ui.waitForIdle()}
    @Test fun loginAndLogoutEraseCredentialsAndProfile(){
        val f=F();start(f);text("email","qa@example.invalid");text("password","fixturepass123")
        f.responses+=token(a);f.responses+=profile(a);submit();ui.onNodeWithText("Minha conta").assertExists()
        f.responses+="";click("Sair");ui.onNodeWithText("Entre no Hypou").assertExists();ui.onNodeWithText("QA").assertDoesNotExist()
        assertEquals("",ui.onNodeWithTag("account.password").fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.EditableText].text);assertNull(f.raw)
    }
    @Test fun recoveryRequiresOtpThenConfirmedPasswordBeforeShowingProfile(){
        val f=F();start(f);click("Esqueci a senha");text("email","qa@example.invalid");f.responses+="{}";submit()
        text("otp","123456");f.responses+=token(a);submit();ui.onNodeWithText("Nova senha").assertExists();assertNull(f.raw)
        text("password","newfixture123");text("confirm","newfixture123");f.responses+="""{"id":"$a"}""";f.responses+=profile(a)
        submit();ui.onNodeWithText("Minha conta").assertExists();assertNotNull(f.raw)
    }
    @Test fun staleEditorAfterIdentitySwitchCannotMutateNewAccount(){
        val f=F();f.raw=token(a);f.responses+=profile(a);start(f);click("Editar perfil")
        f.responses+=token(b);runBlocking {f.svc.login("b@example.invalid","fixture")};val count=f.requests.size
        ui.onNodeWithTag("account.name").performTextReplacement("Outro");submit()
        ui.onNodeWithText("Entre no Hypou").assertExists();assertEquals(count,f.requests.size);assertEquals(b,runBlocking{f.svc.restore()?.userId})
    }

    @Test fun recoveryOtpRequiresSixDigitsAndExplicitSubmit(){
        val f=F();start(f);click("Esqueci a senha");text("email","qa@example.invalid");f.responses+="{}";submit()
        val requests=f.requests.size
        val otp=ui.onNodeWithTag("account.otp")
        val confirm=ui.onNodeWithTag("account.submit")
        listOf("12345","1234567","12a456").forEach { input ->
            otp.performTextReplacement(input);confirm.assertIsNotEnabled()
        }
        otp.performTextReplacement("123-456");confirm.assertIsEnabled()
        assertEquals(requests,f.requests.size);assertNull(f.raw)
        f.responses+=token(a);submit()
        ui.onNodeWithText("Nova senha").assertExists()
        assertEquals(requests+1,f.requests.size);assertNull(f.raw)
    }
    @Test fun sameOwnerOnboardingNotifiesHostOnlyAfterFreshProfile(){
        val f=F();f.raw=token(a);f.responses+=profile(a,false)
        val seen=mutableListOf<String?>();start(f){seen.add(it)}
        ui.onNodeWithText("Seu perfil").assertExists()
        assertEquals(listOf<String?>(null),seen)
        f.responses+=profile(a,false);submit()
        ui.onNodeWithText("Seus interesses").assertExists()
        assertEquals(listOf<String?>(null),seen)
        ui.onNodeWithTag("account.interest.Livros").performScrollTo().performClick()
        f.responses+="null";f.responses+=profile(a);f.responses+=profile(a)
        submit();ui.onNodeWithText("Minha conta").assertExists()
        assertEquals(listOf(null,a),seen)
        assertEquals(listOf("GET","PATCH","POST","PATCH","GET"),f.requests.map{it.method})
        assertTrue(f.responses.isEmpty())
    }
    @Test fun offlinePreviewCanBrowseWithoutCollectingCredentials(){
        ui.setContent{MaterialTheme {AccountScreen()}}
        ui.onNodeWithTag("account.preview").assertExists()
        ui.onNodeWithTag("account.email").assertIsNotEnabled()
        ui.onNodeWithTag("account.password").assertIsNotEnabled()
        click("Criar conta");ui.onNodeWithText("Crie sua conta").assertExists()
        ui.onNodeWithTag("account.submit").assertIsNotEnabled()
        click("Voltar");click("Esqueci a senha")
        ui.onNodeWithText("Recupere o acesso").assertExists()
        ui.onNodeWithTag("account.email").assertIsNotEnabled()
        ui.onNodeWithTag("account.submit").assertIsNotEnabled()
    }

    @Test fun googleExplicitChoiceOnlyExchangesOnceAndRequiresActualProfile(){
        val f=F();var choices=0
        val flow=object:AndroidSocialFlow {
            override fun supports(provider:SocialProvider)=provider==SocialProvider.GOOGLE
            override suspend fun authorize(provider:SocialProvider):AndroidSocialReceipt {
                check(provider==SocialProvider.GOOGLE);choices++
                return AndroidSocialReceipt("fixture-id","fixture-raw-nonce",null,null)
            }
        }
        ui.setContent{MaterialTheme {AccountScreen(controller=f.controller,social=flow)}}
        ui.waitForIdle()
        assertEquals(0,choices);assertTrue(f.requests.isEmpty())
        f.responses+=token(a);f.responses+=profile(a)
        click("Continuar com Google")
        ui.onNodeWithText("Minha conta").assertExists()
        assertEquals(1,choices)
        assertEquals(listOf("POST","GET"),f.requests.map{it.method})
        val q=f.requests.first()
        assertEquals(mapOf("grant_type" to "id_token"),q.query)
        val payload=kotlinx.serialization.json.Json.parseToJsonElement(checkNotNull(q.payload)) as kotlinx.serialization.json.JsonObject
        assertEquals(kotlinx.serialization.json.JsonPrimitive("fixture-raw-nonce"),payload["nonce"])
        assertEquals(kotlinx.serialization.json.JsonPrimitive("google"),payload["provider"])
    }
    @Test fun appleBrowserLaunchWaitsForCallbackWithoutAuthenticating(){
        val f=F();var opens=0
        val browser=object:AndroidBrowserSocialFlow {
            override fun supports(provider:SocialProvider)=provider==SocialProvider.APPLE
            override suspend fun open(provider:SocialProvider){check(provider==SocialProvider.APPLE);opens++}
        }
        ui.setContent{MaterialTheme {AccountScreen(controller=f.controller,browser=browser)}}
        ui.waitForIdle()
        assertEquals(0,opens);click("Continuar com Apple")
        ui.onNodeWithText("Conclua a autorização no navegador e retorne ao Hypou.").assertExists()
        ui.onNodeWithText("Minha conta").assertDoesNotExist()
        assertEquals(1,opens);assertNull(f.raw);assertTrue(f.requests.isEmpty())
    }

    @Test fun guestRegistrationShortcutOnlyAfterAnonymousRestore(){
        val f=F();val owners=mutableListOf<String?>()
        ui.setContent{MaterialTheme {AccountScreen(controller=f.controller,initialEntry=AccountEntry.REGISTER,onGuestAuthOwner={owners.add(it)})}}
        ui.onNodeWithText("Crie sua conta").assertExists()
        assertTrue(f.requests.isEmpty());assertNull(f.raw);assertEquals(listOf<String?>(null),owners)
        click("Voltar");ui.onNodeWithText("Entre no Hypou").assertExists()
        assertTrue(f.requests.isEmpty())
    }
    @Test fun guestEntryPreservesVerifiedIncompleteOwnerAndLogoutCancelsContinuation(){
        val f=F();f.raw=token(a);f.responses+=profile(a,false)
        val events=mutableListOf<String>()
        ui.setContent{MaterialTheme {AccountScreen(controller=f.controller,initialEntry=AccountEntry.REGISTER,
            onGuestAuthOwner={events.add("owner:"+it)},onIdentityChanged={events.add("ready:"+it)},
            onGuestAuthCancelled={events.add("cancel")})}}
        ui.onNodeWithText("Seu perfil").assertExists()
        ui.runOnIdle{assertEquals(listOf("owner:"+a,"ready:null"),events)}
        f.responses+="";click("Sair")
        ui.onNodeWithText("Entre no Hypou").assertExists();assertNull(f.raw)
        ui.runOnIdle{assertEquals(listOf("owner:"+a,"ready:null","cancel","owner:null"),events)}
    }
}
