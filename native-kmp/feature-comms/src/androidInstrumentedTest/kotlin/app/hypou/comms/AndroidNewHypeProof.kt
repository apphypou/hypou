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
import java.net.URLDecoder
import java.net.ProtocolException
import java.security.cert.Certificate
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import javax.net.ssl.HttpsURLConnection

/** Real Android gateway and Compose against only in-memory HTTPS fixtures. No network or real account. */
@RunWith(AndroidJUnit4::class)
class AndroidNewHypeProof {
    @get:Rule val ui=createComposeRule()
    private val me="00000000-0000-4000-8000-000000000001"
    private val peer="00000000-0000-4000-8000-000000000002"
    private val thread="00000000-0000-4000-8000-000000000003"
    private val stamp="2026-12-29T05:10:00.000001+00:00"
    private val marker="/rest/v1/conversation_hype_states"
    private val match="00000000-0000-4000-8000-000000000008"
    private class Local(url:URL,val reply:(Local)->Pair<Int,String>,val onOutput:(Local)->Unit,val onDisconnect:(Local)->Unit):HttpsURLConnection(url) {
        val sent=ByteArrayOutputStream();private val response by lazy{reply(this)}
        override fun setRequestMethod(value:String){if(value=="PATCH"){if(connected)throw ProtocolException("Already connected");method=value}else super.setRequestMethod(value)}
        fun query()=url.query.orEmpty().split('&').filter{it.isNotEmpty()}.associate{
            val p=it.split('=',limit=2);URLDecoder.decode(p[0],"UTF-8") to URLDecoder.decode(p[1],"UTF-8")
        }
        override fun getResponseCode()=response.first
        override fun getInputStream()=ByteArrayInputStream(response.second.toByteArray())
        override fun getOutputStream():ByteArrayOutputStream{onOutput(this);return sent}
        override fun disconnect(){onDisconnect(this)}
        override fun connect(){}
        override fun usingProxy()=false
        override fun getCipherSuite()="fixture"
        override fun getPeerPrincipal():java.security.Principal?=null
        override fun getLocalCertificates():Array<Certificate>?=null
        override fun getServerCertificates():Array<Certificate> = emptyArray()
    }
    private fun gateway(active:AtomicBoolean=AtomicBoolean(true),onOpen:(URL)->Unit={},onOutput:(Local)->Unit={},onDisconnect:(Local)->Unit={},reply:(Local)->Pair<Int,String>)=
        AndroidCommsGateway("https://fixture.example.invalid","test",me,{ChatIdentity(if(active.get())me else peer,"fixture")},
            {_,_->CommsSubscription{}},{url->onOpen(url);Local(url,reply,onOutput,onDisconnect)})
    private fun conversation(status:String="accepted",owner:String=me)=JSONArray().put(JSONObject().put("id",thread)
        .put("matches",JSONObject().put("user_a_id",owner).put("user_b_id",peer).put("status",status))).toString()
    /** Separate status authority reads are not Hype opening/marker operations. */
    private fun statusReply(c:Local):Pair<Int,String>? = when {
        c.url.path=="/rest/v1/conversations" && c.query()["select"]=="id,match_id"->{
            assertEquals(mapOf("id" to "eq.$thread","select" to "id,match_id","limit" to "2"),c.query())
            assertEquals("GET",c.requestMethod)
            200 to """[{"id":"$thread","match_id":"$match"}]"""
        }
        c.url.path=="/rest/v1/matches"->{
            assertEquals(mapOf("id" to "eq.$match","select" to "id,user_a_id,user_b_id,status","limit" to "2"),c.query())
            assertEquals("GET",c.requestMethod)
            200 to """[{"id":"$match","user_a_id":"$me","user_b_id":"$peer","status":"accepted"}]"""
        }
        else->null
    }
    private fun receipt(owner:String=me,at:String=stamp)=JSONArray().put(JSONObject().put("conversation_id",thread)
        .put("user_id",owner).put("opened_at",at)).toString()
    private fun verifyMarker(c:Local){
        assertEquals("Bearer fixture",c.getRequestProperty("Authorization"))
        if(c.requestMethod=="POST"){
            assertEquals(mapOf("on_conflict" to "conversation_id,user_id"),c.query())
            assertEquals("resolution=ignore-duplicates",c.getRequestProperty("Prefer"))
            val b=JSONObject(c.sent.toString("UTF-8"))
            assertEquals(setOf("conversation_id","user_id"),b.keys().asSequence().toSet())
            assertEquals(thread,b.getString("conversation_id"));assertEquals(me,b.getString("user_id"))
        } else assertEquals(mapOf("conversation_id" to "eq.$thread","user_id" to "eq.$me","select" to "conversation_id,user_id,opened_at","limit" to "2"),c.query())
    }
    private fun entry(status:String="accepted",opened:Boolean=false)=JSONObject().put("id",thread).put("last_message_at",stamp)
        .put("unread_count",0).put("match_status",status).put("last_message",JSONObject.NULL)
        .put("hype_opened_at",if(opened)stamp else JSONObject.NULL).put("other_user",JSONObject().put("display_name","Pessoa de teste"))
        .put("other_item",JSONObject().put("name","Livro de teste"))
    @Test fun classifierRequiresExplicitNullsAndAcceptedStatus()=runBlocking {
        val rows=listOf(entry(),entry("completed"),entry(opened=true),entry().apply{remove("last_message")},
            entry().apply{remove("hype_opened_at")},entry().put("hype_opened_at",123),
            entry().put("last_message",JSONObject()).put("hype_opened_at",JSONObject.NULL)).mapIndexed{i,row->
            row.put("id","00000000-0000-4000-8000-"+(i+10).toString().padStart(12,'0'))
        }
        val g=gateway{200 to JSONArray(rows).toString()}
        val details=g.inboxDetails(null,false)
        assertTrue(details.map{it.thread.id}.distinct().size==details.size)
        assertEquals(listOf("Livro de teste",null,null,null,null,null,null),details.map{it.newHypeTitle})
        val duplicate=gateway{200 to JSONArray(listOf(entry(),entry())).toString()}.inboxDetails(null,false)
        assertTrue(duplicate.all{it.newHypeTitle==null})
    }
    @Test fun membershipFreshAcceptedAndExactPersonalReceiptGateOneWrite()=runBlocking {
        for(mode in listOf("opened","uncertainConfirmed","uncertainMissing","wrongOwner","badTime","deniedWrite","completed","foreign")){
            val calls=mutableListOf<String>();var posted=false
            val g=gateway{c->
                calls+=c.requestMethod+" "+c.url.path
                when(c.url.path){
                    "/rest/v1/conversations"->{
                        assertEquals(mapOf("id" to "eq.$thread","select" to "id,matches!inner(user_a_id,user_b_id,status)","limit" to "2"),c.query())
                        200 to conversation(if(mode=="completed")"completed" else "accepted",if(mode=="foreign")peer else me)
                    }
                    marker->{verifyMarker(c)
                        if(c.requestMethod=="POST"){posted=true;(if(mode=="deniedWrite")403 else 503) to ""}
                        else if(mode=="opened" || posted && mode=="uncertainConfirmed")200 to receipt()
                        else if(posted && mode=="wrongOwner")200 to receipt(peer)
                        else if(posted && mode=="badTime")200 to receipt(at="2026-02-30T00:00:00Z")
                        else 200 to "[]"
                    }
                    else->error("unexpected route")
                }
            }
            val result=runCatching{g.markHypeOpened(thread){true}}
            when(mode){
                "opened"->{assertTrue(result.getOrThrow());assertEquals(0,calls.count{it.startsWith("POST")})}
                "completed"->{assertFalse(result.getOrThrow());assertEquals(1,calls.size)}
                "foreign"->{assertTrue(result.isFailure);assertEquals(1,calls.size)}
                "uncertainConfirmed"->{assertTrue(result.getOrThrow());assertEquals(1,calls.count{it.startsWith("POST")})}
                "deniedWrite"->{assertTrue(result.isFailure);assertEquals(listOf("GET /rest/v1/conversations","GET "+marker,"POST "+marker),calls)}
                else->{assertTrue(result.isFailure);assertEquals(1,calls.count{it.startsWith("POST")})}
            }
        }
    }
    @Test fun replacementOwnerCannotWriteAfterPriorMembershipRead()=runBlocking {
        val active=AtomicBoolean(true);var calls=0
        val g=gateway(active){c->
            calls++;assertEquals("/rest/v1/conversations",c.url.path)
            active.set(false);200 to conversation()
        }
        assertTrue(runCatching{g.markHypeOpened(thread){true}}.isFailure);assertEquals(1,calls)
    }
    @Test fun retiredRouteCallbackAfterEitherFreshReadCannotDispatchWrite()=runBlocking {
        for(retireAfterMembership in listOf(true,false)){
            val route=AtomicBoolean(true);val calls=mutableListOf<String>()
            val g=gateway{c->
                calls+=c.requestMethod+" "+c.url.path
                when(c.url.path){
                    "/rest/v1/conversations"->{if(retireAfterMembership)route.set(false);200 to conversation()}
                    marker->{assertEquals("GET",c.requestMethod);route.set(false);200 to "[]"}
                    else->error("unexpected request")
                }
            }
            assertTrue(runCatching{g.markHypeOpened(thread){route.get()}}.exceptionOrNull() is kotlinx.coroutines.CancellationException)
            assertEquals(if(retireAfterMembership)listOf("GET /rest/v1/conversations") else listOf("GET /rest/v1/conversations","GET "+marker),calls)
        }
    }
    @Test fun atomicOpeningPermitStopsConnectionAndBodyDispatchWhenRouteRetiresOnIo()=runBlocking {
        for(retireInFactory in listOf(true,false)){
            val guard=AndroidChatContinuations();val stamp=guard.route;val head=guard.beginHead()
            val calls=mutableListOf<String>();var output:Local?=null;var factoryEntered=false
            val g=gateway(onOpen={url->
                if(url.path==marker && url.query.orEmpty().contains("on_conflict")){
                    factoryEntered=true;if(retireInFactory)guard.invalidate()
                }
            },onOutput={c->
                if(c.url.path==marker){output=c;if(!retireInFactory)guard.invalidate()}
            }){c->
                calls+=c.requestMethod+" "+c.url.path
                when(c.url.path){
                    "/rest/v1/conversations"->200 to conversation()
                    marker->{assertEquals("GET",c.requestMethod);200 to "[]"}
                    else->error("unexpected request")
                }
            }
            assertTrue(runCatching{g.markHypeOpened(thread){guard.currentHead(stamp,head)}}.exceptionOrNull() is kotlinx.coroutines.CancellationException)
            assertTrue(factoryEntered)
            assertEquals(listOf("GET /rest/v1/conversations","GET "+marker),calls)
            if(retireInFactory)assertNull(output)else assertEquals(0,checkNotNull(output).sent.size())
            assertFalse(guard.currentHead(stamp,head))
        }
    }
    @Test fun directHostRouteDoesNotMarkOpeningWithoutKnownHypeTap(){
        val calls=CopyOnWriteArrayList<String>()
        val g=gateway{c->
            statusReply(c)?.let{answer->calls.add(c.requestMethod+" "+c.url.path+" [authority]");return@gateway answer}
            calls.add(c.requestMethod+" "+c.url.path)
            when(c.url.path){
                "/rest/v1/rpc/conversation_page"->200 to JSONArray().put(entry()).toString()
                "/rest/v1/profiles"->200 to JSONArray().put(JSONObject().put("user_id",me).put("chat_terms_accepted_at",stamp)).toString()
                "/rest/v1/messages"->if(c.requestMethod=="PATCH")204 to "" else 200 to "[]"
                else->error("Direct route must not mark a new Hype")
            }
        }
        ui.setContent{CommsScreen(g,conversation=thread)}
        ui.waitUntil(6000){calls.any{it=="PATCH /rest/v1/messages"}}
        ui.waitForIdle()
        assertTrue(calls.none{it.endsWith(marker) || it.endsWith("/rest/v1/conversations")})
        assertTrue(calls.contains("GET /rest/v1/conversations [authority]"))
        assertTrue(calls.contains("GET /rest/v1/matches [authority]"))
    }
    @Test fun backDuringHeldMembershipCannotDispatchMarker(){
        HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.NEW_HYPE_BACK_FIXTURE)
        val entered=AtomicBoolean(false);val returned=AtomicBoolean(false);val release=CountDownLatch(1)
        // The reply flag alone precedes requestOutcome's finally. Observe only
        // the exact held mock connection reaching disconnect; no coroutine or process claim.
        val heldConnection=AtomicReference<Local?>(null);val heldDisconnects=AtomicInteger(0)
        val calls=CopyOnWriteArrayList<String>()
        val g=gateway(onDisconnect={c->if(heldConnection.get()===c)heldDisconnects.incrementAndGet()}){c->
            statusReply(c)?.let{answer->calls.add(c.requestMethod+" "+c.url.path+" [authority]");return@gateway answer}
            calls.add(c.requestMethod+" "+c.url.path)
            when(c.url.path){
                "/rest/v1/rpc/conversation_page"->200 to JSONArray().put(entry()).toString()
                "/rest/v1/profiles"->200 to JSONArray().put(JSONObject().put("user_id",me).put("chat_terms_accepted_at",stamp)).toString()
                "/rest/v1/messages"->if(c.requestMethod=="PATCH")204 to "" else 200 to "[]"
                "/rest/v1/conversations"->{check(heldConnection.compareAndSet(null,c));entered.set(true);check(release.await(10,TimeUnit.SECONDS));returned.set(true);200 to conversation()}
                else->error("Retired route must not dispatch marker")
            }
        }
        try{
            HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.NEW_HYPE_BACK_MOUNT)
            ui.setContent{CommsScreen(g)}
            HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.NEW_HYPE_BACK_INBOX)
            ui.waitUntil(6000){ui.onAllNodesWithTag("comms.new-hype."+thread).fetchSemanticsNodes().isNotEmpty()}
            HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.NEW_HYPE_BACK_OPEN)
            ui.onNodeWithTag("comms.new-hype."+thread).performClick()
            HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.NEW_HYPE_BACK_ENTERED)
            ui.waitUntil(6000){entered.get()}
            HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.NEW_HYPE_BACK_NAVIGATE)
            ui.onNodeWithText("Voltar").performClick()
            HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.NEW_HYPE_BACK_RELEASE)
            release.countDown()
            HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.NEW_HYPE_BACK_RETURN_AND_DISCONNECT)
            ui.waitUntil(6000){returned.get() && calls.count{it=="POST /rest/v1/rpc/conversation_page"}>=2 && heldDisconnects.get()==1}
            HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.NEW_HYPE_BACK_DISCONNECT_ACK)
            HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.NEW_HYPE_BACK_IDLE)
            ui.waitForIdle()
            HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.NEW_HYPE_BACK_NO_DISPATCH)
            assertTrue(calls.none{it.endsWith(marker)})
            HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.NEW_HYPE_BACK_INBOX_RESTORED)
            ui.onNodeWithTag("comms.new-hype."+thread).assertExists()
            assertEquals(1,heldDisconnects.get())
            HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.NEW_HYPE_BACK_DONE)
        } catch(original:Throwable){
            try{
                HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.NEW_HYPE_BACK_THROWN)
                HypouCommsCrashDiagnostic.exception(original)
            }catch(_:Throwable){ /* Diagnostic cannot replace the original failure. */ }
            throw original
        } finally{release.countDown()}
    }
    @Test fun failedReadReceiptDoesNotMarkOrImplicitlyRetryOpening(){
        val recovered=AtomicBoolean(false);val calls=CopyOnWriteArrayList<String>()
        val g=gateway{c->
            statusReply(c)?.let{answer->calls.add(c.requestMethod+" "+c.url.path+" [authority]");return@gateway answer}
            calls.add(c.requestMethod+" "+c.url.path)
            when(c.url.path){
                "/rest/v1/rpc/conversation_page"->200 to JSONArray().put(entry()).toString()
                "/rest/v1/profiles"->200 to JSONArray().put(JSONObject().put("user_id",me).put("chat_terms_accepted_at",stamp)).toString()
                "/rest/v1/messages"->if(c.requestMethod=="PATCH"){if(recovered.get())204 to "" else 503 to ""}else 200 to "[]"
                else->error("Opening should not run after an unconfirmed read")
            }
        }
        ui.setContent{CommsScreen(g)}
        ui.waitUntil(6000){ui.onAllNodesWithTag("comms.new-hype."+thread).fetchSemanticsNodes().isNotEmpty()}
        ui.onNodeWithTag("comms.new-hype."+thread).performClick()
        ui.waitUntil(6000){ui.onAllNodesWithText("Não foi possível confirmar a leitura.").fetchSemanticsNodes().isNotEmpty()}
        recovered.set(true);ui.onNodeWithText("Não foi possível confirmar a leitura.").performClick()
        ui.waitUntil(6000){calls.count{it=="PATCH /rest/v1/messages"}==2}
        ui.waitForIdle()
        assertTrue(calls.none{it.endsWith(marker) || it.endsWith("/rest/v1/conversations")})
    }
    @Test fun newHypeMovesToOrdinaryInboxOnlyAfterExplicitTapAndConfirmedOpening(){
        val opened=AtomicBoolean(false);val calls=CopyOnWriteArrayList<String>()
        val g=gateway{c->
            statusReply(c)?.let{answer->calls.add(c.requestMethod+" "+c.url.path+" [authority]");return@gateway answer}
            calls.add(c.requestMethod+" "+c.url.path)
            when(c.url.path){
                "/rest/v1/rpc/conversation_page"->200 to JSONArray().put(entry(opened=opened.get())).toString()
                "/rest/v1/profiles"->200 to JSONArray().put(JSONObject().put("user_id",me).put("chat_terms_accepted_at",stamp)).toString()
                "/rest/v1/messages"->if(c.requestMethod=="PATCH")204 to "" else 200 to "[]"
                "/rest/v1/conversations"->200 to conversation()
                marker->{verifyMarker(c);if(c.requestMethod=="POST"){opened.set(true);201 to ""}else 200 to if(opened.get())receipt() else "[]"}
                else->error("unexpected route")
            }
        }
        ui.setContent{CommsScreen(g)}
        ui.waitUntil(6000){ui.onAllNodesWithText("Novos hypes").fetchSemanticsNodes().isNotEmpty()}
        assertTrue(calls.none{it.endsWith(marker)})
        ui.onNodeWithTag("comms.new-hype."+thread).performClick()
        ui.waitUntil(6000){calls.count{it=="GET "+marker}==2}
        assertTrue(opened.get());assertEquals(1,calls.count{it=="POST "+marker})
        assertTrue(calls.indexOf("PATCH /rest/v1/messages") < calls.indexOf("POST "+marker))
        ui.onNodeWithText("Voltar").performClick()
        ui.waitUntil(6000){calls.count{it=="POST /rest/v1/rpc/conversation_page"}==2}
        ui.waitUntil(6000){ui.onAllNodesWithText("Pessoa de teste").fetchSemanticsNodes().isNotEmpty() &&
            ui.onAllNodesWithTag("comms.new-hype."+thread).fetchSemanticsNodes().isEmpty()}
        ui.onNodeWithText("Novos hypes").assertDoesNotExist()
        ui.onNodeWithTag("comms.new-hype."+thread).assertDoesNotExist()
        assertEquals(1,calls.count{it=="POST "+marker})
    }
}
