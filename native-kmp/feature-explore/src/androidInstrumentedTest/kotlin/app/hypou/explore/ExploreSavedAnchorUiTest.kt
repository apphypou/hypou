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
class ExploreSavedAnchorUiTest {
    @get:Rule val ui=createAndroidComposeRule<ComponentActivity>()
    private class Port(prefix:String="saved"):ExplorePort,ExploreSavedPort{
        private val all=(0 until 60).map{ExploreAd("$prefix-$it","seller-$it","Produto $it","Livros",1000L+it)}
        var catalog=all
        var catalogReads=0
        var writes=0
        override val supportsSaved=true
        override fun page(criteria:ExploreCriteria,after:ExplorePageKey?,success:(ExploreBatch)->Unit,failure:()->Unit)=success(ExploreBatch(all,null))
        override fun listing(id:String,success:(ExploreAd?)->Unit,failure:()->Unit)=success(all.find{it.id==id})
        override fun advertiser(id:String,success:(Advertiser?)->Unit,failure:()->Unit)=success(null)
        override fun savedIds(ok:(Set<String>)->Unit,fail:()->Unit)=ok(catalog.map{it.id}.toSet())
        override fun savedCatalog(ok:(List<ExploreAd>)->Unit,fail:()->Unit){catalogReads++;ok(catalog)}
        override fun setSaved(id:String,wanted:Boolean,ok:()->Unit,fail:()->Unit){writes++;fail()}
    }
    private fun openSaved(index:Int,id:String){
        ui.onNodeWithTag("explore.saved.open").performClick()
        ui.onNodeWithTag("explore.saved.list").performScrollToIndex(index)
        ui.onNodeWithTag("explore.saved.item."+id).assertIsDisplayed().performClick()
        ui.onNodeWithTag("explore.detail."+id).assertExists()
    }
    @Test fun freshReorderedCatalogRestoresSelectedItemRatherThanOldIndex(){
        val p=Port();val c=ExploreController(p)
        ui.setContent{MaterialTheme{ExploreScreen(c,demo=true)}}
        openSaved(12,"saved-12")
        ui.runOnIdle{
            val selected=p.catalog.single{it.id=="saved-12"}
            p.catalog=p.catalog.filterNot{it.id==selected.id}.toMutableList().apply{add(45,selected)}
            assertEquals(45,p.catalog.indexOf(selected));assertEquals(1,p.catalogReads)
        }
        ui.onNodeWithTag("explore.back").performClick()
        ui.onNodeWithTag("explore.saved.catalog").assertExists()
        // Do not scroll after return: the fresh, reordered result itself must restore the selected ID.
        ui.onNodeWithTag("explore.saved.item.saved-12").assertIsDisplayed()
        ui.runOnIdle{assertEquals(2,p.catalogReads);assertEquals(0,p.writes)}
    }
    @Test fun removedAnchorReturnsToFreshStartAndOwnerReplacementNeverInheritsAnchor(){
        val p=Port();var owner by mutableStateOf(ExploreController(p))
        ui.setContent{MaterialTheme{ExploreScreen(owner,demo=true)}}
        openSaved(12,"saved-12")
        ui.runOnIdle{p.catalog=p.catalog.filterNot{it.id=="saved-12"}}
        ui.onNodeWithTag("explore.back").performClick()
        ui.onNodeWithTag("explore.saved.catalog").assertExists()
        ui.onNodeWithTag("explore.saved.item.saved-12").assertDoesNotExist()
        ui.onNodeWithTag("explore.saved.item.saved-0").assertIsDisplayed()
        val next=Port("new")
        ui.runOnIdle{assertEquals(2,p.catalogReads);owner.disposeSession();owner=ExploreController(next)}
        ui.onNodeWithTag("explore.saved.catalog").assertDoesNotExist()
        ui.onNodeWithTag("explore.saved.open").performClick()
        ui.onNodeWithTag("explore.saved.item.new-0").assertIsDisplayed()
        ui.onNodeWithTag("explore.saved.item.saved-0").assertDoesNotExist()
        ui.runOnIdle{assertEquals(1,next.catalogReads);assertEquals(0,p.writes+next.writes)}
    }
}
