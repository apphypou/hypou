package app.hypou.explore

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ExploreWishMatchesUiTest {
    @get:Rule val ui=createAndroidComposeRule<ComponentActivity>()
    @Test fun ownerMatchPaginationAndOpenUseNewScopedListingRead() {
        val p=WishMatchesJourney();val c=ExploreController(p)
        ui.setContent{MaterialTheme{ExploreScreen(c,demo=true)}}
        ui.onNodeWithText("3 matches realizados").performClick()
        ui.onNodeWithTag("explore.matches.more").performScrollTo().performClick()
        ui.onNodeWithTag("explore.match."+p.b).assertExists()
        ui.onNodeWithTag("explore.match."+p.a).performClick()
        ui.onNodeWithTag("explore.detail."+p.a).assertExists()
        ui.onNodeWithText("Item A atualizado").assertExists()
        ui.onNodeWithTag("explore.matches.catalog").assertDoesNotExist()
        ui.runOnIdle {assertEquals(listOf(0,1),p.reads);assertEquals(listOf(p.a),p.detail)}
    }
    @Test fun unavailableMatchKeepsRemainingPreviewsAccessibleWithoutInventingCount() {
        val p=WishMatchesJourney();val c=ExploreController(p)
        ui.setContent{MaterialTheme{ExploreScreen(c,demo=true)}}
        ui.onNodeWithTag("explore.matches.open").performClick()
        ui.onNodeWithTag("explore.matches.more").performScrollTo().performClick()
        ui.onNodeWithTag("explore.match."+p.b).performClick()
        ui.onNodeWithText("Anúncio indisponível.").assertExists()
        ui.onNodeWithTag("explore.back").performClick()
        ui.onNodeWithText("Matches realizados").performClick()
        ui.onNodeWithTag("explore.match."+p.a).assertExists()
        ui.onNodeWithTag("explore.match."+p.b).assertDoesNotExist()
        ui.onNodeWithTag("explore.matches.refresh").performClick()
        ui.runOnIdle{assertEquals(listOf(0,1,0),p.reads)}
    }
    @Test fun unknownTotalWithNoPreviewsPresentsAnExplicitRefreshNotAnEmptyClaim() {
        val p=WishMatchesJourney().apply{removeA=true};val c=ExploreController(p)
        ui.setContent{MaterialTheme{ExploreScreen(c,demo=true)}}
        ui.onNodeWithTag("explore.matches.open").performClick()
        ui.onNodeWithTag("explore.match."+p.a).performClick()
        ui.onNodeWithText("Anúncio indisponível.").assertExists()
        ui.onNodeWithTag("explore.back").performClick()
        ui.onNodeWithText("Atualizar matches").performClick()
        ui.onNodeWithTag("explore.matches.catalog").assertExists()
        ui.runOnIdle{assertEquals(listOf(0,0),p.reads)}
    }
    @Test fun externalListingClosesOpenFiltersAndRetiredMatchesDisappearForGuest() {
        val p=WishMatchesJourney();val guest=WishMatchesJourney(false);var c by mutableStateOf(ExploreController(p))
        ui.setContent{MaterialTheme{ExploreScreen(c,demo=true)}}
        ui.onNodeWithText("Filtros").performClick();ui.onNodeWithText("Aplicar").assertExists()
        ui.runOnIdle{assertTrue(c.openSharedListing(p.a))}
        ui.onNodeWithTag("explore.detail."+p.a).assertExists()
        ui.onNodeWithText("Aplicar").assertDoesNotExist()
        ui.onNodeWithTag("explore.back").performClick()
        ui.onNodeWithTag("explore.matches.open").performClick();ui.onNodeWithTag("explore.matches.catalog").assertExists()
        ui.runOnIdle {c.disposeSession();c=ExploreController(guest)}
        ui.onNodeWithTag("explore.matches.open").assertDoesNotExist()
        ui.onNodeWithTag("explore.matches.catalog").assertDoesNotExist()
        ui.runOnIdle {assertTrue(guest.reads.isEmpty())}
    }
    @Test fun sameOwnerRemountRefreshesKnownZeroOnceWithoutRecompositionPolling() {
        val p=WishMatchesJourney().apply{empty=true};val c=ExploreController(p)
        var visible by mutableStateOf(true)
        ui.setContent{MaterialTheme{if(visible)ExploreScreen(c,demo=true)}}
        ui.onNodeWithTag("explore.matches.open").assertDoesNotExist()
        ui.runOnIdle {assertTrue(c.wishMatches.state.knownEmpty);assertEquals(listOf(0),p.reads);visible=false}
        ui.waitForIdle()
        ui.runOnIdle {p.empty=false;visible=true}
        ui.onNodeWithText("3 matches realizados").assertExists()
        ui.onNodeWithTag("explore.viewMode").performClick()
        ui.onNodeWithTag("explore.viewMode").performClick()
        ui.onNodeWithTag("explore.matches.open").performClick()
        ui.onNodeWithTag("explore.match."+p.a).assertExists()
        ui.onNodeWithText("Fechar").performClick()
        ui.onNodeWithTag("explore.matches.open").performClick()
        ui.runOnIdle {assertEquals(listOf(0,0),p.reads);assertTrue(p.detail.isEmpty())}
    }
    @Test fun remountKeepsInFlightReadAndRetiredOwnerCannotPopulateGuest() {
        val p=WishMatchesJourney().apply{defer=true};val retired=ExploreController(p)
        val guest=WishMatchesJourney(false);var c by mutableStateOf(retired)
        var visible by mutableStateOf(true)
        ui.setContent{MaterialTheme{if(visible)ExploreScreen(c,demo=true)}}
        ui.runOnIdle {assertEquals(listOf(0),p.reads);assertEquals(ExplorePhase.LOADING,retired.wishMatches.state.phase);visible=false}
        ui.waitForIdle()
        ui.runOnIdle {visible=true}
        ui.onNodeWithTag("explore.viewMode").performClick()
        ui.runOnIdle {
            assertEquals(listOf(0),p.reads);assertEquals(ExplorePhase.LOADING,retired.wishMatches.state.phase)
            retired.disposeSession();c=ExploreController(guest)
        }
        ui.waitForIdle()
        ui.runOnIdle {checkNotNull(p.pending).invoke()}
        ui.onNodeWithTag("explore.matches.open").assertDoesNotExist()
        ui.onNodeWithTag("explore.matches.catalog").assertDoesNotExist()
        ui.runOnIdle {
            assertFalse(retired.wishMatches.state.enabled);assertTrue(retired.wishMatches.state.items.isEmpty())
            assertEquals(listOf(0),p.reads);assertTrue(guest.reads.isEmpty())
        }
    }
}
