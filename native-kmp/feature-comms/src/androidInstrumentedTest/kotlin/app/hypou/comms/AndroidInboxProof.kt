package app.hypou.comms

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.URL
import java.net.ProtocolException
import java.net.URLDecoder
import java.security.cert.Certificate
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.HttpsURLConnection

/** Real Compose screen, navigation and Android gateway adapter; deterministic local responses. */
@RunWith(AndroidJUnit4::class)
class AndroidInboxProof {
    @get:Rule val ui=createComposeRule()
    private val me="00000000-0000-4000-8000-000000000001"
    private val peer="00000000-0000-4000-8000-000000000002"
    private val thread="00000000-0000-4000-8000-000000000003"
    private val message="00000000-0000-4000-8000-000000000004"
    private val stamp="2026-12-29T05:10:00.000001+00:00"
    private val match="00000000-0000-4000-8000-000000000005"
    private class Local(url:URL,val reply:(Local)->Pair<Int,String>):HttpsURLConnection(url) {
        val sent=ByteArrayOutputStream()
        private val response by lazy { reply(this) }
        // Android's concrete HTTPS client supports PATCH, unlike the abstract
        // HttpURLConnection setter inherited by this in-memory fixture.
        override fun setRequestMethod(value:String) {
            if(value=="PATCH") {
                if(connected)throw ProtocolException("Already connected")
                method=value
            } else super.setRequestMethod(value)
        }
        override fun getResponseCode()=response.first
        override fun getInputStream()=ByteArrayInputStream(response.second.toByteArray())
        override fun getOutputStream()=sent
        override fun disconnect() {}
        override fun connect() {}
        override fun usingProxy()=false
        override fun getCipherSuite()="fixture"
        override fun getPeerPrincipal():java.security.Principal?=null
        override fun getLocalCertificates():Array<Certificate>?=null
        override fun getServerCertificates():Array<Certificate> = emptyArray()
    }
    private fun gateway(reply:(Local)->Pair<Int,String>)=
        AndroidCommsGateway("https://fixture.example.invalid","test",me,{ChatIdentity(me,"fixture")},{_,_->CommsSubscription{}},{url->Local(url,reply)})
    private fun waitText(t:String) = ui.waitUntil(6_000){ui.onAllNodesWithText(t).fetchSemanticsNodes().isNotEmpty()}

    @Test fun privateInboxPreviewReadAndRevocation() {
        val reads=AtomicInteger();val inbox=AtomicInteger()
        val photo=JSONObject().put("id",message).put("conversation_id",thread).put("sender_id",peer)
            .put("created_at",stamp).put("message_type","image").put("content","private placeholder")
        val entry=JSONObject().put("id",thread).put("last_message_at",stamp).put("unread_count",1)
            .put("other_user",JSONObject().put("display_name","Pessoa do teste")).put("last_message",photo)
        val service=gateway { c ->
            when(c.url.path){
                "/rest/v1/rpc/conversation_page" -> if(inbox.incrementAndGet()==1)200 to JSONArray().put(entry).toString() else 403 to ""
                "/rest/v1/conversations" -> 200 to """[{"id":"$thread","match_id":"$match"}]"""
                "/rest/v1/matches" -> 200 to """[{"id":"$match","user_a_id":"$me","user_b_id":"$peer","status":"accepted"}]"""
                "/rest/v1/profiles" -> 200 to JSONArray().put(JSONObject().put("user_id",me).put("chat_terms_accepted_at",stamp)).toString()
                "/rest/v1/messages" -> if(c.requestMethod=="PATCH"){
                    val query=c.url.query.split('&').associate { component ->
                        val fields=component.split('=',limit=2)
                        URLDecoder.decode(fields[0],"UTF-8") to URLDecoder.decode(fields[1],"UTF-8")
                    }
                    assertEquals(mapOf("conversation_id" to "eq.$thread","sender_id" to "neq.$me","read_at" to "is.null"),query)
                    assertEquals("Bearer fixture",c.getRequestProperty("Authorization"))
                    assertEquals("application/json",c.getRequestProperty("Content-Type"))
                    val body=JSONObject(c.sent.toString("UTF-8"))
                    assertEquals(setOf("read_at"),body.keys().asSequence().toSet())
                    assertTrue(ChatConsentTime.valid(body.getString("read_at")))
                    reads.incrementAndGet();204 to ""
                } else {
                    assertEquals("GET",c.requestMethod)
                    200 to JSONArray().put(photo).toString()
                }
                else -> error("unexpected route")
            }
        }
        ui.setContent { CommsScreen(service) }
        waitText("Foto")
        ui.onNodeWithText("1 não lida").assertExists()
        ui.onNodeWithText("private placeholder").assertDoesNotExist()
        ui.onNodeWithText("Pessoa do teste").performClick()
        ui.waitUntil(6_000){reads.get()==1}
        ui.onNodeWithText("Voltar").performClick();waitText("Sem acesso. Toque para tentar novamente.")
        ui.onNodeWithText("Pessoa do teste").assertDoesNotExist()
        ui.onNodeWithText("Foto").assertDoesNotExist()
        ui.onNodeWithText("Comece uma conversa por uma troca").assertDoesNotExist()
        assertEquals(1,reads.get())
    }

