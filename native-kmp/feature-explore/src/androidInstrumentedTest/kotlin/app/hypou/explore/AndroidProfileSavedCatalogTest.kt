package app.hypou.explore

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.junit.Rule
import org.junit.Test

/** Synthetic read-only Profile route. No provider, account, saved mutation or network. */
class AndroidProfileSavedCatalogTest {
    @get:Rule val ui=createComposeRule()
    private val owner="11111111-1111-4111-8111-111111111111"
    private val seller="22222222-2222-4222-8222-222222222222"
    private val item="33333333-3333-4333-8333-333333333333"
    private val ad=ExploreAd(item,seller,"Livro salvo","Livros",2000)
    @Test fun profileSavedReadOnlySelectionAndBackUseCurrentRoute(){
        var reads=0;var backs=0
        val opened=mutableListOf<ProfileSavedListingReceipt>()
        val active=mutableStateOf(true)
        val reader=ProfileSavedCatalogReader(owner,7){reads++;listOf(ad)}
        ui.setContent{MaterialTheme{
            ProfileSavedCatalogScreen(reader,{active.value},{opened+=it},{backs++})
        }}
        ui.onNodeWithTag("profile.saved.catalog").assertIsDisplayed()
        ui.onNodeWithText("Remover").assertDoesNotExist()
        ui.onNodeWithTag("profile.saved.item."+item).performClick()
        ui.runOnIdle{
            val route=opened.single()
            check(route.owner==owner && route.route==7L && route.itemID==item && reads==1)
        }
        ui.onNodeWithText("Voltar ao perfil").performClick()
        ui.runOnIdle{check(backs==1);active.value=false}
        ui.onNodeWithTag("profile.saved.item."+item).assertDoesNotExist()
        ui.onNodeWithText("Voltar ao perfil").performTouchInput{click(center)}
        ui.runOnIdle{check(opened.size==1 && backs==1 && reads==1)}
    }
    @Test fun profileSavedFailureRetriesReadOnlyAndTrueEmptyIsDistinct(){
        var reads=0
        val reader=ProfileSavedCatalogReader(owner,8){
            reads++
            if(reads==1)error("Synthetic read unavailable") else emptyList()
        }
        ui.setContent{MaterialTheme{ProfileSavedCatalogScreen(reader,{true},{error("No selection")},{})}}
        ui.onNodeWithText("Não foi possível carregar os itens salvos.").assertIsDisplayed()
        ui.onNodeWithText("Nenhum anúncio ativo nos seus salvos.").assertDoesNotExist()
        ui.onNodeWithText("Tentar novamente").performClick()
        ui.onNodeWithText("Nenhum anúncio ativo nos seus salvos.").assertIsDisplayed()
        ui.runOnIdle{check(reads==2)}
    }
    @Test fun retiredReadCannotPublishRowsOrDeliverSelection(){
        val active=mutableStateOf(true)
        val release=CompletableDeferred<Unit>()
        val started=CompletableDeferred<Unit>()
        val finished=CompletableDeferred<Unit>()
        var opens=0
        val reader=ProfileSavedCatalogReader(owner,9){
            started.complete(Unit)
            withContext(NonCancellable){release.await();finished.complete(Unit);listOf(ad)}
        }
        ui.setContent{MaterialTheme{
            if(active.value)ProfileSavedCatalogScreen(reader,{active.value},{opens++},{})
            else androidx.compose.material3.Text("Perfil inicial")
        }}
        try{
            ui.waitUntil(5_000){started.isCompleted}
            ui.runOnIdle{active.value=false}
            release.complete(Unit)
            ui.waitUntil(5_000){finished.isCompleted}
            ui.onNodeWithText("Perfil inicial").assertIsDisplayed()
            ui.onNodeWithTag("profile.saved.item."+item).assertDoesNotExist()
            ui.runOnIdle{check(opens==0)}
        }finally{release.complete(Unit)}
    }

    @Test fun savedOriginSellerBackReturnsDetailThenDetailBackReturnsProfile(){
        val port=object:ExplorePort{
            override fun page(criteria:ExploreCriteria,after:ExplorePageKey?,success:(ExploreBatch)->Unit,failure:()->Unit){
                success(ExploreBatch(emptyList(),null))
            }
            override fun listing(id:String,success:(ExploreAd?)->Unit,failure:()->Unit){success(ad.takeIf{it.id==id})}
            override fun advertiser(id:String,success:(Advertiser?)->Unit,failure:()->Unit){
                success(Advertiser(seller,"Perfil anunciante","BH").takeIf{it.id==id})
            }
        }
        val controller=ExploreController(port)
        check(controller.openSharedListing(item))
        val returned=mutableStateOf(false)
        ui.setContent{MaterialTheme{
            if(returned.value)androidx.compose.material3.Text("Perfil salvos")
            else ExploreScreenWithRootNotice(controller,onProfileSavedBack={controller.back();returned.value=true},rootNotice={})
        }}
        ui.onNodeWithTag("explore.detail."+item).assertIsDisplayed()
        ui.onNodeWithTag("explore.seller.open").performScrollTo().performClick()
        ui.onNodeWithTag("explore.seller."+seller).assertIsDisplayed()
        ui.onNodeWithTag("explore.back").performClick()
        ui.onNodeWithTag("explore.detail."+item).assertIsDisplayed()
        ui.runOnIdle{check(!returned.value && controller.state.surface==ExploreSurface.DETAIL)}
        ui.onNodeWithTag("explore.back").performClick()
        ui.onNodeWithText("Perfil salvos").assertIsDisplayed()
        ui.runOnIdle{check(controller.state.surface==ExploreSurface.FEED)}
    }

}
