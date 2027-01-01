package app.hypou.comms

import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Exercises the real Compose screen using only chronological, synthetic local messages. */
@RunWith(AndroidJUnit4::class)
class ChatTimelineUiTest {
    @get:Rule val ui=createComposeRule()
    private class Gateway : CommsGateway {
        override val account="00000000-0000-4000-8000-000000000001"
        val a="00000000-0000-4000-8000-000000000002"
        val b="00000000-0000-4000-8000-000000000003"
        private val peer="00000000-0000-4000-8000-000000000004"
        private val signals=mutableMapOf<String,MutableList<()->Unit>>()
        val olderRequests=mutableListOf<Pair<String,ChatPageKey>>()
        private val rows=mutableMapOf(a to (1..70).map{row(a,it)}.toMutableList(),
            b to (1..65).map{row(b,it)}.toMutableList())
        private fun row(thread:String,n:Int):CommsMessage {
            val id="12345678-0000-4000-8000-"+((if(thread==a)1000 else 2000)+n).toString().padStart(12,'0')
            val minute=(n/60).toString().padStart(2,'0')
            val second=(n%60).toString().padStart(2,'0')
            return CommsMessage(id,thread,peer,"2026-01-01T00:$minute:${second}Z",
                (if(thread==a)"A " else "B ")+n,"text",false,null)
        }
        override suspend fun inbox(before:ChatPageKey?)=emptyList<CommsThread>()
        override suspend fun messages(thread:String,before:ChatPageKey?):List<CommsMessage> {
            val all=rows.getValue(thread)
            val end=if(before==null)all.size else {
                olderRequests+=thread to before
                all.indexOfFirst{it.id==before.id && it.stamp==before.stamp}.also{check(it>=0)}
            }
            return all.subList(0,end).takeLast(50).asReversed().toList()
        }
        override suspend fun acceptedTerms()=true
        override suspend fun acceptTerms()=error("Already accepted")
        override suspend fun send(p:PendingSend):CommsMessage=error("No sends in viewport tests")
        override suspend fun read(thread:String){}
        override fun subscribe(thread:String,invalidated:()->Unit):CommsSubscription {
            val bucket=signals.getOrPut(thread){mutableListOf()}
            bucket+=invalidated
            return CommsSubscription{bucket.remove(invalidated)}
        }
        fun append(thread:String,n:Int) {
            rows.getValue(thread).add(row(thread,n))
            val listeners=signals[thread].orEmpty().toList()
            check(listeners.size==1)
            listeners.single().invoke()
        }
        fun cursor(thread:String,n:Int)=row(thread,n).let{ChatPageKey(it.stamp,it.id)}
    }
    private fun timeline()=ui.onNodeWithTag("chat.timeline")
    private fun text(value:String)=ui.onNodeWithText(value)
    private fun waitForText(value:String){
        ui.waitUntil(6_000){ui.onAllNodesWithText(value).fetchSemanticsNodes().isNotEmpty()}
        text(value).assertIsDisplayed()
    }

    @Test fun opensLatestAndFollowsNewMessageOnlyAtTail(){
        try{
            HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.TIMELINE_FIXTURE)
            val fake=Gateway()
            HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.TIMELINE_MOUNT)
            ui.setContent{CommsScreen(fake,conversation=fake.a)}
            HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.TIMELINE_INITIAL_VISIBLE)
            waitForText("A 70")
            HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.TIMELINE_OLD_HIDDEN)
            text("A 21").assertIsNotDisplayed()
            HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.TIMELINE_APPEND71)
            ui.runOnIdle{fake.append(fake.a,71)}
            HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.TIMELINE_NEW71_VISIBLE)
            waitForText("A 71")
            HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.TIMELINE_SCROLL40)
            timeline().performScrollToNode(hasText("A 40"))
            HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.TIMELINE_HISTORY_VISIBLE)
            text("A 40").assertIsDisplayed()
            HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.TIMELINE_TAIL71_HIDDEN)
            text("A 71").assertIsNotDisplayed()
            HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.TIMELINE_APPEND72)
            ui.runOnIdle{fake.append(fake.a,72)}
            HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.TIMELINE_WAIT_IDLE)
            ui.waitForIdle()
            HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.TIMELINE_HISTORY_PRESERVED)
            text("A 40").assertIsDisplayed()
            HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.TIMELINE_NEW72_HIDDEN)
            text("A 72").assertIsNotDisplayed()
            // Returning deliberately to the latest message restores live follow.
            HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.TIMELINE_SCROLL72)
            timeline().performScrollToNode(hasText("A 72"))
            HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.TIMELINE_NEW72_VISIBLE)
            waitForText("A 72")
            HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.TIMELINE_SCROLL_TAIL)
            timeline().performScrollToIndex(52)
            HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.TIMELINE_APPEND73)
            ui.runOnIdle{fake.append(fake.a,73)}
            HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.TIMELINE_NEW73_VISIBLE)
            waitForText("A 73")
            HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.TIMELINE_DONE)
        }catch(original:Throwable){
            try{
                HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.TIMELINE_THROWN)
                HypouCommsCrashDiagnostic.exception(original)
            }catch(_:Throwable){ /* Optional observation never replaces the original failure. */ }
            throw original
        }
    }

    @Test fun olderPagePreservesPriorBoundaryAndNewConversationStartsAtOwnTail(){
        val fake=Gateway()
        var selected by mutableStateOf(fake.a)
        ui.setContent{CommsScreen(fake,conversation=selected)}
        waitForText("A 70")
        timeline().performScrollToIndex(0)
        text("Mensagens anteriores").performClick()
        ui.waitForIdle()
        text("A 21").assertIsDisplayed()
        text("A 70").assertIsNotDisplayed()
        text("Mensagens anteriores").assertDoesNotExist()
        ui.runOnIdle{assertEquals(listOf(fake.a to fake.cursor(fake.a,21)),fake.olderRequests)}
        timeline().performScrollToIndex(0)
        text("A 1").assertIsDisplayed()
        ui.runOnIdle{selected=fake.b}
        waitForText("B 65")
        text("B 16").assertIsNotDisplayed()
        text("A 1").assertDoesNotExist()
    }
}
