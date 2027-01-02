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

/** Actual Compose surfaces and exact internal read ticket over a synthetic feature port.
 * Host owner/admission is covered by PublicProfileLinkRouteTest. No real account or backend. */
@RunWith(AndroidJUnit4::class)
class ExploreInternalPublicProfileUiTest {
    @get:Rule val ui=createAndroidComposeRule<ComponentActivity>()
    private class Port(override val signedIn:Boolean=true):ExplorePort,ExploreLivePort,ExploreSellerSafetyPort,ExploreSellerCatalogPort{
        val seller="20000000-0000-4000-8000-000000000002"
        val item=ExploreAd("20000000-0000-4000-8000-000000000001",seller,"Anúncio QA","Livros",1000)
        var unavailable=false
        val profileReads=mutableListOf<String>();var reputations=0;var catalogs=0;var actions=0
        override fun page(criteria:ExploreCriteria,after:ExplorePageKey?,success:(ExploreBatch)->Unit,failure:()->Unit)=success(ExploreBatch(listOf(item),null))
        override fun listing(id:String,success:(ExploreAd?)->Unit,failure:()->Unit)=success(item.takeIf{it.id==id})
        override fun advertiser(id:String,success:(Advertiser?)->Unit,failure:()->Unit){
            profileReads+=id
            success(if(unavailable)null else Advertiser(seller,"Pessoa QA","Cidade QA","Bio QA"))
        }
        override fun reputation(sellerId:String,success:(SellerReputation)->Unit,failure:()->Unit){reputations++;success(SellerReputation(1,50,2))}
        override fun availability(id:String,success:(Boolean)->Unit,failure:()->Unit)=success(true)
        override fun offerCandidate(id:String,success:(ExploreAd?)->Unit,failure:()->Unit)=error("No offers in profile proof")
        override fun supportsSellerSafety(subject:String)=signedIn && subject==seller
        override fun sellerAction(subject:String,action:SellerSafetyAction,reason:String,description:String,stillCurrent:()->Boolean,done:(SellerSafetyReceipt)->Unit){
            actions++;error("No write in profile proof")
        }
        override fun supportsSellerCatalog(sellerId:String)=signedIn && sellerId==seller
        override fun sellerCatalog(sellerId:String,cursor:ExploreSellerCatalogCursor?,success:(ExploreSellerCatalogPage)->Unit,failure:()->Unit){
            catalogs++;error("No catalog read in direct profile proof")
        }
    }
    @Test fun internalTapShowsOnlyExactBasicProfileAndBackRetiresRead(){
        val p=Port();val c=ExploreController(p);c.start();c.openListing(p.item.id)
        var admitted=true;var ticket:AndroidPublicProfileRead?=null
        ui.setContent{MaterialTheme{ExploreScreenWithInternalProfileRootNotice(c,onProfileSavedBack=null,
            onInternalProfile={id->ticket=c.openAndroidPublicProfile(id){admitted}},
            onInternalProfileBack={admitted=false;ticket?.let(c::retireAndroidPublicProfile) ?: false},
            rootNotice={})}}
        ui.onNodeWithTag("explore.seller.open").assertExists()
        ui.onNodeWithTag("explore.publicProfile.open").performScrollTo().performClick()
        ui.onNodeWithTag("explore.publicProfile.basic").assertExists()
        ui.onNodeWithText("Pessoa QA").assertExists()
        ui.onNodeWithText("Bio QA").assertExists()
        ui.onNodeWithTag("explore.seller.report").assertDoesNotExist()
        ui.onNodeWithTag("explore.seller.block").assertDoesNotExist()
        ui.onNodeWithTag("explore.share.seller."+p.seller).assertDoesNotExist()
        ui.runOnIdle{
            assertEquals(listOf(p.seller),p.profileReads);assertEquals(0,p.reputations)
            assertEquals(0,p.catalogs);assertEquals(0,p.actions);assertNull(c.state.active);assertNotNull(ticket)
        }
        ui.onNodeWithTag("explore.back").performClick()
        ui.onNodeWithTag("explore.deck."+p.item.id).assertExists()
        ui.runOnIdle{assertFalse(c.androidDirectProfileActive());assertNull(c.state.seller);assertFalse(c.retireAndroidPublicProfile(checkNotNull(ticket)))}
    }
    @Test fun guestInternalTapRequestsSignInWithoutProfileReadOrPendingData(){
        val p=Port(false);val c=ExploreController(p);c.start();c.openListing(p.item.id)
        val requested=mutableListOf<String>()
        ui.setContent{MaterialTheme{ExploreScreenWithInternalProfile(c,onGuestAction={_,_,_->error("Wrong item continuation")},
            onInternalProfile={requested+=it})}}
        ui.onNodeWithText("Entrar para ver perfil público").assertExists()
        ui.onNodeWithTag("explore.publicProfile.open").performScrollTo().performClick()
        ui.runOnIdle{
            assertEquals(listOf(p.seller),requested);assertTrue(p.profileReads.isEmpty())
            assertNull(c.state.seller);assertFalse(c.androidDirectProfileActive())
        }
    }
    @Test fun internalProfileUnavailableNeverShowsSellerOrAdmittedActions(){
        val p=Port();p.unavailable=true;val c=ExploreController(p);c.start();c.openListing(p.item.id)
        var ticket:AndroidPublicProfileRead?=null
        ui.setContent{MaterialTheme{ExploreScreenWithInternalProfileRootNotice(c,onProfileSavedBack=null,
            onInternalProfile={id->ticket=c.openAndroidPublicProfile(id){true}},
            onInternalProfileBack={ticket?.let(c::retireAndroidPublicProfile)?:false},rootNotice={})}}
        ui.onNodeWithTag("explore.publicProfile.open").performScrollTo().performClick()
        ui.onNodeWithText("Perfil indisponível.").assertExists()
        ui.onNodeWithText("Pessoa QA").assertDoesNotExist()
        ui.onNodeWithTag("explore.seller.report").assertDoesNotExist()
        ui.runOnIdle{
            assertEquals(listOf(p.seller),p.profileReads);assertNull(c.state.seller)
            assertEquals(0,p.actions);assertEquals(0,p.reputations);assertEquals(0,p.catalogs)
        }
    }
}
