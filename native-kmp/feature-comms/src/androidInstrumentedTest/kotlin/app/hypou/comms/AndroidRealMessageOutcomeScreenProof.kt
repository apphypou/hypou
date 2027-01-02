package app.hypou.comms

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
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
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import javax.net.ssl.HttpsURLConnection

/** Held isolated Compose proof of real gateway result provenance. All HTTP
 * responses are injected in memory; no provider, account, device data or send. */
@RunWith(AndroidJUnit4::class)
class AndroidRealMessageOutcomeScreenProof {
    @get:Rule val ui=createComposeRule()
    private val owner="00000000-0000-4000-8000-000000000001"
    private val thread="00000000-0000-4000-8000-000000000002"
    private val request="00000000-0000-4000-8000-000000000003"
    private val session="00000000-0000-4000-8000-000000000004"
    private val match="00000000-0000-4000-8000-000000000005"
    private val peer="00000000-0000-4000-8000-000000000006"
    private val origin="https://fixture.example.invalid"
    private val pending=PendingSend(owner,thread,request,"Texto sintético pendente")
    private val denial="Sem acesso. Toque para tentar novamente."
    private val transient="Não foi possível atualizar. Tente novamente."
    private enum class Mode { HTTP401, HTTP403, INJECTED, CANCELED, ROTATED_BEARER, BLOCKED_ROUTE, BLOCKED_HEAD, EMPTY }

    private class Local(url:URL,private val expectedToken:String,
        private val answer:(Local)->Pair<Int,String>,private val closed:(Local)->Unit):HttpsURLConnection(url){
        val sent=ByteArrayOutputStream()
        private var exactAuth=false
        private var exactKey=false
        override fun setRequestProperty(key:String,value:String){
            if(key=="Authorization")exactAuth=value=="Bearer "+expectedToken
            if(key=="apikey")exactKey=value=="fixture-public"
            super.setRequestProperty(key,value)
        }
        private val response by lazy{
            check(!instanceFollowRedirects && exactAuth && exactKey)
            answer(this)
        }
        override fun setRequestMethod(value:String){
            when(value){
                "GET","POST"->super.setRequestMethod(value)
                "PATCH"->{if(connected)throw ProtocolException("Already connected");method=value}
                else->throw ProtocolException("Unexpected fixture HTTP method")
            }
        }
        override fun getResponseCode()=response.first
        override fun getInputStream()=ByteArrayInputStream(response.second.toByteArray(Charsets.UTF_8))
        override fun getOutputStream()=sent
        override fun disconnect(){closed(this)}
        override fun connect(){}
        override fun usingProxy()=false
        override fun getCipherSuite()="fixture"
        override fun getLocalCertificates():Array<Certificate>?=null
        override fun getServerCertificates():Array<Certificate> = emptyArray()
    }

    private fun query(url:URL):Map<String,String>{
        val values=linkedMapOf<String,String>()
        for(item in url.query.orEmpty().split('&').filter{it.isNotEmpty()}){
            val pair=item.split('=',limit=2)
            require(pair.size==2)
            val key=URLDecoder.decode(pair[0],"UTF-8")
            require(!values.containsKey(key))
            values[key]=URLDecoder.decode(pair[1],"UTF-8")
        }
        return values
    }

