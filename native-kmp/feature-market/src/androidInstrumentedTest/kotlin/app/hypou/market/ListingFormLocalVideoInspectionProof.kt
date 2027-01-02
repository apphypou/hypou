package app.hypou.market

import android.os.Build
import android.net.Uri
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.ActivityOptionsCompat
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Rule
import org.junit.Test

/**
 * Synthetic UI only. These tests never launch a picker, camera, recorder,
 * provider, upload, actual account or backend. The independent frame test
 * verifies a neutral generated stream in the real private preview lease.
 */
class ListingFormLocalVideoInspectionProof {
    @get:Rule val ui=createAndroidComposeRule<ComponentActivity>()
    private val owner="00000000-0000-4000-8000-000000000001"
    private val item="00000000-0000-4000-8000-000000000002"
    private val origin="https://fixture.example.invalid"
    private inner class Port:MarketRepository by MarketFixture(){
        var prices=0;var saves=0;var staged=0
        override suspend fun price(listing:MarketListing):MarketPriceReview{prices++;error("Unexpected price")}
        override suspend fun save(listing:MarketListing):MarketModeration{saves++;error("Unexpected save")}
    }
    private class FixtureRegistry:ActivityResultRegistry(),ActivityResultRegistryOwner {
        override val activityResultRegistry:ActivityResultRegistry get()=this
        val launches=mutableListOf<Int>()
        override fun <I,O> onLaunch(requestCode:Int,contract:ActivityResultContract<I,O>,input:I,options:ActivityOptionsCompat?){
            check(contract is ActivityResultContracts.PickVisualMedia)
            check((input as PickVisualMediaRequest).mediaType==ActivityResultContracts.PickVisualMedia.VideoOnly)
            launches+=requestCode
            // Deliberately no platform launch or resolver/provider access.
        }
    }
    private fun binding(port:Port,enabled:Boolean=true)=
        ListingFormLocalVideoInspectionBinding(port,origin,owner,{true},enabled)
    private fun mount(port:Port,authority:ListingFormLocalVideoInspectionBinding?){
        ui.setContent{MaterialTheme{
            ListingForm(port,null,{_,_->port.staged++},localVideoInspection=authority){}
        }}
    }
    private fun scroll(m:SemanticsMatcher)=ui.onNode(hasScrollToIndexAction()).performScrollToNode(m)
    private fun noWrites(port:Port)=ui.runOnIdle{check(port.prices==0 && port.saves==0 && port.staged==0)}
    @Test fun defaultOffDoesNotMountInspectionAndOrdinarySubmitRemains(){
        val port=Port();mount(port,binding(port,false))
        ui.onNodeWithTag("listing.video.local.status").assertDoesNotExist()
        scroll(hasText("Enviar para análise"))
        ui.onNodeWithText("Enviar para análise").assertExists()
        noWrites(port)
    }
    @Test fun explicitLocalInspectionHasNoOrdinarySaveAndNeverAutoLaunches(){
        check(Build.VERSION.SDK_INT>=27)
        val port=Port();mount(port,binding(port))
        ui.onNodeWithTag("listing.video.local.status").assertTextEquals("Nenhum quadro de vídeo validado.")
        ui.onNodeWithText("Escolher vídeo").assertIsEnabled()
        ui.onNodeWithTag("listing.video.local.verify").assertIsNotEnabled()
        scroll(hasText("Voltar"))
        ui.onNodeWithText("Enviar para análise").assertDoesNotExist()
        ui.onNodeWithText("Voltar").performClick()
        ui.onNodeWithText("Descartar alterações?").assertExists()
        ui.onNodeWithText("A inspeção será encerrada. O anúncio não será enviado.").assertExists()
        noWrites(port)
    }
    @Test fun mismatchedRepositoryCannotAcquireInspectionOrFallbackToPhotoSave(){
        val port=Port();mount(port,binding(Port()))
        ui.onNodeWithTag("listing.video.local.status").assertTextEquals("Inspeção de vídeo indisponível.")
        ui.onNodeWithText("Escolher vídeo").assertDoesNotExist()
        scroll(hasText("Voltar"))
        ui.onNodeWithText("Enviar para análise").assertDoesNotExist();noWrites(port)
    }
    @Test fun retiredOrRemovedBindingNeverDowngradesMountedFormToOrdinarySave(){
        check(Build.VERSION.SDK_INT>=27)
        val port=Port();val admitted=binding(port)
        val authority=mutableStateOf<ListingFormLocalVideoInspectionBinding?>(admitted)
        ui.setContent{MaterialTheme{
            ListingForm(port,null,{_,_->port.staged++},localVideoInspection=authority.value){}
        }}
        ui.onNodeWithText("Escolher vídeo").assertExists()
        ui.runOnIdle{admitted.retire();authority.value=null}
        ui.onNodeWithTag("listing.video.local.status").assertTextEquals("Inspeção encerrada.")
        ui.onNodeWithText("Escolher vídeo").assertDoesNotExist()
        scroll(hasText("Voltar"))
        ui.onNodeWithText("Enviar para análise").assertDoesNotExist()
        ui.runOnIdle{authority.value=binding(port)}
        ui.onNodeWithTag("listing.video.local.status").assertTextEquals("Inspeção encerrada.")
        ui.onNodeWithText("Escolher vídeo").assertDoesNotExist();noWrites(port)
    }
    @Test fun explicitSyntheticPickerResultRetainsLocalOnlySelectionUntilRemoved(){
        check(Build.VERSION.SDK_INT>=27)
        val port=Port();val admitted=binding(port);val registry=FixtureRegistry()
        ui.setContent{MaterialTheme{CompositionLocalProvider(LocalActivityResultRegistryOwner provides registry){
            ListingForm(port,null,{_,_->port.staged++},localVideoInspection=admitted){}
        }}}
        ui.runOnIdle{check(registry.launches.isEmpty())}
        ui.onNodeWithText("Escolher vídeo").performClick()
        ui.runOnIdle{
            check(registry.launches.size==1)
            // Synthetic URI marker only; never click Conferir, never resolve/open it.
            check(registry.dispatchResult(registry.launches.single(),Uri.parse("content://fixture.invalid/unopened")))
        }
        ui.onNodeWithText("Vídeo selecionado. Confira localmente.").assertExists()
        ui.onNodeWithTag("listing.video.local.verify").assertIsEnabled()
        scroll(hasText("Voltar"))
        ui.onNodeWithText("Enviar para análise").assertDoesNotExist()
        ui.onNodeWithText("Remover vídeo").performClick()
        ui.onNodeWithTag("listing.video.local.verify").assertIsNotEnabled()
        ui.onNodeWithText("Escolher vídeo").assertExists()
        ui.runOnIdle{check(registry.launches.size==1)};noWrites(port)
    }
    @Test fun lateExplicitRequestCanOnlyTombstoneOrdinarySubmitNotAcquireANewForm() {
        check(Build.VERSION.SDK_INT>=27)
        val port=Port()
        val authority=mutableStateOf<ListingFormLocalVideoInspectionBinding?>(null)
        ui.setContent{MaterialTheme{
            ListingForm(port,null,{_,_->port.staged++},localVideoInspection=authority.value){}
        }}
        scroll(hasText("Enviar para análise"))
        ui.onNodeWithText("Enviar para análise").assertExists()
        val late=binding(port)
        ui.runOnIdle{authority.value=late}
        ui.onNodeWithTag("listing.video.local.status").assertTextEquals("Inspeção de vídeo indisponível.")
        ui.onNodeWithText("Escolher vídeo").assertDoesNotExist()
        scroll(hasText("Voltar"));ui.onNodeWithText("Enviar para análise").assertDoesNotExist()
        ui.runOnIdle{authority.value=null}
        ui.onNodeWithTag("listing.video.local.status").assertTextEquals("Inspeção de vídeo indisponível.")
        scroll(hasText("Voltar"));ui.onNodeWithText("Enviar para análise").assertDoesNotExist()
        ui.runOnIdle{check(late.claim(port,null,item)==null)};noWrites(port)
    }
    @Test fun exactAdmissionIsOneShotAndRejectsExistingListing(){
        check(Build.VERSION.SDK_INT>=27)
        val port=Port();val one=binding(port)
        run{
            val listing=MarketListing(item,"Livro de teste","Descricao","Livros","used","BH",2000,1,
                emptyList(),false,editing=true)
            check(one.claim(port,listing,item)==null)
            check(one.claim(Port(),null,item)==null)
            val picker=checkNotNull(one.claim(port,null,item))
            check(picker.scope==ListingVideoScope(origin,owner,item));check(picker.active())
            check(one.claim(port,null,item)==null)
            one.retire();check(!picker.active());check(one.claim(port,null,item)==null)
            var current=true
            val changing=ListingFormLocalVideoInspectionBinding(port,origin,owner,{current},true)
            val old=checkNotNull(changing.claim(port,null,item))
            current=false;check(!old.active())
            current=true;check(!old.active());check(changing.claim(port,null,item)==null)
        }
    }
}
