package app.hypou.market

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import kotlinx.coroutines.CompletableDeferred
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import app.hypou.shared.ApiResponse
import app.hypou.shared.ApiTransport
import org.junit.Rule
import org.junit.Test

class AndroidTradeChatRouteTest {
    @get:Rule val ui=createComposeRule()
    private val match="11111111-1111-4111-8111-111111111111"
    private val me="22222222-2222-4222-8222-222222222222"
    private val peer="33333333-3333-4333-8333-333333333333"
    private val thread="44444444-4444-4444-8444-444444444444"
    private val outsider="55555555-5555-4555-8555-555555555555"
    private var reads=0
    private var open:MarketConversationRoute?=null
    private fun mount(status:String,owner:String=me){
        val detail=object:MarketTradeDetailsSource{
            override suspend fun tradeDetail(id:String)=MarketTradeDetail(id,status,emptyList(),emptyList(),0,0,0,false,false,null)
        }
        val resolver=MarketTradeChatResolver(me,ApiTransport{q->
            check(q.method=="GET" && q.query["match_id"]=="eq."+match)
            reads++
            ApiResponse(200,"""[{"id":"$thread","match_id":"$match","matches":{"id":"$match","user_a_id":"$owner","user_b_id":"$peer","status":"accepted"}}]""")
        }){}
        ui.setContent{MaterialTheme{MarketContractScreen(detail,match,chatResolver=resolver,onOpenChat={open=it},onBack={})}}
    }
    @Test fun acceptedTradeOpensActualConversationOnlyAfterTap(){
        mount("accepted")
        ui.onNodeWithText("Negociação aceita").assertIsDisplayed()
        ui.runOnIdle{check(reads==0 && open==null)}
        ui.onNodeWithText("Abrir conversa").performClick()
        ui.runOnIdle{check(reads==1 && open?.match==match && open?.conversation==thread && open?.owner==me)}
    }
    @Test fun proposalCannotOpenConversation(){
        mount("proposal")
        ui.onNodeWithText("Proposta").assertIsDisplayed()
        ui.onNodeWithText("Abrir conversa").assertDoesNotExist()
        ui.runOnIdle{check(reads==0 && open==null)}
    }
    @Test fun foreignReceiptDoesNotRoute(){
        mount("accepted",owner=outsider)
        ui.onNodeWithText("Abrir conversa").performClick()
        ui.onNodeWithText("Conversa indisponível nesta negociação. Confira novamente.").assertExists()
        ui.runOnIdle{check(reads==1 && open==null)}
    }

    @Test fun backBeforeSuspendedReceiptCannotOpenChat(){
        val pending=CompletableDeferred<ApiResponse>()
        val detail=object:MarketTradeDetailsSource{
            override suspend fun tradeDetail(id:String)=MarketTradeDetail(id,"accepted",emptyList(),emptyList(),0,0,0,false,false,null)
        }
        val resolver=MarketTradeChatResolver(me,ApiTransport{reads++;pending.await()}){}
        var back by mutableStateOf(false)
        // Deliberately leave the renderer mounted after Back; this exercises the synchronous
        // local route guard before any disposal/coroutine cancellation can help.
        ui.setContent{MaterialTheme{
            MarketContractScreen(detail,match,chatResolver=resolver,onOpenChat={open=it},onBack={back=true})
            if(back)Text("Voltando")
        }}
        ui.onNodeWithText("Abrir conversa").performClick()
        ui.runOnIdle{check(reads==1 && open==null)}
        ui.onNodeWithText("Voltar").performClick()
        ui.runOnIdle{
            check(back)
            pending.complete(ApiResponse(200,"""[{"id":"$thread","match_id":"$match","matches":{"id":"$match","user_a_id":"$me","user_b_id":"$peer","status":"accepted"}}]"""))
        }
        ui.waitForIdle()
        ui.runOnIdle{check(open==null && reads==1)}
    }
}
