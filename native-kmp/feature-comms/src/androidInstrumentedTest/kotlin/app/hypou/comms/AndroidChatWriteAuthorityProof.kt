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
import java.net.ProtocolException
import java.net.URL
import java.net.URLDecoder
import java.security.cert.Certificate
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import javax.net.ssl.HttpsURLConnection

/** Actual Android gateway and Compose; all I/O is in-memory, only synthetic UUIDs. */
@RunWith(AndroidJUnit4::class)
class AndroidChatWriteAuthorityProof {
    @get:Rule val ui=createComposeRule()
    private val owner="00000000-0000-4000-8000-000000000001"
    private val peer="00000000-0000-4000-8000-000000000002"
    private val thread="00000000-0000-4000-8000-000000000003"
    private val match="00000000-0000-4000-8000-000000000004"
    private val req="00000000-0000-4000-8000-000000000005"
    private val row="00000000-0000-4000-8000-000000000006"
    private val stamp="2026-12-29T05:10:00Z"
    private val pending=PendingSend(owner,thread,req,"Mensagem de teste")
    private val media=checkNotNull(ChatMediaRules().select(thread,owner,req,"audio/mp4",4))
    private class Local(url:URL,val answer:(Local)->Pair<Int,String>,val onOutput:(Local)->Unit):HttpsURLConnection(url){
        val sent=ByteArrayOutputStream()
        private val response by lazy{answer(this)}
        override fun setRequestMethod(value:String){if(value=="PATCH"){if(connected)throw ProtocolException("Already connected");method=value}else super.setRequestMethod(value)}
        fun query()=url.query.orEmpty().split('&').filter{it.isNotEmpty()}.associate{
            val p=it.split('=',limit=2);URLDecoder.decode(p[0],"UTF-8") to URLDecoder.decode(p[1],"UTF-8")
        }
        override fun getResponseCode()=response.first
        override fun getInputStream()=ByteArrayInputStream(response.second.toByteArray())
        override fun getOutputStream():ByteArrayOutputStream{onOutput(this);return sent}
        override fun disconnect(){}
        override fun connect(){}
        override fun usingProxy()=false
        override fun getCipherSuite()="fixture"
        override fun getPeerPrincipal():java.security.Principal?=null
        override fun getLocalCertificates():Array<Certificate>?=null
        override fun getServerCertificates():Array<Certificate> = emptyArray()
    }
    private fun conv()="""[{"id":"$thread","match_id":"$match"}]"""
    private fun matched(status:String,me:String=owner,id:String=match)="""[{"id":"$id","user_a_id":"$me","user_b_id":"$peer","status":"$status"}]"""
    private fun message()="""{"id":"$row","conversation_id":"$thread","sender_id":"$owner","created_at":"$stamp","content":"${pending.content}","message_type":"text","deleted_at":null,"request_id":"$req"}"""
    private fun terms()="""[{"user_id":"$owner","chat_terms_accepted_at":"$stamp"}]"""
    private fun gateway(token:AtomicReference<String> = AtomicReference("fixture"),
        onSignal:((()->Unit)->Unit)?=null,onOpen:(URL)->Unit={},onOutput:(Local)->Unit={},
        credentialRead:()->Unit={},localCredentialCurrent:(suspend (String)->Boolean)?=null,
        reply:(Local)->Pair<Int,String>)=
        AndroidCommsGateway("https://fixture.example.invalid","public-fixture",owner,{credentialRead();ChatIdentity(owner,token.get())},
            {_,callback->onSignal?.invoke(callback);CommsSubscription{}},{url->onOpen(url);Local(url,reply,onOutput)},localCredentialCurrent)
    private fun authorityQuery(c:Local){
        assertEquals("GET",c.requestMethod)
        assertEquals("Bearer fixture",c.getRequestProperty("Authorization"))
        if(c.url.path=="/rest/v1/conversations")assertEquals(mapOf("id" to "eq.$thread","select" to "id,match_id","limit" to "2"),c.query())
        else assertEquals(mapOf("id" to "eq.$match","select" to "id,user_a_id,user_b_id,status","limit" to "2"),c.query())
    }
    @Test fun actualGatewayAllowsAcceptedCompletedAndRejectsClosedUnknownOrMalformedBeforeAnyDispatch()=runBlocking {
        for(mode in listOf("accepted","completed","cancelled","rejected","pending","proposal","unknown","missing","duplicate","foreign","wrongMatch","duplicateKey","unavailable","denied")){
            val calls=mutableListOf<String>();var writes=0
            val g=gateway{c->
                calls+=c.requestMethod+" "+c.url.path
                when(c.url.path){
                    "/rest/v1/profiles"->200 to terms()
                    "/rest/v1/conversations"->{authorityQuery(c);200 to conv()}
                    "/rest/v1/matches"->{authorityQuery(c);when(mode){
                        "missing"->200 to "[]"
                        "duplicate"->200 to "["+matched("accepted").removeSurrounding("[","]")+","+matched("accepted").removeSurrounding("[","]")+"]"
                        "foreign"->200 to matched("accepted",me=row)
                        "wrongMatch"->200 to matched("accepted",id=row)
                        "duplicateKey"->200 to matched("accepted").replace("\"status\":","\"status\":\"rejected\",\"status\":")
                        "unavailable"->503 to ""
                        "denied"->403 to ""
                        else->200 to matched(mode)
                    }}
                    "/rest/v1/rpc/send_message"->{assertEquals("POST",c.requestMethod);writes++;200 to message()}
                    else->error("unexpected route")
                }
            }
            // Presentation gets a typed exact denial, never an uncaught
            // status exception; dispatch methods still reject denied writes.
            val decision=g.writeAuthority(thread,{true})
            val classified=when(mode){
                "accepted","completed"->ChatWriteAuthority.OPEN
                "cancelled","rejected","pending","proposal"->ChatWriteAuthority.CLOSED
                else->ChatWriteAuthority.UNKNOWN
            }
            assertEquals(mode,classified,decision.authority)
            assertEquals(mode,mode=="denied",decision.denied)
            assertNull(decision.localAttachment)
            assertEquals(0,writes)
            val result=runCatching{g.sendScoped(pending,{true})}
            if(mode in setOf("accepted","completed")){assertEquals(row,result.getOrThrow().id);assertEquals(1,writes)}
            else{
                fun blocked(e:Throwable?)=if(mode=="denied")e is ChatReadDenied else e is ChatWriteUnavailable
                assertTrue(mode,blocked(result.exceptionOrNull()))
                assertEquals(0,writes)
                assertTrue(blocked(runCatching{g.sendMediaScoped(media,{true})}.exceptionOrNull()))
                assertTrue(blocked(runCatching{g.uploadMediaScoped(media,byteArrayOf(1,2,3,4),{true})}.exceptionOrNull()))
                assertFalse(calls.any{it.contains("/storage/") || it.contains("/rpc/send_message")})
            }
        }
    }

