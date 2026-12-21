package app.hypou.market
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.core.app.ActivityOptionsCompat
import androidx.core.content.FileProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MarketNativeUITest {
    @get:Rule val ui=createComposeRule()
    private val target="33333333-3333-4333-8333-333333333333"
    private val seller="22222222-2222-4222-8222-222222222222"
    private val buyer="11111111-1111-4111-8111-111111111111"
    private fun scroll(label:String){ui.onNode(hasScrollAction()).performScrollToNode(hasText(label))}
    private class Registry:ActivityResultRegistry(), ActivityResultRegistryOwner {
        override val activityResultRegistry:ActivityResultRegistry get()=this
        var code:Int?=null
        override fun <I,O> onLaunch(requestCode:Int,contract:ActivityResultContract<I,O>,input:I,options:ActivityOptionsCompat?) {code=requestCode}
        fun deliver(uri:Uri){val rc=checkNotNull(code);code=null;dispatchResult(rc,uri)}
    }
    @Test fun latePickerResultAfterReplacingAccountCannotStageIntoTheNextSession(){
        val a=MarketFixture();val b=MarketFixture();val member=mutableStateOf(a)
        val registry=Registry();val nA=AtomicInteger();val nB=AtomicInteger()
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val testContext=instrumentation.context;val app=instrumentation.targetContext
        val dir=File(testContext.cacheDir,"market-qa-fixtures").apply{mkdirs()}
        val file=File.createTempFile("synthetic-", ".png",dir)
        val bitmap=Bitmap.createBitmap(2,2,Bitmap.Config.ARGB_8888)
        try {file.outputStream().use{check(bitmap.compress(Bitmap.CompressFormat.PNG,100,it))}}finally{bitmap.recycle()}
        val uri=FileProvider.getUriForFile(testContext,testContext.packageName+".marketqa.fileprovider",file)
        testContext.grantUriPermission(app.packageName,uri,Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try {
            ui.setContent {CompositionLocalProvider(LocalActivityResultRegistryOwner provides registry){
                val current=member.value
                key(current){MarketScreen(current,{_,encoded->check(encoded.size>4);if(current===a)nA.incrementAndGet() else nB.incrementAndGet()})}
            }}
            ui.onNodeWithText("Criar anúncio").performClick();scroll("Escolher foto");ui.onNodeWithText("Escolher foto").performClick()
            // Positive control: the very same synthetic URI is accepted by the actual loader & stager.
            ui.runOnIdle{registry.deliver(uri)};ui.waitUntil(10000){nA.get()==1}
            var oldCode=-1;ui.onNodeWithText("Escolher foto").performClick();ui.runOnIdle{oldCode=checkNotNull(registry.code);member.value=b}
            ui.onNodeWithText("Criar anúncio").performClick();scroll("Escolher foto");ui.onNodeWithText("Fotos: 0/10").assertExists()
            ui.runOnIdle{registry.deliver(uri)}
            // Prove B's fresh registration accepts a genuine return rather than asserting absence on an unusable picker.
            ui.onNodeWithText("Escolher foto").performClick();ui.runOnIdle{assertNotEquals(oldCode,checkNotNull(registry.code));registry.deliver(uri)};ui.waitUntil(10000){nB.get()>=1}
            ui.waitForIdle();assertEquals(1,nA.get());assertEquals(1,nB.get())
        } finally {testContext.revokeUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);file.delete()}
    }
    @Test fun selectedOfferIsDisplayedButOnlyAnExplicitAffordableConfirmationSends(){
        val confirmed=mutableListOf<MarketOffer>();val opens=AtomicInteger()
        val fake=object:MarketRepository by MarketFixture(),MarketProposals{
            override suspend fun proposalContext(target:String):MarketProposalContext {
                opens.incrementAndGet();return MarketProposalContext(buyer,MarketTarget(target,seller,"Console de teste",10000,10,15),emptyList(),true)
            }
            override suspend fun confirmProposal(context:MarketProposalContext,offer:MarketOffer):String {
                check(context.target.id==target && context.target.seller==seller);check(context.assess(offer.lines,offer.cash).enabled)
                confirmed+=offer;return offer.requestId
            }
        }
        ui.setContent{MarketScreen(fake,{_,_->error("must not stage")},offerTarget=target,expectedSeller=seller)}
        ui.onNodeWithText("Console de teste").assertExists();scroll("Enviar proposta");ui.onNodeWithText("Enviar proposta").assertIsNotEnabled()
        ui.runOnIdle{assertEquals(1,opens.get());assertTrue(confirmed.isEmpty())}
        scroll("Dinheiro (R$)");ui.onNodeWithText("Dinheiro (R$)").performTextInput("100,00")
        scroll("Enviar proposta");ui.onNodeWithText("Enviar proposta").assertIsEnabled();ui.runOnIdle{assertTrue(confirmed.isEmpty())}
        ui.onNodeWithText("Enviar proposta").performClick()
        ui.runOnIdle{assertEquals(1,confirmed.size);assertEquals(target,confirmed.single().target);assertEquals(10000,confirmed.single().cash)}
    }
}
