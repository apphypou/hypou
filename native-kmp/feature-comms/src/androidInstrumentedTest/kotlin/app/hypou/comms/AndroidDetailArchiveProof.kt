package app.hypou.comms

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.ProtocolException
import java.net.URL
import java.net.URLDecoder
import java.security.cert.Certificate
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import javax.net.ssl.HttpsURLConnection

/** Actual detail renderer, exact personal archive receipt and in-memory HTTPS only. */
@RunWith(AndroidJUnit4::class)
class AndroidDetailArchiveProof {
    @get:Rule val ui=createComposeRule()
    private val owner="00000000-0000-4000-8000-000000000001"
    private val peer="00000000-0000-4000-8000-000000000002"
    private val thread="00000000-0000-4000-8000-000000000003"
    private val match="00000000-0000-4000-8000-000000000004"
    private val message="00000000-0000-4000-8000-000000000005"
    private val stamp="2026-12-29T12:00:00Z"
    private class Local(url:URL,val answer:(Local)->Pair<Int,String>):HttpsURLConnection(url){
        val sent=ByteArrayOutputStream()
        private val reply by lazy{answer(this)}
        override fun setRequestMethod(value:String){
            when(value){
                "GET","POST","DELETE"->super.setRequestMethod(value)
                "PATCH"->{if(connected)throw ProtocolException("Already connected");method=value}
                else->throw ProtocolException("Unexpected fixture HTTP method")
            }
        }
        fun query()=url.query.orEmpty().split('&').filter{it.isNotEmpty()}.associate{
            val p=it.split('=',limit=2);URLDecoder.decode(p[0],"UTF-8") to URLDecoder.decode(p[1],"UTF-8")
        }
        override fun getResponseCode()=reply.first
        override fun getInputStream()=ByteArrayInputStream(reply.second.toByteArray())
        override fun getOutputStream()=sent
        override fun disconnect(){}
        override fun connect(){}
        override fun usingProxy()=false
        override fun getCipherSuite()="fixture"
        override fun getLocalCertificates():Array<Certificate>?=null
        override fun getServerCertificates():Array<Certificate> = emptyArray()
    }
    private inner class Port {
        val status=AtomicReference("cancelled")
        val archived=AtomicBoolean(false)
        val hideReceipt=AtomicBoolean(false)
        val lostResponse=AtomicBoolean(false)
        val statusDenied=AtomicBoolean(false)
        val reads=AtomicInteger()
        val writes=AtomicInteger()
        val deletes=AtomicInteger()
        val entered=AtomicBoolean(false)
        val returned=AtomicBoolean(false)
        val calls=CopyOnWriteArrayList<String>()
        var hold:CountDownLatch?=null
        fun gateway()=AndroidCommsGateway("https://fixture.example.invalid","fixture-public",owner,
            {ChatIdentity(owner,"fixture-local-token")},{_,_->CommsSubscription{}},{url->Local(url){c->
                calls.add(c.requestMethod+" "+c.url.path)
                when(url.path){
                    "/rest/v1/rpc/conversation_page"->{
                        val mode=org.json.JSONObject(c.sent.toString("UTF-8")).getString("p_mode")
                        val listed=when(mode){
                            "main"->!archived.get() || hideReceipt.get()
                            "archived"->archived.get()
                            else->error("Unexpected fixture inbox mode")
                        }
                        200 to if(!listed)"[]" else
                            """[{"id":"$thread","last_message_at":"$stamp","unread_count":0,"other_user":{"display_name":"Ana"},"match_status":"cancelled","last_message":null,"hype_opened_at":"$stamp","other_item":{"name":"Livro"}}]"""
                    }
                    "/rest/v1/profiles"->200 to """[{"user_id":"$owner","chat_terms_accepted_at":"$stamp"}]"""
                    "/rest/v1/conversations"->{
                        assertEquals(mapOf("id" to "eq.$thread","select" to "id,match_id","limit" to "2"),c.query())
                        200 to """[{"id":"$thread","match_id":"$match"}]"""
                    }
                    "/rest/v1/matches"->{
                        assertEquals(mapOf("id" to "eq.$match","select" to "id,user_a_id,user_b_id,status","limit" to "2"),c.query())
                        // Closed history remains readable and personally archivable.
                        if(statusDenied.get())403 to "" else
                            200 to """[{"id":"$match","user_a_id":"$owner","user_b_id":"$peer","status":"${status.get()}"}]"""
                    }
                    "/rest/v1/messages"->if(c.requestMethod=="PATCH")204 to "" else
                        200 to """[{"id":"$message","conversation_id":"$thread","sender_id":"$peer","created_at":"$stamp","content":"Histórico preservado","message_type":"text","deleted_at":null,"request_id":null}]"""
                    "/rest/v1/conversation_archives"->{
                        assertEquals("Bearer fixture-local-token",c.getRequestProperty("Authorization"))
                        if(c.requestMethod=="GET"){
                            assertEquals(mapOf("user_id" to "eq.$owner","conversation_id" to "eq.$thread",
                                "select" to "user_id,conversation_id","limit" to "2"),c.query())
                            reads.incrementAndGet()
                            hold?.let{latch->entered.set(true);check(latch.await(10,TimeUnit.SECONDS));returned.set(true)}
                            200 to if(archived.get() && !hideReceipt.get())"""[{"user_id":"$owner","conversation_id":"$thread"}]""" else "[]"
                        }else if(c.requestMethod=="DELETE"){
                            assertEquals(mapOf("user_id" to "eq.$owner","conversation_id" to "eq.$thread"),c.query())
                            assertEquals(0,c.sent.size())
                            deletes.incrementAndGet();archived.set(false)
                            204 to ""
                        }else{
                            assertEquals("POST",c.requestMethod)
                            assertEquals(mapOf("on_conflict" to "user_id,conversation_id"),c.query())
                            assertEquals("resolution=ignore-duplicates,return=minimal",c.getRequestProperty("Prefer"))
                            val body=org.json.JSONObject(c.sent.toString("UTF-8"))
                            assertEquals(2,body.length());assertEquals(owner,body.getString("user_id"))
                            assertEquals(thread,body.getString("conversation_id"))
                            writes.incrementAndGet();archived.set(true)
                            if(lostResponse.get())500 to "" else 201 to ""
                        }
                    }
                    else->error("Unexpected message/attachment/provider dispatch")
                }
            }})
    }
    private fun mount(p:Port){
        val gateway=p.gateway()
        ui.setContent{CommsScreen(gateway,conversation=thread)}
        waitDetail()
    }
    private fun waitDetail(){
        ui.waitUntil(6_000){ui.onAllNodesWithTag("comms.detail.archive").fetchSemanticsNodes().any{
            !it.config.contains(androidx.compose.ui.semantics.SemanticsProperties.Disabled)
        }}
        ui.onNodeWithText("Histórico preservado").assertExists()
    }
    private fun review(){
        ui.onNodeWithTag("comms.detail.archive").performClick()
        ui.onNodeWithText("Arquivar conversa?").assertExists()
    }
    private fun confirm()=ui.onNodeWithTag("comms.detail.archive.confirm").performClick()
    private fun assertNoMessageDispatch(p:Port){
        assertFalse(p.calls.any{it.contains("/rpc/send_message") || it.contains("/storage/")})
    }
    @Test fun closedDetailArchivesOnlyAfterExplicitConfirmationAndExactReceipt(){
        val p=Port();mount(p)
        ui.onNodeWithText("Enviar").assertIsNotEnabled()
        review();assertEquals(0,p.reads.get());assertEquals(0,p.writes.get())
        ui.onNodeWithTag("comms.detail.archive.cancel").performClick()
        assertEquals(0,p.reads.get());assertEquals(0,p.writes.get())
        review();confirm()
        ui.waitUntil(6_000){ui.onAllNodesWithTag("comms.detail.archive.receipt").fetchSemanticsNodes().isNotEmpty()}
        ui.onNodeWithText("Conversas").assertExists()
        assertEquals(2,p.reads.get());assertEquals(1,p.writes.get());assertTrue(p.archived.get())
        assertNoMessageDispatch(p)
    }
    @Test fun changedOrUnknownMembershipStatusBeforeConfirmationNeverWritesArchive(){
        val p=Port();mount(p)
        review()
        p.status.set("unknown")
        confirm()
        ui.waitUntil(6_000){ui.onAllNodesWithText("Não foi possível confirmar o arquivamento. Verifique antes de tentar novamente.").fetchSemanticsNodes().isNotEmpty()}
        ui.onNodeWithText("Histórico preservado").assertExists()
        assertEquals(0,p.reads.get());assertEquals(0,p.writes.get())
        assertTrue(p.calls.count{it=="GET /rest/v1/matches"}>=2)
        assertNoMessageDispatch(p)
    }
    @Test fun unconfirmedArchiveStaysInDetailAndManualRecheckDoesNotDuplicateWrite(){
        val p=Port();p.hideReceipt.set(true);p.lostResponse.set(true);mount(p)
        review();confirm()
        ui.waitUntil(6_000){ui.onAllNodesWithText("Não foi possível confirmar o arquivamento. Verifique antes de tentar novamente.").fetchSemanticsNodes().isNotEmpty()}
        ui.onNodeWithText("Histórico preservado").assertExists()
        ui.onNodeWithTag("comms.detail.archive.receipt").assertDoesNotExist()
        assertEquals(2,p.reads.get());assertEquals(1,p.writes.get())
        // Two explicit detail rechecks still see an absent receipt; no new POST.
        for(expected in listOf(4,6)){
            review();confirm()
            ui.waitUntil(6_000){p.reads.get()==expected &&
                ui.onAllNodesWithTag("comms.detail.archive").fetchSemanticsNodes().any{
                    !it.config.contains(androidx.compose.ui.semantics.SemanticsProperties.Disabled)
                }}
            assertEquals(1,p.writes.get())
            ui.onNodeWithText("Histórico preservado").assertExists()
        }
        // The same held gateway/member/thread is verify-only from both inbox actions.
        ui.onNodeWithText("Voltar").performClick()
        ui.waitUntil(6_000){ui.onAllNodesWithText("Ana").fetchSemanticsNodes().isNotEmpty()}
        ui.onNodeWithText("Arquivar").performClick()
        ui.waitUntil(6_000){p.reads.get()==8 &&
            ui.onAllNodesWithText("Arquivar").fetchSemanticsNodes().any{
                !it.config.contains(androidx.compose.ui.semantics.SemanticsProperties.Disabled)
            }}
        assertEquals(1,p.writes.get())
        ui.onNodeWithTag("comms.archive-select").performClick()
        ui.onNodeWithTag("comms.archive-choice."+thread).performClick()
        ui.onNodeWithTag("comms.archive-selected").performClick()
        ui.onNodeWithTag("comms.archive-confirm").performClick()
        ui.waitUntil(6_000){p.reads.get()==10 &&
            ui.onAllNodesWithText("0 de 1 confirmadas. Verifique a lista antes de tentar novamente.").fetchSemanticsNodes().isNotEmpty()}
        assertEquals(1,p.writes.get())
        ui.onNodeWithText("Ana").performClick()
        waitDetail()
        p.hideReceipt.set(false)
        review();confirm()
        ui.waitUntil(6_000){ui.onAllNodesWithTag("comms.detail.archive.receipt").fetchSemanticsNodes().isNotEmpty()}
        assertEquals(11,p.reads.get());assertEquals(1,p.writes.get())

        // Deliberate non-held unarchive remains the existing single DELETE.
        ui.onNodeWithText("Ver arquivadas").performClick()
        ui.waitUntil(6_000){ui.onAllNodesWithText("Desarquivar").fetchSemanticsNodes().isNotEmpty()}
        ui.onNodeWithText("Desarquivar").performClick()
        ui.waitUntil(6_000){p.deletes.get()==1 &&
            ui.onAllNodesWithText("Nenhuma conversa arquivada").fetchSemanticsNodes().isNotEmpty()}
        assertEquals(11,p.reads.get())
        ui.onNodeWithText("Voltar para conversas").performClick()
        ui.waitUntil(6_000){ui.onAllNodesWithText("Ana").fetchSemanticsNodes().isNotEmpty()}
        ui.onNodeWithText("Ana").performClick();waitDetail()

        // Make a new, explicit archive attempt ambiguous, then enter Archived
        // while the inbox row is visible but its exact personal receipt is hidden.
        p.hideReceipt.set(true)
        review();confirm()
        ui.waitUntil(6_000){p.reads.get()==13 && p.writes.get()==2 &&
            ui.onAllNodesWithText("Não foi possível confirmar o arquivamento. Verifique antes de tentar novamente.").fetchSemanticsNodes().isNotEmpty()}
        ui.onNodeWithText("Voltar").performClick()
        ui.waitUntil(6_000){ui.onAllNodesWithText("Ver arquivadas").fetchSemanticsNodes().isNotEmpty()}
        ui.onNodeWithText("Ver arquivadas").performClick()
        ui.waitUntil(6_000){ui.onAllNodesWithText("Desarquivar").fetchSemanticsNodes().isNotEmpty()}
        ui.onNodeWithText("Desarquivar").performClick()
        ui.waitUntil(6_000){p.reads.get()==14 &&
            ui.onAllNodesWithText("Não foi possível confirmar a alteração.").fetchSemanticsNodes().isNotEmpty()}
        assertEquals(1,p.deletes.get());assertEquals(2,p.writes.get())
        p.hideReceipt.set(false)
        ui.onNodeWithText("Desarquivar").performClick()
        ui.waitUntil(6_000){p.reads.get()==15 && p.deletes.get()==2 &&
            ui.onAllNodesWithText("Nenhuma conversa arquivada").fetchSemanticsNodes().isNotEmpty()}
        assertEquals(2,p.writes.get())

        // The exact receipt retired the hold before the explicit opposite action.
        // A later deliberate archive of this same thread is not stuck verify-only.
        ui.onNodeWithText("Voltar para conversas").performClick()
        ui.waitUntil(6_000){ui.onAllNodesWithText("Ana").fetchSemanticsNodes().isNotEmpty()}
        ui.onNodeWithText("Ana").performClick();waitDetail()
        p.lostResponse.set(false)
        review();confirm()
        ui.waitUntil(6_000){ui.onAllNodesWithTag("comms.detail.archive.receipt").fetchSemanticsNodes().isNotEmpty()}
        assertEquals(17,p.reads.get());assertEquals(3,p.writes.get());assertEquals(2,p.deletes.get())
        assertNoMessageDispatch(p)
    }
    @Test fun exactCurrentStatusDenialRetiresPrivateDetailWithoutArchiveWrite(){
        val p=Port();mount(p)
        review();p.statusDenied.set(true);confirm()
        ui.waitUntil(6_000){ui.onAllNodesWithText("Sem acesso. Toque para tentar novamente.").fetchSemanticsNodes().isNotEmpty()}
        ui.onNodeWithText("Histórico preservado").assertDoesNotExist()
        ui.onNodeWithTag("comms.detail.archive.receipt").assertDoesNotExist()
        assertEquals(0,p.reads.get());assertEquals(0,p.writes.get())
        assertNoMessageDispatch(p)
    }
    @Test fun backDuringHeldArchivePrecheckCannotDispatchOrPublishLateReceipt(){
        val p=Port();val hold=CountDownLatch(1);p.hold=hold
        mount(p)
        try{
            review();confirm();ui.waitUntil(6_000){p.entered.get()}
            ui.onNodeWithText("Voltar").performClick()
            ui.onNodeWithText("Conversas").assertExists()
            hold.countDown();ui.waitUntil(6_000){p.returned.get()};ui.waitForIdle()
            ui.onNodeWithTag("comms.detail.archive.receipt").assertDoesNotExist()
            assertEquals(1,p.reads.get());assertEquals(0,p.writes.get())
            assertNoMessageDispatch(p)
        }finally{hold.countDown()}
    }
    @Test fun replacementSessionForSameOwnerDropsLateArchiveAndKeepsCurrentDetail(){
        val old=Port();val hold=CountDownLatch(1);old.hold=hold
        val replacement=Port();val active=mutableStateOf(old.gateway())
        ui.setContent{CommsScreen(active.value,conversation=thread)}
        try{
            waitDetail();review();confirm();ui.waitUntil(6_000){old.entered.get()}
            ui.runOnIdle{active.value=replacement.gateway()}
            ui.waitUntil(6_000){replacement.calls.contains("GET /rest/v1/matches")}
            waitDetail()
            hold.countDown();ui.waitUntil(6_000){old.returned.get()};ui.waitForIdle()
            ui.onNodeWithText("Histórico preservado").assertExists()
            ui.onNodeWithTag("comms.detail.archive.receipt").assertDoesNotExist()
            assertEquals(1,old.reads.get());assertEquals(0,old.writes.get())
            assertEquals(0,replacement.reads.get());assertEquals(0,replacement.writes.get())
            assertNoMessageDispatch(old);assertNoMessageDispatch(replacement)
        }finally{hold.countDown()}
    }
}
