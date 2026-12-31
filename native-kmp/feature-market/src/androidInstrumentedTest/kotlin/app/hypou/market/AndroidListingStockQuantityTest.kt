package app.hypou.market

import androidx.activity.ComponentActivity
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** Synthetic inventory/receipt only; no account, network, device picker or storage. */
class AndroidListingStockQuantityTest {
    @get:Rule val ui=createAndroidComposeRule<ComponentActivity>()
    private val id="11111111-1111-4111-8111-111111111111"
    private val photo="22222222-2222-4222-8222-222222222222"
    private fun listing(stock:Int=5,reserved:Int=2,status:String="active"):MarketListing {
        val d=MarketListing(id,"Livro A","Descrição sintética","Livros","used","BH",2000,stock,
            listOf(MarketPhoto(photo,true)),false,editing=true)
        return d.copy(editContext=Revision(id,status,reserved,d.fields().mapValues{it.value.toString()},listOf(photo)).token())
    }
    @Test fun createAndSoldOutPolicyPreserveBoundsAndExplicitRestock() {
        val create=listingStockPolicy(null)
        assertEquals(1,create.initial);assertEquals(1,create.min)
        assertFalse(create.soldOut)
        for(raw in listOf("","0","-1","1.5","+1","1e2","10000","9999999999999"," 2"))assertNull(create.quantity(raw))
        assertEquals(9999,create.quantity("9999") ?: -1)
        val row=listing(0,0,"inactive");val sold=listingStockPolicy(row)
        assertTrue(sold.soldOut);assertEquals(0,sold.initial);assertEquals(0,row.stock)
        assertNull(sold.quantity("0"));assertFalse(row.restock(checkNotNull(row.revision())))
        assertTrue(row.copy(stock=checkNotNull(sold.quantity("1"))).restock(checkNotNull(row.revision())))
        val unknown=listingStockPolicy(listing().copy(editContext=null))
        assertNull(unknown.reserved);assertFalse(unknown.soldOut)
    }
    @Test fun nativeQuantityControlsRespectReservedMinimumAndMaximum() {
        val policy=listingStockPolicy(listing())
        ui.setContent{MaterialTheme{
            var value by remember{mutableStateOf("2")}
            LazyColumn { item { ListingStockQuantityField(value,policy,true){value=it} } }
        }}
        val input=ui.onNodeWithTag("listing-stock-quantity")
        val minus=ui.onNodeWithContentDescription("Diminuir quantidade em estoque")
        val plus=ui.onNodeWithContentDescription("Aumentar quantidade em estoque")
        ui.onNodeWithText("Reservadas: 2").assertIsDisplayed()
        minus.assertIsNotEnabled();plus.assertIsEnabled().performClick();input.assertTextContains("3")
        minus.performClick();input.assertTextContains("2")
        input.performTextReplacement("1")
        val error=ui.onNodeWithText("Informe uma quantidade inteira entre 2 e 9999.").performScrollTo()
        try{error.assertIsDisplayed()}catch(failure:AssertionError){
            // Fixed synthetic geometry categories only. Preserve the exact
            // original visibility assertion and failure; no bounds or UI dump.
            val geometry=runCatching{
                val node=error.fetchSemanticsNode().boundsInRoot
                val root=ui.onRoot().fetchSemanticsNode().boundsInRoot
                when{
                    !node.width.isFinite() || !node.height.isFinite() || !root.width.isFinite() || !root.height.isFinite()->"GEOMETRY_UNKNOWN"
                    node.width<=0f || node.height<=0f->"ERROR_ZERO_CLIPPED"
                    root.width<=0f || root.height<=0f->"ROOT_ZERO_CLIPPED"
                    node.right<=root.left || node.left>=root.right || node.bottom<=root.top || node.top>=root.bottom->"OUTSIDE_ROOT_BOUNDS"
                    else->"ROOT_BOUNDS_OVERLAP"
                }
            }.getOrDefault("GEOMETRY_UNKNOWN")
            val window=runCatching{ui.runOnIdle{
                val decor=ui.activity.window.decorView
                val focus=if(decor.hasWindowFocus())"FOCUSED" else "NOT_FOCUSED"
                val visible=if(decor.getGlobalVisibleRect(android.graphics.Rect()))"DECOR_VISIBLE" else "DECOR_NOT_VISIBLE"
                val ime=if(android.os.Build.VERSION.SDK_INT>=30){
                    when(decor.rootWindowInsets?.isVisible(android.view.WindowInsets.Type.ime())){
                        true->"IME_VISIBLE";false->"IME_HIDDEN";null->"IME_UNKNOWN"
                    }
                }else "IME_UNKNOWN"
                "$focus:$visible:$ime"
            }}.getOrDefault("FOCUS_UNKNOWN:DECOR_UNKNOWN:IME_UNKNOWN")
            runCatching{
                val category="STOCK_ERROR_DISPLAY_HELD:$geometry:$window"
                android.util.Log.i("HypouStockDisplayDiag",category)
                failure.addSuppressed(AssertionError(category))
            }
            throw failure
        }
        minus.assertIsNotEnabled();plus.assertIsNotEnabled()
        input.performScrollTo().performTextReplacement("9999");plus.assertIsNotEnabled();minus.assertIsEnabled()
    }
    @Test fun soldOutFormCannotSubmitUntilOwnerExplicitlyChoosesToRestock() {
        var attempts=0;var stages=0
        val row=listing(0,0,"inactive")
        val port=object:MarketRepository by MarketFixture(){
            override suspend fun listings()=listOf(row)
            override suspend fun wishes()=emptyList<MarketWish>()
            override suspend fun trades()=emptyList<MarketTrade>()
            override suspend fun price(listing:MarketListing):MarketPriceReview {attempts++;error("No write expected")}
            override suspend fun save(listing:MarketListing):MarketModeration {attempts++;error("No write expected")}
        }
        ui.setContent{MaterialTheme{MarketScreen(port,{_,_->stages++},fixture=true)}}
        fun scroll(matcher:SemanticsMatcher){ui.onNode(hasScrollToIndexAction()).performScrollToNode(matcher)}
        scroll(hasText("Livro A · Editar"));ui.onNodeWithText("Livro A · Editar").performClick()
        scroll(hasTestTag("listing-stock-quantity"));ui.onNodeWithTag("listing-stock-quantity").assertTextContains("0")
        scroll(hasText("Enviar para análise"));ui.onNodeWithText("Enviar para análise").assertIsNotEnabled()
        scroll(hasText("Repor estoque"));ui.onNodeWithText("Repor estoque").performClick()
        scroll(hasTestTag("listing-stock-quantity"));ui.onNodeWithTag("listing-stock-quantity").assertTextContains("1")
        scroll(hasText("Enviar para análise"));ui.onNodeWithText("Enviar para análise").assertIsEnabled()
        ui.runOnIdle{assertEquals(0,attempts);assertEquals(0,stages);assertEquals(0,row.stock)}
    }
    @Test fun formBlocksInvalidStockBeforePriceOrSaveThenAllowsExplicitValidStockOnlyEdit() {
        val writes=mutableListOf<MarketListing>();var prices=0;var staged=0
        val row=listing()
        val port=object:MarketRepository by MarketFixture(){
            override suspend fun listings()=listOf(row)
            override suspend fun wishes()=emptyList<MarketWish>()
            override suspend fun trades()=emptyList<MarketTrade>()
            override suspend fun price(listing:MarketListing):MarketPriceReview {prices++;return MarketPriceReview()}
            override suspend fun save(listing:MarketListing):MarketModeration{writes+=listing;return MarketModeration("saved","Alterações salvas.")}
        }
        ui.setContent{MaterialTheme{MarketScreen(port,{_,_->staged++},fixture=true)}}
        fun scroll(matcher:SemanticsMatcher){ui.onNode(hasScrollToIndexAction()).performScrollToNode(matcher)}
        scroll(hasText("Livro A · Editar"));ui.onNodeWithText("Livro A · Editar").performClick()
        scroll(hasTestTag("listing-stock-quantity"));ui.onNodeWithTag("listing-stock-quantity").performTextReplacement("1")
        scroll(hasText("Enviar para análise"));ui.onNodeWithText("Enviar para análise").assertIsNotEnabled()
        ui.runOnIdle{assertEquals(0,prices);assertTrue(writes.isEmpty());assertEquals(0,staged)}
        scroll(hasTestTag("listing-stock-quantity"));ui.onNodeWithTag("listing-stock-quantity").performTextReplacement("2")
        scroll(hasText("Enviar para análise"));ui.onNodeWithText("Enviar para análise").assertIsEnabled().performClick()
        ui.waitUntil(timeoutMillis=5_000L){ui.onAllNodesWithText("Alterações salvas.").fetchSemanticsNodes().isNotEmpty()}
        ui.runOnIdle {
            assertEquals(1,prices);assertEquals(1,writes.size);assertEquals(2,writes.single().stock)
            assertEquals(row.editContext,writes.single().editContext);assertFalse(writes.single().consent);assertEquals(0,staged)
        }
    }
}
