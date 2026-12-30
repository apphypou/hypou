package app.hypou.comms

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.URL
import java.security.cert.Certificate
import javax.net.ssl.HttpsURLConnection

class AndroidChatTextRecoveryTest {
    private val owner="00000000-0000-4000-8000-000000000001"
    private val other="00000000-0000-4000-8000-000000000002"
    private val thread="00000000-0000-4000-8000-000000000003"
    private val request="00000000-0000-4000-8000-000000000004"
    private val session="00000000-0000-4000-8000-000000000005"
    private val newSession="00000000-0000-4000-8000-000000000006"
    private val origin="https://fixture.example.invalid"
    private val p=PendingSend(owner,thread,request,"Texto confirmado? 😀")
    private class Memory { var data:String?=null;var writes=0;var failDelete=false
        fun load()=data
        fun store(value:String?){if(value==null && failDelete)error("disk");writes++;data=value}
        fun journal()=AndroidChatTextJournal(::load,::store)
    }
    private fun checkpoint(j:ChatTextRecoveryJournal,sid:()->String?={session})=
        AndroidChatTextCheckpoint(j,origin,owner,{token->token.takeIf{it==session || it==newSession}}, {sid()})

    @Test fun attemptedTextRestoresOnlySameScopeAndExactRequestAcrossRecreation()=runBlocking{
        val memory=Memory();val first=checkpoint(memory.journal())
        assertNull(first.load(thread){true});assertEquals(0,memory.writes)
        assertTrue(first.retain(p){true});assertNotNull(memory.data)
        assertFalse(memory.data!!.contains(session));assertFalse(memory.data!!.contains("Texto confirmado"))
        val second=checkpoint(memory.journal())
        assertEquals(p,second.load(thread){true})
        assertNull(second.load(other){true})
        assertFalse(second.retain(p.copy(request=newSession)){true})
        assertTrue(second.discard(p){true});assertNull(memory.data)
    }
    @Test fun sameOwnerNewSessionAndDifferentOwnerCannotRestorePriorText()=runBlocking{
        val memory=Memory();val journal=memory.journal();val first=checkpoint(journal)
        first.retain(p){true}
        val next=checkpoint(journal){newSession}
        assertNull(next.load(thread){true});assertNull(memory.data)
        var rejected=false
        try{first.retain(p){true}}catch(_:Exception){rejected=true}
        assertTrue(rejected)
        next.retain(p){true}
        val otherScope=androidChatTextScope(origin,other,newSession)
        val current=checkNotNull(journal.admit(otherScope,journal.generation()))
        assertNull(journal.load(otherScope,current,thread));assertNull(memory.data)
    }
    @Test fun logoutRetiresGenerationAndOldWriterCannotRecreate()=runBlocking{
        val memory=Memory();val j=memory.journal();val ck=checkpoint(j)
        ck.retain(p){true};j.retireAll();assertNull(memory.data)
        var rejected=false
        try{ck.retain(p){true}}catch(_:Exception){rejected=true}
        assertTrue(rejected);assertNull(memory.data)
    }
    @Test fun failedErasureBlocksOldLeaseAndRequiresActualDeletionBeforeNewAdmission()=runBlocking{
        val memory=Memory();val j=memory.journal();val first=checkpoint(j)
        first.retain(p){true};memory.failDelete=true
        try{j.retireAll();fail()}catch(_:IllegalStateException){}
        var rejected=false
        try{checkpoint(j){newSession}.load(thread){true}}catch(_:IllegalStateException){rejected=true}
        assertTrue(rejected)
        memory.failDelete=false
        assertNull(checkpoint(j){newSession}.load(thread){true});assertNull(memory.data)
    }
    @Test fun authoritativeDenialBeforeAdmissionRetiresExactPersistedAttempt()=runBlocking{
        val memory=Memory()
        checkpoint(memory.journal()).retain(p){true}
        val fresh=checkpoint(memory.journal())
        // No recovery load/admission occurred; only the admitted session correlation.
        fresh.capture{true}
        assertTrue(fresh.matchesCapturedIdentity(ChatIdentity(owner,session)))
        assertFalse(fresh.stillAdmitted())
        assertTrue(fresh.retire());assertNull(memory.data)
        assertNull(checkpoint(memory.journal()).load(thread){true})
    }
    @Test fun absentCaptureCannotClaimErasureAndStaleCaptureCannotEraseNewerScope()=runBlocking{
        val memory=Memory();val journal=memory.journal()
        val old=checkpoint(journal);old.retain(p){true}
        val unbound=checkpoint(journal)
        assertFalse(unbound.retire());assertNotNull(memory.data)
        val stale=checkpoint(journal);stale.capture{true}
        val next=checkpoint(journal){newSession}
        val newer=p.copy(request=session,content="Novo envio")
        assertTrue(next.retain(newer){true})
        assertFalse(stale.retire())
        assertEquals(newer,next.load(thread){true})
    }
    @Test fun preAdmissionDenialForeignPersistedScopeNeverErased()=runBlocking{
        val memory=Memory()
        checkpoint(memory.journal()).retain(p){true}
        val otherScope=checkpoint(memory.journal()){newSession}
        otherScope.capture{true}
        assertFalse(otherScope.retire());assertNotNull(memory.data)
        assertEquals(p,checkpoint(memory.journal()).load(thread){true})
    }
    @Test fun capturedSessionDriftRefusesBeforeGatewayRead()=runBlocking{
        val memory=Memory();val ck=checkpoint(memory.journal());ck.capture{true}
        var opened=0
        val g=AndroidCommsGateway(origin,"fixture-public",owner,{ChatIdentity(owner,newSession)},{_,_->CommsSubscription{}},
            {url->opened++;Local(url,200,"[]")})
        var refused=false
        try{g.messagesScoped(thread,null,{true},ck::matchesCapturedIdentity)}catch(_:Exception){refused=true}
        assertTrue(refused);assertEquals(0,opened)
    }
    @Test fun malformedOversizedAndForeignRecordsFailClosed(){
        val scope=androidChatTextScope(origin,owner,session)
        val image=AndroidChatTextCodec.Image(scope,listOf(p))
        val raw=AndroidChatTextCodec.encode(image)
        assertEquals(image,AndroidChatTextCodec.decode(raw))
        for(bad in listOf(raw+"A",raw.dropLast(1),"not-base64","A".repeat(350_001))){
            var rejected=false
            try{AndroidChatTextCodec.decode(bad)}catch(_:Exception){rejected=true}
            assertTrue(rejected)
        }
        for(attempt in listOf(p.copy(account=other),p.copy(content=""),p.copy(content="x".repeat(4001)),
            p.copy(content=" leading"),p.copy(thread="not-a-thread"))){
            var rejected=false
            try{AndroidChatTextCodec.encode(AndroidChatTextCodec.Image(scope,listOf(attempt)))}catch(_:Exception){rejected=true}
            assertTrue(rejected)
        }
    }
    @Test fun exactDiscardCannotClearNewOrOtherAttempt()=runBlocking{
        val memory=Memory();val ck=checkpoint(memory.journal());ck.retain(p){true}
        assertFalse(ck.discard(p.copy(request=newSession)){true})
        assertEquals(p,ck.load(thread){true})
        assertTrue(ck.discard(p){true});assertNull(memory.data)
    }
    @Test fun reducerRestoreRequiresTermsAndNeverPreparesDifferentRequest(){
        val engine=CommsSession(owner);engine.open(thread)
        assertFalse(engine.restorePending(p));engine.setTerms(true)
        assertFalse(engine.restorePending(p.copy(account=other)))
        assertFalse(engine.restorePending(p.copy(thread=other)))
        assertTrue(engine.restorePending(p));assertEquals(p,engine.retry())
        assertEquals(p,engine.prepareSend(p.content,newSession))
        assertFalse(engine.discardPending(p.copy(request=newSession)))
        assertTrue(engine.discardPending(p));assertNull(engine.retry())
    }

