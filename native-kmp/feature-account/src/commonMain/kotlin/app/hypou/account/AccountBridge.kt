package app.hypou.account

/** Deliberately small Objective-C export: strings, lists, primitives, never raw session credentials. */
class NativeAccountState(val page:String,val email:String,val name:String,val bio:String,val location:String,val status:String,val userId:String?,val needsApple:Boolean=false,val resendConfirmed:Boolean=false,val onboardingProfileEditor:Boolean=false)
class AccountBridge(private val controller:AccountController) {
    fun categories():List<String> = AccountRules.interests
    private fun export(r:AccountSnapshot)=NativeAccountState(r.page.name,r.email,r.profile?.name.orEmpty(),r.profile?.bio.orEmpty(),r.profile?.location.orEmpty(),r.status,r.userId,r.needsApple,r.resendConfirmed,
        r.page==AccountPage.EDIT_PROFILE && r.userId!=null && r.profile?.onboarded!=true)
    fun acceptsCallback(url:String):Boolean = NativePreviewRedirect.accepts(url)
    suspend fun callback(url:String):NativeAccountState = export(controller.callback(url))
    suspend fun social(provider:String,idToken:String,nonce:String?,providerAccess:String?):NativeAccountState {
        val p=SocialProvider.entries.firstOrNull { it.wire==provider } ?: return NativeAccountState("LOGIN","","","","","Provedor indisponível.",null)
        return export(controller.signInSocial(p,idToken,nonce,providerAccess))
    }
    @Throws(Exception::class)
    suspend fun settingsAction(action:String,expectedOwner:String):NativeAccountState {
        val command=AccountAction.entries.firstOrNull{it.name==action && it in setOf(AccountAction.CHANGE_PASSWORD,AccountAction.LOGOUT,AccountAction.REQUEST_DELETE)} ?: throw IllegalArgumentException("Ação indisponível")
        return export(controller.performSettings(command,expectedOwner))
    }
    suspend fun confirmDeletion(expectedOwner:String,accepted:Boolean,appleCode:String?):NativeAccountState =
        export(controller.confirmDeletion(expectedOwner,accepted,appleCode))
    suspend fun submit(action:String,email:String,password:String,confirm:String,code:String,accepted:Boolean,name:String,location:String,bio:String,interests:List<String>,appleCode:String?):NativeAccountState {
        val command=AccountAction.entries.firstOrNull{it.name==action} ?: return NativeAccountState("LOGIN","","","","","Ação indisponível.",null)
        val r=controller.perform(command,AccountFields(email,password,confirm,code,accepted,name,location,bio,interests,appleCode))
        return export(r)
    }
}
