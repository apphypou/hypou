package app.hypou.comms

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

/** Actual Material3 presentation using synthetic immutable messages only.
 * No sign/fetch, provider, media playback, file or hardware. */
class ChatTimelineBubbleProof {
    @get:Rule val ui=createComposeRule()
    private fun message(kind:String,deleted:Boolean=false,read:Boolean=false)=CommsMessage(
        "00000000-0000-4000-8000-000000000001","00000000-0000-4000-8000-000000000002",
        "00000000-0000-4000-8000-000000000003","2026-01-01T00:00:00Z","Mensagem sintética",
        kind,deleted,null,readAt=if(read)"2026-01-01T00:00:01Z" else null)
    @Test fun ownTextPreservesCaptionReadStatusAndExplicitDelete(){
        val deleted=AtomicInteger();val opened=AtomicInteger()
        ui.setContent{Column{ChatTimelineBubble(message("text",read=true),"00000000-0000-4000-8000-000000000003",false,false,true,{opened.incrementAndGet()},{deleted.incrementAndGet()})}}
        ui.onNodeWithText("Mensagem sintética").assertExists()
        ui.onNodeWithText("Lida").assertExists()
        ui.onNodeWithText("Abrir mídia").assertDoesNotExist()
        ui.onNodeWithText("Excluir").performClick()
        ui.runOnIdle{assertEquals(1,deleted.get());assertEquals(0,opened.get())}
    }
    @Test fun typedMediaCardsAreExplicitAndNeverFabricateAudioDurationOrPreview(){
        val opened=AtomicInteger()
        ui.setContent{Column{
            ChatTimelineBubble(message("image"),"00000000-0000-4000-8000-000000000004",true,true,false,{opened.incrementAndGet()},{fail()})
            ChatTimelineBubble(message("video"),"00000000-0000-4000-8000-000000000004",true,true,false,{opened.incrementAndGet()},{fail()})
            ChatTimelineBubble(message("audio"),"00000000-0000-4000-8000-000000000004",true,true,false,{opened.incrementAndGet()},{fail()})
        }}
        ui.onNodeWithText("Foto").assertExists()
        ui.onNodeWithContentDescription("Abrir foto do chat").assertIsEnabled()
        ui.onNodeWithContentDescription("Abrir vídeo do chat").assertIsEnabled()
        ui.onNodeWithText("Mensagem de áudio").assertExists()
        ui.onNodeWithContentDescription("Abrir áudio do chat").assertIsEnabled()
        ui.runOnIdle{assertEquals(0,opened.get())}
        ui.onNodeWithContentDescription("Abrir áudio do chat").performClick()
        ui.runOnIdle{assertEquals(1,opened.get())}
    }
    @Test fun deletedAndInvalidMediaNeverExposeOpenOrDeleteActions(){
        val opened=AtomicInteger()
        ui.setContent{Column{
            ChatTimelineBubble(message("image",deleted=true),"00000000-0000-4000-8000-000000000003",true,true,false,{opened.incrementAndGet()},{fail()})
            ChatTimelineBubble(message("video"),"00000000-0000-4000-8000-000000000004",false,false,false,{opened.incrementAndGet()},{fail()})
        }}
        ui.onNodeWithText("Mensagem excluída").assertExists()
        ui.onNodeWithText("Vídeo").assertExists()
        ui.onNodeWithText("Abrir mídia").assertDoesNotExist()
        ui.onNodeWithText("Excluir").assertDoesNotExist()
        ui.runOnIdle{assertEquals(0,opened.get())}
    }
}
