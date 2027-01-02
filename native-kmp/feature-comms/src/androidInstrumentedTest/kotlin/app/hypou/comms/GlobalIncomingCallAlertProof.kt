package app.hypou.comms

import app.hypou.shared.*
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Synthetic owner-level UI, deliberately outside a conversation. No actual
 * SDK/provider/network, ringtone or native OS call notification. */
@RunWith(AndroidJUnit4::class)
class GlobalIncomingCallAlertProof {
    @get:Rule val ui=createComposeRule()
    private val owner="11111111-1111-4111-8111-111111111111"
    private val caller="22222222-2222-4222-8222-222222222222"
    private val thread="33333333-3333-4333-8333-333333333333"
    private val id="44444444-4444-4444-8444-444444444444"
    private val json="""[{"id":"$id","conversation_id":"$thread","caller_id":"$caller","callee_id":"$owner","kind":"audio","status":"ringing"}]"""
    private fun controller(calls:MutableList<ApiRequest>,foreground:()->Boolean,enabled:()->Boolean={true}):GlobalIncomingCallAlertController {
        val wire=ApiTransport{r->calls+=r;ApiResponse(200,json)}
        val canonical=CallSignaling(owner,wire,"wss://fixture.example.invalid",{},{error("No media or terms")})
        return GlobalIncomingCallAlertController(GlobalIncomingCallRead(owner,wire,{},canonical::fetch),{true},foreground,enabled)
    }
    private fun alert()=ui.onNodeWithTag("incoming.global.alert")
    private fun waitAlert(){ui.waitUntil(6000){ui.onAllNodesWithTag("incoming.global.alert").fetchSemanticsNodes().isNotEmpty()};alert().assertIsDisplayed()}
    @Test fun incomingAlertOutsideChatSurvivesTabChangeAndOnlyExplicitInspectReleasesThread(){
        val calls=mutableListOf<ApiRequest>();val inspected=mutableListOf<String>();var tab by mutableStateOf("Explorar")
        val controller=controller(calls,{true})
        ui.setContent{
            Column{
                Text(tab)
                GlobalIncomingCallAlert(controller,true,true,0,onInspectConversation={inspected+=it})
            }
        }
        waitAlert();ui.onNodeWithText("Explorar").assertIsDisplayed()
        ui.runOnIdle{tab="Trocas"}
        ui.onNodeWithText("Trocas").assertIsDisplayed();alert().assertIsDisplayed()
        ui.runOnIdle{assertTrue(inspected.isEmpty());assertEquals(2,calls.size)}
        ui.onNodeWithText("Abrir conversa").performClick()
        alert().assertDoesNotExist()
        ui.runOnIdle{assertEquals(listOf(thread),inspected);assertTrue(calls.all{it.method=="GET"});assertEquals(2,calls.size)}
    }
    @Test fun disabledOrBackgroundAlertNeverReadsAndDismissDoesNotDecline(){
        val calls=mutableListOf<ApiRequest>();var enabled by mutableStateOf(false);var foreground by mutableStateOf(true)
        var revision by mutableLongStateOf(0);val controller=controller(calls,{foreground},{enabled})
        ui.setContent{GlobalIncomingCallAlert(controller,enabled,foreground,revision,onInspectConversation={error("Unexpected inspect")})}
        ui.waitForIdle();alert().assertDoesNotExist();ui.runOnIdle{assertTrue(calls.isEmpty());foreground=false;enabled=true;revision++}
        ui.waitForIdle();alert().assertDoesNotExist();ui.runOnIdle{assertTrue(calls.isEmpty());foreground=true;revision++}
        waitAlert();ui.onNodeWithText("Dispensar aviso").performClick()
        alert().assertDoesNotExist();ui.runOnIdle{assertEquals(2,calls.size);assertTrue(calls.all{it.method=="GET"});revision++}
        waitAlert();ui.runOnIdle{foreground=false}
        alert().assertDoesNotExist();ui.runOnIdle{assertEquals(4,calls.size)}
    }
}
