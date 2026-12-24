package app.hypou.account

import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.*

class BlockedAccount(val id:String,val name:String)
interface AccountPreferences {
    @Throws(Exception::class) fun reminderDisabled():Boolean
    @Throws(Exception::class) fun setReminderDisabled(disabled:Boolean)
    @Throws(Exception::class) fun clearPendingProposal()
}
class AccountPreferencesReadResult(val available:Boolean,val disabled:Boolean)
interface AccountPreferencesCallbacks {
    fun readReminderDisabled():AccountPreferencesReadResult
    fun writeReminderDisabled(disabled:Boolean):Boolean
    fun removePendingProposal():Boolean
}
class AccountPreferencesFromCallbacks(private val callbacks:AccountPreferencesCallbacks):AccountPreferences {
    override fun reminderDisabled():Boolean {
        val result=callbacks.readReminderDisabled()
        if(!result.available)fail(AccountIssue.UNAVAILABLE)
        return result.disabled
    }
    override fun setReminderDisabled(disabled:Boolean){if(!callbacks.writeReminderDisabled(disabled))fail(AccountIssue.UNAVAILABLE)}
    override fun clearPendingProposal(){if(!callbacks.removePendingProposal())fail(AccountIssue.UNAVAILABLE)}
}
interface AvatarPort { suspend fun upload(owner:String,id:String,jpeg:ByteArray,token:String):String }
class AccountSettingsState(val interests:List<String>, val blocked:List<BlockedAccount>, val reminderEnabled:Boolean)
class AccountSettings(private val account:AccountService, private val wire:AccountWire,
                      private val preferences:AccountPreferences,private val avatar:AvatarPort?) {
    private suspend fun req(method:String,path:String,token:String,query:Map<String,String> = emptyMap(),body:JsonObject?=null,prefer:String?=null):String {
        val r=account.guardedRequest(token){wire.send(AccountRequest(method,path,query,body?.toString(),token,prefer))}
        if(r.status in 200..299)return r.json
        fail(when(r.status){401,403->AccountIssue.UNAUTHORIZED;429->AccountIssue.RATE_LIMIT;else->AccountIssue.UNAVAILABLE})
    }
    private suspend fun interests(owner:String,token:String):List<String> = Json.parseToJsonElement(req("GET","rest/v1/user_categories",token,mapOf("select" to "category","user_id" to "eq."+owner))).jsonArray.map {it.jsonObject.getValue("category").jsonPrimitive.content}.distinct()
    private suspend fun blocked(token:String):List<BlockedAccount> = Json.parseToJsonElement(req("POST","rest/v1/rpc/get_my_blocked_users",token,body=buildJsonObject{})).jsonArray.map{row->
        val r=row.jsonObject;val id=r.getValue("user_id").jsonPrimitive.content;if(!userID.matches(id))fail(AccountIssue.UNCONFIRMED_WRITE)
        BlockedAccount(id,r["display_name"]?.let{if(it==JsonNull)null else it.jsonPrimitive.content} ?: "Usuário")
    }
    suspend fun interestSelection(owner:String)=account.scoped(owner){token->interests(owner,token)}
    suspend fun blockedPeople(owner:String)=account.scoped(owner){token->blocked(token)}
    suspend fun load(owner:String)=account.scoped(owner){token-> AccountSettingsState(interests(owner,token),blocked(token),!preferences.reminderDisabled()) }
    suspend fun saveInterests(owner:String,selected:List<String>)=account.scoped(owner){token->
        val categories=selected.distinct()
        if(!AccountRules.interests.containsAll(categories))fail(AccountIssue.INVALID_INTERESTS)
        val body=buildJsonObject {put("p_user_id",owner);put("p_categories",buildJsonArray{categories.sorted().forEach{add(it)}})}
        try{req("POST","rest/v1/rpc/replace_user_categories",token,body=body)}
        catch(e:CancellationException){throw e}
        catch(e:Exception){ if(e is AccountProblem && e.issue!=AccountIssue.UNAVAILABLE)throw e;if(interests(owner,token).toSet()!=categories.toSet())throw e }
        Unit
    }
    suspend fun readReminder(owner:String)=account.localSetting(owner){!preferences.reminderDisabled()}
    suspend fun setReminder(owner:String,enabled:Boolean)=account.localSetting(owner){
        preferences.setReminderDisabled(!enabled);if(!enabled)preferences.clearPendingProposal()
        if(preferences.reminderDisabled()==enabled)fail(AccountIssue.UNCONFIRMED_WRITE)
    }
    suspend fun unblock(owner:String,target:String)=account.scoped(owner){token->
        if(!userID.matches(target) || owner==target)fail(AccountIssue.UNCONFIRMED_WRITE)
        val key=mapOf("blocker_id" to "eq."+owner,"blocked_id" to "eq."+target)
        try{req("DELETE","rest/v1/blocked_users",token,key)}
        catch(e:CancellationException){throw e}
        catch(e:Exception){if(e is AccountProblem && e.issue!=AccountIssue.UNAVAILABLE)throw e
            if(Json.parseToJsonElement(req("GET","rest/v1/blocked_users",token,key+("select" to "blocked_id"))).jsonArray.isNotEmpty())throw e}
        Unit
    }
    /** Platform picker must resize/re-encode to JPEG (without GPS/EXIF) before opting in to upload. */
    suspend fun saveAvatar(owner:String,objectId:String,jpeg:ByteArray):String=account.scoped(owner){token->
        require(userID.matches(objectId) && jpeg.size in 4..(10*1024*1024) &&
            jpeg[0]==0xff.toByte() && jpeg[1]==0xd8.toByte() && jpeg[jpeg.size-2]==0xff.toByte() && jpeg.last()==0xd9.toByte())
        val url=account.guardedRequest(token){(avatar ?: fail(AccountIssue.UNAVAILABLE)).upload(owner,objectId,jpeg,token)}
        val query=mapOf("user_id" to "eq."+owner,"select" to "user_id,avatar_url")
        suspend fun matches(raw:String):Boolean {
            val row=Json.parseToJsonElement(raw).jsonArray.singleOrNull()?.jsonObject ?: return false
            return row["user_id"]?.jsonPrimitive?.content==owner && row["avatar_url"]?.jsonPrimitive?.content==url
        }
        try{if(!matches(req("PATCH","rest/v1/profiles",token,query,buildJsonObject{put("avatar_url",url)},"return=representation")))fail(AccountIssue.UNCONFIRMED_WRITE)}
        catch(e:CancellationException){throw e}
        catch(e:Exception){if(e is AccountProblem && e.issue==AccountIssue.UNAUTHORIZED)throw e;if(!matches(req("GET","rest/v1/profiles",token,query)))throw e}
        url
    }
}
