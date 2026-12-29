package app.hypou.explore

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.math.abs
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Dispatches genuine Compose semantics/actions against the feature screen. No backend, own accounts or sockets. */
@RunWith(AndroidJUnit4::class)
class ExploreNavigationUiTest {
    @get:Rule val ui=createAndroidComposeRule<ComponentActivity>()

    private class Port(override val signedIn:Boolean=true):ExplorePort,ExploreLivePort {
        val rows=(0 until 32).map { ExploreAd("ad-$it","seller-$it","Anúncio $it","Livros",1000L+it,
            description="Texto de demonstração. ".repeat(12),location="Minas Gerais") }
        val requests=mutableListOf<String>()
        var sold=false
        override fun page(criteria:ExploreCriteria,after:ExplorePageKey?,success:(ExploreBatch)->Unit,failure:()->Unit)=success(ExploreBatch(rows,null))
        override fun listing(id:String,success:(ExploreAd?)->Unit,failure:()->Unit)=success(rows.find{it.id==id})
        override fun advertiser(id:String,success:(Advertiser?)->Unit,failure:()->Unit)=success(Advertiser(id,"Perfil de "+id))
        override fun reputation(sellerId:String,success:(SellerReputation)->Unit,failure:()->Unit)=success(SellerReputation(1,50,2))
        override fun availability(id:String,success:(Boolean)->Unit,failure:()->Unit)=success(true)
        override fun offerCandidate(id:String,success:(ExploreAd?)->Unit,failure:()->Unit) {
            requests+=id;success(if(sold)null else rows.find{it.id==id}?.copy(cents=12345))
        }
    }
    private fun mount(port:Port,onGuest:(ExploreAd)->Unit={},onOffer:(ExploreAd)->Unit={}) {
        val controller=ExploreController(port)
        ui.setContent { MaterialTheme { ExploreScreen(controller=controller,demo=true,onGuestOffer=onGuest,onOffer=onOffer) } }
        ui.onNodeWithTag("explore.deck.ad-0").assertExists()
        ui.onNodeWithTag("explore.viewMode").performClick()
        ui.onNodeWithTag("explore.feed").assertIsDisplayed()
    }
    private fun open(index:Int) {
        ui.onNodeWithTag("explore.feed").performScrollToIndex(index)
        ui.onNodeWithTag("explore.open.ad-$index").assertIsDisplayed().performClick()
        ui.onNodeWithTag("explore.detail.ad-$index").assertIsDisplayed()
    }
    @Test fun defaultDeckSwipesAndButtonsUseAFreshDraftAndNeverAutoSubmit() {
        val p=Port();val drafts=mutableListOf<ExploreAd>();val c=ExploreController(p)
        ui.setContent { MaterialTheme { ExploreScreen(c,demo=true,onOffer={drafts+=it}) } }
        ui.onNodeWithTag("explore.deck.media.ad-0").performTouchInput { swipeLeft() }
        ui.onNodeWithTag("explore.deck.ad-1").assertExists()
        ui.onNodeWithTag("explore.deck.offer").performScrollTo().performClick()
        ui.runOnIdle {assertEquals(listOf("ad-1"),p.requests);assertEquals(12345L,drafts.single().cents)}
        ui.onNodeWithTag("explore.deck.dismiss").performScrollTo().performClick()
        ui.onNodeWithTag("explore.deck.ad-2").assertExists()
        ui.onNodeWithTag("explore.deck.media.ad-2").performScrollTo().performTouchInput { swipeRight() }
        ui.runOnIdle {assertEquals(listOf("ad-1","ad-2"),drafts.map{it.id})}
    }
    @Test fun guestDeckOfferRoutesToLoginWithoutRequestOrComposer() {
        val p=Port(false);val guest=mutableListOf<String>();val drafts=mutableListOf<String>();val c=ExploreController(p)
        ui.setContent { MaterialTheme { ExploreScreen(c,demo=true,onGuestOffer={guest+=it.id},onOffer={drafts+=it.id}) } }
        ui.onNodeWithTag("explore.deck.offer").performScrollTo().performClick()
        ui.runOnIdle {assertEquals(listOf("ad-0"),guest);assertTrue(p.requests.isEmpty());assertTrue(drafts.isEmpty())}
    }
    @Test fun deepScrollSellerBackRestoresTheMeasuredRowPosition() {
        mount(Port())
        val list=ui.onNodeWithTag("explore.feed")
        list.performScrollToIndex(14)
        list.performSemanticsAction(SemanticsActions.ScrollBy){it(0f,27f)}
        ui.waitForIdle()
        val row=ui.onNodeWithTag("explore.open.ad-15")
        val before=row.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        row.performClick()
        ui.onNodeWithTag("explore.seller.open").performScrollTo().performClick()
        ui.onNodeWithTag("explore.seller.seller-15").assertIsDisplayed()
        ui.onNodeWithTag("explore.back").performClick()
        ui.onNodeWithTag("explore.detail.ad-15").assertIsDisplayed()
        ui.onNodeWithTag("explore.back").performClick()
        ui.waitForIdle()
        // Deliberately NO performScrollToIndex/Node here: it would mask a broken restore.
        val after=ui.onNodeWithTag("explore.open.ad-15").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue("Restored row moved: before=$before after=$after",abs(after.top-before.top)<=2f)
        assertTrue(abs(after.bottom-before.bottom)<=2f)
    }
    @Test fun signedInOfferRoutesTheSelectedFreshItemExactlyOnce() {
        val p=Port();val route=mutableListOf<ExploreAd>()
        mount(p,onOffer={route+=it})
        open(12)
        ui.onNodeWithTag("explore.offer").performScrollTo().performClick()
        ui.runOnIdle { assertEquals(listOf("ad-12"),p.requests);assertEquals(listOf("ad-12"),route.map{it.id});assertEquals(12345L,route.single().cents) }
    }
    @Test fun guestGetsItemBoundLoginAndNoOfferRead() {
        val p=Port(false);val guest=mutableListOf<String>();val route=mutableListOf<String>()
        mount(p,onGuest={guest+=it.id},onOffer={route+=it.id})
        open(12);ui.onNodeWithTag("explore.offer").performScrollTo().performClick()
        ui.runOnIdle {assertEquals(listOf("ad-12"),guest);assertTrue(p.requests.isEmpty());assertTrue(route.isEmpty())}
    }
    @Test fun soldTargetNeverOpensTheMarketComposer() {
        val p=Port();p.sold=true;val route=mutableListOf<String>()
        mount(p,onOffer={route+=it.id});open(13)
        ui.onNodeWithTag("explore.offer").performScrollTo().performClick()
        ui.onNodeWithText("Anúncio indisponível.").assertIsDisplayed()
        ui.runOnIdle {assertEquals(listOf("ad-13"),p.requests);assertTrue(route.isEmpty())}
    }
}