    @Test fun retiredRouteOrReplacedBearerDuringAuthorityReadCannotWrite()=runBlocking {
        for(stage in listOf("conversation","match"))for(replaceToken in listOf(false,true)){
            val permit=AtomicBoolean(true);val token=AtomicReference("fixture");val calls=mutableListOf<String>()
            fun retire(){if(replaceToken)token.set("replacement") else permit.set(false)}
            val g=gateway(token){c->
                calls+=c.requestMethod+" "+c.url.path
                when(c.url.path){
                    "/rest/v1/profiles"->200 to terms()
                    "/rest/v1/conversations"->{if(stage=="conversation")retire();200 to conv()}
                    "/rest/v1/matches"->{if(stage=="match")retire();200 to matched("accepted")}
                    else->error("unexpected dispatch")
                }
            }
            assertTrue(runCatching{g.sendScoped(pending,{permit.get()})}.exceptionOrNull() is kotlinx.coroutines.CancellationException)
            assertFalse(calls.any{it.startsWith("POST")})
            if(stage=="conversation")assertFalse(calls.any{it.endsWith("/matches")})
        }
    }

    @Test fun credentialChangeInsideConnectionOrBeforeBodyBytesCannotDispatch()=runBlocking {
        for(changeInFactory in listOf(true,false)){
            val token=AtomicReference("fixture");val calls=mutableListOf<String>()
            var factoryEntered=false;var output:Local?=null
            val g=gateway(token,onOpen={url->
                if(url.path=="/rest/v1/rpc/send_message"){
                    factoryEntered=true
                    if(changeInFactory)token.set("replacement")
                }
            },onOutput={c->
                if(c.url.path=="/rest/v1/rpc/send_message"){
                    output=c
                    if(!changeInFactory)token.set("replacement")
                }
            }){c->
                calls+=c.requestMethod+" "+c.url.path
                when(c.url.path){
                    "/rest/v1/profiles"->200 to terms()
                    "/rest/v1/conversations"->200 to conv()
                    "/rest/v1/matches"->200 to matched("accepted")
                    else->error("No response dispatch after credential replacement")
                }
            }
            assertTrue(runCatching{g.sendScoped(pending,{true})}.exceptionOrNull() is kotlinx.coroutines.CancellationException)
            assertTrue(factoryEntered)
            assertEquals(listOf("GET /rest/v1/profiles","GET /rest/v1/conversations","GET /rest/v1/matches"),calls)
            if(changeInFactory)assertNull(output) else assertEquals(0,checkNotNull(output).sent.size())
        }
    }

