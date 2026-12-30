package app.hypou.comms

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.URL
import java.security.cert.Certificate
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.ssl.HttpsURLConnection

/** Actual Compose route, exact local pending receipt and in-memory gateway only. */
@RunWith(AndroidJUnit4::class)
class AndroidChatTextRecoveryProof {
    @get:Rule val ui=createComposeRule()
    private val owner="00000000-0000-4000-8000-000000000001"
    private val thread="00000000-0000-4000-8000-000000000002"
    private val request="00000000-0000-4000-8000-000000000003"
    private val session="00000000-0000-4000-8000-000000000004"
    private val row="00000000-0000-4000-8000-000000000005"
    private val origin="https://fixture.example.invalid"
    private val match="00000000-0000-4000-8000-000000000006"
    private val peer="00000000-0000-4000-8000-000000000007"
    private val p=PendingSend(owner,thread,request,"Texto aguardando")
    private class Local(url:URL,val answer:(Local)->Pair<Int,String>):HttpsURLConnection(url){
        val sent=ByteArrayOutputStream()
        private val response by lazy{answer(this)}
        // The fake inherits java.net.HttpURLConnection's legacy method list.
        // Real Android gateway PATCH must still reach the exact read-marker fixture.
        override fun setRequestMethod(value:String){
            when(value){
                "GET","POST"->super.setRequestMethod(value)
                "PATCH"->{
                    if(connected)throw java.net.ProtocolException("Already connected")
                    method=value
                }
                else->throw java.net.ProtocolException("Unexpected fixture HTTP method")
            }
        }
        override fun getResponseCode()=response.first
        override fun getInputStream()=ByteArrayInputStream(response.second.toByteArray())
        override fun getOutputStream()=sent
        override fun disconnect(){}
        override fun connect(){}
        override fun usingProxy()=false
        override fun getCipherSuite()="fixture"
        override fun getLocalCertificates():Array<Certificate>?=null
        override fun getServerCertificates():Array<Certificate> = emptyArray()
    }
    @Test fun restoredAttemptIsVerifiedButNeverSentUntilExplicitRetry(){
        val writes=CopyOnWriteArrayList<String>();val reads=CopyOnWriteArrayList<String>()
        val confirmed=AtomicBoolean(false)
        val status=java.util.concurrent.atomic.AtomicReference("cancelled")
        val memory=java.util.concurrent.atomic.AtomicReference<String?>()
        fun checkpoint()=AndroidChatTextCheckpoint(AndroidChatTextJournal(memory::get,memory::set),origin,owner,{it},{session})
        runBlocking{assertTrue(checkpoint().retain(p){true})}
        val current=checkpoint()
        val g=AndroidCommsGateway(origin,"fixture-public",owner,{ChatIdentity(owner,session)},{_,_->CommsSubscription{}},
            {url->Local(url){c->
                when(url.path){
                    "/rest/v1/rpc/conversation_page"->200 to "[]"
                    "/rest/v1/conversations"->200 to """[{"id":"$thread","match_id":"$match"}]"""
                    "/rest/v1/matches"->200 to """[{"id":"$match","user_a_id":"$owner","user_b_id":"$peer","status":"${status.get()}"}]"""
                    "/rest/v1/profiles"->200 to """[{"user_id":"$owner","chat_terms_accepted_at":"2026-12-29T11:00:00Z"}]"""
                    "/rest/v1/messages"->{
                        if(c.requestMethod=="PATCH")204 to ""
                        else if(url.query?.contains("request_id=eq.")==true){
                            reads.add("exact")
                            200 to if(confirmed.get())"""[{"id":"$row","conversation_id":"$thread","sender_id":"$owner","request_id":"$request","message_type":"text","content":"${p.content}","created_at":"2026-12-29T12:00:00Z","deleted_at":null}]""" else "[]"
                        }else 200 to "[]"
                    }
                    "/rest/v1/rpc/send_message"->{
                        val body=org.json.JSONObject(c.sent.toString("UTF-8"))
                        check(body.getString("p_content")==p.content && body.getString("p_conversation_id")==thread)
                        writes.add(body.getString("p_request_id"));confirmed.set(true)
                        200 to "{}"
                    }
                    else->500 to "unexpected"
                }
            }})
        ui.setContent{CommsScreen(g,conversation=thread,textCheckpoint=current)}
        ui.waitUntil(5_000){ui.onAllNodesWithText("Texto aguardando").fetchSemanticsNodes().isNotEmpty()}
        assertTrue(reads.isNotEmpty());assertTrue(writes.isEmpty())
        // Closed status never discards the local attempt or permits retry; only read verification.
        ui.waitUntil(5_000){ui.onAllNodesWithText("Verificar mensagem").fetchSemanticsNodes().isNotEmpty()}
        ui.onNodeWithText("Tentar novamente").assertDoesNotExist()
        ui.onNodeWithText("Verificar mensagem").performClick()
        ui.waitUntil(5_000){reads.size>=2 &&
            ui.onAllNodesWithText("Verificar mensagem").fetchSemanticsNodes().any{
                !it.config.contains(androidx.compose.ui.semantics.SemanticsProperties.Disabled)}}
        assertTrue(writes.isEmpty());assertNotNull(memory.get())
        status.set("accepted")
        ui.onNodeWithTag("comms.authority.refresh").performClick()
        ui.waitUntil(5_000){ui.onAllNodesWithText("Tentar novamente").fetchSemanticsNodes().any{
            !it.config.contains(androidx.compose.ui.semantics.SemanticsProperties.Disabled)}}
        ui.onNodeWithText("Tentar novamente").performClick()
        ui.waitUntil(5_000){writes.size==1 && memory.get()==null}
        assertEquals(listOf(request),writes)
    }
    @Test fun authoritativeDeniedReadBeforeRecoveryLoadRetiresPersistedAttempt(){
        val memory=java.util.concurrent.atomic.AtomicReference<String?>()
        fun checkpoint()=AndroidChatTextCheckpoint(AndroidChatTextJournal(memory::get,memory::set),origin,owner,{it},{session})
        runBlocking{assertTrue(checkpoint().retain(p){true})}
        val requests=CopyOnWriteArrayList<String>()
        val g=AndroidCommsGateway(origin,"fixture-public",owner,{ChatIdentity(owner,session)},{_,_->CommsSubscription{}},
            {url->Local(url){c->
                requests.add(c.requestMethod+" "+url.path)
                if(url.path=="/rest/v1/rpc/conversation_page")200 to "[]" else 403 to "{}"
            }})
        ui.setContent{CommsScreen(g,conversation=thread,textCheckpoint=checkpoint())}
        ui.waitUntil(5_000){memory.get()==null &&
            ui.onAllNodesWithText("Sem acesso. Toque para tentar novamente.").fetchSemanticsNodes().isNotEmpty()}
        assertTrue(requests.contains("GET /rest/v1/profiles"))
        assertFalse(requests.contains("POST /rest/v1/rpc/send_message"))
        ui.onNodeWithText(p.content).assertDoesNotExist()
        runBlocking{assertNull(checkpoint().load(thread){true})}
    }

