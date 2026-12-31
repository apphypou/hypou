package app.hypou.nativepreview

import androidx.activity.ComponentActivity
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.hypou.comms.CommsFixture
import app.hypou.comms.CommsScreen
import app.hypou.comms.LocalAndroidCommsChildChrome
import app.hypou.market.MarketContractLine
import app.hypou.market.MarketFixture
import app.hypou.market.MarketListing
import app.hypou.market.MarketModeration
import app.hypou.market.MarketPriceReview
import app.hypou.market.MarketRepository
import app.hypou.market.MarketScreen
import app.hypou.market.MarketTradeDetail
import app.hypou.market.MarketTradeDetailsSource
import app.hypou.shared.Tab
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The real feature renderers and the host's actual chrome adapter, with existing
 * in-process repositories only. No authenticated backend or provider is used. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class HostFocusedChildNavigationTest {
    @get:Rule val compose=createAndroidComposeRule<ComponentActivity>()

    private fun noChrome(){
        compose.onNodeWithTag("hypou-nav-bar").assertDoesNotExist()
        compose.onNodeWithTag("hypou-nav-rail").assertDoesNotExist()
        for(tab in Tab.entries)compose.onNodeWithTag("host-tab-"+tab.name).assertDoesNotExist()
    }
    private fun rootBar(tab:Tab){
        compose.onNodeWithTag("hypou-nav-bar").assertExists()
        compose.onNodeWithTag("hypou-nav-rail").assertDoesNotExist()
        compose.onNodeWithTag("host-tab-"+tab.name).assertIsSelected()
    }
    private fun rootRail(tab:Tab){
        compose.onNodeWithTag("hypou-nav-rail").assertExists()
        compose.onNodeWithTag("hypou-nav-bar").assertDoesNotExist()
        compose.onNodeWithTag("host-tab-"+tab.name).assertIsSelected()
    }

    @Test fun queuedTabCallbackCannotBypassRenderedChildOrRetiredRoute(){
        val owner=Any()
        var admitted:Any=owner
        var route=7L
        val selections=mutableListOf<Tab>()
        val exact=FocusedChildChromeRoute(false,
            stillCurrent={admitted===owner && route==7L},onTab={selections.add(it);Unit})
        val queued=exact::select
        val lateReport=exact::report
        queued(Tab.CHAT)
        check(selections==listOf(Tab.CHAT))
        exact.report(true)
        queued(Tab.PROFILE)
        check(exact.focused && selections==listOf(Tab.CHAT))
        exact.report(false)
        queued(Tab.EXPLORE)
        check(!exact.focused && selections==listOf(Tab.CHAT,Tab.EXPLORE))
        route++
        lateReport(true)
        queued(Tab.TRADES)
        check(!exact.focused && selections==listOf(Tab.CHAT,Tab.EXPLORE))
        admitted=Any()
        lateReport(true)
        queued(Tab.PROFILE)
        check(!exact.focused && selections==listOf(Tab.CHAT,Tab.EXPLORE))
    }

    @Test fun chatDirectOrInboxChildHidesChromeAndRetiredRouteCannotHideNewOwnerRoot(){
        var owner by mutableStateOf(Any())
        var route by mutableStateOf(1L)
        var fixture by mutableStateOf(CommsFixture())
        var direct by mutableStateOf<String?>(fixture.thread)
        var size by mutableStateOf(DpSize(360.dp,640.dp))
        var retired:(()->Unit)?=null
        var tabClicks=0
        compose.setContent {
            DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(size)) {
                HypouTheme {
                    val exactOwner=owner
                    val exactRoute=route
                    val gateway=fixture
                    HostFocusedChildScaffold(exactOwner,exactRoute,Tab.CHAT,direct!=null,
                        stillCurrent={owner===exactOwner && route==exactRoute},
                        onTab={tabClicks++}) {
                        val report=LocalAndroidCommsChildChrome.current
                        SideEffect { if(exactRoute==1L)retired={report(true)} }
                        CommsScreen(gateway,conversation=direct,fixture=true)
                    }
                }
            }
        }
        compose.onNodeWithText("Voltar").assertIsDisplayed()
        noChrome()
        compose.onNodeWithText("Voltar").performClick()
        rootBar(Tab.CHAT) // Incoming host hint is deliberately still non-null.
        compose.onNodeWithText("Conversa de demonstração").performClick()
        compose.onNodeWithText("Voltar").assertIsDisplayed()
        noChrome()
        compose.runOnIdle { size=DpSize(720.dp,600.dp) }
        compose.onNodeWithText("Voltar").assertIsDisplayed()
        noChrome() // Expanded rail also cannot bypass a focused child.
        compose.onNodeWithText("Voltar").performClick()
        rootRail(Tab.CHAT)
        compose.onNodeWithText("Conversa de demonstração").performClick()
        noChrome()
        compose.runOnIdle { owner=Any();route++;fixture=CommsFixture();direct=null }
        compose.onNodeWithText("Conversas").assertExists()
        rootRail(Tab.CHAT)
        compose.runOnIdle { checkNotNull(retired).invoke();check(tabClicks==0) }
        rootRail(Tab.CHAT)
        compose.runOnIdle { size=DpSize(360.dp,640.dp) }
        rootBar(Tab.CHAT)
    }

    @Test fun marketDetailAndUnsavedFormKeepTheirStateAndRestoreOnlyThroughExistingBack(){
        val fixture=MarketFixture()
        val trade="8accf634-9664-443e-8567-2670a44d0001"
        var writes=0
        val source=object:MarketRepository by fixture,MarketTradeDetailsSource{
            override suspend fun tradeDetail(id:String):MarketTradeDetail{
                check(id==trade)
                return MarketTradeDetail(id,"proposal",listOf(MarketContractLine("Livro",2,1500L,false)),
                    emptyList(),0,3000,0,false,false,null)
            }
            override suspend fun price(listing:MarketListing):MarketPriceReview{
                writes++;error("No price request expected")
            }
            override suspend fun save(listing:MarketListing):MarketModeration{
                writes++;error("No listing write expected")
            }
        }
        val owner=Any()
        var size by mutableStateOf(DpSize(360.dp,640.dp))
        var tabClicks=0
        compose.setContent {
            DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(size)) {
                HypouTheme {
                    HostFocusedChildScaffold(owner,1L,Tab.TRADES,false,
                        stillCurrent={true},onTab={tabClicks++}){
                        MarketScreen(source,{_,_->error("No photo staging expected")},fixture=true)
                    }
                }
            }
        }
        rootBar(Tab.TRADES)
        compose.onNodeWithText("Ver detalhes").performClick()
        compose.onNodeWithText("Detalhes da proposta").assertIsDisplayed()
        noChrome()
        compose.onNodeWithText("Voltar").performClick()
        rootBar(Tab.TRADES)
        compose.onNodeWithTag("market.root").performScrollToNode(hasText("Criar anúncio"))
        compose.onNodeWithText("Criar anúncio").performClick()
        noChrome()
        fun nameField():SemanticsNodeInteraction {
            val matcher=hasSetTextAction() and hasText("Nome")
            compose.onNode(hasScrollToIndexAction()).performScrollToNode(matcher)
            return compose.onNode(matcher)
        }
        nameField().performTextReplacement("Rascunho local")
        nameField().assertTextContains("Rascunho local")
        compose.runOnIdle { size=DpSize(720.dp,600.dp) }
        noChrome()
        nameField().assertTextContains("Rascunho local")
        compose.activityRule.scenario.onActivity{it.onBackPressedDispatcher.onBackPressed()}
        compose.onNodeWithText("Descartar alterações?").assertIsDisplayed()
        compose.onNodeWithText("Continuar editando").performClick()
        noChrome()
        nameField().assertTextContains("Rascunho local")
        compose.activityRule.scenario.onActivity{it.onBackPressedDispatcher.onBackPressed()}
        compose.onNodeWithText("Descartar").performClick()
        rootRail(Tab.TRADES)
        compose.onNodeWithTag("market.root").assertExists()
        compose.runOnIdle { check(writes==0 && tabClicks==0) }
    }
}