    @Test fun lateReadCannotClearDenialAndRealtimeRecoversAfterManualRetry() {
        // AndroidChatRealtime delivers invalidations from OkHttp's reader worker,
        // not from Compose's Main-thread runOnIdle block. The JUnit instrumentation
        // thread is our synthetic callback origin; fail if that is ever Main.
        fun requireOffMain(){assertFalse(android.os.Looper.myLooper()===android.os.Looper.getMainLooper())}
        requireOffMain()
        HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.INBOX_LATE_START)
        val oldReceipt=kotlinx.coroutines.CompletableDeferred<Unit>()
        val started=java.util.concurrent.atomic.AtomicBoolean(false)
        val completed=java.util.concurrent.atomic.AtomicBoolean(false)
        val calls=AtomicInteger()
        val nonMainRead=java.util.concurrent.atomic.AtomicBoolean(false)
        val capturedObsolete=java.util.concurrent.atomic.AtomicReference<(() -> Unit)?>(null)
        val obsoleteSubscriptionRetired=java.util.concurrent.atomic.AtomicBoolean(false)
        val signals=java.util.concurrent.CopyOnWriteArrayList<()->Unit>()
        HypouCommsCrashDiagnostic.preMountBoundary(HypouCommsCrashDiagnostic.PreMountBoundary.ALLOCATED)
        val baseline=CommsFixture()
        HypouCommsCrashDiagnostic.preMountBoundary(HypouCommsCrashDiagnostic.PreMountBoundary.BASELINE_READY)
        val svc=object:CommsGateway by baseline, CommsReadDenialDiagnostic {
            override fun readDenialCaught(){
                HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.INBOX_LATE_DENIAL_CAUGHT)
            }
            override suspend fun acceptedTerms()=true
            override suspend fun messages(thread:String,before:ChatPageKey?):List<CommsMessage> {
                if(android.os.Looper.myLooper()!==android.os.Looper.getMainLooper())nonMainRead.set(true)
                val n=calls.incrementAndGet()
                if(n==2){
                    HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.INBOX_LATE_SECOND_READ_DENIAL)
                    val denial=ChatReadDenied()
                    HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.INBOX_LATE_DENIAL_CONSTRUCTED)
                    throw denial
                }
                return listOf(CommsMessage(message,thread,peer,stamp,"Mensagem $n","text",false,null))
            }
            override suspend fun read(thread:String){
                if(started.compareAndSet(false,true)){
                    oldReceipt.await();completed.set(true)
                }
            }
            override fun subscribe(thread:String,invalidated:()->Unit):CommsSubscription {
                signals.add(invalidated);return CommsSubscription {
                    val observe=capturedObsolete.get()===invalidated && calls.get()==2 &&
                        signals.any{it===invalidated} && obsoleteSubscriptionRetired.compareAndSet(false,true)
                    if(observe)HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.INBOX_LATE_FIRST_SUB_CANCEL_ENTER)
                    val removed=signals.remove(invalidated)
                    if(observe && removed && signals.none{it===invalidated})HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.INBOX_LATE_FIRST_SUB_CANCEL_EXIT)
                }
            }
        }
        HypouCommsCrashDiagnostic.preMountBoundary(HypouCommsCrashDiagnostic.PreMountBoundary.SERVICE_READY)
        if(HypouCommsCrashDiagnostic.typedDifferentialEnabled()){
            val typed=object:CommsGateway by svc, CommsReadDenialDiagnostic by svc, AndroidDiagnosticMessageSource, AndroidDiagnosticDenialProbe {
                override fun denialPhase(stage:AndroidDiagnosticDenialStage){
                    HypouCommsCrashDiagnostic.phase(when(stage){
                        AndroidDiagnosticDenialStage.CALLER_ENTRY->HypouCommsCrashDiagnostic.Phase.INBOX_LATE_DENY_CALLER_ENTRY
                        AndroidDiagnosticDenialStage.REDUCER_ENTRY->HypouCommsCrashDiagnostic.Phase.INBOX_LATE_DENY_REDUCER_ENTRY
                        AndroidDiagnosticDenialStage.REDUCER_RETIRED->HypouCommsCrashDiagnostic.Phase.INBOX_LATE_DENY_REDUCER_RETIRED
                        AndroidDiagnosticDenialStage.UI_ENTRY->HypouCommsCrashDiagnostic.Phase.INBOX_LATE_DENY_UI_ENTRY
                        AndroidDiagnosticDenialStage.UI_CLEARED->HypouCommsCrashDiagnostic.Phase.INBOX_LATE_DENY_UI_CLEARED
                        AndroidDiagnosticDenialStage.ATTACHMENT_RETIRED->HypouCommsCrashDiagnostic.Phase.INBOX_LATE_DENY_ATTACHMENT_RETIRED
                        AndroidDiagnosticDenialStage.GUARD_INVALIDATED->HypouCommsCrashDiagnostic.Phase.INBOX_LATE_DENY_GUARD_INVALIDATED
                        AndroidDiagnosticDenialStage.EPOCH_ADVANCED->HypouCommsCrashDiagnostic.Phase.INBOX_LATE_DENY_EPOCH_ADVANCED
                        AndroidDiagnosticDenialStage.SYNC_ENTRY->HypouCommsCrashDiagnostic.Phase.INBOX_LATE_DENY_SYNC_ENTRY
                        AndroidDiagnosticDenialStage.SYNC_RETURN->HypouCommsCrashDiagnostic.Phase.INBOX_LATE_DENY_SYNC_RETURN
                        AndroidDiagnosticDenialStage.NOTICE_SET->HypouCommsCrashDiagnostic.Phase.INBOX_LATE_DENY_NOTICE_SET
                        AndroidDiagnosticDenialStage.RETURN->HypouCommsCrashDiagnostic.Phase.INBOX_LATE_DENY_RETURN
                    })
                }
                override suspend fun messagesOutcome(thread:String,before:ChatPageKey?):AndroidDiagnosticReadOutcome<List<CommsMessage>> {
                    if(android.os.Looper.myLooper()!==android.os.Looper.getMainLooper())nonMainRead.set(true)
                    val n=calls.incrementAndGet()
                    if(n==2){
                        HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.INBOX_LATE_SECOND_READ_DENIAL)
                        HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.INBOX_LATE_TYPED_DENIAL_RETURNED)
                        return AndroidDiagnosticReadOutcome.Denied
                    }
                    return AndroidDiagnosticReadOutcome.Allowed(listOf(CommsMessage(message,thread,peer,stamp,"Mensagem $n","text",false,null)))
                }
            }
            HypouCommsCrashDiagnostic.preMountBoundary(HypouCommsCrashDiagnostic.PreMountBoundary.TYPED_READY)
            HypouCommsCrashDiagnostic.preMountBoundary(HypouCommsCrashDiagnostic.PreMountBoundary.TYPED_MOUNT_ENTER)
            ui.setContent { HypouCommsCrashDiagnostic.preMountBoundary(HypouCommsCrashDiagnostic.PreMountBoundary.TYPED_BODY_ENTER); CommsScreen(typed,conversation=thread) }
        }else{
            HypouCommsCrashDiagnostic.preMountBoundary(HypouCommsCrashDiagnostic.PreMountBoundary.LEGACY_MOUNT_ENTER)
            ui.setContent { HypouCommsCrashDiagnostic.preMountBoundary(HypouCommsCrashDiagnostic.PreMountBoundary.LEGACY_BODY_ENTER); CommsScreen(svc,conversation=thread) }
        }
        HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.INBOX_LATE_MOUNTED)
        waitText("Mensagem 1")
        assertFalse(nonMainRead.get())
        HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.INBOX_LATE_INITIAL_VISIBLE)
        ui.waitUntil(6_000){started.get() && signals.size==1}
        HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.INBOX_LATE_READ_PENDING)
        val obsolete=signals.single()
        HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.INBOX_LATE_OBSOLETE_SIGNAL)
        ui.waitForIdle();requireOffMain()
        HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.INBOX_LATE_OBSOLETE_CALL_ENTER)
        capturedObsolete.set(obsolete)
        obsolete()
        HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.INBOX_LATE_OBSOLETE_CALL_RETURNED)
        HypouCommsCrashDiagnostic.beginAssertionSite(HypouCommsCrashDiagnostic.AssertionSite.DENIAL_WAIT)
        waitText("Sem acesso. Toque para tentar novamente.")
        HypouCommsCrashDiagnostic.endAssertionSite(HypouCommsCrashDiagnostic.AssertionSite.DENIAL_WAIT)
        HypouCommsCrashDiagnostic.beginAssertionSite(HypouCommsCrashDiagnostic.AssertionSite.DENIAL_MAIN_THREAD)
        assertFalse(nonMainRead.get())
        HypouCommsCrashDiagnostic.endAssertionSite(HypouCommsCrashDiagnostic.AssertionSite.DENIAL_MAIN_THREAD)
        HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.INBOX_LATE_DENIAL_VISIBLE)
        HypouCommsCrashDiagnostic.beginAssertionSite(HypouCommsCrashDiagnostic.AssertionSite.RETIRE_WAIT)
        ui.waitUntil(6_000){signals.isEmpty()}
        HypouCommsCrashDiagnostic.endAssertionSite(HypouCommsCrashDiagnostic.AssertionSite.RETIRE_WAIT)
        HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.INBOX_LATE_SUB_RETIRED)
        HypouCommsCrashDiagnostic.beginAssertionSite(HypouCommsCrashDiagnostic.AssertionSite.RECEIPT_RELEASE)
        ui.runOnIdle { oldReceipt.complete(Unit) }
        HypouCommsCrashDiagnostic.endAssertionSite(HypouCommsCrashDiagnostic.AssertionSite.RECEIPT_RELEASE)
        HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.INBOX_LATE_RECEIPT_RELEASED)
        HypouCommsCrashDiagnostic.beginAssertionSite(HypouCommsCrashDiagnostic.AssertionSite.RECEIPT_WAIT)
        ui.waitUntil(6_000){completed.get()}
        HypouCommsCrashDiagnostic.endAssertionSite(HypouCommsCrashDiagnostic.AssertionSite.RECEIPT_WAIT)
        HypouCommsCrashDiagnostic.beginAssertionSite(HypouCommsCrashDiagnostic.AssertionSite.RECEIPT_IDLE)
        ui.waitForIdle()
        HypouCommsCrashDiagnostic.endAssertionSite(HypouCommsCrashDiagnostic.AssertionSite.RECEIPT_IDLE)
        HypouCommsCrashDiagnostic.beginAssertionSite(HypouCommsCrashDiagnostic.AssertionSite.RECEIPT_DENIAL_VISIBLE)
        ui.onNodeWithText("Sem acesso. Toque para tentar novamente.").assertExists()
        HypouCommsCrashDiagnostic.endAssertionSite(HypouCommsCrashDiagnostic.AssertionSite.RECEIPT_DENIAL_VISIBLE)
        HypouCommsCrashDiagnostic.beginAssertionSite(HypouCommsCrashDiagnostic.AssertionSite.RECEIPT_OLD_ABSENT)
        ui.onNodeWithText("Mensagem 1").assertDoesNotExist()
        HypouCommsCrashDiagnostic.endAssertionSite(HypouCommsCrashDiagnostic.AssertionSite.RECEIPT_OLD_ABSENT)
        HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.INBOX_LATE_RECEIPT_IGNORED)
        HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.INBOX_LATE_MANUAL_RETRY)
        HypouCommsCrashDiagnostic.beginAssertionSite(HypouCommsCrashDiagnostic.AssertionSite.RETRY_CLICK)
        ui.onNodeWithText("Sem acesso. Toque para tentar novamente.").performClick()
        HypouCommsCrashDiagnostic.endAssertionSite(HypouCommsCrashDiagnostic.AssertionSite.RETRY_CLICK)
        HypouCommsCrashDiagnostic.beginAssertionSite(HypouCommsCrashDiagnostic.AssertionSite.RETRY_VISIBLE)
        waitText("Mensagem 3")
        HypouCommsCrashDiagnostic.endAssertionSite(HypouCommsCrashDiagnostic.AssertionSite.RETRY_VISIBLE)
        HypouCommsCrashDiagnostic.beginAssertionSite(HypouCommsCrashDiagnostic.AssertionSite.RETRY_SUBSCRIPTION)
        ui.waitUntil(6_000){signals.size==1}
        HypouCommsCrashDiagnostic.endAssertionSite(HypouCommsCrashDiagnostic.AssertionSite.RETRY_SUBSCRIPTION)
        HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.INBOX_LATE_REOPENED)
        HypouCommsCrashDiagnostic.beginAssertionSite(HypouCommsCrashDiagnostic.AssertionSite.OBSOLETE_IGNORED)
        ui.waitForIdle();requireOffMain();obsolete();ui.waitForIdle();assertEquals(3,calls.get())
        HypouCommsCrashDiagnostic.endAssertionSite(HypouCommsCrashDiagnostic.AssertionSite.OBSOLETE_IGNORED)
        HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.INBOX_LATE_OBSOLETE_IGNORED)
        HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.INBOX_LATE_CURRENT_SIGNAL)
        HypouCommsCrashDiagnostic.beginAssertionSite(HypouCommsCrashDiagnostic.AssertionSite.CURRENT_SIGNAL)
        ui.waitForIdle();requireOffMain();signals.single()();waitText("Mensagem 4")
        HypouCommsCrashDiagnostic.endAssertionSite(HypouCommsCrashDiagnostic.AssertionSite.CURRENT_SIGNAL)
        // Observe the final rendered receipt, not only the coroutine response.
        HypouCommsCrashDiagnostic.beginAssertionSite(HypouCommsCrashDiagnostic.AssertionSite.FINAL_IDLE)
        ui.waitForIdle()
        HypouCommsCrashDiagnostic.endAssertionSite(HypouCommsCrashDiagnostic.AssertionSite.FINAL_IDLE)
        HypouCommsCrashDiagnostic.beginAssertionSite(HypouCommsCrashDiagnostic.AssertionSite.FINAL_VISIBLE)
        ui.onNodeWithText("Mensagem 4").assertIsDisplayed()
        HypouCommsCrashDiagnostic.endAssertionSite(HypouCommsCrashDiagnostic.AssertionSite.FINAL_VISIBLE)
        HypouCommsCrashDiagnostic.beginAssertionSite(HypouCommsCrashDiagnostic.AssertionSite.FINAL_DENIAL_ABSENT)
        ui.onNodeWithText("Sem acesso. Toque para tentar novamente.").assertDoesNotExist()
        HypouCommsCrashDiagnostic.endAssertionSite(HypouCommsCrashDiagnostic.AssertionSite.FINAL_DENIAL_ABSENT)
        HypouCommsCrashDiagnostic.beginAssertionSite(HypouCommsCrashDiagnostic.AssertionSite.FINAL_COUNTS)
        assertEquals(4,calls.get());assertEquals(1,signals.size);assertFalse(nonMainRead.get())
        HypouCommsCrashDiagnostic.endAssertionSite(HypouCommsCrashDiagnostic.AssertionSite.FINAL_COUNTS)
        HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.INBOX_LATE_FINAL_VISIBLE)
    }

    @Test fun consentRequiresCorrectOwnerAndValidTimestamp()=runBlocking {
        val bad=gateway { 200 to """[{"user_id":"$peer","chat_terms_accepted_at":"$stamp"}]""" }
        assertTrue(runCatching{bad.acceptedTerms()}.isFailure)
        val malformed=gateway { 200 to """[{"user_id":"$me","chat_terms_accepted_at":"2026-02-30T11:11:11Z"}]""" }
        assertFalse(malformed.acceptedTerms())
        val valid=gateway { 200 to """[{"user_id":"$me","chat_terms_accepted_at":"$stamp"}]""" }
        assertTrue(valid.acceptedTerms())
    }
}
