package app.hypou.explore

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.AnnotatedString
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ExploreFilterDialogUiTest {
    @get:Rule val ui=createAndroidComposeRule<ComponentActivity>()
    private fun openFilters(){ui.onNodeWithText("Filtros").performClick()}
    private fun field(name:String)=ui.onNodeWithTag("explore.filter."+name).performScrollTo()
    private fun apply(){ui.onNodeWithText("Aplicar").assertIsDisplayed().performClick()}
    private fun exactDraft(name:String,value:String){
        field(name).assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText,AnnotatedString(value)))
    }
    private fun assertFilterError(){
        val error=ui.onNodeWithTag("explore.filter.error")
        // IME transitions can finish after Compose's own frame queue is idle.
        ui.waitUntil(timeoutMillis=5_000){error.isDisplayed()}
        error.assertIsDisplayed().assertTextEquals("Confira a faixa de valores.")
    }
    @Test fun invalidValuesRemainDraftAndAccessibleSelectionsApplyExactQuery(){
        ExploreFilterValidationFixture.verify()
        val p=ExploreFilterUiPort();val c=ExploreController(p)
        ui.setContent{MaterialTheme{ExploreScreen(c,demo=true)}}
        openFilters()
        field("minimum").performTextReplacement("abc")
        field("maximum").performTextReplacement("19,99")
        exactDraft("minimum","abc")
        exactDraft("maximum","19,99")
        apply()
        assertFilterError()
        ui.onNodeWithTag("explore.filter.minimum.support",useUnmergedTree=true).performScrollTo()
            .assertIsDisplayed().assertTextEquals("Informe um valor mínimo válido.")
        ui.runOnIdle{assertEquals(listOf(ExploreCriteria()),p.criteria)}
        field("minimum").performTextReplacement("20,00")
        exactDraft("minimum","20,00")
        exactDraft("maximum","19,99")
        apply()
        assertFilterError()
        ui.onNodeWithTag("explore.filter.maximum.support",useUnmergedTree=true).performScrollTo()
            .assertIsDisplayed().assertTextEquals("O máximo não pode ser menor que o mínimo.")
        ui.runOnIdle{assertEquals(1,p.criteria.size)}
        field("maximum").performTextReplacement("25.00")
        val category=ui.onNodeWithTag("explore.filter.category.Livros").performScrollTo()
        category.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role,Role.Checkbox)).assertIsOff()
        category.performClick().assertIsOn()
        val condition=ui.onNodeWithTag("explore.filter.condition.used").performScrollTo()
        condition.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role,Role.RadioButton)).assertIsNotSelected()
        condition.performClick().assertIsSelected()
        val order=ui.onNodeWithTag("explore.filter.order.price_asc").performScrollTo()
        order.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role,Role.RadioButton)).assertIsNotSelected()
        order.performClick().assertIsSelected()
        ui.onNodeWithTag("explore.filter.error").assertDoesNotExist()
        ui.runOnIdle{assertEquals(1,p.criteria.size)}
        apply()
        ui.runOnIdle{
            val expected=ExploreCriteria(categories=setOf("Livros"),min=2000,max=2500,condition="used",order="price_asc")
            assertEquals(listOf(ExploreCriteria(),expected),p.criteria);assertEquals(expected,c.state.criteria)
        }
    }
    @Test fun explicitSearchAndCancelledFilterDraftNeverAlterAppliedQuery(){
        val p=ExploreFilterUiPort();val c=ExploreController(p)
        ui.setContent{MaterialTheme{ExploreScreen(c,demo=true)}}
        ui.onNodeWithText("Busca").performClick()
        ui.onNodeWithTag("explore.search").performTextReplacement("livro")
        ui.runOnIdle{assertEquals(1,p.criteria.size)}
        ui.onNodeWithText("Buscar",substring=false).performClick()
        ui.runOnIdle{assertEquals(ExploreCriteria(term="livro"),p.criteria.last());assertEquals(2,p.criteria.size)}
        openFilters()
        val category=ui.onNodeWithTag("explore.filter.category.Livros").performScrollTo()
        category.performClick().assertIsOn()
        field("minimum").performTextReplacement("90")
        ui.onNodeWithText("Cancelar").performClick()
        ui.runOnIdle{assertEquals(2,p.criteria.size);assertEquals(ExploreCriteria(term="livro"),c.state.criteria)}
        openFilters()
        ui.onNodeWithTag("explore.filter.category.Livros").performScrollTo().assertIsOff()
        field("minimum").assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText,AnnotatedString("")))
        ui.onNodeWithText("Cancelar").performClick()
        ui.runOnIdle{assertEquals(2,p.criteria.size)}
    }
}
