package app.hypou.explore

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ExploreSavedUiTest {
    @get:Rule val ui=createAndroidComposeRule<ComponentActivity>()

    private class Port(override val supportsSaved:Boolean=true):ExplorePort,ExploreSavedPort {
        val ad=ExploreAd("item","seller","Câmera","Eletrônicos",13500)
        val membership=mutableSetOf<String>()
        val writes=mutableListOf<Boolean>()
        var failRead=false
        var deferWrite=false
        var finishWrite:(()->Unit)?=null
        override fun page(criteria:ExploreCriteria,after:ExplorePageKey?,success:(ExploreBatch)->Unit,failure:()->Unit)=success(ExploreBatch(listOf(ad),null))
        override fun listing(id:String,success:(ExploreAd?)->Unit,failure:()->Unit)=success(ad.takeIf { it.id==id })
        override fun advertiser(id:String,success:(Advertiser?)->Unit,failure:()->Unit)=success(Advertiser(id,"Perfil"))
        override fun savedIds(ok:(Set<String>)->Unit,fail:()->Unit){if(failRead)fail() else ok(membership.toSet())}
        override fun savedCatalog(ok:(List<ExploreAd>)->Unit,fail:()->Unit)=ok(listOfNotNull(ad.takeIf{it.id in membership}))
        override fun setSaved(id:String,wanted:Boolean,ok:()->Unit,fail:()->Unit){
            writes+=wanted
            val commit={if(wanted)membership.add(id) else membership.remove(id);ok()}
            if(deferWrite)finishWrite=commit else commit()
        }
    }
    @Test fun receiptGatesMembershipAndSavedDetailReturnsToFreshCatalog() {
        val p=Port().apply {deferWrite=true};val c=ExploreController(p)
        ui.setContent{MaterialTheme{ExploreScreen(c,demo=true)}}
        val save=ui.onNodeWithTag("explore.save.item")
        save.performClick().assertIsNotEnabled()
        ui.runOnIdle {assertTrue(p.membership.isEmpty()); assertEquals(listOf(true),p.writes); p.finishWrite?.invoke()}
        ui.onNodeWithText("Remover dos salvos").assertExists()
        ui.onNodeWithTag("explore.saved.open").performClick()
        ui.onNodeWithTag("explore.saved.item.item").performClick()
        ui.onNodeWithTag("explore.detail.item").assertExists()
        ui.onNodeWithTag("explore.back").performClick()
        ui.onNodeWithTag("explore.saved.catalog").assertExists()
        ui.runOnIdle{p.deferWrite=false}
        ui.onNodeWithText("Remover",substring=false).performClick()
        ui.onNodeWithText("Nenhum anúncio ativo nos seus salvos.").assertExists()
        ui.runOnIdle{assertEquals(listOf(true,false),p.writes);assertTrue(p.membership.isEmpty())}
    }

    @Test fun unknownMembershipRetriesOnlyReadAndIdentityReplacementClosesCatalog() {
        val p=Port().apply{failRead=true}
        var owner by mutableStateOf(ExploreController(p))
        ui.setContent{MaterialTheme{ExploreScreen(owner,demo=true)}}
        ui.onNodeWithText("Atualizar salvos").performClick()
        ui.runOnIdle{assertTrue(p.writes.isEmpty());p.failRead=false}
        ui.onNodeWithText("Atualizar salvos").performClick()
        ui.onNodeWithText("Salvar item").assertExists()
        ui.onNodeWithTag("explore.saved.open").performClick()
        ui.onNodeWithTag("explore.saved.catalog").assertExists()
        ui.runOnIdle {owner=ExploreController(Port(false))}
        ui.onNodeWithTag("explore.saved.catalog").assertDoesNotExist()
        ui.onNodeWithTag("explore.saved.open").assertDoesNotExist()
        ui.onNodeWithTag("explore.save.item").assertDoesNotExist()
    }
}
