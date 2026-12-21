package app.hypou.comms

import kotlinx.coroutines.*
import okhttp3.*
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** Supabase Phoenix v1 invalidation stream. Never trusts a socket frame as message content.
 * One subscription per visible thread; the host closes on background/back/logout. */
class AndroidChatRealtime(server:HttpUrl,private val publicKey:String,private val owner:String,
    private val session:suspend ()->ChatIdentity,private val http:OkHttpClient=OkHttpClient()) {
    private val endpoint=server.newBuilder().encodedPath("/realtime/v1/websocket").query(null)
        .addQueryParameter("apikey", publicKey).addQueryParameter("vsn","1.0.0").build()
    init {require(server.isHttps && server.username.isEmpty() && server.password.isEmpty() && publicKey.isNotBlank())}
    fun observe(thread:String,invalidated:()->Unit):CommsSubscription {
        val id=UUID.fromString(thread).toString();val topic="realtime:messages:$id"
        val job=CoroutineScope(Dispatchers.IO + SupervisorJob())
        job.launch {
            var delayMs=1000L
            while(isActive) {
                val identity=try { session() } catch(e:CancellationException){throw e} catch(_:Exception){delay(delayMs);delayMs=(delayMs*2).coerceAtMost(16000);continue}
                if(!identity.accountId.equals(owner,true)||identity.accessToken.isBlank())break
                val stopped=CompletableDeferred<Unit>();val subscribed=CompletableDeferred<Unit>()
                fun frame(t:String,e:String,r:String,p:JSONObject)=JSONObject().put("topic",t).put("event",e).put("ref",r).put("payload",p).toString()
                val sock=http.newWebSocket(Request.Builder().url(endpoint).build(),object:WebSocketListener(){
                    override fun onOpen(webSocket:WebSocket,response:Response){
                        val change=JSONObject().put("event","*").put("schema","public").put("table","messages").put("filter","conversation_id=eq.$id")
                        val cfg=JSONObject().put("postgres_changes",JSONArray().put(change)).put("presence",JSONObject().put("key","")).put("broadcast",JSONObject().put("self",false).put("ack",false))
                        if(!webSocket.send(frame(topic,"phx_join","1",JSONObject().put("access_token",identity.accessToken).put("config",cfg))))stopped.complete(Unit)
                    }
                    override fun onMessage(webSocket:WebSocket,text:String) {
                        if(!job.isActive||stopped.isCompleted)return
                        val f=try{JSONObject(text)}catch(_:Exception){return};if(f.optString("topic")!=topic)return
                        when(f.optString("event")){
                            "phx_close","phx_error"->stopped.complete(Unit)
                            "phx_reply"->if(f.optString("ref")=="1"){
                                if(f.optJSONObject("payload")?.optString("status")=="ok"){subscribed.complete(Unit);invalidated()}else stopped.complete(Unit)
                            }
                            "postgres_changes"->if(subscribed.isCompleted)invalidated()
                        }
                    }
                    override fun onClosed(webSocket:WebSocket,code:Int,reason:String){stopped.complete(Unit)}
                    override fun onClosing(webSocket:WebSocket,code:Int,reason:String){webSocket.close(code,null);stopped.complete(Unit)}
                    override fun onFailure(webSocket:WebSocket,t:Throwable,response:Response?){stopped.complete(Unit)}
                })
                val pulse=launch{
                    delay(12000);if(!subscribed.isCompleted){stopped.complete(Unit);return@launch}
                    var ref=2;var token=identity.accessToken
                    while(isActive && !stopped.isCompleted) {
                        val live=try { session() }catch(e:CancellationException){throw e}catch(_:Exception){stopped.complete(Unit);break}
                        if(!live.accountId.equals(owner,true) || live.accessToken.isBlank()){stopped.complete(Unit);break}
                        if(live.accessToken!=token){token=live.accessToken;if(!sock.send(frame(topic,"access_token",(ref++).toString(),JSONObject().put("access_token",token)))){stopped.complete(Unit);break}}
                        if(!sock.send(frame("phoenix","heartbeat",(ref++).toString(),JSONObject()))){stopped.complete(Unit);break}
                        delay(20000)
                    }
                }
                try {stopped.await()} finally { pulse.cancel();sock.cancel() }
                if(subscribed.isCompleted)delayMs=1000L
                delay(delayMs);delayMs=(delayMs*2).coerceAtMost(16000)
            }
        }
        return CommsSubscription { job.cancel() }
    }
}