    @Test fun exactCurrentStatusDenialRetiresAttemptWithoutDispatch(){
        val memory=java.util.concurrent.atomic.AtomicReference<String?>()
        fun checkpoint()=AndroidChatTextCheckpoint(AndroidChatTextJournal(memory::get,memory::set),origin,owner,{it},{session})
        runBlocking{assertTrue(checkpoint().retain(p){true})}
        val calls=CopyOnWriteArrayList<String>()
        val g=AndroidCommsGateway(origin,"fixture-public",owner,{ChatIdentity(owner,session)},{_,_->CommsSubscription{}},
            {url->Local(url){c->
                calls.add(c.requestMethod+" "+url.path)
                when(url.path){
                    "/rest/v1/rpc/conversation_page"->200 to "[]"
                    "/rest/v1/profiles"->200 to """[{"user_id":"$owner","chat_terms_accepted_at":"2026-12-29T11:00:00Z"}]"""
                    "/rest/v1/messages"->200 to "[]"
                    "/rest/v1/conversations"->200 to """[{"id":"$thread","match_id":"$match"}]"""
                    "/rest/v1/matches"->403 to ""
                    else->error("No mutation after authoritative denial")
                }
            }})
        ui.setContent{CommsScreen(g,conversation=thread,textCheckpoint=checkpoint())}
        ui.waitUntil(5_000){memory.get()==null &&
            ui.onAllNodesWithText("Sem acesso. Toque para tentar novamente.").fetchSemanticsNodes().isNotEmpty()}
        assertTrue(calls.contains("GET /rest/v1/conversations"))
        assertTrue(calls.contains("GET /rest/v1/matches"))
        // Authority is evaluated before committing the message page: no
        // read receipt, message mutation, attachment or implicit replay.
        assertFalse(calls.contains("PATCH /rest/v1/messages"))
        assertFalse(calls.any{it.contains("/rpc/send_message") || it.contains("/storage/")})
        ui.onNodeWithText(p.content).assertDoesNotExist()
        runBlocking{assertNull(checkpoint().load(thread){true})}
    }

}
