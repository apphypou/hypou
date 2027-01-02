package app.hypou.nativepreview

import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.hypou.shared.Tab
import app.hypou.comms.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class HostAdaptiveNavigationTest {
    @get:Rule val compose=createComposeRule()

    @Test fun barAndRailRetainSelectionAndContentDuringWindowResize() {
        var size by mutableStateOf(DpSize(360.dp,640.dp))
        compose.setContent {
            DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(size) then DeviceConfigurationOverride.FontScale(1.5f)) {
                HypouTheme {
                    var selected by remember { mutableStateOf(Tab.EXPLORE) }
                    HypouScaffold(selected,onTab={selected=it}) {
                        var taps by remember { mutableStateOf(0) }
                        Button(onClick={taps++}) { Text("Contador $taps") }
                    }
                }
            }
        }
        fun tab(t:Tab)=compose.onNodeWithTag("host-tab-"+t.name)
        fun allTargets() {
            for(t in Tab.entries)tab(t).assertIsDisplayed().assertHasClickAction()
                .assertContentDescriptionEquals(t.label).assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        }
        compose.onNodeWithTag("hypou-nav-bar").assertExists()
        compose.onNodeWithTag("hypou-nav-rail").assertDoesNotExist()
        allTargets()
        tab(Tab.CHAT).performClick().assertIsSelected()
        compose.onNodeWithText("Contador 0").performClick()
        compose.onNodeWithText("Contador 1").assertExists()
        compose.runOnIdle { size=DpSize(720.dp,600.dp) }
        compose.onNodeWithTag("hypou-nav-rail").assertExists()
        compose.onNodeWithTag("hypou-nav-bar").assertDoesNotExist()
        allTargets()
        tab(Tab.CHAT).assertIsSelected()
        compose.onNodeWithText("Contador 1").assertExists()
        tab(Tab.TRADES).performClick().assertIsSelected()
        compose.runOnIdle { size=DpSize(700.dp,400.dp) }
        compose.onNodeWithTag("hypou-nav-bar").assertExists()
        compose.onNodeWithTag("hypou-nav-rail").assertDoesNotExist()
        tab(Tab.TRADES).assertIsSelected()
        compose.onNodeWithText("Contador 1").assertExists()
    }

    @Test fun navigationBadgeUsesDestinationSemanticsAndNeverMasksFailureAsZero() {
        var chat by mutableStateOf<NavCount?>(NavCount.Known(125))
        var trades by mutableStateOf<NavCount?>(NavCount.Unavailable)
        compose.setContent {
            HypouTheme { HypouScaffold(Tab.CHAT,{},chat,trades) { Text("Conteúdo") } }
        }
        val c=compose.onNodeWithTag("host-tab-CHAT")
        val t=compose.onNodeWithTag("host-tab-TRADES")
        fun state(node:SemanticsNodeInteraction,value:String) =
            node.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription,value))
        c.assertIsSelected().assertContentDescriptionEquals("Chat")
        state(c,"125 mensagens não lidas")
        state(t,"Contagem de trocas indisponível")
        compose.runOnIdle { chat=NavCount.Unavailable;trades=NavCount.Known(0) }
        state(c,"Contagem de mensagens indisponível")
        state(t,"Nenhuma troca pendente")
        compose.runOnIdle { chat=null;trades=NavCount.Known(1) }
        c.assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.StateDescription))
        state(t,"1 troca pendente")
        c.assertIsSelected()
    }

    @Test fun focusedActualCommsConversationAndHistoryHideBarAndRailWithoutDraftRemount(){
        val fixture=CommsFixture()
        runBlocking{fixture.acceptTerms()}
        val service=object:CommsGateway by fixture,AndroidMissedCallHistorySource{
            override suspend fun missedCallHistory(stillCurrent:()->Boolean):List<AndroidMissedCall>{
                check(stillCurrent());return emptyList()
            }
        }
        val owner=Any()
        var size by mutableStateOf(DpSize(360.dp,640.dp))
        var focus:FocusManager?=null
        var keyboard:SoftwareKeyboardController?=null
        compose.setContent{
            DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(size)){
                HypouTheme{
                    val chrome=rememberCommsChildChrome(owner,Tab.CHAT,1L){CommsChildChromeWitness(owner,Tab.CHAT,1L)}
                    val report=remember(chrome){chrome::report}
                    val localFocus=LocalFocusManager.current;val localKeyboard=LocalSoftwareKeyboardController.current
                    SideEffect{focus=localFocus;keyboard=localKeyboard}
                    HypouScaffold(Tab.CHAT,{},hideChrome=chrome.focused){
                        CompositionLocalProvider(LocalAndroidCommsChildChrome provides report){
                            CommsScreen(service=service)
                        }
                    }
                }
            }
        }
        fun noChrome(){
            compose.onNodeWithTag("hypou-nav-bar").assertDoesNotExist()
            compose.onNodeWithTag("hypou-nav-rail").assertDoesNotExist()
            compose.onNodeWithTag("host-tab-CHAT").assertDoesNotExist()
        }
        compose.onNodeWithTag("hypou-nav-bar").assertExists()
        compose.onNodeWithText("Conversa de demonstração").performClick()
        compose.waitUntil(6000){compose.onAllNodes(hasSetTextAction() and isEnabled()).fetchSemanticsNodes().size==1}
        noChrome()
        compose.onNode(hasSetTextAction()).performTextInput("Rascunho local")
        compose.runOnIdle{focus?.clearFocus(force=true);keyboard?.hide()}
        compose.runOnIdle{size=DpSize(720.dp,600.dp)}
        noChrome()
        compose.onNode(hasSetTextAction()).assertTextContains("Rascunho local")
        compose.onNodeWithText("Voltar").performClick()
        compose.onNodeWithTag("hypou-nav-rail").assertExists()
        compose.onNodeWithTag("comms.calls").performClick()
        compose.waitUntil(6000){compose.onAllNodesWithTag("calls.empty").fetchSemanticsNodes().size==1}
        compose.onNodeWithTag("calls.empty").assertExists()
        noChrome()
        compose.onNodeWithTag("calls.back").performClick()
        compose.onNodeWithTag("hypou-nav-rail").assertExists()
        compose.onNodeWithTag("comms.calls").assertExists()
    }

    @Test fun exactOldCommsChromeReporterCannotHideReplacementOwnerTabOrRoute(){
        data class FixtureOwner(val marker:String)
        var owner by mutableStateOf(FixtureOwner("same"),referentialEqualityPolicy());var route by mutableLongStateOf(1L)
        var tab by mutableStateOf(Tab.CHAT)
        var latest:((Boolean)->Unit)?=null
        compose.setContent{
            HypouTheme{
                val exactOwner=owner;val exactRoute=route;val exactTab=tab
                val chrome=rememberCommsChildChrome(exactOwner,exactTab,exactRoute){
                    CommsChildChromeWitness(owner,tab,route)
                }
                val reporter=remember(chrome){chrome::report}
                SideEffect{latest=reporter}
                HypouScaffold(tab,{},hideChrome=chrome.focused){Text("Conteúdo")}
            }
        }
        lateinit var old:(Boolean)->Unit
        compose.runOnIdle{old=checkNotNull(latest);old(true)}
        compose.onNodeWithTag("host-tab-CHAT").assertDoesNotExist()
        compose.runOnIdle{val prior=owner;owner=FixtureOwner("same");assertEquals(prior,owner);assertNotSame(prior,owner)}
        compose.onNodeWithTag("host-tab-CHAT").assertExists()
        compose.runOnIdle{old(true)}
        compose.onNodeWithTag("host-tab-CHAT").assertExists()
        lateinit var replaced:(Boolean)->Unit
        compose.runOnIdle{replaced=checkNotNull(latest);replaced(true)}
        compose.onNodeWithTag("host-tab-CHAT").assertDoesNotExist()
        // A stale false cannot reveal chrome belonging to a newer exact owner either.
        compose.runOnIdle{old(false)}
        compose.onNodeWithTag("host-tab-CHAT").assertDoesNotExist()
        compose.runOnIdle{route++}
        compose.onNodeWithTag("host-tab-CHAT").assertExists()
        compose.runOnIdle{replaced(true)}
        compose.onNodeWithTag("host-tab-CHAT").assertExists()
        lateinit var chatRoute:(Boolean)->Unit
        compose.runOnIdle{chatRoute=checkNotNull(latest);chatRoute(true)}
        compose.onNodeWithTag("host-tab-CHAT").assertDoesNotExist()
        compose.runOnIdle{tab=Tab.TRADES}
        compose.onNodeWithTag("host-tab-TRADES").assertIsSelected()
        compose.runOnIdle{chatRoute(true);checkNotNull(latest)(true)}
        compose.onNodeWithTag("host-tab-TRADES").assertIsSelected()
    }
}
