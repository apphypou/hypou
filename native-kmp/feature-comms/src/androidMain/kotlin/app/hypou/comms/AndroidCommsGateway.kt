package app.hypou.comms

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
class AndroidCommsGateway(baseURL:String,private val publishableKey:String,override val account:String,
    private val identity:suspend ()->ChatIdentity,
    private val changes:(String,()->Unit)->CommsSubscription):CommsGateway {
    private val base=URI(baseURL)
    init {require(base.scheme=="https" && base.host!=null && base.userInfo==null && base.port in listOf(-1,443) && base.path in listOf("","/") && base.query==null && base.fragment==null && publishableKey.isNotBlank())}
    private suspend fun request(path:String,method:String="GET",q:Map<String,String> = emptyMap(),body:JSONObject?=null):String {
        val current=identity();require(current.accountId.equals(account,true) && current.accessToken.isNotBlank())
        val query=q.entries.joinToString("&"){(k,v)->URLEncoder.encode(k,"UTF-8")+"="+URLEncoder.encode(v,"UTF-8")}
        return withContext(Dispatchers.IO) {
            val conn=base.resolve(path+(if(query.isEmpty()) "" else "?"+query)).toURL().openConnection() as HttpsURLConnection
            try {conn.instanceFollowRedirects=false;conn.connectTimeout=8000;conn.readTimeout=8000;conn.requestMethod=method
                conn.setRequestProperty("Authorization","Bearer "+current.accessToken);conn.setRequestProperty("apikey",publishableKey)
                if(body!=null){conn.doOutput=true;conn.setRequestProperty("Content-Type","application/json");conn.outputStream.use{it.write(body.toString().toByteArray(Charsets.UTF_8))}}
                check(conn.responseCode in 200..299) {"Não foi possível confirmar a solicitação."}
                conn.inputStream.bufferedReader(Charsets.UTF_8).use{it.readText()}
            } finally { conn.disconnect() }
        }
    }
    private fun JSONObject.stringOrNull(k:String) = if(isNull(k)) null else getString(k)
    private fun row(j:JSONObject)=CommsMessage(j.getString("id"),j.getString("conversation_id"),j.getString("sender_id"),j.getString("created_at"),
        j.optString("content",""),j.getString("message_type"),!j.isNull("deleted_at"),j.stringOrNull("request_id"))
    override suspend fun inbox(before:ChatPageKey?):List<CommsThread>{
        val b=JSONObject().put("p_mode","main").put("p_limit",30);if(before!=null)b.put("p_before",before.stamp).put("p_before_id",before.id)
        val a=JSONArray(request("/rest/v1/rpc/conversation_page","POST",body=b))
        return List(a.length()){val j=a.getJSONObject(it);CommsThread(j.getString("id"),j.optJSONObject("other_user")?.stringOrNull("display_name")?:"Pessoa da troca",j.getString("last_message_at"),j.getInt("unread_count"))}
    }
    override suspend fun messages(thread:String,before:ChatPageKey?):List<CommsMessage>{
        val q=mutableMapOf("conversation_id" to "eq.$thread","order" to "created_at.desc,id.desc","limit" to "50","select" to "id,conversation_id,sender_id,created_at,content,message_type,deleted_at,request_id")
        if(before!=null){require(before.stamp.matches(Regex("[0-9T.Z:+-]{20,40}")) && before.id.matches(Regex("[0-9a-fA-F-]{36}")));val t=JSONObject.quote(before.stamp);q["or"]="(created_at.lt.$t,and(created_at.eq.$t,id.lt.${before.id}))"}
        val a=JSONArray(request("/rest/v1/messages",q=q));return List(a.length()){row(a.getJSONObject(it))}
    }
    override suspend fun acceptedTerms():Boolean {val a=JSONArray(request("/rest/v1/profiles",q=mapOf("user_id" to "eq.$account","select" to "chat_terms_accepted_at")));check(a.length()==1);return !a.getJSONObject(0).isNull("chat_terms_accepted_at")}
    private fun now():String {val f=java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",java.util.Locale.ROOT);f.timeZone=java.util.TimeZone.getTimeZone("UTC");return f.format(java.util.Date())}
    override suspend fun acceptTerms(){request("/rest/v1/profiles","PATCH",mapOf("user_id" to "eq.$account"),JSONObject().put("chat_terms_accepted_at",now()));check(acceptedTerms())}
    override suspend fun send(p:PendingSend):CommsMessage {check(p.account==account && acceptedTerms());return row(JSONObject(request("/rest/v1/rpc/send_message","POST",body=JSONObject().put("p_conversation_id",p.thread).put("p_content",p.content).put("p_message_type","text").put("p_request_id",p.request))))}
    override suspend fun read(thread:String){request("/rest/v1/messages","PATCH",mapOf("conversation_id" to "eq.$thread","sender_id" to "neq.$account","read_at" to "is.null"),JSONObject().put("read_at",now()))}
    /** Called only after notification opt-in + account auth, from the host's FCM token callback. */
    suspend fun registerFcm(token:String){require(token.length in 1..4096 && token.none(Char::isWhitespace))
        request("/rest/v1/rpc/register_device_token","POST",body=JSONObject().put("p_token",token).put("p_platform","android"))}
    /** Invoke before auth teardown and clear the per-account stored token only after success. */
    suspend fun unregisterFcm(token:String){require(token.length in 1..4096 && token.none(Char::isWhitespace))
        request("/rest/v1/rpc/unregister_device_token","POST",body=JSONObject().put("p_token",token))}
    override fun subscribe(thread:String,invalidated:()->Unit)=changes(thread,invalidated)
}
