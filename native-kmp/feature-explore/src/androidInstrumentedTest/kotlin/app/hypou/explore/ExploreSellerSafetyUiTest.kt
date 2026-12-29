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
class ExploreSellerSafetyUiTest {
    @get:Rule val ui=createAndroidComposeRule<ComponentActivity>()
    @Test fun exactOwnerReportAndBlockReceiptsWithoutConversationOrRetryWrite(){SellerSafetyFixture.verify()}
    @Test fun sellerActionsRequireConfirmationAndConfirmedBlockImmediatelyRetiresView() {
        val p=SellerUiPort();val c=ExploreController(p);val blocked=mutableListOf<String>()
        c.start();c.openListing(p.listing.id);c.showSeller(0)
        ui.setContent{MaterialTheme{ExploreScreen(c,demo=true,onSellerBlocked={blocked+=it})}}
        ui.onNodeWithTag("explore.seller.report").performClick()
        ui.onNodeWithTag("explore.seller.confirm").assertIsNotEnabled()
        ui.runOnIdle{assertEquals(0,p.actions)}
        ui.onNodeWithText("Golpe").performClick();ui.onNodeWithTag("explore.seller.confirm").performClick()
        ui.runOnIdle{assertEquals(1,p.actions);p.result!!(SellerSafetyReceipt.CONFLICT)}
        ui.onNodeWithText("Já existe uma denúncia em análise.",substring=true).assertExists()
        ui.onNodeWithTag("explore.seller.block").performClick();ui.onNodeWithText("Cancelar").performClick()
        ui.runOnIdle{assertEquals(1,p.actions)}
        ui.onNodeWithTag("explore.seller.block").performClick();ui.onNodeWithTag("explore.seller.confirm").performClick()
        ui.runOnIdle{
            assertEquals(2,p.actions);val finish=p.result!!;finish(SellerSafetyReceipt.CONFIRMED);finish(SellerSafetyReceipt.CONFIRMED)
            assertEquals(listOf(p.listing.sellerId),blocked);assertTrue(c.state.accessDenied);assertTrue(c.state.rows.isEmpty())
        }
        ui.onNodeWithText("Perfil de teste").assertDoesNotExist()
    }
    @Test fun staleSellerRouteAndGuestNeverAdmitNewWrite() {
        val p=SellerUiPort();val c=ExploreController(p);c.start();c.openListing(p.listing.id);c.showSeller(0)
        assertTrue(c.confirmSellerAction(p.listing.sellerId,SellerSafetyAction.REPORT,"Golpe","",{},{}))
        c.back();assertFalse(p.current!!());p.result!!(SellerSafetyReceipt.NOT_CURRENT)
        assertFalse(c.confirmSellerAction(p.listing.sellerId,SellerSafetyAction.BLOCK,onDone={},onBlocked={}))
        c.showSeller(0);assertTrue(c.confirmSellerAction(p.listing.sellerId,SellerSafetyAction.REPORT,"Golpe","",{},{}))
        c.detach();assertFalse(p.current!!());p.result!!(SellerSafetyReceipt.NOT_CURRENT)
        val guest=ExploreController(SellerUiPort(false));guest.start()
        assertFalse(guest.canManageSeller(p.listing.sellerId));assertFalse(guest.confirmSellerAction(p.listing.sellerId,SellerSafetyAction.BLOCK,onDone={},onBlocked={}))
    }
}
