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
    private fun cleanDraft(owner:String,loaded:List<String>,notice:String=""):InterestDraft {
        val normalized=loaded.distinct().sorted();return InterestDraft(owner,normalized,normalized,"CLEAN",notice)
    }
    suspend fun openInterestDraft(owner:String):InterestDraft = mutex.withLock {
        try{cleanDraft(owner,service.interestSelection(owner))}
        catch(e:CancellationException){throw e}
        catch(e:Exception){InterestDraft(owner,emptyList(),emptyList(),"LOAD","Não foi possível carregar os interesses.")}
    }
    suspend fun commitInterestDraft(owner:String,draft:InterestDraft):InterestDraft = mutex.withLock {
        if(draft.owner!=owner)return@withLock InterestDraft(owner,emptyList(),emptyList(),"LOAD","Reabra as preferências desta conta.")
        if(draft.phase !in setOf("DIRTY","VERIFY"))return@withLock draft
        fun pending()=InterestDraft(owner,draft.baseline,draft.selected,"VERIFY","Sua seleção está guardada nesta tela. Verifique antes de tentar salvar de novo.")
        try {
            val stored=service.interestSelection(owner).distinct().sorted()
            if(stored==draft.selected)return@withLock cleanDraft(owner,stored,"Interesses confirmados.")
            if(draft.phase=="VERIFY")return@withLock InterestDraft(owner,stored,draft.selected,"DIRTY","Sua seleção ainda não foi confirmada. Toque em salvar para tentar novamente.")
            service.saveInterests(owner,draft.selected)
            val confirmed=service.interestSelection(owner).distinct().sorted()
            if(confirmed==draft.selected)cleanDraft(owner,confirmed,"Interesses confirmados.") else pending()
        }catch(e:CancellationException){throw e}
        catch(e:Exception){
            if(e is AccountProblem && e.issue==AccountIssue.UNAUTHORIZED) InterestDraft(owner,emptyList(),emptyList(),"LOAD","Sessão alterada. Reabra as preferências.")
            else pending()
        }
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
