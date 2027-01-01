package app.hypou.comms

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Runs in Android instrumentation. No real account, microphone, storage, network or device token. */
@RunWith(AndroidJUnit4::class) class CommsUIProof {
    @get:Rule val compose=createComposeRule()
    private class Permission:VoicePermissionPort {
        var allowed=false;var prompts=0;var complete:((Boolean)->Unit)?=null
        override fun granted()=allowed
        override fun request(result:(Boolean)->Unit){prompts++;complete=result}
        fun respond(grant:Boolean){allowed=grant;val f=complete;complete=null;f?.invoke(grant)}
    }
    private class Capture:VoiceSource {
        var starts=0;var finishes=0;var cancels=0
        override fun start(onInterrupted:()->Unit){starts++}
        override fun finish():ByteArray{finishes++;return byteArrayOf(1,2,3,4)}
        override fun cancel(){cancels++}
    }
    private class Files:AndroidChatFiles {
        var uploads=0;var posts=0
        override suspend fun uploadMedia(f:SelectedChatFile,bytes:ByteArray){uploads++;assertArrayEquals(byteArrayOf(1,2,3,4),bytes)}
        override suspend fun sendMedia(f:SelectedChatFile):CommsMessage {posts++;return CommsMessage(f.id,f.thread,f.owner,"2026-01-01T00:00:00Z","Áudio","audio",false,f.id,f.reference)}
        override suspend fun mediaReceipt(f:SelectedChatFile):CommsMessage?=null
        override suspend fun playback(m:CommsMessage):String = error("not used")
        override suspend fun deleteMine(m:CommsMessage)=error("not used")
    }
    @Test fun permissionCancelAndExplicitSendAreSeparate() {
        val f=CommsFixture();val perm=Permission();val mic=Capture();val files=Files()
        compose.setContent{Column{FilePicker(LocalContext.current,f.thread,f.account,files,true,true,mic,perm){}}}
        compose.runOnIdle{assertEquals(0,perm.prompts);assertEquals(0,mic.starts)}
        compose.onNodeWithText("Gravar áudio").performClick()
        compose.runOnIdle{assertEquals(1,perm.prompts);assertEquals(0,mic.starts);perm.respond(false)}
        compose.onNodeWithText("Microfone não autorizado.").assertIsDisplayed()
        compose.onNodeWithText("Gravar áudio").performClick()
        compose.runOnIdle{perm.respond(true)}
        compose.onNodeWithText("Cancelar gravação").performClick()
        compose.runOnIdle{assertEquals(1,mic.starts);assertEquals(0,mic.finishes);assertEquals(0,files.posts)}
        compose.onNodeWithText("Gravar áudio").performClick();compose.onNodeWithText("Concluir gravação").performClick()
        compose.onNodeWithText("Enviar anexo").assertExists()
        compose.runOnIdle{assertEquals(2,mic.starts);assertEquals(1,mic.finishes);assertEquals(0,files.uploads);assertEquals(0,files.posts)}
        compose.onNodeWithText("Enviar anexo").performClick()
        compose.onNodeWithText("Anexo enviado.").assertExists()
        compose.runOnIdle{assertEquals(1,files.uploads);assertEquals(1,files.posts)}
    }
    @Test fun stalePermissionAfterBackgroundCannotStartCapture(){
        val f=CommsFixture();val perm=Permission();val mic=Capture();val files=Files()
        var visible by mutableStateOf(true)
        compose.setContent{Column{FilePicker(LocalContext.current,f.thread,f.account,files,true,visible,mic,perm){}}}
        compose.onNodeWithText("Gravar áudio").performClick()
        compose.runOnIdle{visible=false};compose.waitForIdle();compose.runOnIdle{perm.respond(true)}
        compose.runOnIdle{assertEquals(0,mic.starts);assertEquals(0,files.posts)}
    }
    @Test fun signingOutDiscardsStagedAudioWithoutSendingItToEitherAccount(){
        val a=CommsFixture();val b="22222222-2222-4222-8222-222222222222"
        val perm=Permission().apply{allowed=true};val mic=Capture();val first=Files();val second=Files()
        var current:String? by mutableStateOf(a.account)
        compose.setContent{current?.let{owner->key(owner){Column{FilePicker(LocalContext.current,a.thread,owner,if(owner==a.account)first else second,true,true,mic,perm){}}}}}
        compose.onNodeWithText("Gravar áudio").performClick();compose.onNodeWithText("Concluir gravação").performClick()
        compose.onNodeWithText("Enviar anexo").assertExists()
        compose.runOnIdle{current=null};compose.waitForIdle();compose.runOnIdle{current=b}
        compose.onNodeWithText("Gravar áudio").assertExists();compose.onNodeWithText("Enviar anexo").assertDoesNotExist()
        compose.runOnIdle{assertEquals(0,first.uploads);assertEquals(0,first.posts);assertEquals(0,second.uploads);assertEquals(0,second.posts)}
    }
    private class UncertainAttachmentFiles:AndroidChatFiles {
        val uploads=mutableListOf<SelectedChatFile>()
        val posts=mutableListOf<SelectedChatFile>()
        var reads=0
        var receipt:CommsMessage?=null
        override suspend fun uploadMedia(f:SelectedChatFile,bytes:ByteArray){
            assertArrayEquals(byteArrayOf(1,2,3,4),bytes);uploads+=f
        }
        override suspend fun sendMedia(f:SelectedChatFile):CommsMessage{
            posts+=f;error("synthetic ambiguous receipt")
        }
        override suspend fun mediaReceipt(f:SelectedChatFile):CommsMessage? {
            assertEquals(uploads.single(),f);reads++;return receipt
        }
        override suspend fun playback(m:CommsMessage):String=error("not used")
        override suspend fun deleteMine(m:CommsMessage)=error("not used")
        fun ack(f:SelectedChatFile,request:String?)=CommsMessage(
            "00000000-0000-4000-8000-000000000090",f.thread,f.owner,"2026-01-01T00:00:00Z",
            "Anexo",f.kind,false,request,f.reference
        )
    }
    @Test fun uncertainAudioVerificationIsReadOnlyAndExplicitRetryReusesOriginalRequest(){
        val f=CommsFixture();val perm=Permission().apply{allowed=true};val capture=Capture();val files=UncertainAttachmentFiles()
        var refreshes=0
        compose.setContent{Column{FilePicker(LocalContext.current,f.thread,f.account,files,true,true,capture,perm){refreshes++}}}
        compose.onNodeWithText("Gravar áudio").performClick()
        compose.onNodeWithText("Concluir gravação").performClick()
        compose.runOnIdle{assertEquals(0,files.uploads.size);assertEquals(0,files.posts.size)}
        compose.onNodeWithText("Enviar anexo").performClick()
        compose.onNodeWithText("Envio não confirmado.").assertExists()
        compose.runOnIdle{
            assertEquals(1,files.uploads.size);assertEquals(1,files.posts.size);assertEquals(0,files.reads)
            assertEquals(files.uploads.single(),files.posts.single());assertEquals("audio/mp4",files.posts.single().mime)
        }
        compose.onNodeWithText("Verificar envio").performClick()
        compose.onNodeWithText("Aguardando confirmação. Não foi reenviado.").assertExists()
        compose.runOnIdle{
            assertEquals(1,files.reads);assertEquals(1,files.posts.size);assertEquals(0,refreshes)
            files.receipt=files.ack(files.uploads.single(),"00000000-0000-4000-8000-000000000099")
        }
        compose.onNodeWithText("Verificar envio").performClick()
        compose.onNodeWithText("Aguardando confirmação. Não foi reenviado.").assertExists()
        compose.runOnIdle{assertEquals(2,files.reads);assertEquals(1,files.posts.size);assertEquals(0,refreshes)}
        compose.onNodeWithText("Tentar reenviar áudio").performClick() // Wrong non-null receipt never permits a write.
        compose.onNodeWithText("Envio não confirmado.").assertExists()
        compose.runOnIdle{assertEquals(3,files.reads);assertEquals(1,files.posts.size);files.receipt=null}
        compose.onNodeWithText("Tentar reenviar áudio").performClick()
        compose.onNodeWithText("Envio não confirmado.").assertExists()
        compose.runOnIdle{
            assertEquals(4,files.reads);assertEquals(1,files.uploads.size);assertEquals(2,files.posts.size)
            assertEquals(files.posts.first(),files.posts.last())
            assertEquals(files.uploads.single().id,files.posts.last().id)
            assertEquals(0,refreshes)
            files.receipt=files.ack(files.uploads.single(),files.uploads.single().id)
        }
        compose.onNodeWithText("Verificar envio").performClick()
        compose.onNodeWithText("Anexo enviado.").assertExists()
        compose.onNodeWithText("Tentar reenviar áudio").assertDoesNotExist()
        compose.runOnIdle{assertEquals(5,files.reads);assertEquals(1,files.uploads.size);assertEquals(2,files.posts.size);assertEquals(1,refreshes)}
    }
    @Test fun uncertainPhotoAndVideoVerificationNeverPostsAgain()=kotlinx.coroutines.test.runTest {
        val fixture=CommsFixture()
        for(mime in listOf("image/jpeg","video/mp4")){
            val file=checkNotNull(ChatMediaRules().select(fixture.thread,fixture.account,"00000000-0000-4000-8000-000000000042",mime,4))
            val a=ChatMediaAttempt(file);val files=UncertainAttachmentFiles()
            assertTrue(runCatching{performChatAttachmentAction(a,ChatAttachmentAction.SEND,byteArrayOf(1,2,3,4),files)}.isFailure)
            assertEquals(1,files.uploads.size);assertEquals(1,files.posts.size);assertEquals(MediaStage.AWAITING_RECEIPT,a.stage)
            assertNull(performChatAttachmentAction(a,ChatAttachmentAction.VERIFY,null,files))
            assertNull(performChatAttachmentAction(a,ChatAttachmentAction.SEND,null,files))
            assertNull(performChatAttachmentAction(a,ChatAttachmentAction.RETRY_AUDIO,null,files))
            assertEquals(1,files.reads);assertEquals(1,files.uploads.size);assertEquals(1,files.posts.size)
            files.receipt=files.ack(file,null)
            val ack=checkNotNull(performChatAttachmentAction(a,ChatAttachmentAction.VERIFY,null,files))
            assertTrue(a.confirm(ack));assertEquals(MediaStage.DELIVERED,a.stage)
            assertEquals(2,files.reads);assertEquals(1,files.posts.size)
        }
    }
    private class AdminFixture(private val base:CommsFixture=CommsFixture()):CommsGateway by base,ChatAdministration {
        val id=base.thread;var archived=false;var reportCalls=0;var blocked=0
        override suspend fun inboxMode(before:ChatPageKey?,archived:Boolean)=if(this.archived==archived)base.inbox(before)else emptyList()
        override suspend fun archive(thread:String,archived:Boolean){require(thread==id);this.archived=archived}
        override suspend fun report(thread:String,reason:String,description:String){require(thread==id);require(reason=="Assédio" && description=="descrição de teste");reportCalls++}
        override suspend fun block(thread:String):String{require(thread==id);blocked++;return "00000000-0000-4000-8000-000000000099"}
    }
    @Test fun archiveAndModerationRequireUserActions(){
        val f=AdminFixture();var invalidations=0
        compose.setContent{CommsScreen(service=f,onPeerBlocked={invalidations++})}
        compose.onNodeWithText("Arquivar").performClick();compose.runOnIdle{assertTrue(f.archived)}
        compose.onNodeWithText("Ver arquivadas").performClick();compose.onNodeWithText("Desarquivar").performClick()
        compose.runOnIdle{assertFalse(f.archived)}
        compose.onNodeWithText("Voltar para conversas").performClick();compose.onNodeWithText("Conversa de demonstração").performClick()
        compose.onNodeWithText("Denunciar").performClick();compose.onNodeWithText("Assédio").performClick()
        compose.onNodeWithText("Detalhes (opcional)").performTextInput("descrição de teste")
        compose.runOnIdle{assertEquals(0,f.reportCalls)};compose.onNodeWithText("Enviar denúncia").performClick()
        compose.runOnIdle{assertEquals(1,f.reportCalls)}
        compose.onNodeWithText("Bloquear").performClick();compose.onNodeWithText("Cancelar").performClick()
        compose.runOnIdle{assertEquals(0,f.blocked);assertEquals(0,invalidations)}
        compose.onNodeWithText("Bloquear").performClick()
        compose.onNode(hasText("Bloquear") and hasAnyAncestor(isDialog())).performClick()
        compose.runOnIdle{assertEquals(1,f.blocked);assertEquals(1,invalidations)}
    }
    @Test fun microphonePendingAndDeniedGuidanceDoNotStartOrSendLegacyCapture(){
        val f=CommsFixture();val perm=Permission();val mic=Capture();val files=Files()
        compose.setContent{Column{FilePicker(LocalContext.current,f.thread,f.account,files,true,true,mic,perm){}}}
        compose.onNodeWithText("Gravar áudio").performClick()
        compose.onNodeWithText("Aguardando autorização do microfone.").assertIsDisplayed()
        compose.onNodeWithText("Gravar áudio").assertIsNotEnabled()
        compose.onNodeWithText("Microfone não autorizado.").assertDoesNotExist()
        compose.runOnIdle{assertEquals(1,perm.prompts);assertEquals(0,mic.starts);perm.respond(false)}
        compose.onNodeWithText("Aguardando autorização do microfone.").assertDoesNotExist()
        compose.onNodeWithText("Microfone não autorizado.").assertIsDisplayed()
        compose.onNodeWithText("Libere o microfone nas configurações do Android e tente novamente.").assertIsDisplayed()
        compose.onNodeWithText("Gravar áudio").assertIsEnabled()
        compose.onNodeWithText("Concluir gravação").assertDoesNotExist()
        compose.runOnIdle{assertEquals(0,mic.starts);assertEquals(0,mic.finishes);assertEquals(0,files.uploads);assertEquals(0,files.posts)}
    }
}
