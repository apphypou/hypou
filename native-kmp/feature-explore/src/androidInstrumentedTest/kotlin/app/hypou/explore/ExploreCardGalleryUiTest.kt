package app.hypou.explore

import androidx.activity.ComponentActivity
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ExploreCardGalleryUiTest {
    @get:Rule val ui=createAndroidComposeRule<ComponentActivity>()
    private val item=ExploreAd("gallery","seller","Câmera","Eletrônicos",5500,
        imageUrls=listOf("front","back"),photoFrames=listOf(ExplorePhotoFrame(),ExplorePhotoFrame(13.0,25.0,2.0)),
        video=ExploreVideo("clip","poster"))
    private class P(val ad:ExploreAd):ExplorePort{
        var lookups=0
        override fun page(criteria:ExploreCriteria,after:ExplorePageKey?,success:(ExploreBatch)->Unit,failure:()->Unit)=success(ExploreBatch(listOf(ad),null))
        override fun listing(id:String,success:(ExploreAd?)->Unit,failure:()->Unit){lookups++;success(ad.takeIf{it.id==id})}
        override fun advertiser(id:String,success:(Advertiser?)->Unit,failure:()->Unit)=success(null)
    }
    @Test fun photoControlsKeepCurrentAdAndVideoOpensOnlyAfterExplicitTap() {
        val p=P(item);val c=ExploreController(p);c.start();var offers=0
        ui.setContent{MaterialTheme{ExploreDiscoveryDeck(item,ExploreSavedState(),c,true,{offers++},{},
            renderPhoto={source,frame->Text("fixture: $source / ${frame.scale}")})}}
        ui.onNodeWithText("Foto 1 de 3").assertExists();ui.onNodeWithText("fixture: front / 1.0").assertExists()
        ui.onNodeWithTag("explore.gallery.next").performScrollTo().performClick()
        ui.onNodeWithText("Foto 2 de 3").assertExists();ui.onNodeWithText("fixture: back / 2.0").assertExists()
        ui.onNodeWithTag("explore.gallery.next").performScrollTo().performClick()
        ui.onNodeWithText("Vídeo 3 de 3").assertExists()
        ui.onNodeWithText("fixture: poster / 1.0").assertExists()
        ui.runOnIdle {assertEquals(0,offers);assertEquals(0,p.lookups);assertEquals(listOf("gallery"),c.state.rows.map{it.id})}
        ui.onNodeWithTag("explore.gallery.video").performScrollTo().performClick()
        ui.runOnIdle{assertEquals(0,offers);assertEquals(1,p.lookups);assertEquals(ExploreSurface.DETAIL,c.state.surface)}
    }
    @Test fun switchingItemResetsGalleryAndEmptyMediaHasNoNavigation() {
        var ad by mutableStateOf(item);val c=ExploreController(P(item))
        ui.setContent{MaterialTheme{ExploreDiscoveryDeck(ad,ExploreSavedState(),c,false,{},{},renderPhoto={url,_->Text("fixture: $url")})}}
        ui.onNodeWithTag("explore.gallery.previous").performScrollTo().performClick()
        ui.onNodeWithText("Vídeo 3 de 3").assertExists()
        ui.runOnIdle {ad=item.copy(id="outro",imageUrls=listOf("lateral"),video=null)}
        ui.onNodeWithText("fixture: lateral").assertExists();ui.onNodeWithTag("explore.gallery.next").assertDoesNotExist()
        ui.runOnIdle {ad=ad.copy(imageUrls=emptyList())}
        ui.onNodeWithText("Sem foto disponível").assertExists();ui.onNodeWithTag("explore.gallery.video").assertDoesNotExist()
    }
}
