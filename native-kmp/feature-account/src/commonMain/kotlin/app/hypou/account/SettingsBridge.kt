package app.hypou.account

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class SettingsResult(val ready:Boolean,val interests:List<String>,val blocked:List<BlockedAccount>,val reminderEnabled:Boolean,val status:String)
class DeviceReminderResult(val ready:Boolean,val enabled:Boolean)
class SettingsBridge(private val service:AccountSettings) {
    private val mutex=Mutex()
    fun choices(): List<String> = AccountRules.interests
    private suspend fun action(owner:String,write:suspend()->Unit):SettingsResult = mutex.withLock {
        try {write();val result=service.load(owner);SettingsResult(true,result.interests,result.blocked,result.reminderEnabled,"")}
        catch(e:CancellationException){throw e}
        catch(e:Exception){SettingsResult(false,emptyList(),emptyList(),false,"Não foi possível confirmar suas configurações. Atualize antes de tentar novamente.")}
    }
    suspend fun deviceReminder(owner:String):DeviceReminderResult = deviceReminderAction(owner,null)
    suspend fun updateDeviceReminder(owner:String,enabled:Boolean):DeviceReminderResult = deviceReminderAction(owner,enabled)
    private suspend fun deviceReminderAction(owner:String,change:Boolean?):DeviceReminderResult = try {
        if(change!=null)service.setReminder(owner,change)
        DeviceReminderResult(true,service.readReminder(owner))
    }catch(e:CancellationException){throw e}
    catch(e:Exception){DeviceReminderResult(false,false)}
    suspend fun load(owner:String)=action(owner){}
    suspend fun interests(owner:String,selected:List<String>)=action(owner){service.saveInterests(owner,selected)}
    suspend fun reminder(owner:String,enabled:Boolean)=action(owner){service.setReminder(owner,enabled)}
    suspend fun unblock(owner:String,userId:String)=action(owner){service.unblock(owner,userId)}
    suspend fun avatar(owner:String,objectId:String,jpeg:ByteArray)=action(owner){service.saveAvatar(owner,objectId,jpeg)}
}
