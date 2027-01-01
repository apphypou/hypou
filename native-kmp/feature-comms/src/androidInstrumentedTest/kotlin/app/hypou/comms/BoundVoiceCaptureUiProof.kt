package app.hypou.comms

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import kotlinx.coroutines.runBlocking
import java.util.concurrent.atomic.AtomicInteger

/** Synthetic UI only: no camera, permission activity, recorder, provider or network. */
class BoundVoiceCaptureUiProof {
    @get:Rule val ui=createComposeRule()
    private class Port(var permitted:Boolean=true):BoundVoicePort {
        var starts=0;var finishes=0;var cleanups=0;var syncInterrupt=false;var requestThrows=false
        var clean=true;val bytes=byteArrayOf(1,2,3)
        var permission:((Boolean)->Unit)?=null
        var interrupt:(()->Unit)?=null
        override fun granted()=permitted
        override fun request(result:(Boolean)->Unit){permission=result;if(requestThrows)error("synthetic permission launch")}
        override fun start(interrupted:()->Unit){starts++;interrupt=interrupted;if(syncInterrupt)interrupted()}
        override fun finish():ByteArray{finishes++;return bytes}
        override fun cleanup():Boolean{cleanups++;return clean}
    }
    /** Match FilePicker's real parent layout; assert the synthetic touch targets
     * do not overlap each other before trying to finish a recording. */
    private fun assertFinishAndCancelSeparate(){
        val finish=ui.onNodeWithText("Concluir gravação").fetchSemanticsNode().boundsInRoot
        val cancel=ui.onNodeWithText("Cancelar gravação").fetchSemanticsNode().boundsInRoot
        assertTrue("Finish and cancel touch layout must not overlap",finish.bottom<=cancel.top)
    }
    @Test fun synchronousInterruptionCannotRestoreRecordingOrPublish(){
        val a=ChatCaptureArbiter();val s=a.newScope();val p=Port().apply{syncInterrupt=true}
        val received=AtomicInteger()
        ui.setContent{Column{BoundVoiceCaptureButton(a,s,true,true,{true},{p}){received.incrementAndGet()}}}
        ui.onNodeWithText("Gravar áudio").performClick()
        ui.onNodeWithText("Concluir gravação").assertDoesNotExist()
        ui.onNodeWithText("Gravação interrompida. Nenhum áudio enviado.").assertExists()
        ui.onNodeWithText("Gravar áudio").assertIsEnabled()
        ui.runOnIdle{assertEquals(1,p.starts);assertEquals(1,p.cleanups);assertEquals(0,received.get())}
    }
    @Test fun stalePermissionCannotStartReplacementVoiceOrCompetingCamera(){
        val a=ChatCaptureArbiter();val old=a.newScope();val next=a.newScope()
        val p=Port(false);val q=Port(false);val received=AtomicInteger()
        var replace by mutableStateOf(false)
        ui.setContent {
            Column{
                if(replace)key(next){BoundVoiceCaptureButton(a,next,true,true,{true},{q}){received.incrementAndGet()}}
                else key(old){BoundVoiceCaptureButton(a,old,true,true,{true},{p}){received.incrementAndGet()}}
            }
        }
        ui.onNodeWithText("Gravar áudio").performClick()
        ui.runOnIdle{assertNotNull(p.permission);assertNull(a.claim(old,ChatCaptureArbiter.Kind.CAMERA){true});replace=true}
        ui.onNodeWithText("Gravar áudio").performClick()
        ui.runOnIdle{
            assertNotNull(q.permission);p.permission?.invoke(true)
            assertEquals(0,p.starts);assertEquals(0,q.starts)
            assertNull(a.claim(next,ChatCaptureArbiter.Kind.GALLERY){true})
        }
        ui.onNodeWithText("Concluir gravação").assertDoesNotExist()
        ui.runOnIdle{q.permission?.invoke(true);assertEquals(1,q.starts)}
        ui.onNodeWithText("Concluir gravação").assertExists()
        ui.onNodeWithText("Cancelar gravação").performClick()
        ui.runOnIdle{assertEquals(0,received.get());assertEquals(1,q.cleanups)}
    }
    @Test fun heldCleanupAfterExplicitFinishWipesBufferAndBlocksGalleryCameraUntilRetry(){
        val a=ChatCaptureArbiter();val s=a.newScope();val p=Port().apply{clean=false};val received=AtomicInteger()
        ui.setContent{Column{BoundVoiceCaptureButton(a,s,true,true,{true},{p}){received.incrementAndGet()}}}
        ui.onNodeWithText("Gravar áudio").performClick()
        assertFinishAndCancelSeparate()
        ui.onNodeWithText("Concluir gravação").performClick()
        ui.onNodeWithText("Tentar liberar captura").assertExists()
        ui.runOnIdle{
            assertEquals(0,received.get());assertEquals(1,p.finishes);assertArrayEquals(ByteArray(3),p.bytes)
            assertNull(a.claim(s,ChatCaptureArbiter.Kind.GALLERY){true});assertNull(a.claim(a.newScope(),ChatCaptureArbiter.Kind.CAMERA){true})
            p.clean=true
        }
        ui.onNodeWithText("Tentar liberar captura").performClick()
        ui.onNodeWithText("Gravar áudio").assertIsEnabled()
        ui.runOnIdle{
            assertNotNull(a.claim(s,ChatCaptureArbiter.Kind.CAMERA){true});assertEquals(2,p.cleanups)
        }
    }
    @Test fun explicitFinishHandsOneExactLocalDraftAfterCleanupAndPermissionThrowRecovers(){
        val a=ChatCaptureArbiter();val s=a.newScope();val failed=Port(false).apply{requestThrows=true};val p=Port()
        var first=true;var got:ByteArray?=null
        ui.setContent{Column{BoundVoiceCaptureButton(a,s,true,true,{true},{if(first){first=false;failed}else p}){bytes->
            check(p.cleanups==1);got=bytes
        }}}
        ui.onNodeWithText("Gravar áudio").performClick()
        ui.onNodeWithText("Não foi possível iniciar o microfone.").assertExists()
        ui.runOnIdle{assertEquals(1,failed.cleanups);assertEquals(0,failed.starts);assertNull(got)}
        ui.onNodeWithText("Gravar áudio").performClick()
        ui.onNodeWithText("Concluir gravação").assertExists()
        ui.runOnIdle{assertNull(got);assertEquals(0,p.finishes)}
        assertFinishAndCancelSeparate()
        ui.onNodeWithText("Concluir gravação").performClick()
        ui.runOnIdle{assertSame(p.bytes,got);assertEquals(1,p.finishes);assertEquals(1,p.cleanups);got?.fill(0)}
        ui.onNodeWithText("Gravar áudio").assertIsEnabled()
    }
    @Test fun exactPendingPermissionAndDeniedGuidanceNeverAcquireVoice(){
        val a=ChatCaptureArbiter();val s=a.newScope();val p=Port(false);val received=AtomicInteger()
        ui.setContent{Column{BoundVoiceCaptureButton(a,s,true,true,{true},{p}){received.incrementAndGet()}}}
        ui.onNodeWithText("Gravar áudio").performClick()
        ui.onNodeWithText("Aguardando autorização do microfone.").assertIsDisplayed()
        ui.onNodeWithText("Gravar áudio").assertIsNotEnabled()
        ui.onNodeWithText("Microfone não autorizado.").assertDoesNotExist()
        ui.runOnIdle{assertNotNull(p.permission);assertEquals(0,p.starts);p.permission?.invoke(false)}
        ui.onNodeWithText("Aguardando autorização do microfone.").assertDoesNotExist()
        ui.onNodeWithText("Microfone não autorizado.").assertIsDisplayed()
        ui.onNodeWithText("Libere o microfone nas configurações do Android e tente novamente.").assertIsDisplayed()
        ui.onNodeWithText("Gravar áudio").assertIsEnabled()
        ui.onNodeWithText("Concluir gravação").assertDoesNotExist()
        ui.runOnIdle{assertEquals(0,p.starts);assertEquals(0,p.finishes);assertEquals(1,p.cleanups);assertEquals(0,received.get())}
    }
}
