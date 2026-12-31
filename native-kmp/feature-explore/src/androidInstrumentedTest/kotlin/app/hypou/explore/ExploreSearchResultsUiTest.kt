package app.hypou.explore

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.AnnotatedString
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Actual Compose search actions and controller callbacks, controlled synthetic
 * pages only. No network, media, provider, real account or write. */
@RunWith(AndroidJUnit4::class)
class ExploreSearchResultsUiTest {
    @get:Rule val ui=createAndroidComposeRule<ComponentActivity>()
    private data class Request(val query:ExploreCriteria,val after:ExplorePageKey?,
        val success:(ExploreBatch)->Unit,val failure:()->Unit)
    private class Port:ExplorePort,ExploreAccessSignal {
        val requests=mutableListOf<Request>()
        val known=mutableMapOf<String,ExploreAd>()
        private var deny:(()->Unit)?=null
        fun ad(id:String)=ExploreAd(id,"synthetic-seller","Item "+id,"Livros",2000,
            condition="used").also{known[id]=it}
        override fun onAccessDenied(listener:(()->Unit)?){deny=listener}
        fun denyCurrent(){checkNotNull(deny).invoke()}
        override fun page(criteria:ExploreCriteria,after:ExplorePageKey?,
            success:(ExploreBatch)->Unit,failure:()->Unit){requests+=Request(criteria,after,success,failure)}
        override fun listing(id:String,success:(ExploreAd?)->Unit,failure:()->Unit)=success(known[id])
        override fun advertiser(id:String,success:(Advertiser?)->Unit,failure:()->Unit)=success(null)
        fun complete(i:Int,rows:List<ExploreAd> = emptyList(),next:ExplorePageKey?=null)=
            requests[i].success(ExploreBatch(rows,next))
        fun fail(i:Int)=requests[i].failure()
    }
    private fun mount(c:ExploreController){ui.setContent{MaterialTheme{ExploreScreen(c,demo=true,photo={})}}}
    private fun openSearch(){ui.onNodeWithText("Busca",substring=false).performClick()}
    private fun closeSearch(){ui.onNodeWithText("Fechar busca",substring=false).performClick()}
    private fun input()=ui.onNodeWithTag("explore.search")
    private fun draft(value:String){input().performTextReplacement(value)}
    private fun submit(){ui.onNodeWithTag("explore.search.submit").performClick()}
    private fun clear(){ui.onNodeWithTag("explore.search.clear").performClick()}
    private fun applied(value:String){ui.onNodeWithTag("explore.search.applied").assertTextEquals("Busca aplicada: "+value)}
    private fun list()=ui.onNodeWithTag("explore.feed")
    private fun mode()=ui.onNodeWithTag("explore.viewMode")
    private fun exactInput(value:String){input().assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText,AnnotatedString(value)))}

    @Test fun submittedTermSurvivesClosingAndClearsWithoutResettingFiltersOrRootViewPreference(){
        val p=Port();val c=ExploreController(p);mount(c)
        val filters=ExploreCriteria(categories=setOf("Livros"),min=1000,max=4000,condition="used",order="price_asc")
        ui.runOnIdle{
            p.complete(0,listOf(p.ad("root")))
            assertTrue(c.filters("",listOf("Livros"),"10,00","40,00","used","price_asc"))
            assertEquals(filters,p.requests[1].query)
            p.complete(1,listOf(p.ad("filtered")))
        }
        ui.onNodeWithTag("explore.deck.filtered").assertIsDisplayed()
        openSearch();draft("  livro  ")
        ui.runOnIdle{assertEquals(2,p.requests.size)}
        submit();applied("livro");mode().assertDoesNotExist()
        ui.runOnIdle{
            assertEquals(filters.copy(term="livro"),p.requests[2].query)
            assertNull(p.requests[2].after)
            assertTrue(c.state.rows.isEmpty())
            p.complete(2,listOf(p.ad("book-a"),p.ad("book-b")))
        }
        closeSearch();applied("livro");list().assertExists()
        openSearch();exactInput("livro");draft("rascunho não aplicado");closeSearch()
        applied("livro");list().assertExists()
        ui.runOnIdle{assertEquals(3,p.requests.size)}
        openSearch();exactInput("livro");closeSearch()
        clear()
        ui.runOnIdle{
            assertEquals(filters,p.requests[3].query);assertNull(p.requests[3].after)
            p.complete(3,listOf(p.ad("filtered-new")))
        }
        ui.onNodeWithTag("explore.search.applied").assertDoesNotExist()
        ui.onNodeWithTag("explore.deck.filtered-new").assertIsDisplayed()
        mode().assertTextContains("Ver lista").performClick()
        list().assertExists()
        openSearch();draft("outra busca");submit();closeSearch();applied("outra busca")
        ui.runOnIdle{
            assertEquals(filters.copy(term="outra busca"),p.requests[4].query)
            p.complete(4,listOf(p.ad("other")))
        }
        clear()
        ui.runOnIdle{
            assertEquals(filters,p.requests[5].query);p.complete(5,listOf(p.ad("filtered-again")))
            assertEquals(6,p.requests.size);assertEquals(filters,c.state.criteria)
        }
        list().assertExists();mode().assertTextContains("Ver cartão")
        ui.onNodeWithTag("explore.search.applied").assertDoesNotExist()
        ui.runOnIdle{assertTrue(p.requests.all{it.after==null})}
    }

    @Test fun staleSearchCannotReplaceNewResultsAndPaginationAndBackKeepExactQuery(){
        val p=Port();val c=ExploreController(p);mount(c)
        ui.runOnIdle{p.complete(0,listOf(p.ad("ordinary")))}
        openSearch();draft("antiga");submit();applied("antiga")
        draft("mesa");input().performImeAction();applied("mesa");closeSearch()
        ui.runOnIdle{
            assertEquals(listOf("", "antiga","mesa"),p.requests.map{it.query.term})
            p.complete(1,listOf(p.ad("obsolete")))
            assertEquals("mesa",c.state.criteria.term);assertTrue(c.state.rows.isEmpty())
            assertEquals(ExplorePhase.LOADING,c.state.feedPhase)
        }
        ui.onNodeWithTag("explore.status.LOADING_EMPTY").assertExists()
        ui.onNodeWithTag("explore.item.obsolete").assertDoesNotExist()
        ui.runOnIdle{p.complete(2,listOf(p.ad("table-a"),p.ad("table-b")),ExplorePageKey(offset=2))}
        list().performScrollToIndex(0);ui.onNodeWithTag("explore.open.table-a").assertIsDisplayed()
        list().performScrollToIndex(1);ui.onNodeWithTag("explore.open.table-b").assertIsDisplayed().performClick()
        ui.onNodeWithTag("explore.detail.table-b").assertIsDisplayed()
        ui.onNodeWithTag("explore.back").performClick()
        applied("mesa");list().assertExists()
        ui.runOnIdle{assertEquals(3,p.requests.size);assertEquals("mesa",c.state.criteria.term)}
        list().performScrollToIndex(2);ui.onNodeWithText("Ver mais anúncios").performClick()
        ui.runOnIdle{
            assertEquals(ExploreCriteria(term="mesa"),p.requests[3].query)
            assertEquals(2,p.requests[3].after?.offset)
            assertEquals(listOf("table-a","table-b"),p.requests[3].after?.verifyVisible)
            p.fail(3)
        }
        ui.onNodeWithTag("explore.status.STALE_CONTENT").assertExists()
        ui.onNodeWithText("Tentar novamente").performClick()
        ui.runOnIdle{
            assertEquals(p.requests[3].query,p.requests[4].query);assertEquals(p.requests[3].after,p.requests[4].after)
            p.complete(4,listOf(p.ad("table-c")))
            assertEquals(listOf("table-a","table-b","table-c"),c.state.rows.map{it.id})
        }
        ui.onNodeWithTag("explore.status.STALE_CONTENT").assertDoesNotExist()
        list().performScrollToIndex(2);ui.onNodeWithTag("explore.open.table-c").assertIsDisplayed()
        mode().assertDoesNotExist()
    }

    @Test fun failedAndDeniedSearchNeverPromotesOldRowsAndOnlyExplicitRetryRecovers(){
        val p=Port();val c=ExploreController(p);mount(c)
        ui.runOnIdle{p.complete(0,listOf(p.ad("ordinary")))}
        openSearch();draft("livro");submit();closeSearch()
        ui.runOnIdle{p.fail(1);assertTrue(c.state.rows.isEmpty())}
        applied("livro");ui.onNodeWithTag("explore.status.ERROR_EMPTY").assertExists()
        ui.onNodeWithTag("explore.deck.ordinary").assertDoesNotExist()
        ui.onNodeWithText("Tentar novamente").performClick()
        openSearch();draft("rascunho sem acesso")
        ui.runOnIdle{
            assertEquals(p.requests[1].query,p.requests[2].query)
            p.denyCurrent();p.complete(2,listOf(p.ad("late-private")))
            assertTrue(c.state.accessDenied);assertTrue(c.state.rows.isEmpty());assertEquals(3,p.requests.size)
        }
        ui.onNodeWithTag("explore.status.ACCESS_UNCONFIRMED").assertExists()
        ui.onNodeWithTag("explore.item.late-private").assertDoesNotExist()
        ui.onNodeWithTag("explore.search.clear").assertIsNotEnabled()
        ui.onNodeWithTag("explore.search.submit").assertIsNotEnabled()
        ui.onNodeWithText("Fechar busca",substring=false).assertIsEnabled().performClick()
        applied("livro")
        ui.onNodeWithText("Busca",substring=false).assertIsNotEnabled()
        ui.runOnIdle{assertEquals(3,p.requests.size)}
        ui.onNodeWithText("Tentar novamente").performClick()
        ui.runOnIdle{
            assertEquals(p.requests[2].query,p.requests[3].query)
            p.complete(3,listOf(p.ad("confirmed")))
            assertFalse(c.state.accessDenied);assertEquals(listOf("confirmed"),c.state.rows.map{it.id})
        }
        applied("livro");list().performScrollToIndex(0)
        ui.onNodeWithTag("explore.open.confirmed").assertIsDisplayed()
        ui.onNodeWithTag("explore.search.clear").assertIsEnabled()
    }

    @Test fun staleSearchActionsCannotReviveAcrossEqualCriteriaOrAReopenedPanel(){
        val p=Port();val c=ExploreController(p)
        var observed:ExploreSearchActionSnapshot?=null
        ui.setContent{MaterialTheme{ExploreScreenWithSearchActionObserver(c){observed=it}}}
        ui.runOnIdle{p.complete(0,listOf(p.ad("root")))}
        // Compose's cached semantics action calls its mutable node's current
        // onClick. Capture the actual app lambda used by the rendered button.
        fun actions()=ui.runOnIdle{checkNotNull(observed)}
        mode().assertIsDisplayed()
        val oldMode=checkNotNull(actions().mode)
        openSearch();draft("alfa");submit();applied("alfa")
        var firstAlfa:ExploreCriteria?=null
        ui.runOnIdle{p.complete(1,listOf(p.ad("alfa")));firstAlfa=c.state.criteria}
        ui.onNodeWithTag("explore.search.submit").assertIsEnabled()
        ui.onNodeWithText("Fechar busca",substring=false).assertIsEnabled()
        val oldAlfa=actions()
        val oldSubmit=checkNotNull(oldAlfa.submit)
        val oldClose=oldAlfa.toggle
        // No panel close here: equality of criteria alone would revive the old
        // actions after alfa -> beta -> alfa within the same panel generation.
        draft("beta");submit();draft("alfa");submit()
        ui.runOnIdle{
            assertEquals(firstAlfa,c.state.criteria);assertNotSame(firstAlfa,c.state.criteria)
            p.complete(2,listOf(p.ad("old-beta")));p.complete(3,listOf(p.ad("new-alfa")))
        }
        draft("rascunho atual")
        val currentAlfa=actions()
        assertNotSame(oldSubmit,currentAlfa.submit);assertNotSame(oldClose,currentAlfa.toggle)
        ui.runOnIdle{oldSubmit();oldClose();assertEquals(4,p.requests.size)}
        applied("alfa");exactInput("rascunho atual")
        val sameCriterion=actions()
        val sameCriterionClose=sameCriterion.toggle
        val sameCriterionSubmit=checkNotNull(sameCriterion.submit)
        closeSearch();openSearch();draft("rascunho mais novo")
        // Criteria identity has not changed, but the panel generation has.
        val reopened=actions()
        assertNotSame(sameCriterionClose,reopened.toggle);assertNotSame(sameCriterionSubmit,reopened.submit)
        ui.runOnIdle{
            sameCriterionClose();sameCriterionSubmit()
            assertEquals(4,p.requests.size)
        }
        exactInput("rascunho mais novo");applied("alfa");closeSearch();clear()
        ui.runOnIdle{
            assertEquals(ExploreCriteria(),p.requests[4].query)
            p.complete(4,listOf(p.ad("root-restored")))
        }
        assertNotSame(oldMode,actions().mode)
        ui.runOnIdle{oldMode();assertEquals(5,p.requests.size)}
        ui.onNodeWithTag("explore.deck.root-restored").assertIsDisplayed()
        mode().assertTextContains("Ver lista").performClick()
        list().assertExists()
    }

    @Test fun sameControllerRemountRetainsAppliedTermButRetiredOwnerCannotSubmitOrRevealOldResults(){
        val a=Port();val b=Port();val first=ExploreController(a);val second=ExploreController(b)
        var controller by mutableStateOf<ExploreController?>(first)
        var observed:ExploreSearchActionSnapshot?=null
        ui.setContent{MaterialTheme{controller?.let{ExploreScreenWithSearchActionObserver(it){actions->observed=actions}}}}
        ui.runOnIdle{a.complete(0,listOf(a.ad("first-root")))}
        openSearch();draft("primeira");submit();closeSearch()
        ui.runOnIdle{a.complete(1,listOf(a.ad("first-result")));controller=null}
        ui.runOnIdle{controller=first}
        applied("primeira");list().performScrollToIndex(0)
        ui.onNodeWithTag("explore.open.first-result").assertIsDisplayed()
        ui.runOnIdle{assertEquals(2,a.requests.size)}
        openSearch();exactInput("primeira");draft("pendente");submit()
        // The retired callback would dispatch this different, valid draft if
        // it incorrectly remained live (an equal submitted term is a no-op).
        draft("rascunho de dono retirado");exactInput("rascunho de dono retirado")
        ui.onNodeWithTag("explore.search.submit").assertIsEnabled()
        val retired=ui.runOnIdle{checkNotNull(observed?.submit)}
        ui.runOnIdle{
            assertEquals(3,a.requests.size);controller=second
        }
        ui.runOnIdle{
            // First controller is intentionally still alive: detached UI callback
            // itself must not start another request, even without disposeSession.
            retired();a.complete(2,listOf(a.ad("old-owner-late")))
            assertEquals(3,a.requests.size);assertEquals(1,b.requests.size)
            assertEquals(ExploreCriteria(),b.requests[0].query)
            b.complete(0,listOf(b.ad("second-root")))
        }
        ui.onNodeWithTag("explore.search.applied").assertDoesNotExist()
        ui.onNodeWithTag("explore.item.old-owner-late").assertDoesNotExist()
        ui.onNodeWithTag("explore.deck.old-owner-late").assertDoesNotExist()
        ui.onNodeWithTag("explore.deck.second-root").assertIsDisplayed()
        openSearch();exactInput("")
        ui.runOnIdle{assertEquals(1,b.requests.size)}
    }
}
