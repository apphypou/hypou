package app.hypou.explore

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ExploreFeedStatusUiTest {
    @get:Rule val ui=createAndroidComposeRule<ComponentActivity>()
    @Test fun partialEmptyRetriesExactPageAndTerminalListCanRefresh(){
        ExploreFeedStatusFixture.verify()
        val p=ExploreStatusUiPort();val c=ExploreController(p)
        ui.setContent{MaterialTheme{ExploreScreen(c,demo=true)}}
        ui.onNodeWithTag("explore.status.LOADING_EMPTY").assertExists()
        ui.runOnIdle{p.complete(next=ExplorePageKey(offset=30))}
        ui.onNodeWithTag("explore.status.CONTINUATION").assertExists()
        ui.onNodeWithText("Ainda não há itens por aqui").assertDoesNotExist()
        // Exercise the real next-page button in deck before switching to list.
        ui.onNodeWithText("Ver mais anúncios").performClick()
        ui.runOnIdle{assertEquals(listOf(null,30),p.offsets);p.complete(next=ExplorePageKey(offset=60))}
        ui.onNodeWithTag("explore.status.CONTINUATION").assertExists()
        ui.onNodeWithTag("explore.viewMode").performClick()
        ui.onNodeWithText("Ver mais anúncios").performClick()
        ui.runOnIdle{p.fail()}
        ui.onNodeWithTag("explore.status.ERROR_EMPTY").assertExists()
        ui.onNodeWithText("Ajustar filtros").assertExists()
        ui.onNodeWithText("Tentar novamente").performClick()
        ui.runOnIdle{p.complete()}
        ui.onNodeWithTag("explore.status.EMPTY").assertExists()
        ui.onNodeWithText("Atualizar anúncios").performClick()
        ui.runOnIdle{assertEquals(listOf(null,30,60,60,null),p.offsets);p.complete()}
    }
    @Test fun sortedEmptyIsNotFilteredAndClearUsesRealQuery(){
        val p=ExploreStatusUiPort();val c=ExploreController(p)
        ui.setContent{MaterialTheme{ExploreScreen(c,demo=true)}}
        ui.runOnIdle{p.complete();c.filters("",emptyList(),"","","","price_asc");p.complete()}
        ui.onNodeWithTag("explore.status.EMPTY").assertExists()
        ui.onNodeWithTag("explore.status.FILTERED_EMPTY").assertDoesNotExist()
        ui.runOnIdle{c.search("livro");p.complete()}
        ui.onNodeWithTag("explore.status.FILTERED_EMPTY").assertExists()
        ui.onNodeWithText("Limpar filtros").performClick()
        ui.runOnIdle{assertEquals(ExploreCriteria(),c.state.criteria);p.complete()}
        ui.onNodeWithTag("explore.status.EMPTY").assertExists()
    }
    @Test fun failedRefreshPreservesLoadedCardAndNeverClaimsOfflineOrSold(){
        val p=ExploreStatusUiPort();val c=ExploreController(p)
        ui.setContent{MaterialTheme{ExploreScreen(c,demo=true)}}
        ui.runOnIdle{p.complete(listOf(p.ad));c.refresh();p.fail()}
        ui.onNodeWithTag("explore.status.STALE_CONTENT").assertExists()
        ui.onNodeWithTag("explore.deck.status-fixture").assertExists()
        ui.onNodeWithText("Sem conexão",substring=true).assertDoesNotExist()
        ui.onNodeWithText("Anúncio indisponível.").assertDoesNotExist()
        ui.onNodeWithText("Tentar novamente").performClick()
        ui.runOnIdle{p.complete(listOf(p.ad));assertEquals(listOf(null,null,null),p.offsets)}
        ui.onNodeWithTag("explore.status.STALE_CONTENT").assertDoesNotExist()
        ui.onNodeWithTag("explore.deck.status-fixture").assertExists()
    }
}