    private class Local(url:URL,private val status:Int,private val raw:String,
        private val onOutput:()->Unit={},private val onStatus:()->Unit={}):HttpsURLConnection(url){
        val sent=ByteArrayOutputStream()
        val outputs=java.util.concurrent.atomic.AtomicInteger();val statuses=java.util.concurrent.atomic.AtomicInteger()
        override fun connect()=Unit
        override fun disconnect()=Unit
        override fun usingProxy()=false
        override fun getResponseCode():Int{statuses.incrementAndGet();onStatus();return status}
        override fun getInputStream()=ByteArrayInputStream(raw.toByteArray())
        override fun getOutputStream():ByteArrayOutputStream{outputs.incrementAndGet();onOutput();return sent}
        override fun getCipherSuite()="fixture"
        override fun getLocalCertificates():Array<Certificate>?=null
        override fun getServerCertificates():Array<Certificate> = emptyArray()
    }
    private fun receipt(content:String=p.content,account:String=owner)=
        """[{"id":"$other","conversation_id":"$thread","sender_id":"$account","request_id":"$request","message_type":"text","content":"$content","created_at":"2026-12-29T12:01:00Z","deleted_at":null}]"""
    private val terms="""[{"user_id":"$owner","chat_terms_accepted_at":"2026-12-29T11:00:00Z"}]"""
    @Test fun exactReadBeforeExplicitRetryAvoidsDuplicateSendIfAlreadyConfirmed()=runBlocking{
        val calls=mutableListOf<Local>()
        val g=AndroidCommsGateway(origin,"fixture-public",owner,{ChatIdentity(owner,session)},{_,_->CommsSubscription{}},
            {url->Local(url,200,receipt()).also{calls+=it}})
        assertNotNull(g.sendCheckpointedText(p,{true},{it.accessToken==session}))
        assertEquals(listOf("GET"),calls.map{it.requestMethod})
        assertEquals("/rest/v1/messages",calls.single().url.path)
        val options=java.net.URLDecoder.decode(calls.single().url.query,"UTF-8").split("&").toSet()
        assertTrue(options.containsAll(setOf("conversation_id=eq.$thread","sender_id=eq.$owner","request_id=eq.$request","message_type=eq.text","limit=2")))
    }
    @Test fun unconfirmedExplicitAttemptWritesOnceAndOnlyReadsAfterLostResponse()=runBlocking{
        val calls=mutableListOf<Local>()
        val match="00000000-0000-4000-8000-000000000007"
        val conversation="""[{"id":"$thread","match_id":"$match"}]"""
        val negotiation="""[{"id":"$match","user_a_id":"$owner","user_b_id":"$other","status":"accepted"}]"""
        val g=AndroidCommsGateway(origin,"fixture-public",owner,{ChatIdentity(owner,session)},{_,_->CommsSubscription{}},
            {url->val result=when(calls.size){
                0->{assertEquals("/rest/v1/messages",url.path);200 to "[]"}
                1->{assertEquals("/rest/v1/profiles",url.path);200 to terms}
                2->{assertEquals("/rest/v1/conversations",url.path);200 to conversation}
                3->{assertEquals("/rest/v1/matches",url.path);200 to negotiation}
                4->{assertEquals("/rest/v1/rpc/send_message",url.path);500 to ""}
                5->{assertEquals("/rest/v1/messages",url.path);200 to receipt()}
                else->error("Unexpected retry or request")
            }
                Local(url,result.first,result.second).also{calls+=it}})
        assertNotNull(g.sendCheckpointedText(p,{true},{it.accessToken==session}))
        assertEquals(listOf("GET","GET","GET","GET","POST","GET"),calls.map{it.requestMethod})
        fun query(call:Local)=java.net.URLDecoder.decode(call.url.query,"UTF-8").split("&").toSet()
        assertEquals(setOf("id=eq.$thread","select=id,match_id","limit=2"),query(calls[2]))
        assertEquals(setOf("id=eq.$match","select=id,user_a_id,user_b_id,status","limit=2"),query(calls[3]))
        assertEquals(query(calls.first()),query(calls.last()))
        assertEquals(1,calls.count{it.requestMethod=="POST"})
        val sent=org.json.JSONObject(calls[4].sent.toString("UTF-8"))
        assertEquals(request,sent.getString("p_request_id"));assertEquals(p.content,sent.getString("p_content"))
        assertEquals(thread,sent.getString("p_conversation_id"));assertEquals(4,sent.length())
    }
    @Test fun foreignMalformedPartialOrWrongSessionNeverDispatches()=runBlocking{
        for((status,body) in listOf(200 to receipt(account=other),200 to receipt(content="Different"),206 to "[]")){
            val calls=mutableListOf<Local>()
            val g=AndroidCommsGateway(origin,"fixture-public",owner,{ChatIdentity(owner,session)},{_,_->CommsSubscription{}},
                {url->Local(url,status,body).also{calls+=it}})
            var denied=false
            try{g.sendCheckpointedText(p,{true},{it.accessToken==session})}catch(_:Exception){denied=true}
            assertTrue(denied);assertEquals(listOf("GET"),calls.map{it.requestMethod})
        }
        var opened=0
        val g=AndroidCommsGateway(origin,"fixture-public",owner,{ChatIdentity(owner,newSession)},{_,_->CommsSubscription{}},
            {url->opened++;Local(url,200,"[]")})
        var refused=false
        try{g.sendCheckpointedText(p,{true},{it.accessToken==session})}catch(_:Exception){refused=true}
        assertTrue(refused);assertEquals(0,opened)
    }
    @Test fun epochFlipBetweenInitialIdentityAndIoPreventsConnectionOpening()=runBlocking{
        val checks=java.util.concurrent.atomic.AtomicInteger();val opens=java.util.concurrent.atomic.AtomicInteger()
        val epoch=java.util.concurrent.atomic.AtomicLong()
        val g=AndroidCommsGateway(origin,"fixture-public",owner,{ChatIdentity(owner,session)},{_,_->CommsSubscription{}},
            {url->opens.incrementAndGet();Local(url,200,"[]")})
        var retired=false
        try{g.messagesScoped(thread,null,{true}){
            if(checks.incrementAndGet()==2)epoch.incrementAndGet()
            epoch.get()==0L
        }}catch(_:kotlinx.coroutines.CancellationException){retired=true}
        assertTrue(retired);assertEquals(0,opens.get())
    }