    private inner class Rig(private val mode:Mode) {
        val memory=AtomicReference<String?>()
        val bearer=AtomicReference("fixture-bearer")
        val requests=CopyOnWriteArrayList<String>()
        val callbacks=CopyOnWriteArrayList<()->Unit>()
        val primaryReads=AtomicInteger()
        val closedPrimary=AtomicInteger()
        val entered=CountDownLatch(1)
        val release=CountDownLatch(1)
        fun checkpoint()=AndroidChatTextCheckpoint(AndroidChatTextJournal(memory::get,memory::set),
            origin,owner,{token->if(token in setOf("fixture-bearer","fixture-renewed"))session else null},{session})
        init {runBlocking{assertTrue(checkpoint().retain(pending){true})}}
        val gateway=AndroidCommsGateway(origin,"fixture-public",owner,{ChatIdentity(owner,bearer.get())},
            {id,invalidated->
                check(id==thread);callbacks.add(invalidated)
                CommsSubscription{callbacks.remove(invalidated)}
            },{url->
                Local(url,bearer.get(),{c->respond(url,c)},{c->
                    if(url.path=="/rest/v1/messages" && c.requestMethod=="GET" && !query(url).containsKey("request_id"))
                        closedPrimary.incrementAndGet()
                })
            })
        private fun respond(url:URL,c:Local):Pair<Int,String>{
            requests.add(c.requestMethod+" "+url.path)
            val q=query(url)
            return when(url.path){
                "/rest/v1/rpc/conversation_page"->{check(c.requestMethod=="POST");200 to "[]"}
                "/rest/v1/profiles"->{check(c.requestMethod=="GET" && q["user_id"]=="eq."+owner)
                    200 to """[{"user_id":"$owner","chat_terms_accepted_at":"2026-12-29T11:00:00Z"}]"""}
                "/rest/v1/conversations"->{check(c.requestMethod=="GET" && q["id"]=="eq."+thread)
                    200 to """[{"id":"$thread","match_id":"$match"}]"""}
                "/rest/v1/matches"->{check(c.requestMethod=="GET" && q["id"]=="eq."+match)
                    200 to """[{"id":"$match","user_a_id":"$owner","user_b_id":"$peer","status":"accepted"}]"""}
                "/rest/v1/messages"->{
                    check(q["conversation_id"]=="eq."+thread)
                    when{
                        c.requestMethod=="PATCH"->{check(q["sender_id"]=="neq."+owner && q["read_at"]=="is.null")
                            check(org.json.JSONObject(c.sent.toString("UTF-8")).has("read_at"))
                            204 to ""}
                        c.requestMethod=="GET" && q.containsKey("request_id")->{
                            check(q["request_id"]=="eq."+request && q["sender_id"]=="eq."+owner && q["limit"]=="2")
                            200 to "[]"}
                        c.requestMethod=="GET"->{
                            check(q["order"]=="created_at.desc,id.desc" && q["limit"]=="50" && q["select"]=="id,conversation_id,sender_id,created_at,content,message_type,deleted_at,request_id,media_url,read_at")
                            val n=primaryReads.incrementAndGet()
                            when(mode){
                                Mode.HTTP401->401 to "{}"
                                Mode.HTTP403->403 to "{}"
                                Mode.INJECTED->throw ChatReadDenied()
                                Mode.CANCELED->throw CancellationException("fixture canceled")
                                Mode.ROTATED_BEARER->{bearer.set("fixture-renewed");403 to "{}"}
                                Mode.BLOCKED_ROUTE->{check(n==1);entered.countDown();check(release.await(10,TimeUnit.SECONDS));403 to "{}"}
                                Mode.BLOCKED_HEAD->if(n==1){
                                    HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.TYPED_HEAD_OLD_IO_ENTERED)
                                    entered.countDown();check(release.await(10,TimeUnit.SECONDS))
                                    HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.TYPED_HEAD_OLD_IO_RELEASED)
                                    403 to "{}"
                                }else{check(n==2);HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.TYPED_HEAD_NEW_IO_ALLOWED);200 to "[]"}
                                Mode.EMPTY->200 to "[]"
                            }
                        }
                        else->error("Unexpected message request")
                    }
                }
                else->error("Unexpected fixture operation")
            }
        }
        fun assertRetained(){
            assertNotNull(memory.get())
            runBlocking{assertEquals(pending,checkpoint().load(thread){true})}
        }
        fun assertErased(){
            assertNull(memory.get())
            runBlocking{assertNull(checkpoint().load(thread){true})}
        }
        fun noDispatch(){
            assertFalse(requests.any{it=="POST /rest/v1/rpc/send_message"})
            assertFalse(requests.any{it.startsWith("DELETE ")})
        }
        fun noStatusOrReceipt(){
            noDispatch()
            assertFalse(requests.contains("GET /rest/v1/conversations"))
            assertFalse(requests.contains("GET /rest/v1/matches"))
            assertFalse(requests.contains("PATCH /rest/v1/messages"))
            assertEquals(primaryReads.get(),requests.count{it=="GET /rest/v1/messages"})
        }
    }

    private fun mount(r:Rig){ui.setContent{CommsScreen(r.gateway,conversation=thread,textCheckpoint=r.checkpoint())}}
    private fun waitText(t:String)=ui.waitUntil(6_000){ui.onAllNodesWithText(t).fetchSemanticsNodes().isNotEmpty()}
    private fun assertConfirmed(mode:Mode){
        val r=Rig(mode);mount(r)
        ui.waitUntil(6_000){r.memory.get()==null && ui.onAllNodesWithText(denial).fetchSemanticsNodes().isNotEmpty()}
        ui.onNodeWithText(denial).assertIsDisplayed()
        ui.onNodeWithText(pending.content).assertDoesNotExist()
        r.assertErased();r.noStatusOrReceipt();assertEquals(1,r.primaryReads.get())
    }
    @Test fun exactCurrent401RetiresPersistedAttemptOnlyAfterHttpDenial(){assertConfirmed(Mode.HTTP401)}
    @Test fun exactCurrent403RetiresPersistedAttemptOnlyAfterHttpDenial(){assertConfirmed(Mode.HTTP403)}
    @Test fun exceptionalReadDeniedIsTransientAndNeverRetiresPersistedAttempt(){
        HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.TYPED_EXCEPTIONAL_FIXTURE)
        try{
            val r=Rig(Mode.INJECTED);mount(r)
            HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.TYPED_EXCEPTIONAL_MOUNT_RETURNED)
            // The exact primary fake disconnect is invoked by gateway's IO finally
            // before the injected exception returns. Keep the original 6s budget,
            // but require the actual completion alongside the same transient UI.
            ui.waitUntil(6_000){ui.onAllNodesWithText(transient).fetchSemanticsNodes().isNotEmpty() && r.closedPrimary.get()==1}
            HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.TYPED_EXCEPTIONAL_CLOSED_TRANSIENT)
            ui.waitForIdle()
            HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.TYPED_EXCEPTIONAL_IDLE)
            ui.onNodeWithText(denial).assertDoesNotExist()
            r.assertRetained();r.noStatusOrReceipt();assertEquals(1,r.primaryReads.get())
            HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.TYPED_EXCEPTIONAL_FINAL_ASSERTED)
        }catch(t:Throwable){
            HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.TYPED_EXCEPTIONAL_THROWN)
            throw t
        }
    }
    @Test fun canceledReadNeverRetiresPersistedAttempt(){
        val r=Rig(Mode.CANCELED);mount(r)
        ui.waitUntil(6_000){r.closedPrimary.get()==1 && ui.onAllNodesWithTag("comms.text-recovery-refresh").fetchSemanticsNodes().isNotEmpty()};ui.waitForIdle()
        ui.onNodeWithText(denial).assertDoesNotExist()
        r.assertRetained();r.noStatusOrReceipt();assertEquals(1,r.primaryReads.get())
    }
    @Test fun sameSessionRotatedBearerDoesNotAuthorizeOld403(){
        val r=Rig(Mode.ROTATED_BEARER);mount(r)
        ui.waitUntil(6_000){r.closedPrimary.get()==1 && ui.onAllNodesWithTag("comms.text-recovery-refresh").fetchSemanticsNodes().isNotEmpty()};ui.waitForIdle()
        ui.onNodeWithText(denial).assertDoesNotExist()
        r.assertRetained();r.noStatusOrReceipt();assertEquals(1,r.primaryReads.get())
    }
    @Test fun lateDeniedReadAfterBackDoesNotErasePersistedAttempt(){
        val r=Rig(Mode.BLOCKED_ROUTE);mount(r)
        try{
            assertTrue(r.entered.await(6,TimeUnit.SECONDS))
            ui.onNodeWithText("Voltar").performClick()
        }finally{r.release.countDown()}
        ui.waitUntil(6_000){r.closedPrimary.get()==1 && ui.onAllNodesWithText("Comece uma conversa por uma troca").fetchSemanticsNodes().isNotEmpty()};ui.waitForIdle()
        ui.onNodeWithText(denial).assertDoesNotExist()
        r.assertRetained();r.noStatusOrReceipt();assertEquals(1,r.primaryReads.get())
    }
    @Test fun oldDeniedHeadCannotRetireAfterNewHeadAllowedEmpty(){
        HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.TYPED_HEAD_START)
        val r=Rig(Mode.BLOCKED_HEAD);mount(r)
        HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.TYPED_HEAD_MOUNT_RETURNED)
        try{
            assertTrue(r.entered.await(6,TimeUnit.SECONDS))
            HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.TYPED_HEAD_OLD_WAIT_RETURNED)
            ui.waitUntil(6_000){r.callbacks.size==1}
            HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.TYPED_HEAD_CALLBACK_READY)
            assertFalse(android.os.Looper.myLooper()===android.os.Looper.getMainLooper())
            r.callbacks.single()()
            HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.TYPED_HEAD_CALLBACK_RETURNED)
            waitText("Tentar novamente")
            HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.TYPED_HEAD_RETRY_VISIBLE)
            assertEquals(2,r.primaryReads.get())
            HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.TYPED_HEAD_TWO_READS_ASSERTED)
        }finally{
            HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.TYPED_HEAD_RELEASE_ENTER)
            r.release.countDown()
            HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.TYPED_HEAD_RELEASE_RETURNED)
        }
        ui.waitUntil(6_000){r.closedPrimary.get()==2}
        HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.TYPED_HEAD_BOTH_CLOSED)
        ui.waitForIdle()
        HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.TYPED_HEAD_IDLE)
        ui.onNodeWithText(denial).assertDoesNotExist()
        r.assertRetained();r.noDispatch();assertEquals(2,r.primaryReads.get())
        assertEquals(1,r.requests.count{it=="PATCH /rest/v1/messages"})
        assertEquals(r.primaryReads.get()+1,r.requests.count{it=="GET /rest/v1/messages"})
        HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.TYPED_HEAD_FINAL_ASSERTED)
    }
    @Test fun currentAllowedEmptyPageRetainsAttemptAndDoesNotSend(){
        val r=Rig(Mode.EMPTY);mount(r)
        waitText("Tentar novamente");ui.waitForIdle()
        ui.onNodeWithText(denial).assertDoesNotExist()
        r.assertRetained();r.noDispatch();assertEquals(1,r.primaryReads.get())
        assertEquals(1,r.requests.count{it=="PATCH /rest/v1/messages"})
        assertEquals(r.primaryReads.get()+1,r.requests.count{it=="GET /rest/v1/messages"})
    }
}
