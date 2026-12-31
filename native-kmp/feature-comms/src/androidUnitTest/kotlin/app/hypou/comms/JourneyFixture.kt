package app.hypou.comms

import io.ktor.client.engine.mock.*
import io.ktor.http.*
import java.io.*
import java.net.*
import java.security.cert.Certificate
import javax.net.ssl.HttpsURLConnection
import org.json.*

/** Test input only. This fixture dispatches in memory. It never opens a URL or starts a listener. */
internal class JourneyFixture {
    companion object {
        val A=id(1); val B=id(2); val OTHER=id(3); val ITEM=id(4); val PHOTO=id(5); val OFFER=id(6)
        val MATCH=id(7); val THREAD=id(8); val REQUEST=id(9); val MSG=id(10)
        const val ORIGIN="https://journey.example.invalid"; const val KEY="sb_publishable_syntheticfixture"
        const val STAMP="2026-01-01T10:00:00Z"
        val jpeg=byteArrayOf(0xff.toByte(),0xd8.toByte(),0xff.toByte(),0xd9.toByte())
        private fun id(i:Int)="00000000-0000-4000-8000-"+i.toString().padStart(12,'0')
        fun email(who:String)=if(who==A)"a@journey.invalid" else "b@journey.invalid"
    }
    enum class Mode { NORMAL, FOREIGN_PROFILE, LOST_PROPOSAL, QUEUED, FOREIGN_MATCH, NO_TERMS, RETIRED_AFTER_ROUTE }
    var mode=Mode.NORMAL
    private var listing:JSONObject?=null; private var uploaded=false;private var registered=false
    private var itemActive=false;private var matchState:String?=null;private var conversation:String?=null
    private var message:JSONObject?=null; private val issued=mutableMapOf<String,String>();private var counter=0
    data class Response(val code:Int,val body:String)
    val events=mutableListOf<String>()
    private fun ok(x:Any)=Response(200,x.toString())
    private fun one(x:JSONObject)=JSONArray().put(x).toString()
    private fun obj(vararg xs:Pair<String,Any>)=JSONObject().also{j->xs.forEach{(k,v)->j.put(k,v)}}
    private fun need(x:Boolean,category:String){if(!x)throw AssertionError("Contract mismatch: "+category)}
    private fun mark(x:String){events+=x}
    fun engine(dispatcher:kotlinx.coroutines.CoroutineDispatcher)=MockEngine.create { this.dispatcher=dispatcher;addHandler { req->
        val url=req.url;need(url.protocol==URLProtocol.HTTPS && url.host=="journey.example.invalid" && url.port==443,"ktor host")
        val q=url.parameters.entries().associate{(k,v)->need(v.size==1,"duplicate query");k to v.single()}
        val out=dispatch(req.method.value,url.encodedPath,q,req.headers["Authorization"],req.headers["apikey"],req.body.toByteArray(),req.headers["x-upsert"])
        respond(out.body,HttpStatusCode.fromValue(out.code),headersOf(HttpHeaders.ContentType,"application/json"))
    } }
    fun open(url:URL):HttpsURLConnection {
        need(url.protocol=="https" && url.host=="journey.example.invalid" && url.port in listOf(-1,443) && url.userInfo==null && url.ref==null,"https host")
        return object:HttpsURLConnection(url){
            val output=ByteArrayOutputStream();private var cached:Response?=null
            private fun read():Response { cached?.let{return it}
                need(!instanceFollowRedirects,"redirects")
                val q=linkedMapOf<String,String>()
                for(kv in url.query.orEmpty().split("&").filter{it.isNotEmpty()}){
                    val p=kv.split("=",limit=2);need(p.size==2,"query arity")
                    val key=URLDecoder.decode(p[0],"UTF-8");need(q.put(key,URLDecoder.decode(p[1],"UTF-8"))==null,"duplicate query")
                }
                return dispatch(requestMethod,url.path,q,getRequestProperty("Authorization"),getRequestProperty("apikey"),output.toByteArray(),null).also{cached=it}
            }
            override fun connect()=Unit
            override fun disconnect()=Unit
            override fun usingProxy()=false
            override fun getResponseCode()=read().code
            override fun getInputStream():InputStream=ByteArrayInputStream(read().body.toByteArray())
            override fun getOutputStream():OutputStream=output
            override fun getContentLengthLong():Long=read().body.toByteArray().size.toLong()
            override fun getCipherSuite()="fixture"
            override fun getLocalCertificates():Array<Certificate>?=null
            override fun getServerCertificates():Array<Certificate> = emptyArray()
        }
    }
    @Synchronized private fun dispatch(m:String,p:String,q:Map<String,String>,auth:String?,key:String?,data:ByteArray,upsert:String?):Response {
        need(key==KEY,"public key")
        if(m=="POST" && p!="/auth/v1/token" && p!="/auth/v1/logout")need(q.isEmpty(),"operation query")
        fun payload()=JSONObject(data.toString(Charsets.UTF_8))
        fun bodyKeys(j:JSONObject,vararg fields:String)=need(j.keys().asSequence().toSet()==fields.toSet(),"request fields")
        if(p=="/auth/v1/token"){
            need(m=="POST" && auth==null && q==mapOf("grant_type" to "password"),"password flow")
            val j=payload();bodyKeys(j,"email","password");val u=listOf(A,B).single{email(it)==j.getString("email")}
            need(j.getString("password")=="synthetic-pass-1234","fixture password")
            val token="synthetic-"+(++counter);issued[token]=u;mark("login")
            return ok(obj("access_token" to token,"refresh_token" to "synthetic-refresh","expires_at" to 9000,
                "user" to obj("id" to u,"email" to email(u),"identities" to JSONArray().put(obj("provider" to "email")))))
        }
        val token=auth?.takeIf{it.startsWith("Bearer ")}?.removePrefix("Bearer ")
        val u=issued[token]?:throw AssertionError("Missing synthetic private lease")
        fun members()=obj("id" to MATCH,"user_a_id" to A,"user_b_id" to B,"status" to (matchState?:"none"))
        val media=ORIGIN+"/functions/v1/item-media/item-images/"+B+"/"+ITEM+"/"+PHOTO+".jpg"
        when(m+" "+p) {
            "GET /rest/v1/profiles" -> {
                need(q["user_id"]=="eq."+u,"own profile")
                if(q["select"]=="user_id,chat_terms_accepted_at"){
                    need(q.size==2,"terms query");mark("terms")
                    return ok(one(obj("user_id" to u,"chat_terms_accepted_at" to if(mode==Mode.NO_TERMS)JSONObject.NULL else STAMP)))
                }
                need(q==mapOf("user_id" to "eq."+u,"select" to "user_id,display_name,location,bio,onboarding_completed","limit" to "1"),"profile query")
                mark("profile");return ok(one(obj("user_id" to if(mode==Mode.FOREIGN_PROFILE)OTHER else u,"display_name" to "Fixture","location" to "MG","bio" to "Teste","onboarding_completed" to true)))
            }
            "POST /auth/v1/logout" -> {need(q==mapOf("scope" to "global"),"logout scope");issued.remove(token);mark("logout");return ok("{}")}
            "POST /rest/v1/items" -> {
                val j=payload();need(u==B && listing==null && q.isEmpty(),"new listing")
                bodyKeys(j,"id","user_id","name","description","location","category","condition","stock_quantity","market_value","margin_up","margin_down","status")
                need(j.getString("id")==ITEM && j.getString("user_id")==B && j.getString("status")=="pending_moderation" && j.getInt("market_value")==200 && j.getInt("stock_quantity")==1,"listing fields")
                listing=j;mark("listing");return Response(201,one(obj("id" to ITEM)))
            }
            "GET /rest/v1/item_images" -> {need(u==B && listing!=null && q==mapOf("item_id" to "eq."+ITEM,"image_url" to "eq."+media,"select" to "id"),"image lookup");mark("imageLookup");return ok(if(registered)one(obj("id" to PHOTO)) else "[]")}
            "POST /storage/v1/object/item-images/"+B+"/"+ITEM+"/"+PHOTO+".jpg" -> {
                need(u==B && listing!=null && !uploaded && upsert=="false" && data.contentEquals(jpeg),"synthetic bytes");uploaded=true;mark("upload");return Response(201,"{}")
            }
            "POST /rest/v1/item_images" -> {
                val j=payload();bodyKeys(j,"item_id","position","image_url","focal_x","focal_y","focal_scale")
                need(u==B && uploaded && !registered && j.getString("item_id")==ITEM && j.getString("image_url")==media && j.getInt("position")==0,"image link");registered=true;mark("imageLink");return Response(201,"[]")
            }
            "POST /functions/v1/moderate-item" -> {val j=payload();bodyKeys(j,"item_id","ai_consent_version")
                need(u==B && registered && j.getString("item_id")==ITEM && j.getString("ai_consent_version")=="2026-09-27","synthetic moderation")
                itemActive=mode!=Mode.QUEUED;mark("moderation");return ok(obj("approved" to itemActive,"queued" to !itemActive,"reason" to "Fixture"))}
            "GET /rest/v1/items" -> {
                need(u==A && q["status"]=="eq.active" && q["deleted_at"]=="is.null" && q["available_quantity"]=="gt.0","active-only")
                val select="id,user_id,name,status,deleted_at,market_value,available_quantity"
                if(q["id"]=="eq."+ITEM){need(q.keys==setOf("id","select","status","deleted_at","available_quantity") && q["select"]==select+",margin_down,margin_up","target projection");mark("target")
                    if(!itemActive)return ok("[]");val l=checkNotNull(listing);return ok(one(obj("id" to ITEM,"user_id" to B,"name" to l.getString("name"),"status" to "active","deleted_at" to JSONObject.NULL,"market_value" to l.getInt("market_value"),"available_quantity" to 1,"margin_down" to l.getInt("margin_down"),"margin_up" to l.getInt("margin_up"))))}
                need(q["user_id"]=="eq."+A && q["order"]=="created_at.desc" && q["select"]==select && q.size==6,"inventory");mark("inventory");return ok("[]")
            }
            "POST /rest/v1/rpc/create_proposal_with_receipt" -> {
                val j=payload();bodyKeys(j,"p_request_id","p_my_item_ids","p_their_item_id","p_cash_amount_cents","p_quantities")
                need(u==A && itemActive && matchState==null && j.getString("p_request_id")==OFFER && j.getString("p_their_item_id")==ITEM && j.getInt("p_cash_amount_cents")==200 && j.getJSONArray("p_quantities").length()==0 && j.getJSONArray("p_my_item_ids").length()==0,"proposal")
                matchState="proposal";mark("proposal");return if(mode==Mode.LOST_PROPOSAL)Response(503,"{}") else ok(JSONObject.quote(MATCH))
            }
            "POST /rest/v1/rpc/get_proposal_submission_receipt" -> {val j=payload();bodyKeys(j,"p_request_id");need(u==A && matchState!=null && j.getString("p_request_id")==OFFER,"proposal receipt");mark("proposalReceipt");return ok(JSONObject.quote(MATCH))}
            "GET /rest/v1/matches" -> {
                if(q.containsKey("or")){need(q["or"]=="(user_a_id.eq."+u+",user_b_id.eq."+u+")" && q["order"]=="created_at.desc,id.desc" && q["limit"]=="31" && q["select"]=="id,created_at,status,user_a_id,user_b_id,confirmed_by_a,confirmed_by_b,cash_amount_cents,cash_payer_user_id,item_a:items!matches_item_a_id_fkey(id,name),item_b:items!matches_item_b_id_fkey(id,name)" && q.keys==setOf("or","order","select","limit"),"trade feed");mark("listTrades");return ok(if(matchState==null)"[]" else one(members().put("created_at",STAMP).put("confirmed_by_a",false).put("confirmed_by_b",false).put("cash_amount_cents",200).put("cash_payer_user_id",A)))}
                need(conversation!=null && q==mapOf("id" to "eq."+MATCH,"select" to "id,user_a_id,user_b_id,status","limit" to "2"),"write authority match");mark("chatMatch");return ok(one(members()))
            }
            "GET /rest/v1/public_profiles" -> {val other=if(u==A)B else A;need(q==mapOf("select" to "user_id,display_name","user_id" to "in.("+other+")"),"public counterparty");return ok(one(obj("user_id" to other,"display_name" to "Partner")))}
            "GET /rest/v1/match_items" -> {need(q==mapOf("select" to "match_id,side,quantity,item:item_id(id,name)","match_id" to "in.("+MATCH+")"),"match items");return ok("[]")}
            "POST /rest/v1/rpc/accept_match" -> {val j=payload();bodyKeys(j,"p_match_id");need(u==B && matchState=="proposal" && j.getString("p_match_id")==MATCH,"seller accept");matchState="accepted";conversation=THREAD;mark("accept");return ok("true")}
            "GET /rest/v1/conversations" -> {
                if(q["match_id"]=="eq."+MATCH){need(q==mapOf("select" to "id,match_id,matches:match_id(id,user_a_id,user_b_id,status)","match_id" to "eq."+MATCH,"limit" to "2"),"conversation FK");mark("resolve");val c=conversation?:return ok("[]");val r=members();if(mode==Mode.FOREIGN_MATCH)r.put("user_a_id",OTHER);val receipt=ok(one(obj("id" to c,"match_id" to MATCH,"matches" to r)));if(mode==Mode.RETIRED_AFTER_ROUTE)matchState="cancelled";return receipt}
                need(conversation!=null && q==mapOf("id" to "eq."+THREAD,"select" to "id,match_id","limit" to "2"),"write authority conversation");mark("chatConversation");return ok(one(obj("id" to THREAD,"match_id" to MATCH)))
            }
            "POST /rest/v1/rpc/send_message" -> {
                val j=payload();bodyKeys(j,"p_conversation_id","p_content","p_message_type","p_request_id")
                need(matchState=="accepted" && conversation==j.getString("p_conversation_id") && u==A && mode!=Mode.NO_TERMS && message==null && j.getString("p_request_id")==REQUEST && j.getString("p_message_type")=="text" && j.getString("p_content")=="Oi","send")
                val r=obj("id" to MSG,"conversation_id" to THREAD,"sender_id" to u,"request_id" to REQUEST,"content" to "Oi","message_type" to "text","created_at" to STAMP,"deleted_at" to JSONObject.NULL)
                message=r;mark("text");return ok(r)
            }
            "GET /rest/v1/messages" -> {need(u==B && q["conversation_id"]=="eq."+THREAD && q["limit"]=="50" && q["order"]=="created_at.desc,id.desc" && q["select"]=="id,conversation_id,sender_id,created_at,content,message_type,deleted_at,request_id,media_url,read_at" && q.keys==setOf("conversation_id","limit","order","select"),"chat messages");mark("read");return ok(message?.let(::one)?:"[]")}
            else -> throw AssertionError("Unexpected method or route in journey")
        }
    }
}
