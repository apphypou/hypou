package app.hypou.explore

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test
import kotlin.test.assertNotNull

/** Synthetic renderer test for the optional actual feed root slot.
 * No authenticated production account, network or notice reader. */
class ExplorePendingNoticeRootSlotTest {
    @get:Rule val ui=createComposeRule()
    private val tag="explore.notice.root.fixture"
    private fun awaitRoot(){ui.waitUntil(5000){ui.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()}}

    @Test fun noticeRootSlotIsHiddenForSearchFiltersAndNestedDetail() {
        val controller=ExploreController(ExploreFixturePort())
        ui.setContent{MaterialTheme{
            ExploreScreenWithRootNotice(controller,rootNotice={live->
                if(live())Text("Root notice fixture",Modifier.testTag(tag))
            })
        }}
        awaitRoot()
        ui.onNodeWithTag(tag).assertIsDisplayed()
        ui.onNodeWithText("Busca",substring=false).performClick()
        ui.onNodeWithTag(tag).assertDoesNotExist()
        ui.onNodeWithText("Fechar busca",substring=false).performClick()
        awaitRoot()
        ui.onNodeWithText("Filtros",substring=false).performClick()
        ui.onNodeWithTag(tag).assertDoesNotExist()
        ui.onNodeWithText("Cancelar",substring=false).performClick()
        awaitRoot()
        val selected=ui.runOnIdle{assertNotNull(controller.state.rows.firstOrNull()?.id)}
        ui.runOnIdle{controller.openListing(selected)}
        ui.waitUntil(5000){ui.onAllNodesWithTag("explore.detail."+selected).fetchSemanticsNodes().isNotEmpty()}
        ui.onNodeWithTag(tag).assertDoesNotExist()
        ui.runOnIdle{controller.back()}
        awaitRoot()
    }
}