    @Test fun uploadAndMediaMessageEachRequireFreshAuthority()=runBlocking {
        val status=AtomicReference("accepted")
        val calls=mutableListOf<String>()
        val g=gateway{c->
            calls+=c.requestMethod+" "+c.url.path
            when(c.url.path){
                "/rest/v1/profiles"->200 to terms()
                "/rest/v1/conversations"->{authorityQuery(c);200 to conv()}
                "/rest/v1/matches"->{authorityQuery(c);200 to matched(status.get())}
                "/storage/v1/object/chat-media-private/"+media.path->{
                    assertEquals("POST",c.requestMethod);assertArrayEquals(byteArrayOf(1,2,3,4),c.sent.toByteArray());201 to ""
                }
                "/rest/v1/rpc/send_message"->{
                    assertEquals("POST",c.requestMethod)
                    val body=org.json.JSONObject(c.sent.toString("UTF-8"))
                    assertEquals(req,body.getString("p_request_id"))
                    assertEquals(media.reference,body.getString("p_media_url"))
                    200 to """{"id":"$row","conversation_id":"$thread","sender_id":"$owner","created_at":"$stamp","content":"Áudio","message_type":"audio","deleted_at":null,"request_id":"$req","media_url":"${media.reference}"}"""
                }
                else->error("Unexpected route")
            }
        }
        g.uploadMediaScoped(media,byteArrayOf(1,2,3,4),{true})
        status.set("cancelled")
        assertTrue(runCatching{g.sendMediaScoped(media,{true})}.exceptionOrNull() is ChatWriteUnavailable)
        assertFalse(calls.any{it.contains("/rpc/send_message")})
        status.set("completed")
        assertEquals("audio",g.sendMediaScoped(media,{true}).kind)
        assertEquals(1,calls.count{it.contains("/storage/")})
        assertEquals(1,calls.count{it.contains("/rpc/send_message")})
        assertEquals(3,calls.count{it.endsWith("/rest/v1/matches")})
        assertEquals("GET /rest/v1/matches",calls[calls.indexOfFirst{it.contains("/storage/")}-1])
        assertEquals("GET /rest/v1/matches",calls[calls.indexOfFirst{it.contains("/rpc/send_message")}-1])
    }

    @Test fun uncertainReceiptsRemainReadOnlyWhenClosed()=runBlocking {
        val calls=mutableListOf<String>()
        val g=gateway{c->
            calls+=c.requestMethod+" "+c.url.path
            when(c.url.path){
                "/rest/v1/messages"->200 to if(c.query()["message_type"]=="eq.text")"["+message()+"]" else "[]"
                else->error("Verification must not query or mutate write authority")
            }
        }
        val ack=g.verifyTextAttempt(pending,{true},{it.accountId==owner})
        assertEquals(row,checkNotNull(ack).id)
        assertNull(g.mediaReceiptScoped(media,{true}))
        assertEquals(listOf("GET /rest/v1/messages","GET /rest/v1/messages"),calls)
    }

