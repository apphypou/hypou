package app.hypou.account

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class SettingsResult(val ready:Boolean,val interests:List<String>,val blocked:List<BlockedAccount>,val reminderEnabled:Boolean,val status:String)
class SettingsBridge(private val service:AccountSettings) {
    private val mutex=Mutex()
    fun choices(): List<String> = AccountRules.interests
    private suspend fun action(owner:String,write:suspend()->Unit):SettingsResult = mutex.withLock {
        try {write();val result=service.load(owner);SettingsResult(true,result.interests,result.blocked,result.reminderEnabled,"")}
        catch(e:CancellationException){throw e}
        catch(e:Exception){SettingsResult(false,emptyList(),emptyList(),false,"Não foi possível confirmar suas configurações. Atualize antes de tentar novamente.")}
    }
    suspend fun load(owner:String)=action(owner){}
    suspend fun interests(owner:String,selected:List<String>)=action(owner){service.saveInterests(owner,selected)}
    suspend fun reminder(owner:String,enabled:Boolean)=action(owner){service.setReminder(owner,enabled)}
    suspend fun unblock(owner:String,userId:String)=action(owner){service.unblock(owner,userId)}
    suspend fun avatar(owner:String,objectId:String,jpeg:ByteArray)=action(owner){service.saveAvatar(owner,objectId,jpeg)}
}
