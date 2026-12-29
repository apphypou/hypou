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
class ExploreGuestActionUiTest {
    @get:Rule val ui=createAndroidComposeRule<ComponentActivity>()
    @Test fun typedGuestOfferChoosesLoginWithoutInvokingLegacyOrWriting() {
        val p=SellerUiPort(false);val c=ExploreController(p)
        val chosen=mutableListOf<Triple<ExploreGuestIntent,String,Boolean>>();var legacy=0
        ui.setContent{MaterialTheme{ExploreScreen(c,demo=true,onGuestOffer={legacy++},onGuestSeller={legacy++},
            onGuestAction={kind,id,create->chosen+=Triple(kind,id,create)})}}
        ui.onNodeWithTag("explore.deck.offer").performScrollTo().performClick()
        ui.runOnIdle{assertTrue(chosen.isEmpty());assertEquals(0,legacy)}
        ui.onNodeWithTag("explore.guest.login").performClick()
        ui.runOnIdle {
            assertEquals(listOf(Triple(ExploreGuestIntent.OFFER,p.listing.id,false)),chosen)
            assertEquals(0,legacy);assertEquals(0,p.actions);assertEquals(ExploreSurface.FEED,c.state.surface)
        }
    }
    @Test fun guestSavedCancelThenRegisterPreservesExactItemOnly() {
        val p=SellerUiPort(false);val c=ExploreController(p)
        val chosen=mutableListOf<Triple<ExploreGuestIntent,String,Boolean>>()
        ui.setContent{MaterialTheme{ExploreScreen(c,demo=true,onGuestAction={kind,id,create->chosen+=Triple(kind,id,create)})}}
        ui.onNodeWithText("Salvar").performScrollTo().performClick()
        ui.onNodeWithText("Cancelar").performClick()
        ui.runOnIdle{assertTrue(chosen.isEmpty())}
        ui.onNodeWithText("Salvar").performScrollTo().performClick()
        ui.onNodeWithTag("explore.guest.register").performClick()
        ui.runOnIdle{
            assertEquals(listOf(Triple(ExploreGuestIntent.SAVED,p.listing.id,true)),chosen)
            assertFalse(c.savedItems.state.enabled);assertEquals(0,p.actions)
        }
    }
    @Test fun externalItemChangeClosesStaleGuestPromptAndSellerIntentUsesDetailOnly() {
        val p=SellerUiPort(false);val c=ExploreController(p)
        val chosen=mutableListOf<Triple<ExploreGuestIntent,String,Boolean>>();var legacy=0
        ui.setContent{MaterialTheme{ExploreScreen(c,demo=true,onGuestOffer={legacy++},onGuestSeller={legacy++},
            onGuestAction={kind,id,create->chosen+=Triple(kind,id,create)})}}
        ui.onNodeWithTag("explore.deck.offer").performScrollTo().performClick()
        ui.onNodeWithTag("explore.guest.login").assertExists()
        ui.runOnIdle{assertTrue(c.openSharedListing(p.listing.id))}
        ui.onNodeWithTag("explore.guest.login").assertDoesNotExist()
        ui.onNodeWithTag("explore.seller.open").performScrollTo().performClick()
        ui.onNodeWithTag("explore.guest.login").performClick()
        ui.runOnIdle{
            assertEquals(listOf(Triple(ExploreGuestIntent.SELLER,p.listing.id,false)),chosen)
            assertEquals(0,legacy);assertEquals(ExploreSurface.DETAIL,c.state.surface)
            assertNull(c.guestTicket("not-a-uuid"))
            val ticket=requireNotNull(c.guestTicket(p.listing.id));c.detach();assertFalse(c.acceptsGuest(ticket))
            val member=ExploreController(SellerUiPort());member.start();assertNull(member.guestTicket(p.listing.id))
        }
    }
}
