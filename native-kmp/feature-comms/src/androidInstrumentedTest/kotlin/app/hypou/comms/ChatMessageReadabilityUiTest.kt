package app.hypou.comms

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.TimeZone
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs

/** Real rendered Compose bubbles with canonical synthetic rows. No external/media/provider calls. */
@RunWith(AndroidJUnit4::class)
class ChatMessageReadabilityUiTest {
    @get:Rule val ui=createComposeRule()
    private val me="00000000-0000-4000-8000-000000000001"
    private val peer="00000000-0000-4000-8000-000000000002"
    private val thread="00000000-0000-4000-8000-000000000003"
    private val zone=TimeZone.getTimeZone("GMT-03:00")
    private val time="2026-01-01T12:34:00.123456+00:00"
    private val read="2026-01-01T12:35:00Z"
    private fun row(n:Int,sender:String=me,body:String="Mensagem $n",kind:String="text",deleted:Boolean=false,
                    stamp:String=time,readAt:String?=null)=CommsMessage(
        "00000000-0000-4000-8000-"+n.toString().padStart(12,'0'),
        thread,sender,stamp,body,kind,deleted,null,null,readAt)
    private fun bubble(m:CommsMessage)=ui.onNodeWithTag("chat.bubble."+m.id)
    private fun clock(m:CommsMessage)=ui.onNodeWithTag("chat.clock."+m.id)
    private fun receipt(m:CommsMessage)=ui.onNodeWithTag("chat.receipt."+m.id)

    @Test fun renderedBubblesDistinguishOwnPeerSystemDeletedAndExactReadStatus(){
        val own=row(10,readAt=read)
        val other=row(11,sender=peer,body="Resposta",readAt=read)
        val system=row(12,kind="system",body="Troca concluída")
        val deleted=row(13,deleted=true,body="Conteúdo privado antigo")
        ui.setContent{MaterialTheme{
            Column(Modifier.fillMaxWidth().testTag("readability.viewport")){
                listOf(own,other,system,deleted).forEach{ChatMessageBubble(it,me,zone)}
            }
        }}
        bubble(own).assertIsDisplayed().assertContentDescriptionEquals("Sua mensagem")
        bubble(other).assertIsDisplayed().assertContentDescriptionEquals("Mensagem recebida")
        bubble(system).assertIsDisplayed().assertContentDescriptionEquals("Mensagem do sistema")
        bubble(deleted).assertIsDisplayed()
        val bounds=ui.onNodeWithTag("readability.viewport").fetchSemanticsNode().boundsInRoot
        val ownBounds=bubble(own).fetchSemanticsNode().boundsInRoot
        val otherBounds=bubble(other).fetchSemanticsNode().boundsInRoot
        val systemBounds=bubble(system).fetchSemanticsNode().boundsInRoot
        assertTrue(ownBounds.center.x>bounds.center.x)
        assertTrue(otherBounds.center.x<bounds.center.x)
        assertTrue(abs(systemBounds.center.x-bounds.center.x)<2f)
        clock(own).assertTextEquals("09:34");receipt(own).assertTextEquals("Lida")
        clock(other).assertTextEquals("09:34");receipt(other).assertDoesNotExist()
        clock(system).assertDoesNotExist();receipt(system).assertDoesNotExist()
        ui.onNodeWithText("Troca concluída").assertIsDisplayed()
        ui.onNodeWithText("Mensagem excluída").assertIsDisplayed()
        ui.onNodeWithText("Conteúdo privado antigo").assertDoesNotExist()
        receipt(deleted).assertDoesNotExist()
    }