    @Test fun epochFlipAtOpenOrBodyAcquisitionNeverWritesOrRequestsStatus()=runBlocking{
        for(flipAtOpen in listOf(true,false)){
            val epoch=java.util.concurrent.atomic.AtomicLong()
            lateinit var opened:Local
            val g=AndroidCommsGateway(origin,"fixture-public",owner,{ChatIdentity(owner,session)},{_,_->CommsSubscription{}},
                {url->
                    Local(url,204,"",onOutput={if(!flipAtOpen)epoch.incrementAndGet()}).also{
                        opened=it;if(flipAtOpen)epoch.incrementAndGet()
                    }
                })
            var retired=false
            try{g.inboxDetails(null,false,{true}){epoch.get()==0L}}catch(_:kotlinx.coroutines.CancellationException){retired=true}
            assertTrue(retired);assertEquals(if(flipAtOpen)0 else 1,opened.outputs.get())
            assertEquals(0,opened.sent.size());assertEquals(0,opened.statuses.get())
        }
    }

    @Test fun epochFlipAtDeniedStatusIsNotAuthoritative()=runBlocking{
        for(status in listOf(401,403)){
            val epoch=java.util.concurrent.atomic.AtomicLong()
            lateinit var opened:Local
            val g=AndroidCommsGateway(origin,"fixture-public",owner,{ChatIdentity(owner,session)},{_,_->CommsSubscription{}},
                {url->Local(url,status,"",onStatus={epoch.incrementAndGet()}).also{opened=it}})
            var retired=false;var denied=false
            try{g.messagesScoped(thread,null,{true}){epoch.get()==0L}}
            catch(_:kotlinx.coroutines.CancellationException){retired=true}
            catch(_:ChatReadDenied){denied=true}
            assertTrue(retired);assertFalse(denied);assertEquals(1,opened.statuses.get())
        }
    }

    @Test fun providerSessionChangeAfterStatusIsNotDenialButSameSessionIs()=runBlocking{
        for(changed in listOf(true,false)){
            val token=java.util.concurrent.atomic.AtomicReference(session)
            val g=AndroidCommsGateway(origin,"fixture-public",owner,{ChatIdentity(owner,token.get())},{_,_->CommsSubscription{}},
                {url->Local(url,403,"",onStatus={if(changed)token.set(newSession)})})
            var retired=false;var denied=false
            try{g.messagesScoped(thread,null,{true}){it.accessToken==session}}
            catch(_:kotlinx.coroutines.CancellationException){retired=true}
            catch(_:ChatReadDenied){denied=true}
            assertEquals(changed,retired);assertEquals(!changed,denied)
        }
    }

}
