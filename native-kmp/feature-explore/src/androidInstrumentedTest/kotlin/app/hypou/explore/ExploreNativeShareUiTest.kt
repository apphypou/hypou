package app.hypou.explore

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CopyOnWriteArrayList

/** The system chooser is built but never launched: only the injected synthetic
 * receiver observes the Intent. No account, network, share destination or send. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class ExploreNativeShareUiTest {
    @get:Rule val ui=createAndroidComposeRule<ComponentActivity>()
    private fun id(n:Int)="00000000-0000-4000-8000-"+n.toString().padStart(12,'0')
    private val seller=Advertiser(id(3),"Perfil público","private location","private bio")
    private val a=ExploreAd(id(1),seller.id,"Câmera","Eletrônicos",12500,description="private note")
    private val b=a.copy(id=id(2),name="Monitor")
    private inner class Port:ExplorePort,ExploreLivePort{
        override val signedIn=true
        override fun page(criteria:ExploreCriteria,after:ExplorePageKey?,success:(ExploreBatch)->Unit,failure:()->Unit)=success(ExploreBatch(listOf(a,b),null))
        override fun listing(id:String,success:(ExploreAd?)->Unit,failure:()->Unit)=success(listOf(a,b).singleOrNull{it.id==id})
        override fun advertiser(id:String,success:(Advertiser?)->Unit,failure:()->Unit)=success(seller.takeIf{it.id==id})
        override fun offerCandidate(id:String,success:(ExploreAd?)->Unit,failure:()->Unit)=error("Unexpected offer")
        override fun availability(id:String,success:(Boolean)->Unit,failure:()->Unit)=success(true)
        override fun reputation(sellerId:String,success:(SellerReputation)->Unit,failure:()->Unit)=success(SellerReputation(0,null,null))
    }
    private val launched=CopyOnWriteArrayList<Intent>()
    private fun show(demo:Boolean=false,launch:(Intent)->Unit={launched.add(it)}):ExploreController {
        val c=ExploreController(Port());c.start()
        ui.setContent{
            MaterialTheme {
                CompositionLocalProvider(LocalExploreShareLauncher provides launch){
                    ExploreScreen(controller=c,demo=demo,photo={})
                }
            }
        }
        return c
    }
    @Suppress("DEPRECATION")
    private fun assertChooser(intent:Intent,title:String,text:String,url:String){
        assertEquals(Intent.ACTION_CHOOSER,intent.action)
        val send=checkNotNull(intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT))
        assertEquals(Intent.ACTION_SEND,send.action);assertEquals("text/plain",send.type)
        assertEquals(title,send.getStringExtra(Intent.EXTRA_SUBJECT))
        assertEquals(text+"\n"+url,send.getStringExtra(Intent.EXTRA_TEXT))
        assertEquals(setOf(Intent.EXTRA_SUBJECT,Intent.EXTRA_TEXT),send.extras?.keySet())
        assertNull(send.data);assertNull(send.clipData);assertNull(send.component);assertNull(send.getPackage())
        assertEquals(0,send.flags and (Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION))
    }
    private fun scrollListTo(tag:String){
        ui.onNodeWithTag("explore.feed").performScrollToNode(hasTestTag(tag))
    }
    @Test fun explicitReadyListAndDetailTapsBuildExactChooserWithoutSending() {
        val c=show()
        ui.onNodeWithTag("explore.viewMode").performClick()
        val listTag="explore.share.item.feed."+b.id
        scrollListTo(listTag)
        ui.runOnIdle {assertTrue(launched.isEmpty())}
        ui.onNodeWithTag(listTag).assertHasClickAction().performClick()
        ui.runOnIdle {
            assertEquals(1,launched.size)
            assertChooser(launched.single(),"Monitor — Hypou","Olha esse item no Hypou: Monitor por R$ 125,00! Quer trocar?","https://app.hypou.app/item/"+b.id)
            assertEquals(ExploreSurface.FEED,c.state.surface)
        }
        val open="explore.open."+b.id
        scrollListTo(open);ui.onNodeWithTag(open).performClick()
        val detailTag="explore.share.item.detail."+b.id
        ui.onNodeWithTag(detailTag).performScrollTo().performClick()
        ui.runOnIdle {
            assertEquals(2,launched.size)
            assertChooser(launched.last(),"Monitor — Hypou","Olha esse item no Hypou: Monitor por R$ 125,00! Quer trocar?","https://app.hypou.app/item/"+b.id)
            c.disposeSession()
        }
        ui.onNodeWithTag(detailTag).assertDoesNotExist()
        ui.runOnIdle{assertEquals(2,launched.size)}
    }
    @Test fun sellerShareIsExactPublicProfileAndNeverIncludesItemOrPrivateBio() {
        val c=show()
        ui.onNodeWithTag("explore.viewMode").performClick()
        val open="explore.open."+a.id
        scrollListTo(open);ui.onNodeWithTag(open).performClick()
        ui.onNodeWithTag("explore.seller.open").performScrollTo().performClick()
        val tag="explore.share.seller."+seller.id
        ui.onNodeWithTag(tag).performScrollTo().performClick()
        ui.runOnIdle{
            assertEquals(1,launched.size)
            assertChooser(launched.single(),"Perfil público — HYPOU","Veja o perfil de Perfil público no HYPOU.","https://app.hypou.app/usuario/"+seller.id)
            c.disposeSession()
        }
        ui.onNodeWithTag(tag).assertDoesNotExist()
    }
    @Test fun chooserUnavailableShowsErrorWithoutAutomaticRetry() {
        var calls=0
        show(launch={calls++;throw ActivityNotFoundException("synthetic")})
        ui.onNodeWithTag("explore.viewMode").performClick()
        val tag="explore.share.item.feed."+a.id
        scrollListTo(tag);ui.onNodeWithTag(tag).performClick()
        ui.onNodeWithText("Não foi possível abrir o compartilhamento.").assertExists()
        ui.runOnIdle{assertEquals(1,calls)}
    }
    @Test fun demoDoesNotExposeDeckListDetailOrSellerShareEvenForUuidFixture() {
        show(demo=true)
        ui.onNodeWithText("Compartilhar").assertDoesNotExist()
        ui.onNodeWithTag("explore.viewMode").performClick()
        val share="explore.share.item.feed."+a.id
        ui.onNodeWithTag(share).assertDoesNotExist()
        val open="explore.open."+a.id
        scrollListTo(open);ui.onNodeWithTag(open).performClick()
        ui.onNodeWithTag("explore.share.item.detail."+a.id).assertDoesNotExist()
        ui.onNodeWithTag("explore.seller.open").performScrollTo().performClick()
        ui.onNodeWithTag("explore.share.seller."+seller.id).assertDoesNotExist()
        ui.runOnIdle{assertTrue(launched.isEmpty())}
    }
    @Test fun deckSharesOnlyItsCurrentCardViaFakeChooserAndNeverAutomatically() {
        val c=show()
        val aTag="explore.share.deck."+a.id
        ui.onNodeWithTag(aTag).performScrollTo().assertHasClickAction()
        ui.runOnIdle{assertTrue(launched.isEmpty())}
        ui.onNodeWithTag(aTag).performClick()
        ui.runOnIdle{
            assertEquals(1,launched.size)
            assertChooser(launched.single(),"Câmera — Hypou","Olha esse item no Hypou: Câmera por R$ 125,00! Quer trocar?","https://app.hypou.app/item/"+a.id)
            assertEquals(a.id,c.state.rows.first().id)
        }
        ui.onNodeWithTag("explore.deck.dismiss").performScrollTo().performClick()
        val bTag="explore.share.deck."+b.id
        ui.onNodeWithTag(aTag).assertDoesNotExist()
        ui.onNodeWithTag(bTag).performScrollTo()
        ui.runOnIdle{assertEquals(1,launched.size)}
        ui.onNodeWithTag(bTag).performClick()
        ui.runOnIdle{
            assertEquals(2,launched.size)
            assertChooser(launched.last(),"Monitor — Hypou","Olha esse item no Hypou: Monitor por R$ 125,00! Quer trocar?","https://app.hypou.app/item/"+b.id)
        }
    }

    @Test fun deckSecurityExceptionIsHandledWithoutAutomaticRetryOrExternalLaunch() {
        var calls=0
        show(launch={calls++;throw SecurityException("synthetic")})
        val tag="explore.share.deck."+a.id
        ui.onNodeWithTag(tag).performScrollTo().performClick()
        ui.onNodeWithText("Não foi possível abrir o compartilhamento.").assertExists()
        ui.runOnIdle{assertEquals(1,calls);assertTrue(launched.isEmpty())}
    }

}