    @Test fun onlyCanonicalOwnRowsShowSentOrValidReadAndInvalidClockIsNotInvented(){
        val sent=row(20)
        val malformed=row(21,readAt="invalid")
        val before=row(22,readAt="2026-01-01T12:33:00Z")
        val invalidClock=row(23,stamp="2026-02-30T00:00:00Z",readAt=read)
        var owner by mutableStateOf(me)
        ui.setContent{MaterialTheme{
            Column(Modifier.fillMaxWidth()){
                listOf(sent,malformed,before,invalidClock).forEach{ChatMessageBubble(it,owner,zone)}
            }
        }}
        listOf(sent,malformed,before,invalidClock).forEach{receipt(it).assertTextEquals("Enviada")}
        clock(invalidClock).assertDoesNotExist()
        ui.onNodeWithText("Entregue").assertDoesNotExist()
        ui.onNodeWithText("Lida").assertDoesNotExist()
        ui.runOnIdle{owner=peer}
        listOf(sent,malformed,before,invalidClock).forEach{
            receipt(it).assertDoesNotExist();bubble(it).assertContentDescriptionEquals("Mensagem recebida")
        }
    }

    @Test fun realConversationUsesExistingOneItemPerMessageAndNoExtraRequestsFromPresentation(){
        val rows=listOf(row(30,sender=peer,body="Primeira"),
            row(31,body="Minha resposta",stamp="2026-01-01T12:35:00Z",
                readAt="2026-01-01T12:36:00Z"),
            row(32,kind="system",body="Estado do contrato",stamp="2026-01-01T12:36:00Z"),
            row(33,deleted=true,body="Não renderizar",stamp="2026-01-01T12:37:00Z"))
        val inbox=AtomicInteger();val messages=AtomicInteger();val reads=AtomicInteger();val sent=AtomicInteger()
        val gateway=object:CommsGateway{
            override val account=me
            override suspend fun inbox(before:ChatPageKey?):List<CommsThread>{inbox.incrementAndGet();return emptyList()}
            override suspend fun messages(thread:String,before:ChatPageKey?):List<CommsMessage>{
                check(thread==this@ChatMessageReadabilityUiTest.thread && before==null)
                messages.incrementAndGet();return rows.asReversed()
            }
            override suspend fun acceptedTerms()=true
            override suspend fun acceptTerms()=error("No terms write.")
            override suspend fun send(p:PendingSend):CommsMessage{sent.incrementAndGet();error("No sends.")}
            override suspend fun read(thread:String){check(thread==this@ChatMessageReadabilityUiTest.thread);reads.incrementAndGet()}
            override fun subscribe(thread:String,invalidated:()->Unit)=CommsSubscription{}
        }
        HypouCommsFocusedProbe.mark("RD_RIG_READY")
        ui.setContent{MaterialTheme{CommsScreen(gateway,conversation=thread)}}
        HypouCommsFocusedProbe.mark("RD_MOUNT_RETURNED")
        ui.waitUntil(6_000){reads.get()>0 && ui.onAllNodesWithTag("chat.bubble."+rows.last().id).fetchSemanticsNodes().isNotEmpty()}
        HypouCommsFocusedProbe.mark("RD_READY_VISIBLE")
        ui.waitForIdle()
        HypouCommsFocusedProbe.mark("RD_INITIAL_IDLE")
        val before=listOf(inbox.get(),messages.get(),reads.get())
        HypouCommsFocusedProbe.mark("RD_COUNTS_CAPTURED")
        val timeline=ui.onNodeWithTag("chat.timeline")
        for((index,message) in rows.withIndex()){
            timeline.performScrollToIndex(index)
            HypouCommsFocusedProbe.scroll(index,false)
            bubble(message).assertIsDisplayed()
            HypouCommsFocusedProbe.scroll(index,true)
        }
        timeline.performScrollToNode(hasTestTag("chat.bubble."+rows[1].id))
        HypouCommsFocusedProbe.mark("RD_TARGET_SCROLL")
        receipt(rows[1]).assertTextEquals("Lida")
        HypouCommsFocusedProbe.mark("RD_RECEIPT_ASSERTED")
        ui.onNodeWithText("Não renderizar").assertDoesNotExist()
        HypouCommsFocusedProbe.mark("RD_DELETED_HIDDEN")
        ui.waitForIdle()
        HypouCommsFocusedProbe.mark("RD_FINAL_IDLE")
        assertEquals(before,listOf(inbox.get(),messages.get(),reads.get()))
        HypouCommsFocusedProbe.mark("RD_COUNTS_ASSERTED")
        assertEquals(0,sent.get())
        HypouCommsFocusedProbe.mark("RD_NO_SEND_ASSERTED")
    }
}
