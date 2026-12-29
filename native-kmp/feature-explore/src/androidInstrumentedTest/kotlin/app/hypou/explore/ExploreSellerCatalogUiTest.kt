package app.hypou.explore

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** In-memory seller catalog and fresh listing response; no live media, accounts or writes. */
class ExploreSellerCatalogUiTest {
    @get:Rule val ui=createAndroidComposeRule<ComponentActivity>()
    private val first="10000000-0000-4000-8000-000000000001"
    private val second="10000000-0000-4000-8000-000000000002"
    private val seller="10000000-0000-4000-8000-000000000003"
    @Test fun visibleSellerCatalogOpensFreshSelectedListingOnlyOnTap(){
        val calls=mutableListOf<String>();var finish:((ExploreAd?)->Unit)?=null
        val p=object:ExplorePort,ExploreLivePort,ExploreSellerCatalogPort {
            override val signedIn=true
            override fun page(criteria:ExploreCriteria,after:ExplorePageKey?,success:(ExploreBatch)->Unit,failure:()->Unit)=success(ExploreBatch(listOf(ExploreAd(first,seller,"Livro A","Livros",3000)),null))
            override fun listing(id:String,success:(ExploreAd?)->Unit,failure:()->Unit) {
                calls+=id
                if(id==first)success(ExploreAd(first,seller,"Livro A","Livros",3000))else finish=success
            }
            override fun advertiser(id:String,success:(Advertiser?)->Unit,failure:()->Unit)=success(Advertiser(seller,"Perfil de teste"))
            override fun reputation(sellerId:String,success:(SellerReputation)->Unit,failure:()->Unit)=success(SellerReputation(0,null,null))
            override fun availability(id:String,success:(Boolean)->Unit,failure:()->Unit)=success(true)
            override fun offerCandidate(id:String,success:(ExploreAd?)->Unit,failure:()->Unit)=error("No offer")
            override fun supportsSellerCatalog(sellerId:String)=sellerId==seller
            override fun sellerCatalog(sellerId:String,cursor:ExploreSellerCatalogCursor?,success:(ExploreSellerCatalogPage)->Unit,failure:()->Unit)=success(
                ExploreSellerCatalogPage(listOf(ExploreSellerCatalogItem(second,seller,"Livro B","Livros","BH",4000)),null))
        }
        val c=ExploreController(p);c.start();c.openListing(first);c.showSeller(0)
        ui.setContent{MaterialTheme{ExploreScreen(c,demo=true)}}
        val entry=ui.onNodeWithTag("explore.seller.listing."+second)
        entry.performScrollTo().assertIsDisplayed()
        ui.runOnIdle{assertEquals(listOf(first),calls)}
        entry.performClick()
        ui.runOnIdle{assertEquals(listOf(first,second),calls);assertNull(c.state.active);checkNotNull(finish)(ExploreAd(second,seller,"Livro atualizado","Livros",5000))}
        ui.onNodeWithTag("explore.detail."+second).assertIsDisplayed()
        ui.onNodeWithText("Livro atualizado").assertIsDisplayed()
        ui.onNodeWithTag("explore.seller.listing."+second).assertDoesNotExist()
    }
}
