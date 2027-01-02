package app.hypou.comms

import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.URLEncoder
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.ssl.HttpsURLConnection

data class ChatIdentity(val accountId:String,val accessToken:String)
internal enum class ChatWriteAuthority { OPEN, CLOSED, UNKNOWN }
internal class ChatWriteUnavailable:IllegalStateException("Conversa indisponível para novos envios.")
/** A real, exact-current HTTP message read. An authenticated denial is not a
 * successful empty page; other transport/parse/cancellation errors still throw. */
internal sealed interface AndroidMessageReadOutcome {
    data class Allowed(val messages:List<CommsMessage>):AndroidMessageReadOutcome
    data object ConfirmedHttpDenied:AndroidMessageReadOutcome
}
/** An authenticated receipt write is confirmed only by an admitted successful
 * response. A rejected write neither revokes a successful message read nor
 * admits a subsequent opening marker. This is not the message-read outcome. */
internal enum class AndroidReadReceiptOutcome { CONFIRMED, CONFIRMED_HTTP_DENIED, REJECTED_HTTP_STATUS }
private sealed interface ChatHttpOutcome {
    data class Payload(val value:String):ChatHttpOutcome
    data object ConfirmedHttpDenied:ChatHttpOutcome
    data object RejectedReceiptStatus:ChatHttpOutcome
}
/** No bearer is exposed by this capability. It only re-checks an already
 * admitted, current local attachment authority. */
internal class ChatLocalAttachmentPermit(private val verify:suspend ()->Boolean){
    suspend fun valid():Boolean=verify()
}
internal class ChatAuthorityDecision(val authority:ChatWriteAuthority,val localAttachment:ChatLocalAttachmentPermit?,
    val denied:Boolean=false,val captureWitness:ChatCameraCaptureWitness?=null) {
    init {
        require(!denied || (authority==ChatWriteAuthority.UNKNOWN && localAttachment==null && captureWitness==null))
        require(captureWitness==null || (authority==ChatWriteAuthority.OPEN && localAttachment!=null))
    }
}

/** Separate from a write/head permit: one captured, local-only camera identity
 * may survive the expected external Activity stop. It cannot authorize a
 * read, write, stream, launch or publication by itself. Its caller must bind
 * the route to the exact attachment form/member generation (not the renewed
 * foreground/head epoch). Any observed retirement is sticky. */
internal fun exactCameraCaptureWitness(
    route:()->Boolean, expectedIdentityCurrent:()->Boolean,
    localCredentialCurrent:suspend ()->Boolean
):ChatCameraCaptureWitness {
    val alive=AtomicBoolean(true)
    fun current():Boolean {
        if(!alive.get())return false
        val ok=try{route() && expectedIdentityCurrent() && route()}
            catch(e:kotlinx.coroutines.CancellationException){alive.set(false);throw e}
            catch(_:Exception){false}
        if(!ok)alive.set(false)
        return ok && alive.get()
    }
    suspend fun sameCredential():Boolean {
        if(!current())return false
        return try {
            val ok=localCredentialCurrent() && current()
            if(!ok)alive.set(false)
            ok && alive.get()
        }catch(e:kotlinx.coroutines.CancellationException){alive.set(false);throw e}
        catch(_:Exception){alive.set(false);false}
    }
    return ChatCameraCaptureWitness(::current,::sameCredential)
}
/** Bearer tokens are read per request; redirect following is off. Observer supplied by
 * authenticated Supabase Realtime host, never replaced by an imaginary local receipt. */
