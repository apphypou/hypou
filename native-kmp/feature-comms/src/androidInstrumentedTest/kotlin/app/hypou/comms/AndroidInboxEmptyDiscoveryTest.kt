package app.hypou.comms

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.*
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Explicit discovery navigation from exact current empty Inbox only.
 * All inbox responses and callback are synthetic, no external action or writes. */
class AndroidInboxEmptyDiscoveryTest {
    @get:Rule val ui=createComposeRule()
    private class Port:CommsGateway by CommsFixture(),ChatAdministration,AndroidMissedCallHistorySource {
        val calls=AtomicInteger();val writes=AtomicInteger();val returned=AtomicInteger()
        val replies=java.util.concurrent.ConcurrentLinkedQueue<CompletableDeferred<List<CommsThread>>>()
        @Volatile var holdAcrossCancellation=false
        fun reply():CompletableDeferred<List<CommsThread>> = CompletableDeferred<List<CommsThread>>().also{replies.add(it)}
        override suspend fun inboxMode(before:ChatPageKey?,archived:Boolean):List<CommsThread>{
            check(before==null);calls.incrementAndGet();val gate=checkNotNull(replies.poll())
            if(holdAcrossCancellation)return withContext(NonCancellable){gate.await().also{returned.incrementAndGet()}}
            return gate.await().also{returned.incrementAndGet()}
        }
        override suspend fun inbox(before:ChatPageKey?)=inboxMode(before,false)
        override suspend fun missedCallHistory(stillCurrent:()->Boolean):List<AndroidMissedCall>{check(stillCurrent());return emptyList()}
        override suspend fun archive(thread:String,archived:Boolean){writes.incrementAndGet();error("No archive")}
        override suspend fun report(thread:String,reason:String,description:String){writes.incrementAndGet();error("No report")}
        override suspend fun block(thread:String):String{writes.incrementAndGet();error("No block")}
        override suspend fun acceptTerms(){writes.incrementAndGet();error("No terms write")}
        override suspend fun read(thread:String){writes.incrementAndGet();error("No read receipt")}
        override suspend fun send(p:PendingSend):CommsMessage{writes.incrementAndGet();error("No send")}
    }
    private fun mount(p:Port,opened:AtomicInteger){ui.setContent{MaterialTheme{
        CompositionLocalProvider(LocalCommsEmptyDiscovery provides {opened.incrementAndGet();Unit}){
            CommsScreen(p)
        }
    }}}
    private fun waitTag(){ui.waitUntil(5_000){ui.onAllNodesWithTag("comms.empty.explore").fetchSemanticsNodes().isNotEmpty()}}
    private fun waitText(text:String){ui.waitUntil(5_000){ui.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()}}
    private fun calls(p:Port,n:Int){ui.waitUntil(5_000){p.calls.get()==n};ui.waitForIdle()}
    @Test fun explicitDiscoveryOnlyAfterFreshActiveEmptyAndNeverArchiveErrorOrDenial(){
        val p=Port();val opened=AtomicInteger()
        val first=p.reply();val archive=p.reply();val activeFailure=p.reply();val denial=p.reply();val recovered=p.reply()
        try{
            mount(p,opened);calls(p,1)
            ui.onNodeWithTag("comms.empty.explore").assertDoesNotExist()
            first.complete(emptyList());waitTag()
            val stale=checkNotNull(ui.onNodeWithTag("comms.empty.explore").fetchSemanticsNode().config[SemanticsActions.OnClick].action)
            assertEquals(0,opened.get());ui.onNodeWithTag("comms.empty.explore").assertIsDisplayed().performClick()
            assertEquals(1,opened.get())
            ui.onNodeWithTag("comms.calls").performClick()
            ui.onNodeWithTag("calls.history").assertExists()
            ui.onNodeWithTag("comms.empty.explore").assertDoesNotExist()
            ui.runOnIdle{stale.invoke()}
            assertEquals(1,opened.get());ui.onNodeWithTag("calls.history").assertExists()
            ui.onNodeWithTag("calls.back").performClick();waitTag()
            ui.onNodeWithText("Ver arquivadas").performClick();calls(p,2)
            ui.onNodeWithTag("comms.empty.explore").assertDoesNotExist()
            archive.complete(emptyList());waitText("Nenhuma conversa arquivada")
            ui.onNodeWithTag("comms.empty.explore").assertDoesNotExist()
            ui.onNodeWithText("Voltar para conversas").performClick();calls(p,3)
            ui.onNodeWithTag("comms.empty.explore").assertDoesNotExist()
            activeFailure.completeExceptionally(IllegalStateException("Synthetic unavailable"))
            waitText("Não foi possível atualizar. Tente novamente.")
            ui.onNodeWithTag("comms.empty.explore").assertDoesNotExist()
            ui.onNodeWithText("Não foi possível atualizar. Tente novamente.").performClick();calls(p,4)
            denial.completeExceptionally(ChatReadDenied());waitText("Sem acesso. Toque para tentar novamente.")
            ui.onNodeWithTag("comms.empty.explore").assertDoesNotExist()
            ui.onNodeWithText("Sem acesso. Toque para tentar novamente.").performClick();calls(p,5)
            recovered.complete(emptyList());waitTag()
            assertEquals(1,opened.get());assertEquals(0,p.writes.get())
        }finally{listOf(first,archive,activeFailure,denial,recovered).forEach{it.complete(emptyList())}}
    }
    @Test fun obsoleteActiveEmptyReceiptCannotCreateDiscoveryInArchivedScope(){
        val p=Port();val opened=AtomicInteger();p.holdAcrossCancellation=true
        val delayed=p.reply();val archived=p.reply()
        try{
            mount(p,opened);calls(p,1)
            ui.onNodeWithText("Ver arquivadas").performClick();calls(p,2)
            archived.complete(emptyList());waitText("Nenhuma conversa arquivada")
            delayed.complete(emptyList())
            ui.waitUntil(5_000){p.returned.get()==2};ui.waitForIdle()
            ui.onNodeWithTag("comms.empty.explore").assertDoesNotExist()
            assertEquals(0,opened.get());assertEquals(0,p.writes.get())
        }finally{delayed.complete(emptyList());archived.complete(emptyList())}
    }
    @Test fun directThreadNeverExposesEmptyInboxDiscoveryUntilExplicitBack(){
        val fixture=CommsFixture();val opened=AtomicInteger()
        val p=object:CommsGateway by fixture{
            override suspend fun inbox(before:ChatPageKey?)=emptyList<CommsThread>()
            override suspend fun read(thread:String){check(thread==fixture.thread)} // synthetic receipt only
        }
        ui.setContent{MaterialTheme{
            CompositionLocalProvider(LocalCommsEmptyDiscovery provides {opened.incrementAndGet();Unit}){
                CommsScreen(p,conversation=fixture.thread)
            }
        }}
        ui.onNodeWithText("Voltar").assertExists()
        ui.onNodeWithTag("comms.empty.explore").assertDoesNotExist()
        assertEquals(0,opened.get())
        ui.onNodeWithText("Voltar").performClick()
        waitTag();ui.onNodeWithTag("comms.empty.explore").performClick()
        assertEquals(1,opened.get())
    }

}
