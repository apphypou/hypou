package app.hypou.explore

import app.hypou.shared.*
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*

/** Actual shared packet adapter tested against a deterministic local-only response model. */
internal object SellerSafetyFixture {
    const val owner="10000000-0000-0000-0000-000000000001"
    const val seller="20000000-0000-0000-0000-000000000002"
    const val other="30000000-0000-0000-0000-000000000003"
    class Wire:ApiTransport{
        var visible=true;var presentBlock=false;var report:Pair<String,String>?=null
        var accept=false;var postStatus=503;var postCount=0;var foreign=false;var beforePost:(()->Unit)?=null
        override suspend fun execute(request:ApiRequest):ApiResponse {
            check(request.authenticated)
            val table=request.path.last();val q=request.query
            if(request.method=="POST"){
                postCount++;check(q.isEmpty()&&request.headers==mapOf("Prefer" to "return=minimal"))
                val body=Json.parseToJsonElement(request.body!!).jsonObject
                when(table){
                    "blocked_users"->{check(body.keys==setOf("blocker_id","blocked_id") && body["blocker_id"]!!.jsonPrimitive.content==owner&&body["blocked_id"]!!.jsonPrimitive.content==seller);if(accept)presentBlock=true}
                    "reports"->{check(body.keys==setOf("reporter_id","reported_user_id","reason","description") && body["reporter_id"]!!.jsonPrimitive.content==owner && body["reported_user_id"]!!.jsonPrimitive.content==seller);if(accept)report=body["reason"]!!.jsonPrimitive.content to body["description"]!!.jsonPrimitive.content}
                    else -> error("no external or special paths")
                };return ApiResponse(postStatus,"")
            }
            check(request.method=="GET"&&request.headers.isEmpty())
            return when(table){
                "public_profiles"->{check(q["user_id"]=="eq.$seller"&&q["select"]=="user_id"&&q["limit"]=="2");beforePost?.invoke();ApiResponse(200,if(visible)"""[{"user_id":"${if(foreign)other else seller}"}]""" else "[]")}
                "blocked_users"->{check(q["blocker_id"]=="eq.$owner"&&q["blocked_id"]=="eq.$seller"&&q["limit"]=="2");ApiResponse(200,if(presentBlock)"""[{"blocker_id":"$owner","blocked_id":"$seller"}]""" else "[]")}
                "reports"->{check(q["reporter_id"]=="eq.$owner"&&q["reported_user_id"]=="eq.$seller"&&q["status"]=="eq.pending");ApiResponse(200,report?.let{(why,details)->"""[{"reporter_id":"$owner","reported_user_id":"$seller","status":"pending","reason":"$why","description":"$details"}]"""} ?: "[]")}
                else -> error("unexpected endpoint")
            }
        }
    }
    fun verify()=runBlocking {
        val wire=Wire();val service=ExploreSellerSafety(owner,wire)
        suspend fun send(action:SellerSafetyAction,reason:String="Golpe",details:String="Detalhes sintéticos")=service.perform(seller,action,reason,details){true}
        check(service.perform(owner,SellerSafetyAction.BLOCK,"",""){true}==SellerSafetyReceipt.NOT_CURRENT && wire.postCount==0)
        wire.visible=false;check(send(SellerSafetyAction.BLOCK)==SellerSafetyReceipt.NOT_CURRENT && wire.postCount==0)
        wire.visible=true;wire.foreign=true;check(send(SellerSafetyAction.BLOCK)==SellerSafetyReceipt.NOT_CURRENT && wire.postCount==0)
        wire.foreign=false;var current=true;wire.beforePost={current=false}
        check(service.perform(seller,SellerSafetyAction.BLOCK,"",""){current}==SellerSafetyReceipt.NOT_CURRENT && wire.postCount==0)
        wire.beforePost=null
        check(send(SellerSafetyAction.REPORT,"inválido")==SellerSafetyReceipt.NOT_CURRENT&&wire.postCount==0)
        // A successful status without receipt isn't success. A 503 with exact receipt is success.
        wire.postStatus=201;check(send(SellerSafetyAction.REPORT)==SellerSafetyReceipt.UNAVAILABLE&&wire.postCount==1)
        wire.accept=true;wire.postStatus=503;check(send(SellerSafetyAction.REPORT)==SellerSafetyReceipt.CONFIRMED&&wire.postCount==2)
        check(send(SellerSafetyAction.REPORT)==SellerSafetyReceipt.CONFIRMED&&wire.postCount==2)
        check(send(SellerSafetyAction.REPORT,"Perfil falso")==SellerSafetyReceipt.CONFLICT&&wire.postCount==2)
        check(send(SellerSafetyAction.BLOCK)==SellerSafetyReceipt.CONFIRMED&&wire.postCount==3)
        check(send(SellerSafetyAction.BLOCK)==SellerSafetyReceipt.CONFIRMED&&wire.postCount==3)
        check(send(SellerSafetyAction.REPORT)==SellerSafetyReceipt.NOT_CURRENT&&wire.postCount==3)
    }
}
internal class SellerUiPort(private val signed:Boolean=true):ExplorePort,ExploreSellerSafetyPort,ExploreLivePort {
    override val signedIn:Boolean get()=signed
    val listing=ExploreAd("40000000-0000-0000-0000-000000000004",SellerSafetyFixture.seller,"Livro","Livros",1000)
    var actions=0;var result:((SellerSafetyReceipt)->Unit)?=null;var current:(()->Boolean)?=null
    override fun supportsSellerSafety(subject:String)=signed&&subject==listing.sellerId
    override fun sellerAction(subject:String,action:SellerSafetyAction,reason:String,description:String,stillCurrent:()->Boolean,done:(SellerSafetyReceipt)->Unit){
        check(subject==listing.sellerId);actions++;current=stillCurrent;result=done
    }
    override fun page(criteria:ExploreCriteria,after:ExplorePageKey?,success:(ExploreBatch)->Unit,failure:()->Unit)=success(ExploreBatch(listOf(listing),null))
    override fun listing(id:String,success:(ExploreAd?)->Unit,failure:()->Unit)=success(listing.takeIf{it.id==id})
    override fun advertiser(id:String,success:(Advertiser?)->Unit,failure:()->Unit)=success(Advertiser(id,"Perfil de teste"))
    override fun offerCandidate(id:String,success:(ExploreAd?)->Unit,failure:()->Unit)=success(listing)
    override fun availability(id:String,success:(Boolean)->Unit,failure:()->Unit)=success(true)
    override fun reputation(sellerId:String,success:(SellerReputation)->Unit,failure:()->Unit)=success(SellerReputation(0,null,null))
}
