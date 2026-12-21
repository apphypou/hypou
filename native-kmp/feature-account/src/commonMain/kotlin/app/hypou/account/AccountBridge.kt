package app.hypou.account

/** Deliberately small Objective-C export: strings, lists, primitives, never raw session credentials. */
class NativeAccountState(val page:String,val email:String,val name:String,val bio:String,val location:String,val status:String,val userId:String?)
class AccountBridge(private val controller:AccountController) {
    fun categories():List<String> = AccountRules.interests
    suspend fun submit(action:String,email:String,password:String,confirm:String,code:String,accepted:Boolean,name:String,location:String,bio:String,interests:List<String>,appleCode:String?):NativeAccountState {
        val command=AccountAction.entries.firstOrNull{it.name==action} ?: return NativeAccountState("LOGIN","","","","","Ação indisponível.",null)
        val r=controller.perform(command,AccountFields(email,password,confirm,code,accepted,name,location,bio,interests,appleCode))
        return NativeAccountState(r.page.name,r.email,r.profile?.name.orEmpty(),r.profile?.bio.orEmpty(),r.profile?.location.orEmpty(),r.status,r.userId)
    }
}
