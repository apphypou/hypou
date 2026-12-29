package app.hypou.comms

import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.URLEncoder
import javax.net.ssl.HttpsURLConnection

data class ChatIdentity(val accountId:String,val accessToken:String)
/** Bearer tokens are read per request; redirect following is off. Observer supplied by
 * authenticated Supabase Realtime host, never replaced by an imaginary local receipt. */
class AndroidCommsGateway internal constructor(baseURL:String,private val publishableKey:String,override val account:String,
    private val identity:suspend ()->ChatIdentity,
    private val changes:(String,()->Unit)->CommsSubscription,
    private val open:(java.net.URL)->HttpsURLConnection):CommsGateway, AndroidChatFiles, ChatAdministration, AndroidMissedCallHistorySource, AndroidBulkArchiveSource {
    constructor(baseURL:String,publishableKey:String,account:String,identity:suspend ()->ChatIdentity,changes:(String,()->Unit)->CommsSubscription)
        :this(baseURL,publishableKey,account,identity,changes,{it.openConnection() as HttpsURLConnection})
    private val base=URI(baseURL)
    init {require(base.scheme=="https" && base.host!=null && base.userInfo==null && base.port in listOf(-1,443) && base.path in listOf("","/") && base.query==null && base.fragment==null && publishableKey.isNotBlank())}
    private suspend fun credential():ChatIdentity {
        kotlinx.coroutines.currentCoroutineContext().ensureActive()
        return identity().also { require(it.accountId.equals(account,true) && it.accessToken.isNotBlank()) }
    }
    private suspend fun request(path:String,method:String="GET",q:Map<String,String> = emptyMap(),body:JSONObject?=null,prefer:String?=null,
                                stillCurrent:(()->Boolean)?=null,responseLimit:Int?=null, boundedStatus:Int=200,identityCurrent:((ChatIdentity)->Boolean)?=null):String {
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
        val result = try { withContext(Dispatchers.IO) {
            suspend fun permit(){kotlinx.coroutines.currentCoroutineContext().ensureActive();currentIdentity(current)}
            permit()
            val conn=open(base.resolve(path+(if(query.isEmpty()) "" else "?"+query)).toURL())
            try {
                permit();conn.instanceFollowRedirects=false;conn.connectTimeout=8000;conn.readTimeout=8000;conn.requestMethod=method
                conn.setRequestProperty("Authorization","Bearer "+current.accessToken);conn.setRequestProperty("apikey",publishableKey)
                if(prefer!=null)conn.setRequestProperty("Prefer",prefer)
                if(body!=null){
                    val payload=body.toString().toByteArray(Charsets.UTF_8)
                    permit();conn.doOutput=true;conn.setRequestProperty("Content-Type","application/json")
                    permit()
                    conn.outputStream.use{out->permit();out.write(payload);permit()}
                }
                permit()
                val status=conn.responseCode
                permit()
                if(status==401 || status==403)throw ChatReadDenied()
                check(if(responseLimit==null)status in 200..299 else status==boundedStatus) {"Não foi possível confirmar a solicitação."}
                permit()
                val raw=if(responseLimit==null)conn.inputStream.bufferedReader(Charsets.UTF_8).use{it.readText()}
                else conn.inputStream.use{readMissedCallUtf8(it,responseLimit)}
                permit();raw
            } finally { conn.disconnect() }
        }} catch(e:ChatReadDenied){
            // A denied HTTP result must belong to the still-current captured session.
            // Ordinary legacy requests without an identity lease retain their prior behavior.
            if(identityCurrent!=null){
                currentIdentity(current)
                val after=try{credential()}catch(x:kotlinx.coroutines.CancellationException){throw x}
                    catch(_:Exception){throw kotlinx.coroutines.CancellationException("Chat session no longer confirmed.")}
                currentIdentity(after);currentIdentity(current)
            }
            throw e
        }
        val after=credential() // Drop a late response after account replacement, including private media URLs.
        currentIdentity(after);currentIdentity(current)
        return result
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
        identityCurrent:((ChatIdentity)->Boolean)?=null):List<CommsMessage>{
        val q=mutableMapOf("conversation_id" to "eq.$thread","order" to "created_at.desc,id.desc","limit" to "50","select" to "id,conversation_id,sender_id,created_at,content,message_type,deleted_at,request_id,media_url,read_at")
        if(before!=null){require(before.stamp.matches(Regex("[0-9T.Z:+-]{20,40}")) && before.id.matches(Regex("[0-9a-fA-F-]{36}")));val t=JSONObject.quote(before.stamp);q["or"]="(created_at.lt.$t,and(created_at.eq.$t,id.lt.${before.id}))"}
        val a=JSONArray(request("/rest/v1/messages",q=q,stillCurrent=stillCurrent,identityCurrent=identityCurrent));return List(a.length()){row(a.getJSONObject(it))}
    }
    override suspend fun acceptedTerms():Boolean = acceptedTermsScoped()
    internal suspend fun acceptedTermsScoped(stillCurrent:(()->Boolean)?=null,identityCurrent:((ChatIdentity)->Boolean)?=null):Boolean {
        val a=JSONArray(request("/rest/v1/profiles",q=mapOf("user_id" to "eq.$account","select" to "user_id,chat_terms_accepted_at"),
            stillCurrent=stillCurrent,identityCurrent=identityCurrent));check(a.length()==1)
        val row=a.getJSONObject(0);check(row.getString("user_id").equals(account,true))
        return row.stringOrNull("chat_terms_accepted_at")?.let { ChatConsentTime.valid(it) } == true}
    private fun now():String {val f=java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",java.util.Locale.ROOT);f.timeZone=java.util.TimeZone.getTimeZone("UTC");return f.format(java.util.Date())}
    override suspend fun acceptTerms(){request("/rest/v1/profiles","PATCH",mapOf("user_id" to "eq.$account"),JSONObject().put("chat_terms_accepted_at",now()));check(acceptedTerms())}
    override suspend fun send(p:PendingSend):CommsMessage {check(p.account==account && acceptedTerms());return row(JSONObject(request("/rest/v1/rpc/send_message","POST",body=JSONObject().put("p_conversation_id",p.thread).put("p_content",p.content).put("p_message_type","text").put("p_request_id",p.request))))}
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
        val terms=MissedCallStrictRows(request("/rest/v1/profiles",q=mapOf(
            "user_id" to "eq.$account","select" to "user_id,chat_terms_accepted_at","limit" to "2"),
            stillCurrent=stillCurrent,responseLimit=4096,identityCurrent=identityCurrent),1).parse().single()
        check(terms.keys==setOf("user_id","chat_terms_accepted_at") &&
            terms["user_id"]?.equals(account,true)==true && terms["chat_terms_accepted_at"]?.let(ChatConsentTime::valid)==true)
        try{
            request("/rest/v1/rpc/send_message","POST",body=JSONObject().put("p_conversation_id",p.thread)
                .put("p_content",p.content).put("p_message_type","text").put("p_request_id",p.request),
                stillCurrent=stillCurrent,responseLimit=32_768,identityCurrent=identityCurrent)
        }catch(e:kotlinx.coroutines.CancellationException){throw e}
        catch(e:ChatReadDenied){throw e}
        catch(_:Exception){}
        return verifyTextAttempt(p,stillCurrent,identityCurrent)
    }
    override suspend fun read(thread:String)=readScoped(thread)
    internal suspend fun readScoped(thread:String,stillCurrent:(()->Boolean)?=null,identityCurrent:((ChatIdentity)->Boolean)?=null){
        request("/rest/v1/messages","PATCH",mapOf("conversation_id" to "eq.$thread","sender_id" to "neq.$account","read_at" to "is.null"),
            JSONObject().put("read_at",now()),stillCurrent=stillCurrent,identityCurrent=identityCurrent)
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
    override suspend fun archiveSelected(ids:List<String>,stillCurrent:()->Boolean):AndroidArchiveBatchResult {
        val path="/rest/v1/conversation_archives"
        return AndroidArchiveBatch(account,read={id,permit->
            request(path,q=mapOf("user_id" to "eq.$account","conversation_id" to "eq.$id",
                "select" to "user_id,conversation_id","limit" to "2"),stillCurrent=permit,responseLimit=4096)
        },write={id,permit->
            val body=JSONObject().put("user_id",account).put("conversation_id",id)
            val response=request(path,"POST",mapOf("on_conflict" to "user_id,conversation_id"),body,
                "resolution=ignore-duplicates,return=minimal",stillCurrent=permit,responseLimit=4096,boundedStatus=201)
            check(response.isEmpty())
        }).submit(ids,stillCurrent)
    }
    override suspend fun archive(thread:String,archived:Boolean){
        require(ChatMediaRules().validMessageId(thread));val path="/rest/v1/conversation_archives"
        val where=mapOf("user_id" to "eq.$account","conversation_id" to "eq.$thread")
        try{if(archived)request(path,"POST",mapOf("on_conflict" to "user_id,conversation_id"),JSONObject().put("user_id",account).put("conversation_id",thread),"resolution=ignore-duplicates")
            else request(path,"DELETE",where)}
        catch(e:kotlinx.coroutines.CancellationException){throw e}
        catch(_:Exception){val rows=JSONArray(request(path,q=where+("select" to "conversation_id")))
            check(if(archived)rows.length()==1 && rows.getJSONObject(0).getString("conversation_id").equals(thread,true) else rows.length()==0)}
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
    override suspend fun uploadMedia(f:SelectedChatFile,bytes:ByteArray) {
        require(f.owner.equals(account,true) && mediaRules.select(f.thread,f.owner,f.id,f.mime,bytes.size.toLong())==f && acceptedTerms())

        withContext(Dispatchers.IO) {
            suspend fun conn(path:String):HttpsURLConnection { val me=credential();return open(base.resolve(path).toURL()).apply{
                instanceFollowRedirects=false;connectTimeout=8000;readTimeout=45000;setRequestProperty("apikey",publishableKey);setRequestProperty("Authorization","Bearer "+me.accessToken)
            }}
            val upload=conn("/storage/v1/object/chat-media-private/"+f.path)
            try {
                upload.requestMethod="POST";upload.doOutput=true;upload.setRequestProperty("Content-Type",f.mime);upload.setRequestProperty("x-upsert","false");upload.setFixedLengthStreamingMode(bytes.size)
                upload.outputStream.use{it.write(bytes)};check(upload.responseCode in 200..299)
            } catch(e:kotlinx.coroutines.CancellationException){throw e}
            catch(_:Exception) {
                val verify=conn("/storage/v1/object/authenticated/chat-media-private/"+f.path)
                try {verify.requestMethod="HEAD";check(verify.responseCode==200 && verify.contentType.substringBefore(';')==f.mime && verify.contentLength.toLong()==f.bytes)}finally{verify.disconnect()}
            } finally {upload.disconnect()}
        }
        credential() // No successful upload checkpoint if the member lease ended.
    }
    override suspend fun sendMedia(f:SelectedChatFile):CommsMessage {
        check(acceptedTerms())
        require(f.owner.equals(account,true) && mediaRules.select(f.thread,f.owner,f.id,f.mime,f.bytes)==f)
        val b=JSONObject().put("p_conversation_id",f.thread).put("p_message_type",f.kind).put("p_media_url",f.reference)
            .put("p_content",if(f.kind=="image")"📷 Imagem" else if(f.kind=="audio")"🎤 Áudio" else "🎬 Vídeo")
        if(f.usesRpcRequestId)b.put("p_request_id",f.id)
        return row(JSONObject(request("/rest/v1/rpc/send_message","POST",body=b)))
    }
    override suspend fun mediaReceipt(f:SelectedChatFile):CommsMessage? {
        require(f.owner.equals(account,true) && mediaRules.select(f.thread,f.owner,f.id,f.mime,f.bytes)==f);val a=JSONArray(request("/rest/v1/messages",q=mapOf("conversation_id" to "eq."+f.thread,"sender_id" to "eq."+account,"media_url" to "eq."+f.reference,"limit" to "2")))
        check(a.length()<=1);return if(a.length()==1)row(a.getJSONObject(0)) else null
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
