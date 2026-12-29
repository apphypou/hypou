package app.hypou.explore

import app.hypou.shared.ApiRequest
import app.hypou.shared.ApiTransport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.*

/** Direct public-profile action, never a fabricated conversation or service-role operation. */
object ExploreSellerRules {
    val reasons=listOf("Golpe","Conteúdo impróprio","Assédio","Perfil falso","Outro")
    private val id=Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
    fun validTarget(owner:String?,subject:String):Boolean=owner!=null && id.matches(owner) && id.matches(subject) && owner!=subject
    fun validReport(reason:String,description:String)=reason in reasons && description.length<=1000
}
enum class SellerSafetyAction { REPORT, BLOCK }
enum class SellerSafetyReceipt { CONFIRMED, CONFLICT, UNAVAILABLE, NOT_CURRENT }
internal interface ExploreSellerSafetyPort {
    fun supportsSellerSafety(subject:String):Boolean
    fun sellerAction(subject:String,action:SellerSafetyAction,reason:String,description:String,
                     stillCurrent:()->Boolean,done:(SellerSafetyReceipt)->Unit)
}
internal class ExploreSellerSafety(private val owner:String,private val api:ApiTransport) {
    // One owner-bound service retains only target IDs for unresolved dispatched block requests.
    private val uncertainBlocks=mutableSetOf<String>()
    private fun rowText(row:JsonObject,key:String):String?=(row[key] as? JsonPrimitive)?.takeIf{it.isString}?.content
    private suspend fun rows(table:String,query:Map<String,String>):List<JsonObject> {
        val result=withTimeout(4000) {api.execute(ApiRequest("GET",listOf("rest","v1",table),query))}
        require(result.status in 200..299)
        val array=Json.parseToJsonElement(result.body).jsonArray
        require(array.size<=2);return array.map{it.jsonObject}
    }
    suspend fun perform(subject:String,action:SellerSafetyAction,reason:String,description:String,stillCurrent:()->Boolean):SellerSafetyReceipt {
        if(!ExploreSellerRules.validTarget(owner,subject) ||
            (action==SellerSafetyAction.REPORT && !ExploreSellerRules.validReport(reason,description)))return SellerSafetyReceipt.NOT_CURRENT
        try{
            if(!stillCurrent())return SellerSafetyReceipt.NOT_CURRENT
            val blockQ=mapOf("blocker_id" to "eq.$owner","blocked_id" to "eq.$subject","select" to "blocker_id,blocked_id","limit" to "2")
            fun ownBlock(result:List<JsonObject>)=result.singleOrNull()?.let{rowText(it,"blocker_id")==owner&&rowText(it,"blocked_id")==subject}==true
            if(action==SellerSafetyAction.BLOCK && subject in uncertainBlocks){
                // A previous dispatched block may now hide the target profile. Confirm ONLY its exact owner/target
                // receipt before visibility; if absent, any new write still requires fresh visibility and this tap.
                val unresolved=rows("blocked_users",blockQ)
                if(ownBlock(unresolved)){uncertainBlocks.remove(subject);return SellerSafetyReceipt.CONFIRMED}
                if(unresolved.isNotEmpty())return SellerSafetyReceipt.UNAVAILABLE
                uncertainBlocks.remove(subject)
                if(!stillCurrent())return SellerSafetyReceipt.NOT_CURRENT
            }
            val profile=rows("public_profiles",mapOf("select" to "user_id","user_id" to "eq.$subject","limit" to "2"))
            if(profile.singleOrNull()?.let {rowText(it,"user_id")}!=subject || !stillCurrent())return SellerSafetyReceipt.NOT_CURRENT
            val prior=rows("blocked_users",blockQ)
            if(!stillCurrent())return SellerSafetyReceipt.NOT_CURRENT
            if(prior.isNotEmpty())return if(action==SellerSafetyAction.BLOCK && ownBlock(prior)) SellerSafetyReceipt.CONFIRMED else SellerSafetyReceipt.NOT_CURRENT
            val path=if(action==SellerSafetyAction.BLOCK)"blocked_users" else "reports"
            val reportQ=mapOf("reporter_id" to "eq.$owner","reported_user_id" to "eq.$subject","status" to "eq.pending",
                "select" to "reporter_id,reported_user_id,status,reason,description","limit" to "2")
            fun report(result:List<JsonObject>):SellerSafetyReceipt {
                val row=result.singleOrNull() ?: return SellerSafetyReceipt.UNAVAILABLE
                if(rowText(row,"reporter_id")!=owner || rowText(row,"reported_user_id")!=subject || rowText(row,"status")!="pending")return SellerSafetyReceipt.UNAVAILABLE
                val existing=row["description"]
                if(existing==null || (existing !is JsonNull && (existing as? JsonPrimitive)?.isString!=true))return SellerSafetyReceipt.UNAVAILABLE
                return if(rowText(row,"reason")==reason && (rowText(row,"description").orEmpty()==description)) SellerSafetyReceipt.CONFIRMED else SellerSafetyReceipt.CONFLICT
            }
            if(action==SellerSafetyAction.REPORT){
                val existing=rows(path,reportQ)
                if(!stillCurrent())return SellerSafetyReceipt.NOT_CURRENT
                if(existing.isNotEmpty())return report(existing)
            }
            val body=buildJsonObject{
                if(action==SellerSafetyAction.BLOCK){put("blocker_id",owner);put("blocked_id",subject)}
                else {put("reporter_id",owner);put("reported_user_id",subject);put("reason",reason);if(description.isNotEmpty())put("description",description)}
            }
            if(!stillCurrent())return SellerSafetyReceipt.NOT_CURRENT
            // Shared ApiTransport permits an ordinary POST, not a new upsert Prefer value. Unique conflicts
            // are reconciled by the exact same scoped receipt, never by another POST or schema change.
            var outcomeUncertain=false
            try {
                val status=withTimeout(8000){
                    api.execute(ApiRequest("POST",listOf("rest","v1",path),body=body.toString(),headers=mapOf("Prefer" to "return=minimal")))
                }.status
                outcomeUncertain=status==0 || status in 200..299 || status==409 || status>=500
            }
            catch(_:TimeoutCancellationException){currentCoroutineContext().ensureActive();outcomeUncertain=true}
            catch(e:CancellationException){throw e}
            catch(_:Exception){outcomeUncertain=true}
            currentCoroutineContext().ensureActive()
            return if(action==SellerSafetyAction.BLOCK){
                if(outcomeUncertain)uncertainBlocks.add(subject)
                if(ownBlock(rows(path,blockQ))){
                    uncertainBlocks.remove(subject);SellerSafetyReceipt.CONFIRMED
                }else SellerSafetyReceipt.UNAVAILABLE
            }else report(rows(path,reportQ))
        }catch(_:TimeoutCancellationException){currentCoroutineContext().ensureActive();return SellerSafetyReceipt.UNAVAILABLE}
         catch(e:CancellationException){throw e}
         catch(_:Exception){return SellerSafetyReceipt.UNAVAILABLE}
    }
}