class AndroidCommsGateway internal constructor(baseURL:String,private val publishableKey:String,override val account:String,
    private val identity:suspend ()->ChatIdentity,
    private val changes:(String,()->Unit)->CommsSubscription,
    private val open:(java.net.URL)->HttpsURLConnection,
    private val localCredentialCurrent:(suspend (String)->Boolean)?=null):CommsGateway, AndroidChatFiles, ChatAdministration, AndroidMissedCallHistorySource, AndroidBulkArchiveSource {
    constructor(baseURL:String,publishableKey:String,account:String,identity:suspend ()->ChatIdentity,changes:(String,()->Unit)->CommsSubscription)
        :this(baseURL,publishableKey,account,identity,changes,{it.openConnection() as HttpsURLConnection})
    companion object {
        /** Android host supplies an exact no-network current-member/vault check.
         * The existing constructor stays compatible; without this capability a
         * real gateway cannot open a selected local provider stream. */
        fun withLocalAttachmentCredential(baseURL:String,publishableKey:String,account:String,
            identity:suspend ()->ChatIdentity,changes:(String,()->Unit)->CommsSubscription,
            localCredentialCurrent:suspend (String)->Boolean):AndroidCommsGateway =
            AndroidCommsGateway(baseURL,publishableKey,account,identity,changes,
                {it.openConnection() as HttpsURLConnection},localCredentialCurrent)
    }
    // One gateway is owned by one admitted host member; route remounts reuse it.
    // Do not key by rotating bearer, and never persist an attempted archive.
    // Opaque invalidation only: one token per confirmed, exact-fenced read PATCH.
    // Never exposes a conversation, credential, response or optimistic count.
    private val unreadReceiptSignal=MutableStateFlow<Any?>(null)
    val unreadReceiptRefresh:StateFlow<Any?> = unreadReceiptSignal.asStateFlow()
    private val archiveMutex=Mutex()
    private val archiveAttempts=java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val base=URI(baseURL)
    init {require(base.scheme=="https" && base.host!=null && base.userInfo==null && base.port in listOf(-1,443) && base.path in listOf("","/") && base.query==null && base.fragment==null && publishableKey.isNotBlank())}
    private suspend fun credential():ChatIdentity {
        kotlinx.coroutines.currentCoroutineContext().ensureActive()
        return identity().also { require(it.accountId.equals(account,true) && it.accessToken.isNotBlank()) }
    }
    private suspend fun request(path:String,method:String="GET",q:Map<String,String> = emptyMap(),body:JSONObject?=null,prefer:String?=null,
                                stillCurrent:(()->Boolean)?=null,responseLimit:Int?=null, boundedStatus:Int=200,identityCurrent:((ChatIdentity)->Boolean)?=null,
                                beforeBodyDispatch:(()->Unit)?=null):String =
        when(val outcome=requestOutcome(path,method,q,body,prefer,stillCurrent,responseLimit,boundedStatus,identityCurrent,beforeBodyDispatch,false)){
            is ChatHttpOutcome.Payload->outcome.value
            ChatHttpOutcome.ConfirmedHttpDenied->throw ChatReadDenied()
            ChatHttpOutcome.RejectedReceiptStatus->error("Unexpected receipt outcome.")
        }
    /** Only the exact HTTP status branch yields ConfirmedHttpDenied; injected
     * exceptions and cancellation remain exceptional for compatibility. */
    private suspend fun requestOutcome(path:String,method:String,q:Map<String,String>,body:JSONObject?,prefer:String?,
        stillCurrent:(()->Boolean)?,responseLimit:Int?,boundedStatus:Int,identityCurrent:((ChatIdentity)->Boolean)?,
        beforeBodyDispatch:(()->Unit)?,receiptStatusOutcome:Boolean):ChatHttpOutcome {
        // This opt-in is private and restricted to the existing mark-read PATCH,
        // never a message/terms read or any other mutation.
        require(!receiptStatusOutcome || path=="/rest/v1/messages" && method=="PATCH" &&
            q.keys==setOf("conversation_id","sender_id","read_at") && q["sender_id"]=="neq.$account" &&
            q["read_at"]=="is.null" && body!=null && prefer==null && responseLimit==null &&
            boundedStatus==200 && beforeBodyDispatch==null)
        // Optional atomic route + session-generation lease. Check the exact credential at
        // every boundary before an operation can acquire the body stream, write, or dispatch.
        // A request already dispatched cannot be undone; its stale result is never authoritative.
        fun currentRoute(){if(stillCurrent?.invoke()==false)throw kotlinx.coroutines.CancellationException("Opening route retired.")}
        fun currentIdentity(value:ChatIdentity){
            currentRoute()
            if(identityCurrent?.invoke(value)==false)throw kotlinx.coroutines.CancellationException("Chat session retired.")
            currentRoute()
        }
        currentRoute();val current=credential();currentIdentity(current)
        val query=q.entries.joinToString("&"){(k,v)->URLEncoder.encode(k,"UTF-8")+"="+URLEncoder.encode(v,"UTF-8")}
        // A denied HTTP result is carried as a typed internal absence from IO.
        // Revalidate the same admitted session on the caller before declaring it
        // authoritative; do not launch an exceptional status result from IO.
        suspend fun confirmedDenial(){
            if(identityCurrent!=null){
                currentIdentity(current)
                val after=try{credential()}catch(x:kotlinx.coroutines.CancellationException){throw x}
                    catch(_:Exception){throw kotlinx.coroutines.CancellationException("Chat session no longer confirmed.")}
                currentIdentity(after);currentIdentity(current)
            }
        }
        val result:ChatHttpOutcome = try { withContext(Dispatchers.IO) {
            suspend fun permit(){
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                currentIdentity(current)
                if(identityCurrent!=null){
                    // An exact-bound status/dispatch must see the still installed
                    // credential at each IO boundary, not merely the earlier capture.
                    val live=try{credential()}
                        catch(e:kotlinx.coroutines.CancellationException){throw e}
                        catch(_:Exception){throw kotlinx.coroutines.CancellationException("Chat session no longer confirmed.")}
                    currentIdentity(live);currentIdentity(current)
                }
            }
            permit()
            val conn=open(base.resolve(path+(if(query.isEmpty()) "" else "?"+query)).toURL())
            try {
                permit();conn.instanceFollowRedirects=false;conn.connectTimeout=8000;conn.readTimeout=8000;conn.requestMethod=method
                conn.setRequestProperty("Authorization","Bearer "+current.accessToken);conn.setRequestProperty("apikey",publishableKey)
                if(prefer!=null)conn.setRequestProperty("Prefer",prefer)
                if(body!=null){
                    val payload=body.toString().toByteArray(Charsets.UTF_8)
                    permit();conn.doOutput=true;conn.setRequestProperty("Content-Type","application/json")
                    permit();beforeBodyDispatch?.invoke()
                    conn.outputStream.use{out->permit();out.write(payload);permit()}
                }
                permit()
                val status=conn.responseCode
                permit()
                if(status==401 || status==403)return@withContext ChatHttpOutcome.ConfirmedHttpDenied
                // Only the exact read-receipt write opt-in observes an ordinary
                // rejected HTTP status without constructing an exception on IO.
                if(receiptStatusOutcome && status in 300..599)return@withContext ChatHttpOutcome.RejectedReceiptStatus
                check(if(responseLimit==null)status in 200..299 else status==boundedStatus) {"Não foi possível confirmar a solicitação."}
                permit()
                val raw=if(responseLimit==null)conn.inputStream.bufferedReader(Charsets.UTF_8).use{it.readText()}
                else conn.inputStream.use{readMissedCallUtf8(it,responseLimit)}
                permit();ChatHttpOutcome.Payload(raw)
            } finally { conn.disconnect() }
        }} catch(e:ChatReadDenied){
            // Keep injected/legacy gateway denials consistent with the exact fence.
            confirmedDenial();throw e
        }
        when(result){
            ChatHttpOutcome.ConfirmedHttpDenied,ChatHttpOutcome.RejectedReceiptStatus->{
                // Receipt outcome must not cross a retired caller-side route
                // even when its caller has only a route fence (no identity fence).
                if(receiptStatusOutcome)currentRoute()
                confirmedDenial()
                if(receiptStatusOutcome)currentRoute()
                return result
            }
            is ChatHttpOutcome.Payload->{
                val after=credential() // Drop a late response after account replacement, including private media URLs.
                currentIdentity(after);currentIdentity(current)
                if(receiptStatusOutcome && stillCurrent!=null && identityCurrent!=null){
                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                    unreadReceiptSignal.value=Any()
                }
                return result
            }
        }
    }
    /** Exact bearer for the whole fresh authority/dispatch sequence. */
    private suspend fun authorityIdentity(stillCurrent:(()->Boolean)?,identityCurrent:((ChatIdentity)->Boolean)?,
        capture:((ChatIdentity)->Unit)?=null): (ChatIdentity)->Boolean {
        if(stillCurrent?.invoke()==false)throw kotlinx.coroutines.CancellationException("Chat route retired.")
        val expected=credential()
        fun bound(value:ChatIdentity)=value==expected &&
            stillCurrent?.invoke()!=false && identityCurrent?.invoke(value)!=false
        if(!bound(expected))throw kotlinx.coroutines.CancellationException("Chat session retired.")
        capture?.invoke(expected)
        return ::bound
    }
    private suspend fun readWriteAuthorityBound(thread:String,stillCurrent:(()->Boolean)?,bound:(ChatIdentity)->Boolean):ChatWriteAuthority {
        // Fixed flat projections permit strict bounded JSON (including duplicate keys).
        // Status must belong to the exact matched negotiation and current participant.
        return try {
            require(ChatMediaRules().validMessageId(thread) && ChatMediaRules().validMessageId(account))
            val conv=MissedCallStrictRows(request("/rest/v1/conversations",q=mapOf(
                "id" to "eq."+thread,"select" to "id,match_id","limit" to "2"),
                stillCurrent=stillCurrent,responseLimit=4096,identityCurrent=bound),1).parse().single()
            check(conv.keys==setOf("id","match_id") && conv["id"]==thread)
            val matchId=checkNotNull(conv["match_id"]);check(ChatMediaRules().validMessageId(matchId))
            val match=MissedCallStrictRows(request("/rest/v1/matches",q=mapOf(
                "id" to "eq."+matchId,"select" to "id,user_a_id,user_b_id,status","limit" to "2"),
                stillCurrent=stillCurrent,responseLimit=4096,identityCurrent=bound),1).parse().single()
            check(match.keys==setOf("id","user_a_id","user_b_id","status") && match["id"]==matchId)
            val userA=checkNotNull(match["user_a_id"]);val userB=checkNotNull(match["user_b_id"])
            check(ChatMediaRules().validMessageId(userA) && ChatMediaRules().validMessageId(userB) && !userA.equals(userB,true))
            check(userA.equals(account,true) xor userB.equals(account,true))
            requireNotNull(ChatSafetyRules().target(account,userA,userB))
            if(stillCurrent?.invoke()==false || !bound(credential()))throw kotlinx.coroutines.CancellationException("Chat authority retired.")
            when(match["status"]){
                "accepted","completed"->ChatWriteAuthority.OPEN
                "cancelled","rejected","pending","proposal"->ChatWriteAuthority.CLOSED
                else->ChatWriteAuthority.UNKNOWN
            }
        }catch(e:kotlinx.coroutines.CancellationException){throw e}
        // Only an actual exact-current authenticated 401/403 is a denial.
        // Absent, invalid, closed and unavailable status are read-only, never
        // grounds for retiring an uncertain local attempted message.
        catch(e:ChatReadDenied){throw e}
        catch(_:Exception){ChatWriteAuthority.UNKNOWN}
    }
    internal suspend fun writeAuthority(thread:String,stillCurrent:(()->Boolean)?=null,
        identityCurrent:((ChatIdentity)->Boolean)?=null,captureRouteCurrent:(()->Boolean)?=null):ChatAuthorityDecision {
        var captured:ChatIdentity?=null
        val bound=authorityIdentity(stillCurrent,identityCurrent){captured=it}
        val status=try{readWriteAuthorityBound(thread,stillCurrent,bound)}
            catch(_:ChatReadDenied){
                // Presentation consumes this exact verified denial explicitly;
                // closed, malformed and unavailable authority remain distinct.
                return ChatAuthorityDecision(ChatWriteAuthority.UNKNOWN,null,denied=true)
            }
        val local=localCredentialCurrent
        val expected=checkNotNull(captured)
        val permit=if(status==ChatWriteAuthority.OPEN && local!=null)ChatLocalAttachmentPermit{
            // This callback is injected by the exact HostMember and is local
            // vault comparison only; do not invoke credential()/identity() here.
            try{bound(expected) && local(expected.accessToken) && bound(expected)}
            catch(e:kotlinx.coroutines.CancellationException){throw e}
            catch(_:Exception){false}
        }else null
        // Do not widen the original head-bound permit. The optional capture
        // witness has no transport capability; the coordinator requires a fresh
        // distinct head + local permit after an expected external stop.
        val capture=if(permit!=null && local!=null && captureRouteCurrent!=null && bound(expected))
            exactCameraCaptureWitness(captureRouteCurrent,{identityCurrent?.invoke(expected)!=false},{local(expected.accessToken)})
                .takeIf{it.current()}
            else null
        return ChatAuthorityDecision(status,permit,captureWitness=capture)
    }

    private suspend fun requireWriteAuthority(thread:String,stillCurrent:(()->Boolean)?,bound:(ChatIdentity)->Boolean){
        if(readWriteAuthorityBound(thread,stillCurrent,bound)!=ChatWriteAuthority.OPEN)throw ChatWriteUnavailable()
    }

    override suspend fun missedCallHistory(stillCurrent:()->Boolean):List<AndroidMissedCall> =
        AndroidMissedCallReader(account,AndroidMissedCallRead{path,q,limit->
            request(path,q=q,stillCurrent=stillCurrent,responseLimit=limit)
        }).load(stillCurrent)
    private fun JSONObject.stringOrNull(k:String) = if(isNull(k)) null else getString(k)
    private fun row(j:JSONObject)=CommsMessage(j.getString("id"),j.getString("conversation_id"),j.getString("sender_id"),j.getString("created_at"),
        j.optString("content",""),j.getString("message_type"),!j.isNull("deleted_at"),j.stringOrNull("request_id"),j.stringOrNull("media_url"),j.stringOrNull("read_at"))
    override suspend fun inbox(before:ChatPageKey?)=inboxMode(before,false)
    override suspend fun inboxMode(before:ChatPageKey?,archived:Boolean):List<CommsThread> =
        inboxDetails(before,archived).map { it.thread }

    internal suspend fun inboxDetails(before:ChatPageKey?,archived:Boolean,stillCurrent:(()->Boolean)?=null,
        identityCurrent:((ChatIdentity)->Boolean)?=null):List<AndroidInboxDetail>{
        val b=JSONObject().put("p_mode",if(archived)"archived" else "main").put("p_limit",30);if(before!=null)b.put("p_before",before.stamp).put("p_before_id",before.id)
        val a=JSONArray(request("/rest/v1/rpc/conversation_page","POST",body=b,stillCurrent=stillCurrent,identityCurrent=identityCurrent))
        val entries=List(a.length()) {
            val j=a.getJSONObject(it)
            val t=CommsThread(j.getString("id"),j.optJSONObject("other_user")?.stringOrNull("display_name")?.takeIf(String::isNotBlank)?:"Usuário",j.getString("last_message_at"),j.getInt("unread_count"))
            val m=j.optJSONObject("last_message")
            // Do not guess ownership, reuse another conversation's preview or expose media paths.
            val preview=if(m!=null && m.isNull("conversation_id")) null else AndroidInboxDetail.caption(
                t,account,m?.stringOrNull("conversation_id"),m?.stringOrNull("sender_id"),
                m?.stringOrNull("message_type"),m?.stringOrNull("content"),m!=null && !m.isNull("deleted_at"),
                j.optJSONObject("my_item")?.stringOrNull("name"),j.optJSONObject("other_item")?.stringOrNull("name"),
                j.optBoolean("cash_only",false))
            val hype=AndroidInboxDetail.newHypeTitle(j.opt("match_status") as? String,
                j.has("last_message") && j.isNull("last_message"),j.has("hype_opened_at") && j.isNull("hype_opened_at"),
                j.optJSONObject("other_item")?.opt("name") as? String)
            AndroidInboxDetail(t,preview,hype)
        }
        val counts=entries.groupingBy{it.thread.id.lowercase()}.eachCount()
        return entries.map{if(counts[it.thread.id.lowercase()]!=1)it.copy(newHypeTitle=null) else it}
    }
    override suspend fun messages(thread:String,before:ChatPageKey?):List<CommsMessage> = messagesScoped(thread,before)
    internal suspend fun messagesScoped(thread:String,before:ChatPageKey?,stillCurrent:(()->Boolean)?=null,
        identityCurrent:((ChatIdentity)->Boolean)?=null):List<CommsMessage> =
        messageRows(request("/rest/v1/messages",q=messageQuery(thread,before),stillCurrent=stillCurrent,identityCurrent=identityCurrent))
    /** Deliberately requires both fences. Unbound public/legacy callers retain
     * their original throwing API; the screen must capture a durable identity
     * and exact route/head lease before using this result-style message read. */
    internal suspend fun messagesScopedOutcome(thread:String,before:ChatPageKey?,stillCurrent:()->Boolean,
        identityCurrent:(ChatIdentity)->Boolean):AndroidMessageReadOutcome {
        // The durable caller fence is session-scoped; an old bearer from the
        // same session must not make a later credential's 401 authoritative.
        val bound=authorityIdentity(stillCurrent,identityCurrent)
        return when(val outcome=requestOutcome("/rest/v1/messages","GET",messageQuery(thread,before),null,null,
            stillCurrent,null,200,bound,null,false)){
            is ChatHttpOutcome.Payload->AndroidMessageReadOutcome.Allowed(messageRows(outcome.value))
            ChatHttpOutcome.ConfirmedHttpDenied->AndroidMessageReadOutcome.ConfirmedHttpDenied
            ChatHttpOutcome.RejectedReceiptStatus->error("Unexpected receipt outcome.")
        }
    }
    private fun messageRows(raw:String):List<CommsMessage>{
        val a=JSONArray(raw);return List(a.length()){row(a.getJSONObject(it))}
    }
    private fun messageQuery(thread:String,before:ChatPageKey?):Map<String,String>{
        val q=mutableMapOf("conversation_id" to "eq.$thread","order" to "created_at.desc,id.desc","limit" to "50","select" to "id,conversation_id,sender_id,created_at,content,message_type,deleted_at,request_id,media_url,read_at")
        if(before!=null){require(before.stamp.matches(Regex("[0-9T.Z:+-]{20,40}")) && before.id.matches(Regex("[0-9a-fA-F-]{36}")));val t=JSONObject.quote(before.stamp);q["or"]="(created_at.lt.$t,and(created_at.eq.$t,id.lt.${before.id}))"}
        return q
    }
    override suspend fun acceptedTerms():Boolean = acceptedTermsScoped()
    internal suspend fun acceptedTermsScoped(stillCurrent:(()->Boolean)?=null,identityCurrent:((ChatIdentity)->Boolean)?=null):Boolean {
        val a=JSONArray(request("/rest/v1/profiles",q=mapOf("user_id" to "eq.$account","select" to "user_id,chat_terms_accepted_at"),
            stillCurrent=stillCurrent,identityCurrent=identityCurrent));check(a.length()==1)
        val row=a.getJSONObject(0);check(row.getString("user_id").equals(account,true))
        return row.stringOrNull("chat_terms_accepted_at")?.let { ChatConsentTime.valid(it) } == true}
    private fun now():String {val f=java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",java.util.Locale.ROOT);f.timeZone=java.util.TimeZone.getTimeZone("UTC");return f.format(java.util.Date())}
    override suspend fun acceptTerms(){request("/rest/v1/profiles","PATCH",mapOf("user_id" to "eq.$account"),JSONObject().put("chat_terms_accepted_at",now()));check(acceptedTerms())}
    override suspend fun send(p:PendingSend):CommsMessage = sendScoped(p)
    internal suspend fun sendScoped(p:PendingSend,stillCurrent:(()->Boolean)?=null,
        identityCurrent:((ChatIdentity)->Boolean)?=null):CommsMessage {
        require(p.account==account)
        val bound=authorityIdentity(stillCurrent,identityCurrent)
        check(acceptedTermsScoped(stillCurrent,bound))
        requireWriteAuthority(p.thread,stillCurrent,bound)
        return row(JSONObject(request("/rest/v1/rpc/send_message","POST",body=JSONObject().put("p_conversation_id",p.thread)
            .put("p_content",p.content).put("p_message_type","text").put("p_request_id",p.request),
            stillCurrent=stillCurrent,identityCurrent=bound)))
    }
    /** Recovery lookup is owner + thread + request + kind, never a page guess. */
    internal suspend fun verifyTextAttempt(p:PendingSend,stillCurrent:()->Boolean,identityCurrent:(ChatIdentity)->Boolean):CommsMessage? {
        require(p.account==account && ChatMediaRules().validMessageId(p.thread) && ChatMediaRules().validMessageId(p.request))
        val rows=MissedCallStrictRows(request("/rest/v1/messages",q=mapOf(
            "conversation_id" to "eq.${p.thread}","sender_id" to "eq.$account",
            "request_id" to "eq.${p.request}","message_type" to "eq.text",
            "select" to "id,conversation_id,sender_id,request_id,message_type,content,created_at,deleted_at","limit" to "2"),
            stillCurrent=stillCurrent,responseLimit=32_768,identityCurrent=identityCurrent),1).parse()
        if(rows.isEmpty())return null
        val r=rows.single()
        check(r.keys==setOf("id","conversation_id","sender_id","request_id","message_type","content","created_at","deleted_at"))
        val id=checkNotNull(r["id"]);check(ChatMediaRules().validMessageId(id))
        check(r["conversation_id"]?.equals(p.thread,true)==true && r["sender_id"]?.equals(account,true)==true &&
            r["request_id"]?.equals(p.request,true)==true && r["message_type"]=="text")
        val stamp=checkNotNull(r["created_at"]);missedCallMicros(stamp)
        val deleted=r["deleted_at"]?.also{missedCallMicros(it)}!=null
        check(deleted || r["content"]==p.content)
        return CommsMessage(id,p.thread,account,stamp,if(deleted)"" else p.content,"text",deleted,p.request)
    }
    /** Once explicitly tapped, the exact journaled request may be submitted once.
     * A lost HTTP response gets one scoped read, never an automatic retry. */
    internal suspend fun sendCheckpointedText(p:PendingSend,stillCurrent:()->Boolean,identityCurrent:(ChatIdentity)->Boolean):CommsMessage? {
        require(p.account==account)
        val prior=verifyTextAttempt(p,stillCurrent,identityCurrent);if(prior!=null)return prior
        val bound=authorityIdentity(stillCurrent,identityCurrent)
        val terms=MissedCallStrictRows(request("/rest/v1/profiles",q=mapOf(
            "user_id" to "eq.$account","select" to "user_id,chat_terms_accepted_at","limit" to "2"),
            stillCurrent=stillCurrent,responseLimit=4096,identityCurrent=bound),1).parse().single()
        check(terms.keys==setOf("user_id","chat_terms_accepted_at") &&
            terms["user_id"]?.equals(account,true)==true && terms["chat_terms_accepted_at"]?.let(ChatConsentTime::valid)==true)
        requireWriteAuthority(p.thread,stillCurrent,bound)
        try{
            request("/rest/v1/rpc/send_message","POST",body=JSONObject().put("p_conversation_id",p.thread)
                .put("p_content",p.content).put("p_message_type","text").put("p_request_id",p.request),
                stillCurrent=stillCurrent,responseLimit=32_768,identityCurrent=bound)
        }catch(e:kotlinx.coroutines.CancellationException){throw e}
        catch(e:ChatReadDenied){throw e}
        catch(_:Exception){}
        return verifyTextAttempt(p,stillCurrent,bound)
    }
    override suspend fun read(thread:String)=readScoped(thread)
    internal suspend fun readScoped(thread:String,stillCurrent:(()->Boolean)?=null,identityCurrent:((ChatIdentity)->Boolean)?=null){
        request("/rest/v1/messages","PATCH",mapOf("conversation_id" to "eq.$thread","sender_id" to "neq.$account","read_at" to "is.null"),
            JSONObject().put("read_at",now()),stillCurrent=stillCurrent,identityCurrent=identityCurrent)
    }
    /** Internal result-style variant of the same PATCH. Legacy read/readScoped
     * still throw; cancellation and injected transport/body errors still throw.
     * No retry, new dispatch, authorization decision or opening write here. */
    internal suspend fun readReceiptOutcome(thread:String,stillCurrent:(()->Boolean)?,
        identityCurrent:((ChatIdentity)->Boolean)?):AndroidReadReceiptOutcome =
        when(requestOutcome("/rest/v1/messages","PATCH",mapOf("conversation_id" to "eq.$thread","sender_id" to "neq.$account","read_at" to "is.null"),
            JSONObject().put("read_at",now()),null,stillCurrent,null,200,identityCurrent,null,true)){
            is ChatHttpOutcome.Payload->AndroidReadReceiptOutcome.CONFIRMED
            ChatHttpOutcome.ConfirmedHttpDenied->AndroidReadReceiptOutcome.CONFIRMED_HTTP_DENIED
            ChatHttpOutcome.RejectedReceiptStatus->AndroidReadReceiptOutcome.REJECTED_HTTP_STATUS
        }
    /** Personal opening receipt, called only after an explicit thread opening and successful message read.
     * Fresh accepted-state and exact membership precede a single idempotent write. Never replay an uncertain write. */
    internal suspend fun markHypeOpened(thread:String,stillCurrent:()->Boolean):Boolean {
        fun currentRoute(){if(!stillCurrent())throw kotlinx.coroutines.CancellationException("Opening route retired.")}
        currentRoute();require(ChatMediaRules().validMessageId(thread))
        val selected=JSONArray(request("/rest/v1/conversations",q=mapOf("id" to "eq.$thread",
            "select" to "id,matches!inner(user_a_id,user_b_id,status)","limit" to "2"),stillCurrent=stillCurrent))
        currentRoute();check(selected.length()==1)
        val row=selected.getJSONObject(0);check((row.opt("id") as? String)?.equals(thread,true)==true)
        val match=row.getJSONObject("matches")
        requireNotNull(ChatSafetyRules().target(account,match.getString("user_a_id"),match.getString("user_b_id")))
        val status=match.opt("status") as? String
        check(status in setOf("accepted","completed","cancelled","rejected"))
        if(status!="accepted")return false
        val path="/rest/v1/conversation_hype_states"
        val filters=mapOf("conversation_id" to "eq.$thread","user_id" to "eq.$account",
            "select" to "conversation_id,user_id,opened_at","limit" to "2")
        suspend fun confirmed():Boolean {
            currentRoute();val rows=JSONArray(request(path,q=filters,stillCurrent=stillCurrent));currentRoute();check(rows.length()<=1)
            if(rows.length()==0)return false
            val proof=rows.getJSONObject(0)
            check((proof.opt("conversation_id") as? String)?.equals(thread,true)==true &&
                (proof.opt("user_id") as? String)?.equals(account,true)==true &&
                (proof.opt("opened_at") as? String)?.let(ChatConsentTime::valid)==true)
            return true
        }
        if(confirmed())return true
        currentRoute()
        // The lease is checked in each request before and after I/O. A failed/uncertain
        // POST is checked once; authentication denial never produces an apparent receipt.
        try{request(path,"POST",mapOf("on_conflict" to "conversation_id,user_id"),
            JSONObject().put("conversation_id",thread).put("user_id",account),"resolution=ignore-duplicates",stillCurrent=stillCurrent)}
        catch(e:kotlinx.coroutines.CancellationException){throw e}
        catch(e:ChatReadDenied){throw e}
        catch(_:Exception){}
        currentRoute();check(confirmed()){"Não foi possível confirmar a abertura."}
        return true
    }
    override suspend fun archiveSelected(ids:List<String>,stillCurrent:()->Boolean):AndroidArchiveBatchResult =
        archiveSelectedBound(ids,stillCurrent,null)
    internal suspend fun archiveSelectedBound(ids:List<String>,stillCurrent:()->Boolean,
        identityCurrent:((ChatIdentity)->Boolean)?):AndroidArchiveBatchResult =
        archiveBatch(ids,stillCurrent,authorityIdentity(stillCurrent,identityCurrent))
    /** The detail acts on the same personal archive receipt as a one-row batch.
     * It is independent of message-write authority (closed histories may archive).
     * Bind the exact admitted credential for the whole explicit action. */
    internal suspend fun archiveDetail(thread:String,stillCurrent:()->Boolean,
        identityCurrent:((ChatIdentity)->Boolean)?=null):AndroidArchiveBatchResult {
        val bound=authorityIdentity(stillCurrent,identityCurrent)
        // A direct/restored UUID is not an inbox membership receipt. Re-read
        // the exact match participants, but CLOSED is still personal archiveable.
        if(readWriteAuthorityBound(thread,stillCurrent,bound)==ChatWriteAuthority.UNKNOWN)throw ChatWriteUnavailable()
        return archiveBatch(listOf(thread),stillCurrent,bound)
    }
    private suspend fun archiveBatch(ids:List<String>,stillCurrent:()->Boolean,
        identityCurrent:((ChatIdentity)->Boolean)):AndroidArchiveBatchResult = archiveMutex.withLock {
        val path="/rest/v1/conversation_archives"
        var readDenied=false
        val result=AndroidArchiveBatch(account,read={id,permit->
            val raw=try{
                request(path,q=mapOf("user_id" to "eq.$account","conversation_id" to "eq.$id",
                    "select" to "user_id,conversation_id","limit" to "2"),stillCurrent=permit,responseLimit=4096,
                    identityCurrent=identityCurrent)
            }catch(e:ChatReadDenied){readDenied=true;throw e}
            // Only exact current readback retires an attempted marker. A missing,
            // malformed or unavailable receipt never authorizes another POST.
            if(AndroidArchiveSelection.exactReceipt(raw,account,id)){
                if(!permit())throw kotlinx.coroutines.CancellationException("Archive route retired.")
                archiveAttempts.remove(id.lowercase())
            }
            raw
        },write={id,permit->
            val key=id.lowercase()
            if(key !in archiveAttempts){
                val body=JSONObject().put("user_id",account).put("conversation_id",id)
                val response=request(path,"POST",mapOf("on_conflict" to "user_id,conversation_id"),body,
                    "resolution=ignore-duplicates,return=minimal",stillCurrent=permit,responseLimit=4096,boundedStatus=201,
                    identityCurrent=identityCurrent,beforeBodyDispatch={
                        // No suspension between the exact IO lease check and this
                        // process-local marker, before the first possible body dispatch.
                        if(!permit())throw kotlinx.coroutines.CancellationException("Archive route retired.")
                        check(archiveAttempts.add(key))
                    })
                check(response.isEmpty())
            }
            // A held thread reaches only the batch's following exact GET.
        }).submit(ids,stillCurrent)
        if(readDenied)throw ChatReadDenied()
        result
    }
    override suspend fun archive(thread:String,archived:Boolean){
        require(ChatMediaRules().validMessageId(thread))
        if(archived){
            check(archiveSelectedBound(listOf(thread),{true},null).confirmed==1)
            return
        }
        unarchiveBound(thread,{true},null)
    }
    internal suspend fun unarchiveBound(thread:String,stillCurrent:()->Boolean,
        identityCurrent:((ChatIdentity)->Boolean)?){
        require(AndroidArchiveSelection.valid(thread))
        val bound=authorityIdentity(stillCurrent,identityCurrent)
        archiveMutex.withLock {
            val path="/rest/v1/conversation_archives"
            val where=mapOf("user_id" to "eq.$account","conversation_id" to "eq.$thread")
            val key=thread.lowercase()
            if(key in archiveAttempts){
                // An archived inbox row alone cannot resolve a lost personal
                // archive receipt. Before the opposite mutation, prove the exact
                // current personal row; absent/invalid/unavailable remains HOLD.
                val raw=request(path,q=where+mapOf("select" to "user_id,conversation_id","limit" to "2"),
                    stillCurrent=stillCurrent,responseLimit=4096,identityCurrent=bound)
                check(AndroidArchiveSelection.exactReceipt(raw,account,thread))
                if(!stillCurrent() || !bound(credential()))throw kotlinx.coroutines.CancellationException("Archive route retired.")
                archiveAttempts.remove(key)
            }
            // For non-held rows this is the existing explicit DELETE+readback path.
            // Held rows reach it only after the exact archive receipt above.
            try{request(path,"DELETE",where,stillCurrent=stillCurrent,identityCurrent=bound)}
            catch(e:kotlinx.coroutines.CancellationException){throw e}
            catch(_:Exception){
                val rows=JSONArray(request(path,q=where+("select" to "conversation_id"),
                    stillCurrent=stillCurrent,identityCurrent=bound));check(rows.length()==0)
            }
        }
    }
    private suspend fun peer(thread:String):String {
        require(ChatMediaRules().validMessageId(thread))
        val rows=JSONArray(request("/rest/v1/conversations",q=mapOf("id" to "eq.$thread","select" to "id,matches!inner(user_a_id,user_b_id)")))
        check(rows.length()==1);val row=rows.getJSONObject(0);check(row.getString("id").equals(thread,true));val m=row.getJSONObject("matches")
        return requireNotNull(ChatSafetyRules().target(account,m.getString("user_a_id"),m.getString("user_b_id")))
    }
    override suspend fun report(thread:String,reason:String,description:String) {
        val rules=ChatSafetyRules();require(rules.validReason(reason));val other=peer(thread)
        val b=JSONObject().put("reporter_id",account).put("reported_user_id",other).put("reason",reason);if(description.isNotEmpty())b.put("description",description)
        try{request("/rest/v1/reports","POST",body=b)}
        catch(e:kotlinx.coroutines.CancellationException){throw e}
        catch(_:Exception){val rows=JSONArray(request("/rest/v1/reports",q=mapOf("reporter_id" to "eq.$account","reported_user_id" to "eq.$other","status" to "eq.pending","select" to "reason,description","limit" to "2")))
            check(rows.length()==1);val r=rows.getJSONObject(0);check(rules.sameReport(reason,description,r.getString("reason"),r.stringOrNull("description")))}
    }
    override suspend fun block(thread:String):String{
        val other=peer(thread);val path="/rest/v1/blocked_users"
        try{request(path,"POST",mapOf("on_conflict" to "blocker_id,blocked_id"),JSONObject().put("blocker_id",account).put("blocked_id",other),"resolution=ignore-duplicates")}
        catch(e:kotlinx.coroutines.CancellationException){throw e}
        catch(_:Exception){val rows=JSONArray(request(path,q=mapOf("blocker_id" to "eq.$account","blocked_id" to "eq.$other","select" to "blocked_id")))
            check(rows.length()==1 && rows.getJSONObject(0).getString("blocked_id").equals(other,true))}
        return other
    }
    private val mediaRules=ChatMediaRules()
    override suspend fun uploadMedia(f:SelectedChatFile,bytes:ByteArray) = uploadMediaScoped(f,bytes)
    internal suspend fun uploadMediaScoped(f:SelectedChatFile,bytes:ByteArray,stillCurrent:(()->Boolean)?=null,
        identityCurrent:((ChatIdentity)->Boolean)?=null) {
        require(f.owner.equals(account,true) && mediaRules.select(f.thread,f.owner,f.id,f.mime,bytes.size.toLong())==f)
        val bound=authorityIdentity(stillCurrent,identityCurrent)
        check(acceptedTermsScoped(stillCurrent,bound))
        requireWriteAuthority(f.thread,stillCurrent,bound)
        withContext(Dispatchers.IO) {
            suspend fun permit():ChatIdentity {
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                val me=try{credential()}
                    catch(e:kotlinx.coroutines.CancellationException){throw e}
                    catch(_:Exception){throw kotlinx.coroutines.CancellationException("Chat session no longer confirmed.")}
                if(!bound(me))throw kotlinx.coroutines.CancellationException("Chat session retired.")
                return me
            }
            suspend fun conn(path:String):HttpsURLConnection {
                val me=permit();val result=open(base.resolve(path).toURL())
                try {
                    permit()
                    return result.apply{
                        instanceFollowRedirects=false;connectTimeout=8000;readTimeout=45000
                        setRequestProperty("apikey",publishableKey);setRequestProperty("Authorization","Bearer "+me.accessToken)
                    }
                }catch(e:Exception){result.disconnect();throw e}
            }
            val upload=conn("/storage/v1/object/chat-media-private/"+f.path)
            try {
                upload.requestMethod="POST";upload.doOutput=true;upload.setRequestProperty("Content-Type",f.mime)
                upload.setRequestProperty("x-upsert","false");upload.setFixedLengthStreamingMode(bytes.size)
                permit()
                upload.outputStream.use{permit();it.write(bytes);permit()}
                permit();val status=upload.responseCode;permit();check(status in 200..299)
            } catch(e:kotlinx.coroutines.CancellationException){throw e}
            catch(_:Exception) {
                // An uncertain upload may only be verified, never uploaded a second time.
                val verify=conn("/storage/v1/object/authenticated/chat-media-private/"+f.path)
                try {verify.requestMethod="HEAD";permit();val status=verify.responseCode;permit()
                    check(status==200 && verify.contentType.substringBefore(';')==f.mime && verify.contentLength.toLong()==f.bytes)
                }finally{verify.disconnect()}
            } finally {upload.disconnect()}
        }
        if(!bound(credential()))throw kotlinx.coroutines.CancellationException("Chat session retired.")
    }
    override suspend fun sendMedia(f:SelectedChatFile):CommsMessage = sendMediaScoped(f)
    internal suspend fun sendMediaScoped(f:SelectedChatFile,stillCurrent:(()->Boolean)?=null,
        identityCurrent:((ChatIdentity)->Boolean)?=null):CommsMessage {
        require(f.owner.equals(account,true) && mediaRules.select(f.thread,f.owner,f.id,f.mime,f.bytes)==f)
        val bound=authorityIdentity(stillCurrent,identityCurrent)
        check(acceptedTermsScoped(stillCurrent,bound))
        requireWriteAuthority(f.thread,stillCurrent,bound)
        val b=JSONObject().put("p_conversation_id",f.thread).put("p_message_type",f.kind).put("p_media_url",f.reference)
            .put("p_content",if(f.kind=="image")"📷 Imagem" else if(f.kind=="audio")"🎤 Áudio" else "🎬 Vídeo")
        if(f.usesRpcRequestId)b.put("p_request_id",f.id)
        return row(JSONObject(request("/rest/v1/rpc/send_message","POST",body=b,stillCurrent=stillCurrent,identityCurrent=bound)))
    }
    override suspend fun mediaReceipt(f:SelectedChatFile):CommsMessage? = mediaReceiptScoped(f)
    internal suspend fun mediaReceiptScoped(f:SelectedChatFile,stillCurrent:(()->Boolean)?=null,
        identityCurrent:((ChatIdentity)->Boolean)?=null):CommsMessage? {
        require(f.owner.equals(account,true) && mediaRules.select(f.thread,f.owner,f.id,f.mime,f.bytes)==f)
        val bound=authorityIdentity(stillCurrent,identityCurrent)
        val a=JSONArray(request("/rest/v1/messages",q=mapOf("conversation_id" to "eq."+f.thread,"sender_id" to "eq."+account,"media_url" to "eq."+f.reference,"limit" to "2"),
            stillCurrent=stillCurrent,responseLimit=32768,identityCurrent=bound))
        check(a.length()<=1);return if(a.length()==1)row(a.getJSONObject(0)) else null
    }
    /** Actual private viewer uses one scoped sign then bounded same-origin
     * fetch. Legacy playback remains for existing callers, but a signed URI
     * never leaves this method or enters the native remote VideoView. */
    internal suspend fun localPlayback(m:CommsMessage,stillCurrent:()->Boolean,
        identityCurrent:((ChatIdentity)->Boolean)?=null):ChatPrivatePlayback {
        check(ChatNativePlaybackProcess.fence.available())
        check(!m.deleted)
        val path=requireNotNull(mediaRules.ownedObject(m.mediaRef,m.thread,m.sender))
        ChatPrivatePlaybackRules.cap(m.kind)
        var captured:ChatIdentity?=null
        val bound=authorityIdentity(stillCurrent,identityCurrent){captured=it}
        val expected=checkNotNull(captured)
        val local=checkNotNull(localCredentialCurrent)
        val route={bound(expected)}
        suspend fun admitted()=try{route() && local(expected.accessToken) && route()}
            catch(e:kotlinx.coroutines.CancellationException){throw e}
            catch(_:Exception){false}
        if(!admitted())throw kotlinx.coroutines.CancellationException("Mídia local indisponível.")
        val raw=request("/storage/v1/object/sign/chat-media-private/"+path,"POST",
            body=JSONObject().put("expiresIn",600),stillCurrent=stillCurrent,responseLimit=16384,identityCurrent=bound)
        if(!admitted())throw kotlinx.coroutines.CancellationException("Mídia local indisponível.")
        val exact=ChatPrivatePlaybackRules.signed(base,path,JSONObject(raw).getString("signedURL"))
        val prepared=fetchChatPrivatePlayback(exact,m.kind,route,::admitted,open)
        if(!ChatNativePlaybackProcess.fence.available()){
            prepared.retire();error("Reprodução anterior ainda não liberada.")
        }
        return prepared
    }
    override suspend fun playback(m:CommsMessage):String {
        check(!m.deleted);val path=requireNotNull(mediaRules.ownedObject(m.mediaRef,m.thread,m.sender))
        val signed=URI(JSONObject(request("/storage/v1/object/sign/chat-media-private/"+path,"POST",body=JSONObject().put("expiresIn",600))).getString("signedURL"))
        check(signed.scheme==null && signed.rawAuthority==null && signed.rawPath=="/object/sign/chat-media-private/"+path && signed.rawFragment==null && signed.rawQuery?.split("&")?.any{it.startsWith("token=")&&it.length>6}==true)
        return base.resolve("/storage/v1"+signed.toASCIIString()).toString()
    }
    override suspend fun deleteMine(m:CommsMessage){require(mediaRules.canDelete(m,account));request("/rest/v1/rpc/soft_delete_message","POST",body=JSONObject().put("p_message_id",m.id))}
    /** Called only after notification opt-in + account auth, from the host's FCM token callback. */
    suspend fun registerFcm(token:String){require(token.length in 1..4096 && token.none(Char::isWhitespace))
        request("/rest/v1/rpc/register_device_token","POST",body=JSONObject().put("p_token",token).put("p_platform","android"))}
    /** Invoke before auth teardown and clear the per-account stored token only after success. */
    suspend fun unregisterFcm(token:String){require(token.length in 1..4096 && token.none(Char::isWhitespace))
        request("/rest/v1/rpc/unregister_device_token","POST",body=JSONObject().put("p_token",token))}
    override fun subscribe(thread:String,invalidated:()->Unit)=changes(thread,invalidated)
}
