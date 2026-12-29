package app.hypou.explore

import app.hypou.shared.*
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*

/** Local synthetic transport; no network or actual reports/blocks. */
internal object UncertainSellerBlockFixture {
    private const val owner="10000000-0000-0000-0000-000000000001"
    private const val target="20000000-0000-0000-0000-000000000002"
    private const val other="30000000-0000-0000-0000-000000000003"
    class Wire:ApiTransport {
        var visible=true
        var commit=true
        var status=503
        var postCount=0
        var readbackFails=false
        var blockRows="[]"
        val requests=mutableListOf<String>()
        override suspend fun execute(request:ApiRequest):ApiResponse {
            check(request.authenticated)
            val table=request.path.last()
            val subject=request.query["user_id"]?.removePrefix("eq.") ?: request.query["blocked_id"]?.removePrefix("eq.")
            requests+=request.method+":"+table+":"+(subject ?: target)
            if(request.method=="POST"){
                check(table=="blocked_users" && request.query.isEmpty() && request.headers==mapOf("Prefer" to "return=minimal"))
                val body=Json.parseToJsonElement(request.body!!).jsonObject
                check(body.keys==setOf("blocker_id","blocked_id") && body["blocker_id"]!!.jsonPrimitive.content==owner && body["blocked_id"]!!.jsonPrimitive.content==target)
                postCount++
                if(commit){blockRows="""[{"blocker_id":"$owner","blocked_id":"$target"}]""";visible=false}
                readbackFails=true
                return ApiResponse(status,"")
            }
            check(request.method=="GET" && request.headers.isEmpty())
            return when(table) {
                "public_profiles" -> ApiResponse(200,if(visible&&subject==target)"""[{"user_id":"$target"}]""" else "[]")
                "blocked_users" -> {
                    check(request.query["blocker_id"]=="eq.$owner"&&subject==target)
                    if(readbackFails){readbackFails=false;ApiResponse(503,"")} else ApiResponse(200,blockRows)
                }
                else -> error("Unexpected local path")
            }
        }
    }
    fun verifiedRecovery()=runBlocking {
        val w=Wire();val s=ExploreSellerSafety(owner,w)
        suspend fun block(id:String=target)=s.perform(id,SellerSafetyAction.BLOCK,"",""){true}
        check(block()==SellerSafetyReceipt.UNAVAILABLE && w.postCount==1 && !w.visible)
        w.requests.clear()
        check(block(other)==SellerSafetyReceipt.NOT_CURRENT && w.requests==listOf("GET:public_profiles:$other"))
        w.requests.clear()
        check(block()==SellerSafetyReceipt.CONFIRMED && w.requests==listOf("GET:blocked_users:$target") && w.postCount==1)
        val fresh=ExploreSellerSafety(owner,w)
        w.requests.clear()
        check(fresh.perform(target,SellerSafetyAction.BLOCK,"",""){true}==SellerSafetyReceipt.NOT_CURRENT && w.requests==listOf("GET:public_profiles:$target"))
    }
    fun refusalAndReconfirmation()=runBlocking {
        val w=Wire().apply{commit=false};val s=ExploreSellerSafety(owner,w)
        suspend fun block()=s.perform(target,SellerSafetyAction.BLOCK,"",""){true}
        check(block()==SellerSafetyReceipt.UNAVAILABLE && w.postCount==1)
        w.visible=false;w.blockRows="""[{"blocker_id":"$other","blocked_id":"$target"}]"""
        w.requests.clear()
        check(block()==SellerSafetyReceipt.UNAVAILABLE && w.requests==listOf("GET:blocked_users:$target") && w.postCount==1)
        w.blockRows="[]";w.requests.clear()
        check(block()==SellerSafetyReceipt.NOT_CURRENT && w.requests==listOf("GET:blocked_users:$target","GET:public_profiles:$target") && w.postCount==1)
        w.visible=true;w.commit=true;check(block()==SellerSafetyReceipt.UNAVAILABLE && w.postCount==2)
        check(block()==SellerSafetyReceipt.CONFIRMED && w.postCount==2)
        val denial=Wire().apply{status=403;commit=false}
        val denied=ExploreSellerSafety(owner,denial)
        check(denied.perform(target,SellerSafetyAction.BLOCK,"",""){true}==SellerSafetyReceipt.UNAVAILABLE)
        denial.visible=false;denial.requests.clear()
        check(denied.perform(target,SellerSafetyAction.BLOCK,"",""){true}==SellerSafetyReceipt.NOT_CURRENT)
        check(denial.requests==listOf("GET:public_profiles:$target") && denial.postCount==1)
    }
}
