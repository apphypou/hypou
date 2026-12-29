package app.hypou.explore

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CopyOnWriteArrayList

/** Controlled synthetic bitmaps and completion order; no URLs, sockets, backend or real users. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class ExploreGalleryLifecycleUiTest {
    @get:Rule val ui=createAndroidComposeRule<ComponentActivity>()
    private data class Request(val source:String,val result:CompletableDeferred<Bitmap?>)
    private val requests=CopyOnWriteArrayList<Request>()
    private suspend fun load(source:String):Bitmap? {
        val request=Request(source,CompletableDeferred());requests+=request
        // Simulate a loader that returns even after its original composition was cancelled.
        return withContext(NonCancellable){request.result.await()}
    }
    private fun awaitRequests(n:Int){
        ui.waitUntil(timeoutMillis=5_000L){requests.size>=n}
        assertEquals(n,requests.size)
    }
    private fun pixels(color:Int)=Bitmap.createBitmap(2,2,Bitmap.Config.ARGB_8888).also{it.eraseColor(color)}
    @After fun release(){requests.forEach{it.result.complete(null)}}
    private val item=ExploreAd("gallery-lifecycle","seller","Câmera","Eletrônicos",5500,imageUrls=listOf("front","back"))
    private class Port(val ad:ExploreAd):ExplorePort{
        var lookups=0
        override fun page(criteria:ExploreCriteria,after:ExplorePageKey?,success:(ExploreBatch)->Unit,failure:()->Unit)=success(ExploreBatch(listOf(ad),null))
        override fun listing(id:String,success:(ExploreAd?)->Unit,failure:()->Unit){lookups++;success(ad.takeIf{it.id==id})}
        override fun advertiser(id:String,success:(Advertiser?)->Unit,failure:()->Unit)=success(null)
    }
    @Test fun loadingFailureSameUrlRetryAndLatePreviousSlideCannotReplaceCurrent(){
        val p=Port(item);val c=ExploreController(p);c.start();var offers=0
        ui.setContent{MaterialTheme{ExploreDiscoveryDeck(item,ExploreSavedState(),c,true,{offers++},{},photoLoader=::load)}}
        awaitRequests(1)
        ui.onNodeWithTag("explore.thumbnail.loading",useUnmergedTree=true).assertExists()
        ui.onNodeWithTag("explore.thumbnail.failed",useUnmergedTree=true).assertDoesNotExist()
        assertTrue(requests[0].result.complete(null))
        ui.onNodeWithTag("explore.thumbnail.failed",useUnmergedTree=true).assertExists()
        ui.onNodeWithTag("explore.thumbnail.retry",useUnmergedTree=true).performScrollTo().performTouchInput{click()}
        awaitRequests(2)
        assertEquals(listOf("front","front"),requests.map{it.source})
        ui.onNodeWithTag("explore.thumbnail.loading",useUnmergedTree=true).assertExists()
        ui.onNodeWithTag("explore.gallery.next").performScrollTo().performClick()
        awaitRequests(3)
        assertEquals("back",requests[2].source)
        assertTrue(requests[1].result.complete(pixels(0xff225588.toInt())))
        ui.onNodeWithTag("explore.thumbnail.loading",useUnmergedTree=true).assertExists()
        ui.onNodeWithContentDescription("Câmera: Foto 1 de 2").assertDoesNotExist()
        assertTrue(requests[2].result.complete(pixels(0xff44aa77.toInt())))
        ui.onNodeWithContentDescription("Câmera: Foto 2 de 2").assertExists()
        ui.onNodeWithTag("explore.thumbnail.loading",useUnmergedTree=true).assertDoesNotExist()
        ui.onNodeWithTag("explore.thumbnail.failed",useUnmergedTree=true).assertDoesNotExist()
        ui.runOnIdle{
            assertEquals(0,p.lookups);assertEquals(0,offers);assertEquals(ExploreSurface.FEED,c.state.surface)
            assertEquals(listOf(item.id),c.state.rows.map{it.id})
        }
    }
    @Test fun compactWishThumbnailDoesNotIntroduceClippedRetryControls(){
        ui.setContent {
            MaterialTheme {
                Box(Modifier.size(64.dp).testTag("compact.thumbnail.frame")){
                    ExploreThumbnail("compact",loader=::load)
                }
            }
        }
        awaitRequests(1)
        val frame=ui.onNodeWithTag("compact.thumbnail.frame")
        frame.assertWidthIsEqualTo(64.dp).assertHeightIsEqualTo(64.dp)
        ui.onNodeWithTag("explore.thumbnail.loading",useUnmergedTree=true).assertDoesNotExist()
        ui.onNodeWithText("Prévia da foto indisponível").assertExists()
        requests[0].result.complete(null)
        ui.onNodeWithText("Prévia da foto indisponível").assertExists()
        ui.onNodeWithTag("explore.thumbnail.retry",useUnmergedTree=true).assertDoesNotExist()
        ui.onNodeWithTag("explore.thumbnail.failed",useUnmergedTree=true).assertDoesNotExist()
        frame.assertWidthIsEqualTo(64.dp).assertHeightIsEqualTo(64.dp)
        assertEquals(1,requests.size)
    }
    @Test fun compactLargeTextGalleryTargetsAndPoliteOrdinalRemainNative(){
        val p=Port(item);val c=ExploreController(p);c.start()
        ui.setContent {
            DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(DpSize(320.dp,640.dp)) then DeviceConfigurationOverride.FontScale(1.5f)){
                MaterialTheme{ExploreDiscoveryDeck(item,ExploreSavedState(),c,false,{},{},photoLoader=::load)}
            }
        }
        awaitRequests(1)
        requests[0].result.complete(null)
        ui.onNodeWithTag("explore.thumbnail.retry",useUnmergedTree=true).performScrollTo().performClick()
        awaitRequests(2)
        assertEquals(listOf("front","front"),requests.map{it.source})
        requests[1].result.complete(pixels(0xff225588.toInt()))
        ui.onNodeWithContentDescription("Câmera: Foto 1 de 2").assertExists()
        val position=ui.onNodeWithTag("explore.gallery.position")
        position.assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion,LiveRegionMode.Polite))
        position.assertTextEquals("Foto 1 de 2")
        for(tag in listOf("explore.gallery.previous","explore.gallery.next")){
            ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().assertHasClickAction().assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        }
        ui.onNodeWithTag("explore.gallery.previous").performClick()
        awaitRequests(3)
        requests[2].result.complete(pixels(0xff44aa77.toInt()))
        position.assertTextEquals("Foto 2 de 2")
        ui.onNodeWithContentDescription("Câmera: Foto 2 de 2").assertExists()
        ui.runOnIdle{assertEquals(0,p.lookups);assertEquals(ExploreSurface.FEED,c.state.surface)}
    }
}
