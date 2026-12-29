package app.hypou.nativepreview

import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.hypou.shared.Tab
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
}