    @Test fun localAttachmentWitnessChecksExactCredentialWithoutAcquiringOrDispatchingAnotherRequest()=runBlocking {
        val route=AtomicBoolean(true)
        val localBearer=AtomicReference("fixture")
        var authReads=0;var localReads=0
        val calls=mutableListOf<String>()
        fun reply(c:Local):Pair<Int,String>{
            calls+=c.requestMethod+" "+c.url.path
            return when(c.url.path){
                "/rest/v1/conversations"->{authorityQuery(c);200 to conv()}
                "/rest/v1/matches"->{authorityQuery(c);200 to matched("accepted")}
                else->error("Unexpected local attachment authority route")
            }
        }
        val g=gateway(credentialRead={authReads++},localCredentialCurrent={held->localReads++;held==localBearer.get()},reply=::reply)
        val decision=g.writeAuthority(thread,{route.get()})
        assertEquals(ChatWriteAuthority.OPEN,decision.authority)
        val local=checkNotNull(decision.localAttachment)
        val prior=authReads;val priorCalls=calls.toList()
        assertTrue(local.valid())
        localBearer.set("replacement")
        assertFalse(local.valid())
        localBearer.set("fixture");route.set(false)
        assertFalse(local.valid())
        assertEquals(2,localReads)
        assertEquals(prior,authReads);assertEquals(priorCalls,calls)
        // A real gateway lacking the non-network validator is not allowed to
        // turn an OPEN status into a capability for ContentResolver.
        val missing=gateway(reply=::reply).writeAuthority(thread,{true})
        assertEquals(ChatWriteAuthority.OPEN,missing.authority);assertNull(missing.localAttachment)
    }

    @Test fun pickerGenerationSurvivesExpectedBackgroundButNotOwnerOrOlderResult(){
        val ownerCurrent=AtomicBoolean(true)
        val gate=ChatAttachmentPickerGate<String>{ownerCurrent.get()}
        val first=checkNotNull(gate.begin(true));assertTrue(gate.claimLaunch(first,true))
        // DocumentsUI may stop the Activity and invalidate the old status head.
        // Selection stays inert until a *new* foreground authority is confirmed.
        assertTrue(gate.receive(first,"synthetic-content"))
        assertNull(gate.take(false));assertTrue(gate.view.selected)
        assertEquals("synthetic-content",gate.take(true));assertNull(gate.take(true))
        val second=checkNotNull(gate.begin(true));assertTrue(gate.claimLaunch(second,true))
        assertFalse(gate.receive(first,"stale-result"));assertEquals(second,gate.view.request)
        assertTrue(gate.receive(second,null));assertFalse(gate.view.selected)
        val third=checkNotNull(gate.begin(true));assertTrue(gate.claimLaunch(third,true))
        // The exact form/owner generation can retire before Compose disposal.
        ownerCurrent.set(false)
        assertFalse(gate.receive(third,"retired-owner"));assertNull(gate.take(true));assertNull(gate.begin(true))
        assertTrue(gate.view.retired)
    }

    @Test fun liveComposerTracksConfirmedStatusAndRetainsReadableHistory(){
        val status=AtomicReference("accepted")
        val signal=AtomicReference<(() -> Unit)?>()
        val calls=CopyOnWriteArrayList<String>()
        val g=gateway(onSignal={signal.set(it)}){c->
            calls.add(c.requestMethod+" "+c.url.path)
            when(c.url.path){
                "/rest/v1/rpc/conversation_page"->200 to "[]"
                "/rest/v1/profiles"->200 to terms()
                "/rest/v1/messages"->if(c.requestMethod=="PATCH")204 to "" else 200 to "["+message()+"]"
                "/rest/v1/conversations"->{authorityQuery(c);200 to conv()}
                "/rest/v1/matches"->{authorityQuery(c);200 to matched(status.get())}
                else->error("no writes, media or provider")
            }
        }
        ui.setContent{CommsScreen(g,conversation=thread)}
        fun waitEnabled(){ui.waitUntil(6_000){
            ui.onAllNodesWithText("Anexar mídia").fetchSemanticsNodes().any{
                !it.config.contains(androidx.compose.ui.semantics.SemanticsProperties.Disabled)
            } && signal.get()!=null
        }}
        waitEnabled()
        ui.onNodeWithText("Sua mensagem").performTextInput("Rascunho")
        ui.onNodeWithText("Enviar").assertIsEnabled()
        status.set("cancelled");ui.runOnIdle{checkNotNull(signal.get()).invoke()}
        ui.waitUntil(6_000){ui.onAllNodesWithText("Conversa encerrada. Você pode consultar o histórico.").fetchSemanticsNodes().isNotEmpty()}
        ui.onNodeWithText("Rascunho").assertIsNotEnabled()
        ui.onNodeWithText("Enviar").assertIsNotEnabled()
        ui.onNodeWithText("Anexar mídia").assertIsNotEnabled()
        ui.onNodeWithText(pending.content).assertExists()
        status.set("completed");ui.onNodeWithTag("comms.authority.refresh").performClick();waitEnabled()
        ui.onNodeWithText("Enviar").assertIsEnabled()
        assertFalse(calls.any{it.contains("/rpc/send_message") || it.contains("/storage/")})
    }
}
