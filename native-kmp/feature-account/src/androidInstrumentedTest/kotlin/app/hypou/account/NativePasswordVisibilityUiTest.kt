package app.hypou.account

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.concurrent.ConcurrentLinkedQueue
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** Synthetic Compose-only credentials and memory vault. No real account, network, provider or persistence. */
class NativePasswordVisibilityUiTest {
    @get:Rule val ui=createAndroidComposeRule<ComponentActivity>()
    private val owner="11111111-1111-4111-8111-111111111111"
    private fun token()="""{"user":{"id":"$owner","email":"qa@example.invalid","identities":[]},"access_token":"fixture","refresh_token":"fixture-r","expires_at":9000}"""
    private class Port:AccountWire,AccountVault,AccountLifecycle {
        var raw:String?=null
        val replies=ConcurrentLinkedQueue<AccountReply>()
        val requests=ConcurrentLinkedQueue<AccountRequest>()
        override suspend fun send(request:AccountRequest):AccountReply{requests+=request;return checkNotNull(replies.poll())}
        override fun load()=raw
        override fun store(session:String?){raw=session}
        override fun nowEpochSeconds()=1000L
        override suspend fun devicePushToken():String?=null
        override suspend fun forgetDevicePushToken(){}
        override suspend fun clearPrivateData(previousUserId:String?){}
        val controller=AccountController(AccountService(this,this,this))
    }
    private fun mount(p:Port){ui.setContent{MaterialTheme{AccountScreen(controller=p.controller)}};ui.waitForIdle()}
    private fun field(tag:String)=ui.onNodeWithTag("account."+tag)
    private fun text(tag:String,value:String){field(tag).performScrollTo().performTextReplacement(value)}
    private fun click(label:String){ui.onNodeWithText(label).performScrollTo().performClick();ui.waitForIdle()}
    private fun submit(){field("submit").performScrollTo().assertIsEnabled().performClick();ui.waitForIdle()}
    private fun control(label:String)=ui.onNodeWithContentDescription(label,useUnmergedTree=true)
    private fun toggle(label:String){control(label).performScrollTo().assertIsEnabled().performClick();ui.waitForIdle()}
    private fun hidden(tag:String,controlName:String){
        assertTrue(field(tag).fetchSemanticsNode().config.contains(SemanticsProperties.Password))
        control("Mostrar "+controlName).assertExists()
    }
    private fun revealed(tag:String,controlName:String,value:String){
        val semantics=field(tag).fetchSemanticsNode().config
        assertFalse(semantics.contains(SemanticsProperties.Password))
        assertEquals(value,semantics[SemanticsProperties.EditableText].text)
        control("Ocultar "+controlName).assertExists()
    }
    @Test fun explicitRevealPreservesInputAndSubmitHidesEvenAfterFailure(){
        val p=Port();mount(p);text("email","qa@example.invalid");text("password","fixturepass123")
        hidden("password","senha");toggle("Mostrar senha");revealed("password","senha","fixturepass123")
        assertTrue(p.requests.isEmpty());assertNull(p.raw)
        toggle("Ocultar senha");hidden("password","senha")
        toggle("Mostrar senha");revealed("password","senha","fixturepass123")
        assertTrue(p.requests.isEmpty())
        p.replies+=AccountReply(401,"""{"error_code":"invalid_credentials"}""")
        submit();ui.onNodeWithText("E-mail, senha ou código inválido.").assertExists()
        hidden("password","senha")
        assertEquals(1,p.requests.size);assertNull(p.raw)
        val request=p.requests.single()
        assertEquals("fixturepass123",Json.parseToJsonElement(checkNotNull(request.payload)).jsonObject.getValue("password").jsonPrimitive.content)
        toggle("Mostrar senha");revealed("password","senha","fixturepass123")
        assertEquals(1,p.requests.size)
    }
    @Test fun recoveryFieldsRevealIndependentlyAndPageChangeHidesBoth(){
        val p=Port();mount(p);click("Esqueci a senha");text("email","qa@example.invalid")
        p.replies+=AccountReply(200,"{}");submit();text("otp","123456")
        p.replies+=AccountReply(200,token());submit();ui.onNodeWithText("Nova senha").assertExists()
        text("password","fixtureNew123");text("confirm","fixtureConfirm123")
        hidden("password","senha");hidden("confirm","confirmação de senha")
        val before=p.requests.size
        toggle("Mostrar senha");revealed("password","senha","fixtureNew123")
        hidden("confirm","confirmação de senha")
        toggle("Mostrar confirmação de senha");revealed("confirm","confirmação de senha","fixtureConfirm123")
        toggle("Ocultar senha");hidden("password","senha");revealed("confirm","confirmação de senha","fixtureConfirm123")
        assertEquals(before,p.requests.size);assertNull(p.raw)
        click("Voltar");ui.onNodeWithText("Entre no Hypou").assertExists()
        hidden("password","senha");assertEquals("",field("password").fetchSemanticsNode().config[SemanticsProperties.EditableText].text)
        ui.onNodeWithTag("account.confirm").assertDoesNotExist()
        assertEquals(before,p.requests.size);assertNull(p.raw)
    }
    @Test fun backgroundAndReplacedControllerNeverKeepRevealedPassword(){
        val a=Port();val b=Port();val current=mutableStateOf(a)
        ui.setContent{MaterialTheme{AccountScreen(controller=current.value.controller)}};ui.waitForIdle()
        text("password","fixturepass123");toggle("Mostrar senha");revealed("password","senha","fixturepass123")
        ui.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        ui.activityRule.scenario.moveToState(Lifecycle.State.RESUMED);ui.waitForIdle()
        hidden("password","senha")
        toggle("Mostrar senha");revealed("password","senha","fixturepass123")
        ui.runOnIdle{current.value=b};ui.waitForIdle()
        hidden("password","senha");assertEquals("",field("password").fetchSemanticsNode().config[SemanticsProperties.EditableText].text)
        assertTrue(a.requests.isEmpty());assertTrue(b.requests.isEmpty());assertNull(a.raw);assertNull(b.raw)
    }
}
