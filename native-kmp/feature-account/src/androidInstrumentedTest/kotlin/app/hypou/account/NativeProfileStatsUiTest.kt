package app.hypou.account

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import app.hypou.shared.ApiRequest
import app.hypou.shared.ApiResponse
import app.hypou.shared.ApiTransport
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** Actual Compose profile component + existing real ProfileStatsReader over scripted
 * owner-filtered normal wire. No backend, credentials, provider or SDK activity. */
@OptIn(ExperimentalTestApi::class)
class NativeProfileStatsUiTest {
    @get:Rule val ui=createComposeRule()
    private val a="11111111-1111-4111-8111-111111111111"
    private val b="22222222-2222-4222-8222-222222222222"
    private fun id(i:Int)="00000000-0000-0000-0000-"+i.toString().padStart(12,'0')
    private val date="2026-12-01T10:00:00Z"
    private fun rating(i:Int,owner:String,score:Int=5) =
        """{"id":"${id(i)}","rated_id":"$owner","score":$score,"comment":"Avaliação $i","created_at":"$date","rater_display_name":"Pessoa $i","rater_item_name":"Livro $i"}"""
    private fun count(q:ApiRequest,trades:Long,all:Long)=ApiResponse(200,"",if(q.query["status"]=="eq.completed")trades else all)
    private fun screen(reader:ProfileStatsReader,owner:String){ui.setContent{MaterialTheme {OwnProfileStatsPanel(reader,owner)}}}
    private fun see(label:String){ui.waitUntil(8_000){ui.onAllNodesWithText(label,substring=false).fetchSemanticsNodes().size==1}}
    private fun click(label:String){ui.onNodeWithText(label,substring=false).performClick();ui.waitForIdle()}
    @Test fun verifiedCountsAndEmptyReviewsAreNotUnavailable(){
        val calls=AtomicInteger();val r=ProfileStatsReader(a,ApiTransport{q->
            check(q.authenticated)
            when(q.method){
                "HEAD"->{check(q.query["or"]=="(user_a_id.eq.$a,user_b_id.eq.$a)");count(q,0,0)}
                "GET"->{check(q.query["rated_id"]=="eq.$a");ApiResponse(200,"[]")}
                "POST"->{calls.incrementAndGet();check(q.body=="""{"_user_id":"$a"}""");ApiResponse(200,"[]")}
                else->error("Unexpected request")
            }
        })
        screen(r,a);see("Sem avaliações");see("0 avaliações recebidas")
        ui.onNodeWithTag("profile.stats.trades").assertTextContains("0")
        assertEquals(0,calls.get())
        click("Avaliações recebidas")
        see("Você ainda não recebeu avaliações.");assertEquals(1,calls.get())
    }
    @Test fun failedNextReviewPageRetainsConfirmedRowsAndExplicitRetry(){
        val pages=AtomicInteger();val statsPages=AtomicInteger()
        val reader=ProfileStatsReader(a,ApiTransport{q->
            check(q.authenticated)
            when(q.method){
                "HEAD"->count(q,2,8)
                "GET"->if(statsPages.getAndIncrement()==0)ApiResponse(200,"["+rating(1,a,4)+","+rating(2,a,5)+"]") else ApiResponse(200,"[]")
                "POST"->{
                    check(q.path==listOf("rest","v1","rpc","get_user_ratings_with_items") && q.body=="""{"_user_id":"$a"}""")
                    when(pages.getAndIncrement()){
                        0->ApiResponse(200,(60 downTo 10).joinToString(",","[","]"){rating(it,a)})
                        1->ApiResponse(503,"{}")
                        2->{check(q.query["or"]?.contains(id(11))==true);ApiResponse(200,"["+rating(10,a)+"]")}
                        else->error("No automatic retry")
                    }
                }
                else->error("Unexpected request")
            }
        })
        screen(reader,a);see("4,5 ★");see("2 avaliações recebidas")
        click("Avaliações recebidas")
        ui.onNodeWithTag("profile.review."+id(60)).assertExists()
        click("Carregar mais avaliações");see("Não foi possível carregar as avaliações.")
        ui.onNodeWithTag("profile.review."+id(60)).assertExists()
        assertEquals(2,pages.get())
        click("Tentar novamente")
        ui.waitUntil(8_000){pages.get()==3 && ui.onAllNodesWithText("Carregar mais avaliações").fetchSemanticsNodes().isEmpty()}
    }
    @Test fun obsoleteOwnerResultAndMalformedCountNeverAppearAsZero(){
        val entered=AtomicInteger();val release=CompletableDeferred<Unit>()
        val stale=ProfileStatsReader(a,ApiTransport{q->
            if(q.method=="HEAD"){entered.incrementAndGet();withContext(NonCancellable){release.await()};count(q,99,99)}
            else ApiResponse(200,"[]")
        })
        val replacement=ProfileStatsReader(b,ApiTransport{q->
            if(q.method=="HEAD")ApiResponse(200,"",null) else ApiResponse(200,"[]")
        })
        val selected=mutableStateOf(stale to a)
        ui.setContent{MaterialTheme{OwnProfileStatsPanel(selected.value.first,selected.value.second)}}
        try {
            ui.waitUntil(8_000){entered.get()>0}
            ui.runOnIdle{selected.value=replacement to b}
            see("Não foi possível carregar sua atividade.")
            release.complete(Unit);ui.waitForIdle()
            ui.onNodeWithText("99").assertDoesNotExist()
            ui.onNodeWithText("Sem avaliações").assertDoesNotExist()
            ui.onNodeWithText("0 avaliações recebidas").assertDoesNotExist()
        }finally{release.complete(Unit)}
    }
}
