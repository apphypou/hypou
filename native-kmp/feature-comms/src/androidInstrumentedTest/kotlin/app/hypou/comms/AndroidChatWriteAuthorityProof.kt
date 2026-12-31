package app.hypou.comms

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.MediaStore
import androidx.test.platform.app.InstrumentationRegistry
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import java.io.File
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

    @Test fun cameraIdentitySurvivesOnlyExpectedHeadRenewalAndNeverRefreshesCredentials()=runBlocking {
        val head=AtomicBoolean(true)
        val form=AtomicBoolean(true)
        val token=AtomicReference("fixture")
        val localBearer=AtomicReference("fixture")
        val calls=CopyOnWriteArrayList<String>()
        val reads=java.util.concurrent.atomic.AtomicInteger()
        val localReads=java.util.concurrent.atomic.AtomicInteger()
        val g=gateway(token=token,credentialRead={reads.incrementAndGet()},
            localCredentialCurrent={held->localReads.incrementAndGet();held==localBearer.get()}){c->
            calls+=c.requestMethod+" "+c.url.path
            authorityQuery(c)
            if(c.url.path=="/rest/v1/conversations")200 to conv() else 200 to matched("accepted")
        }
        val initial=g.writeAuthority(thread,{head.get()},captureRouteCurrent={form.get()})
        val oldPermit=checkNotNull(initial.localAttachment)
        val camera=checkNotNull(initial.captureWitness)
        assertTrue(camera.current());assertTrue(camera.sameCredential());assertTrue(oldPermit.valid())
        val oldRequestCount=calls.size;val oldIdentityReads=reads.get()
        head.set(false)
        assertFalse(oldPermit.valid())
        assertTrue(camera.current());assertTrue(camera.sameCredential())
        assertEquals(oldRequestCount,calls.size);assertEquals(oldIdentityReads,reads.get())
        val renewedHead=AtomicBoolean(true)
        val fresh=g.writeAuthority(thread,{renewedHead.get()},captureRouteCurrent={form.get()})
        val freshPermit=checkNotNull(fresh.localAttachment)
        assertNotSame(oldPermit,freshPermit);assertTrue(freshPermit.valid())
        assertTrue(camera.sameCredential())
        val prior=calls.size;val auth=reads.get()
        localBearer.set("replacement")
        assertFalse(camera.sameCredential());assertFalse(camera.current())
        localBearer.set("fixture")
        assertFalse(camera.sameCredential());assertFalse(camera.current())
        assertEquals(prior,calls.size);assertEquals(auth,reads.get())
        assertTrue(localReads.get()>0)
    }

    @Test fun cameraIdentityRetirementInFlightCannotRearmOldFormOrIdentity()=runBlocking {
        val form=AtomicBoolean(true)
        val identityCurrent=AtomicBoolean(true)
        val localReads=java.util.concurrent.atomic.AtomicInteger()
        var duringLocal:()->Unit={}
        val g=gateway(localCredentialCurrent={held->
            localReads.incrementAndGet();duringLocal();held=="fixture"
        }){c->authorityQuery(c);if(c.url.path=="/rest/v1/conversations")200 to conv() else 200 to matched("accepted")}
        val decision=g.writeAuthority(thread,{true},{identityCurrent.get()},{form.get()})
        val old=checkNotNull(decision.captureWitness)
        duringLocal={form.set(false)}
        assertFalse(old.sameCredential())
        val calls=localReads.get()
        form.set(true);duringLocal={}
        assertFalse(old.sameCredential());assertEquals(calls,localReads.get())
        val next=checkNotNull(g.writeAuthority(thread,{true},{identityCurrent.get()},{form.get()}).captureWitness)
        assertTrue(next.sameCredential())
        identityCurrent.set(false)
        assertFalse(next.current());identityCurrent.set(true)
        val prior=localReads.get()
        assertFalse(next.sameCredential());assertEquals(prior,localReads.get())
    }

    @Test fun cameraWitnessRequiresOpenStatusExactLocalValidatorAndExplicitFormIdentity()=runBlocking {
        fun wire(status:String,local:suspend (String)->Boolean = {true})=gateway(localCredentialCurrent=local){c->
            authorityQuery(c);if(c.url.path=="/rest/v1/conversations")200 to conv() else 200 to matched(status)
        }
        val closed=wire("cancelled").writeAuthority(thread,{true},captureRouteCurrent={true})
        assertEquals(ChatWriteAuthority.CLOSED,closed.authority);assertNull(closed.captureWitness)
        val noForm=wire("accepted").writeAuthority(thread,{true})
        assertNotNull(noForm.localAttachment);assertNull(noForm.captureWitness)
        val noLocal=gateway{c->
            authorityQuery(c);if(c.url.path=="/rest/v1/conversations")200 to conv() else 200 to matched("accepted")
        }.writeAuthority(thread,{true},captureRouteCurrent={true})
        assertEquals(ChatWriteAuthority.OPEN,noLocal.authority);assertNull(noLocal.localAttachment);assertNull(noLocal.captureWitness)
        val staleForm=wire("accepted").writeAuthority(thread,{true},captureRouteCurrent={false})
        assertNotNull(staleForm.localAttachment);assertNull(staleForm.captureWitness)
        val denied=gateway(localCredentialCurrent={true}){c->authorityQuery(c);403 to "{}"}
            .writeAuthority(thread,{true},captureRouteCurrent={true})
        assertTrue(denied.denied);assertNull(denied.captureWitness)
    }

    @Test fun cameraWitnessPreservesCancellationAndOptionalCallbackFailureDoesNotBroadenAuthority()=runBlocking {
        var failRoute=true
        val cancelled=kotlinx.coroutines.CancellationException("synthetic cancelled camera route")
        val witness=exactCameraCaptureWitness(
            route={if(failRoute)throw cancelled else true},
            expectedIdentityCurrent={true},localCredentialCurrent={error("retired must not read local credential")})
        try{witness.current();fail("camera cancellation swallowed")}
        catch(e:kotlinx.coroutines.CancellationException){assertSame(cancelled,e)}
        failRoute=false
        assertFalse(witness.current());assertFalse(witness.sameCredential())
        val g=gateway(localCredentialCurrent={true}){c->
            authorityQuery(c);if(c.url.path=="/rest/v1/conversations")200 to conv() else 200 to matched("accepted")
        }
        val ordinary=g.writeAuthority(thread,{true},captureRouteCurrent={error("synthetic optional route failure")})
        assertEquals(ChatWriteAuthority.OPEN,ordinary.authority)
        assertTrue(checkNotNull(ordinary.localAttachment).valid());assertNull(ordinary.captureWitness)
        try{g.writeAuthority(thread,{true},captureRouteCurrent={throw cancelled});fail("gateway cancellation swallowed")}
        catch(e:kotlinx.coroutines.CancellationException){assertSame(cancelled,e)}
    }

    /** Exact synthetic same-UID result producer, never an Activity start,
     * real provider or permission launch. Host still executes the actual
     * authenticated authority read/refresh and real local JPEG preparation. */
    private class HostCameraRig:ChatCameraLaunchPort,ChatCameraUiLifecycle {
        private val app=InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        var launches=0
        @Volatile private var exact:Uri?=null
        private var callback:((Boolean)->Unit)?=null
        private var stop:(()->Unit)?=null
        private var destroy:(()->Unit)?=null
        private var registered=false
        override fun register(key:String,callback:(Boolean)->Unit):ChatCameraLaunchRegistration {
            check(key.startsWith("hypou-camera-v1-") && !registered)
            registered=true;this.callback=callback
            return object:ChatCameraLaunchRegistration{
                override fun launch(uri:Uri){
                    check(registered && exact==null && ChatCameraPaths.validUri(app,uri))
                    check(ChatPhotoTakePicture().createIntent(app,uri).action==MediaStore.ACTION_IMAGE_CAPTURE)
                    exact=uri;launches++
                }
                override fun unregister(){registered=false}
            }
        }
        override fun bind(onStop:()->Unit,onDestroy:()->Unit):()->Unit{
            check(stop==null && destroy==null)
            stop=onStop;destroy=onDestroy
            return {stop=null;destroy=null}
        }
        fun background(){checkNotNull(stop).invoke()}
        fun result(write:Boolean){
            if(write){
                check(registered)
                val bitmap=Bitmap.createBitmap(2,2,Bitmap.Config.ARGB_8888)
                try {
                    bitmap.eraseColor(0xff245588.toInt())
                    checkNotNull(app.contentResolver.openOutputStream(checkNotNull(exact),"w")).use{
                        check(bitmap.compress(Bitmap.CompressFormat.JPEG,90,it))
                    }
                }finally{bitmap.recycle()}
            }
            checkNotNull(callback).invoke(true)
        }
        fun removed()=exact?.let{u->!File(File(app.cacheDir,ChatCameraPaths.DIRECTORY),u.pathSegments.last()).exists()}==true
    }
    private fun captureHostGateway(status:AtomicReference<String>,signal:AtomicReference<(() -> Unit)?>,
        calls:CopyOnWriteArrayList<String>)=gateway(onSignal={signal.set(it)},localCredentialCurrent={it=="fixture"}){c->
            calls.add(c.requestMethod+" "+c.url.path)
            when(c.url.path){
                "/rest/v1/rpc/conversation_page"->200 to "[]"
                "/rest/v1/profiles"->200 to terms()
                "/rest/v1/messages"->if(c.requestMethod=="PATCH")204 to "" else 200 to "["+message()+"]"
                "/rest/v1/conversations"->{authorityQuery(c);200 to conv()}
                "/rest/v1/matches"->{authorityQuery(c);200 to matched(status.get())}
                else->error("no external media, provider or chat mutation")
            }
        }
    private fun waitCamera(signal:AtomicReference<(() -> Unit)?>){
        ui.waitUntil(6000){ui.onAllNodesWithText("Tirar foto").fetchSemanticsNodes().any{
            !it.config.contains(androidx.compose.ui.semantics.SemanticsProperties.Disabled)
        } && signal.get()!=null}
    }
    @Test fun configuredHostRefreshAdmitsFreshCameraHeadWithoutWideningOldHeadOrAutoSend(){
        val status=AtomicReference("accepted")
        val changes=AtomicReference<(() -> Unit)?>()
        val calls=CopyOnWriteArrayList<String>()
        val rig=HostCameraRig()
        val host=ChatCaptureHostConfig(rig,rig)
        val g=captureHostGateway(status,changes,calls)
        ui.setContent{CompositionLocalProvider(LocalChatCaptureHost provides host){CommsScreen(g,conversation=thread)}}
        waitCamera(changes)
        ui.onNodeWithText("Anexar mídia").assertIsNotEnabled() // no synthetic gallery fixture configured
        ui.onNodeWithText("Tirar foto").performClick()
        ui.runOnIdle{assertEquals(1,rig.launches);rig.background();rig.result(write=true)}
        ui.onNodeWithText("Enviar anexo").assertDoesNotExist()
        ui.runOnIdle{assertFalse(rig.removed());checkNotNull(changes.get()).invoke()}
        ui.waitUntil(6000){ui.onAllNodesWithText("Foto selecionada. Nada foi enviado.").fetchSemanticsNodes().isNotEmpty()}
        ui.onNodeWithText("Enviar anexo").assertIsDisplayed()
        ui.runOnIdle{
            assertTrue(rig.removed())
            assertFalse(calls.any{it.contains("/rpc/send_message") || it.contains("/storage/")})
        }
    }
    @Test fun configuredHostClosedStatusRetiresPendingCameraAndLateResultIsInert(){
        val status=AtomicReference("accepted")
        val changes=AtomicReference<(() -> Unit)?>()
        val calls=CopyOnWriteArrayList<String>()
        val rig=HostCameraRig()
        val host=ChatCaptureHostConfig(rig,rig)
        val g=captureHostGateway(status,changes,calls)
        ui.setContent{CompositionLocalProvider(LocalChatCaptureHost provides host){CommsScreen(g,conversation=thread)}}
        waitCamera(changes)
        ui.onNodeWithText("Tirar foto").performClick()
        ui.runOnIdle{assertEquals(1,rig.launches);rig.background();status.set("cancelled");checkNotNull(changes.get()).invoke()}
        ui.waitUntil(6000){ui.onAllNodesWithText("Conversa encerrada. Você pode consultar o histórico.").fetchSemanticsNodes().isNotEmpty() && rig.removed()}
        ui.runOnIdle{rig.result(write=false);assertTrue(rig.removed())}
        ui.onNodeWithText("Tirar foto").assertIsNotEnabled()
        ui.onNodeWithText("Enviar anexo").assertDoesNotExist()
        assertFalse(calls.any{it.contains("/rpc/send_message") || it.contains("/storage/")})
    }

    @Test fun configuredHostReplacementRetiresOldCaptureAndCannotUseOldVoiceFactory(){
        val status=AtomicReference("accepted")
        val changes=AtomicReference<(() -> Unit)?>()
        val calls=CopyOnWriteArrayList<String>()
        val oldRig=HostCameraRig();val newRig=HostCameraRig()
        val oldFactory=java.util.concurrent.atomic.AtomicInteger()
        val newFactory=java.util.concurrent.atomic.AtomicInteger()
        val started=java.util.concurrent.atomic.AtomicInteger()
        fun factory(counter:java.util.concurrent.atomic.AtomicInteger):()->BoundVoicePort = {
            counter.incrementAndGet()
            object:BoundVoicePort{
                override fun granted()=true
                override fun request(result:(Boolean)->Unit)=error("No permission Activity")
                override fun start(interrupted:()->Unit){started.incrementAndGet()}
                override fun finish():ByteArray=error("Only cancel in this synthetic test")
                override fun cleanup()=true
            }
        }
        val old=ChatCaptureHostConfig(oldRig,oldRig,voiceFactory=factory(oldFactory))
        val replacement=ChatCaptureHostConfig(newRig,newRig,voiceFactory=factory(newFactory))
        var host by mutableStateOf<ChatCaptureHostConfig?>(old)
        val g=captureHostGateway(status,changes,calls)
        ui.setContent{CompositionLocalProvider(LocalChatCaptureHost provides host){CommsScreen(g,conversation=thread)}}
        waitCamera(changes)
        ui.onNodeWithText("Tirar foto").performClick()
        ui.runOnIdle{assertEquals(1,oldRig.launches);host=replacement}
        waitCamera(changes)
        ui.runOnIdle{
            assertTrue(oldRig.removed());oldRig.result(write=false)
            assertEquals(0,newRig.launches);assertEquals(0,oldFactory.get())
        }
        ui.onNodeWithText("Enviar anexo").assertDoesNotExist()
        ui.onNodeWithText("Gravar áudio").assertIsEnabled().performClick()
        ui.waitUntil(6000){started.get()==1}
        assertEquals(0,oldFactory.get());assertEquals(1,newFactory.get())
        ui.onNodeWithText("Cancelar gravação").performClick()
        ui.runOnIdle{host=null}
        ui.onNodeWithText("Tirar foto").assertDoesNotExist()
        // Do not tap the ordinary legacy recorder; it is not configured for
        // this synthetic host. No actual microphone/permission is exercised.
        assertFalse(calls.any{it.contains("/rpc/send_message") || it.contains("/storage/")})
    }
}
