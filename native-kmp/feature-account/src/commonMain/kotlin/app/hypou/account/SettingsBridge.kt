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
    // iOS has independently visible settings sections; never fetch blocked identities as collateral.
    private suspend fun section(work:suspend()->SettingsResult):SettingsResult = mutex.withLock {
        try { work() } catch(e:CancellationException){throw e}
        catch(e:Exception){SettingsResult(false,emptyList(),emptyList(),false,"Não foi possível confirmar. Tente novamente.")}
    }
    suspend fun interestSelection(owner:String)=section { SettingsResult(true,service.interestSelection(owner),emptyList(),false,"") }
    suspend fun updateInterestSelection(owner:String,selected:List<String>)=section {
        service.saveInterests(owner,selected);val stored=service.interestSelection(owner)
        check(stored.toSet()==selected.toSet());SettingsResult(true,stored,emptyList(),false,"")
    }
    suspend fun blockedPeople(owner:String)=section {SettingsResult(true,emptyList(),service.blockedPeople(owner),false,"")}
    suspend fun confirmUnblock(owner:String,userId:String)=section {
        service.unblock(owner,userId);val left=service.blockedPeople(owner)
        check(left.none{it.id==userId});SettingsResult(true,emptyList(),left,false,"")
    }
    suspend fun updateAvatarOnly(owner:String,objectId:String,jpeg:ByteArray)=section {
        service.saveAvatar(owner,objectId,jpeg);SettingsResult(true,emptyList(),emptyList(),false,"")
    }
    suspend fun load(owner:String)=action(owner){}
    suspend fun interests(owner:String,selected:List<String>)=action(owner){service.saveInterests(owner,selected)}
    suspend fun reminder(owner:String,enabled:Boolean)=action(owner){service.setReminder(owner,enabled)}
    suspend fun unblock(owner:String,userId:String)=action(owner){service.unblock(owner,userId)}
    suspend fun avatar(owner:String,objectId:String,jpeg:ByteArray)=action(owner){service.saveAvatar(owner,objectId,jpeg)}
}
