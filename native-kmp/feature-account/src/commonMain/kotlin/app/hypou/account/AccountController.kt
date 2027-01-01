package app.hypou.account

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex

/** UI-neutral workflow. Native views collect input and render a snapshot; they never handle tokens. */
enum class AccountPage { LOGIN, REGISTER, SIGNUP_CODE, RECOVER, RECOVERY_CODE, RESET_PASSWORD, LOAD_PROFILE, EDIT_PROFILE, INTERESTS, HOME, CHANGE_PASSWORD, DELETE_CONFIRM }
enum class AccountAction { RESTORE, BACK, REGISTER, RECOVER, EDIT, CHANGE_PASSWORD, REQUEST_DELETE, SUBMIT, RESEND, LOGOUT }
class AccountFields(val email:String="", val password:String="", val confirm:String="", val code:String="", val accepted:Boolean=false,
                    val name:String="", val location:String="", val bio:String="", val interests:List<String> = emptyList(), val appleCode:String?=null)
class AccountSnapshot(val page:AccountPage, val email:String, val profile:AccountProfile?, val status:String, val userId:String?, val needsApple:Boolean=false,val resendConfirmed:Boolean=false)
internal class AndroidOnboardingPreparedResult(val snapshot:AccountSnapshot,val preparation:AndroidOnboardingPreparation?)
internal class AndroidOnboardingFinishedResult(val snapshot:AccountSnapshot,val completion:AndroidOnboardingCompletion?)
internal class AndroidAvatarSaveResult(val confirmed:Boolean,val status:String)
class AccountController(private val service:AccountService) {
    private val guard=Mutex()
    private var page=AccountPage.LOGIN
    private var email=""
    private var owner:PublicAccount?=null
    private var profile:AccountProfile?=null
    private fun snapshot(status:String="",resendConfirmed:Boolean=false)=AccountSnapshot(page,email,profile,status,owner?.userId,owner?.appleLinked==true,resendConfirmed)
    private suspend fun loadProfile() {
        page=AccountPage.LOAD_PROFILE
        profile=service.profileFor(owner?.userId ?: fail(AccountIssue.UNAUTHORIZED))
        page=if(profile?.onboarded==true) AccountPage.HOME else AccountPage.EDIT_PROFILE
    }
    private suspend fun entered(u:PublicAccount) { owner=u; profile=null;email=u.email.orEmpty();loadProfile() }
    private fun cleared() { owner=null; profile=null; email="";page=AccountPage.LOGIN }
    private fun message(problem:AccountProblem)=when(problem.issue) {
        AccountIssue.CONFIRM_EMAIL -> "Confirme o código enviado para seu e-mail."
        AccountIssue.DUPLICATE -> "Use o login ou a recuperação de senha para continuar."
        AccountIssue.INVALID_EMAIL -> "Informe um e-mail válido."
        AccountIssue.INVALID_CREDENTIALS -> "E-mail, senha ou código inválido."
        AccountIssue.INVALID_PASSWORD -> "Use 12 ou mais caracteres, com letras e números."
        AccountIssue.INVALID_CODE -> "Digite os seis dígitos do código."
        AccountIssue.TERMS -> "Aceite os Termos de Uso para continuar."
        AccountIssue.INVALID_NAME -> "Informe um nome de até 80 caracteres e uma bio de até 500."
        AccountIssue.INVALID_INTERESTS -> "Escolha ao menos um dos interesses da lista."
        AccountIssue.UNAUTHORIZED -> "Sua sessão não está disponível."
        AccountIssue.RATE_LIMIT -> "Aguarde antes de tentar de novo."
        AccountIssue.SAME_PASSWORD -> "Essa senha já está em uso."
        AccountIssue.NEED_APPLE -> "Confirme sua identidade com a Apple."
        AccountIssue.UNCONFIRMED_WRITE -> "Não foi possível confirmar a alteração."
        AccountIssue.UNAVAILABLE -> "Serviço indisponível. Tente novamente."
    }
    suspend fun callback(url:String):AccountSnapshot {
        guard.lock() // launch URLs can arrive while restore() is still hydrating; never drop a callback.
        try {
            when(service.consumeAuthCallback(url)) {
                CodePurpose.RECOVERY -> page=AccountPage.RESET_PASSWORD
                CodePurpose.SIGNUP -> service.restore()?.let { entered(it) }
            }
            return snapshot()
        }catch(e:CancellationException){throw e}catch(e:Exception){return snapshot("Não foi possível confirmar o link. Solicite outro e-mail ou use o código.")}
        finally{guard.unlock()}
    }
    suspend fun signInSocial(provider:SocialProvider,idToken:String,nonce:String?,providerAccess:String?):AccountSnapshot {
        if(!guard.tryLock())return snapshot("Aguarde a operação em andamento.")
        try {
            if(page!=AccountPage.LOGIN && page!=AccountPage.REGISTER)return snapshot()
            entered(service.social(provider,idToken,nonce,providerAccess));return snapshot()
        } catch(e:CancellationException){throw e}
          catch(e:AccountProblem){return snapshot(message(e))}
          catch(e:Exception){return snapshot("Não foi possível entrar com o provedor.")}
        finally{guard.unlock()}
    }
    /** Only the currently admitted, onboarded HOME owner may trigger the exact
     * public read. Hold the existing UI workflow guard through chooser admission. */
    internal suspend fun shareOwnPublicProfile(expected:String,stillVisible:()->Boolean,
        deliver:(OwnPublicProfileShare)->Unit):Boolean {
        if(!guard.tryLock())return false
        try {
            fun current()=page==AccountPage.HOME && owner?.userId==expected &&
                profile?.userId==expected && profile?.onboarded==true && stillVisible()
            if(!current())return false
            return service.shareOwnPublicProfile(expected,::current,deliver)
        } catch(e:CancellationException){throw e}
          catch(_:Exception){return false}
        finally{guard.unlock()}
    }
    /** Android-only split. INTERESTS remains the legacy controller page;
     * the verified final choice is transient Android presentation state.
     * Existing perform(SUBMIT) semantics, including iOS, are untouched. */
    internal suspend fun prepareAndroidOnboarding(expected:String,categories:List<String>,stillCurrent:()->Boolean):AndroidOnboardingPreparedResult {
        if(!guard.tryLock())return AndroidOnboardingPreparedResult(snapshot("Aguarde a operação em andamento."),null)
        try{
            fun current()=page==AccountPage.INTERESTS && owner?.userId==expected && profile?.userId==expected &&
                profile?.onboarded==false && stillCurrent()
            if(!current())return AndroidOnboardingPreparedResult(snapshot("A conta ou tela mudou."),null)
            val prepared=service.prepareAndroidOnboardingFor(categories,expected,::current)
            if(!current())return AndroidOnboardingPreparedResult(snapshot("A conta ou tela mudou."),null)
            return AndroidOnboardingPreparedResult(snapshot(),prepared)
        }catch(e:CancellationException){throw e}
        catch(e:AccountProblem){
            if(e.issue==AccountIssue.UNAUTHORIZED && owner!=null && service.currentOwner()!=owner?.userId)cleared()
            val status=if(e.issue==AccountIssue.UNCONFIRMED_WRITE)
                "Não foi possível confirmar os interesses. Confira a mesma seleção antes de alterar." else message(e)
            return AndroidOnboardingPreparedResult(snapshot(status),null)
        }catch(_:Exception){return AndroidOnboardingPreparedResult(snapshot("Não foi possível confirmar os interesses."),null)}
        finally{guard.unlock()}
    }
    internal suspend fun discardAndroidOnboarding(prepared:AndroidOnboardingPreparation):AccountSnapshot{
        if(!guard.tryLock())return snapshot("Aguarde a operação em andamento.")
        try{
            return if(service.discardAndroidOnboarding(prepared))snapshot()
                else snapshot("A conclusão ainda não foi confirmada. Confira a mesma escolha antes de voltar.")
        }finally{guard.unlock()}
    }
    internal suspend fun finishAndroidOnboarding(prepared:AndroidOnboardingPreparation,choice:AndroidOnboardingChoice,
        expected:String,stillCurrent:()->Boolean):AndroidOnboardingFinishedResult {
        if(!guard.tryLock())return AndroidOnboardingFinishedResult(snapshot("Aguarde a operação em andamento."),null)
        try{
            fun current()=page==AccountPage.INTERESTS && owner?.userId==expected && profile?.userId==expected &&
                profile?.onboarded==false && stillCurrent()
            if(!current() || prepared.owner!=expected)return AndroidOnboardingFinishedResult(snapshot("A conta ou tela mudou."),null)
            val confirmed=service.completeAndroidOnboardingFor(prepared,choice,expected,::current)
            if(!current() || confirmed.userId!=expected || !confirmed.onboarded)
                return AndroidOnboardingFinishedResult(snapshot("Não foi possível confirmar a conclusão."),null)
            profile=confirmed;page=AccountPage.HOME
            return AndroidOnboardingFinishedResult(snapshot(),AndroidOnboardingCompletion(expected,choice))
        }catch(e:CancellationException){throw e}
        catch(e:AccountProblem){
            if(e.issue==AccountIssue.UNAUTHORIZED && owner!=null && service.currentOwner()!=owner?.userId)cleared()
            return AndroidOnboardingFinishedResult(snapshot(message(e)),null)
        }catch(_:Exception){return AndroidOnboardingFinishedResult(snapshot("Não foi possível confirmar a conclusão."),null)}
        finally{guard.unlock()}
    }

    /** Android-only authenticated edit; no location mutation on stale Profile route. */
    internal suspend fun saveAndroidProfileEdit(expected:String,fields:AccountFields,
        stillCurrent:()->Boolean):AccountSnapshot=saveAndroidEstablishedProfile(expected,fields,null,stillCurrent)
    internal suspend fun saveAndroidRegionProfileEdit(expected:String,fields:AccountFields,region:AndroidApproximateRegion,
        stillCurrent:()->Boolean):AccountSnapshot=saveAndroidEstablishedProfile(expected,fields,region,stillCurrent)
    private suspend fun saveAndroidEstablishedProfile(expected:String,fields:AccountFields,region:AndroidApproximateRegion?,
        stillCurrent:()->Boolean):AccountSnapshot{
        if(!guard.tryLock())return snapshot("Aguarde a operação em andamento.")
        try{
            val baseline=profile
            fun current()=page==AccountPage.EDIT_PROFILE && owner?.userId==expected &&
                profile===baseline && baseline?.userId==expected && baseline?.onboarded==true && stillCurrent()
            if(!current())return snapshot("A conta ou tela mudou.")
            if(region!=null && region.label!=fields.location)return snapshot("Selecione a região novamente.")
            val edited=if(region==null)service.saveAndroidProfileEditFor(fields.name,fields.bio,fields.location,
                checkNotNull(baseline).location,expected,::current)
                else service.saveAndroidTypedRegionFor(fields.name,fields.bio,region,expected,true,true,::current)
            if(!current() || edited.userId!=expected || !edited.onboarded)return snapshot("A conta ou tela mudou.")
            profile=edited;page=AccountPage.HOME
            return snapshot()
        }catch(e:CancellationException){throw e}
        catch(e:AccountProblem){
            if(e.issue==AccountIssue.UNAUTHORIZED && owner!=null && service.currentOwner()!=owner?.userId)cleared()
            return snapshot(if(e.issue==AccountIssue.UNCONFIRMED_WRITE)
                "Não foi possível confirmar a alteração. Confira os mesmos dados antes de editar novamente." else message(e))
        }catch(_:Exception){return snapshot("Não foi possível confirmar a alteração. Confira os mesmos dados antes de editar novamente.")}
        finally{guard.unlock()}
    }

    internal fun supportsAndroidProfileAvatar():Boolean=service.supportsAndroidProfileAvatar()
    /** HOME member or just-confirmed incomplete onboarding profile only.
     * No mutable global identity, stale form, generic transport or optimistic
     * confirmation. The UI owns the explicit selected draft and save tap. */
    internal suspend fun saveAndroidAvatar(expected:String,draft:AndroidAvatarDraft,established:Boolean,
        stillCurrent:()->Boolean):AndroidAvatarSaveResult{
        if(!guard.tryLock())return AndroidAvatarSaveResult(false,"Aguarde a operação em andamento.")
        try{
            val baseline=profile
            val expectedPage=if(established)AccountPage.HOME else AccountPage.INTERESTS
            fun current()=page==expectedPage && owner?.userId==expected && profile===baseline &&
                baseline?.userId==expected && baseline.onboarded==established && stillCurrent()
            if(!current())return AndroidAvatarSaveResult(false,"A conta ou tela mudou.")
            service.saveAndroidProfileAvatarFor(expected,draft,established,::current)
            if(!current())return AndroidAvatarSaveResult(false,"A conta ou tela mudou.")
            return AndroidAvatarSaveResult(true,"Foto de perfil atualizada.")
        }catch(e:CancellationException){throw e}
        catch(_:Exception){return AndroidAvatarSaveResult(false,"Não foi possível confirmar a foto de perfil.")}
        finally{guard.unlock()}
    }
    /** A confirmed initial profile can advance independently of its optional
     * avatar. A retired photo response cannot publish a success, but it must
     * not strand the already-confirmed profile on a stale form. Local owner
     * observation only, no refresh or network. */
    internal suspend fun reconcileAndroidInitialProfile(expected:String):AccountSnapshot?{
        if(!guard.tryLock())return null
        try{
            val baseline=profile ?:return null
            if(page!=AccountPage.INTERESTS || owner?.userId!=expected || baseline.userId!=expected ||
                baseline.onboarded || !service.matchesAndroidInitialProfileReceipt(expected,baseline))return null
            return snapshot()
        }finally{guard.unlock()}
    }
    /** Android initial profile: optional explicit typed region only. The
     * manual-text UI retains its label/coordinate semantics but uses an exact
     * scoped write and can never bypass a held typed mutation. The owner/profile route remains exact. */
    internal suspend fun saveAndroidInitialProfile(expected:String,fields:AccountFields,region:AndroidApproximateRegion?,
        stillCurrent:()->Boolean):AccountSnapshot{
        if(!guard.tryLock())return snapshot("Aguarde a operação em andamento.")
        try{
            val baseline=profile
            fun current()=page==AccountPage.EDIT_PROFILE && owner?.userId==expected && profile===baseline &&
                (baseline==null || (baseline.userId==expected && !baseline.onboarded)) && stillCurrent()
            if(!current() || (region!=null && region.label!=fields.location))return snapshot("A conta ou tela mudou.")
            val saved=if(region!=null)service.saveAndroidTypedRegionFor(fields.name,fields.bio,region,expected,false,baseline!=null,::current)
                else service.saveAndroidInitialTextProfileFor(fields.name,fields.bio,fields.location,
                    baseline?.location.orEmpty(),expected,baseline!=null,::current)
            if(!current() || saved.userId!=expected || saved.onboarded)return snapshot("A conta ou tela mudou.")
            profile=saved;page=AccountPage.INTERESTS
            return snapshot()
        }catch(e:CancellationException){throw e}
        catch(e:AccountProblem){
            if(e.issue==AccountIssue.UNAUTHORIZED && owner!=null && service.currentOwner()!=owner?.userId)cleared()
            return snapshot(if(e.issue==AccountIssue.UNCONFIRMED_WRITE)
                "Não foi possível confirmar a alteração. Confira os mesmos dados antes de editar novamente." else message(e))
        }catch(_:Exception){return snapshot("Não foi possível confirmar a alteração. Confira os mesmos dados antes de editar novamente.")}
        finally{guard.unlock()}
    }

    suspend fun perform(action:AccountAction,fields:AccountFields):AccountSnapshot = performInternal(action,fields,null)
    /** Security settings actions are scoped to the account that opened the settings sheet. */
    suspend fun performSettings(action:AccountAction,expectedOwner:String):AccountSnapshot =
        performInternal(action,AccountFields(),expectedOwner)
    /** Android Settings navigation only. Local identity lookup may suspend;
     * an explicitly transferred route must still be current before changing the page.
     * Legacy performSettings and iOS retain their original behavior. */
    internal suspend fun performAndroidSettingsNavigation(action:AccountAction,expectedOwner:String,stillCurrent:()->Boolean):AccountSnapshot {
        require(action in setOf(AccountAction.CHANGE_PASSWORD,AccountAction.REQUEST_DELETE))
        return performInternal(action,AccountFields(),expectedOwner,settingsCurrent=stillCurrent)
    }
    suspend fun confirmDeletion(expectedOwner:String,accepted:Boolean,appleCode:String?):AccountSnapshot =
        performInternal(AccountAction.SUBMIT,AccountFields(accepted=accepted,appleCode=appleCode),null,expectedOwner)
    /** Android-only confirm path; all existing Swift/legacy callers keep strict Apple code flow. */
    internal companion object {
        const val ANDROID_LOCAL_CLEAR_UNCONFIRMED="Sessão local encerrada. Não foi possível confirmar a limpeza dos dados locais."
    }
    /** Caller holds the controller guard. Never clear a replacement installed
     * identity; this is observation only, not a refresh or remote retry. */
    private suspend fun clearAndroidAuthoritativeLocalOwner(expectedOwner:String):Boolean {
        if(owner?.userId!=null && owner?.userId!=expectedOwner)return false
        val empty=try{service.currentOwner()==null}
          catch(e:CancellationException){throw e}
          catch(_:Exception){false}
        if(!empty)return false
        cleared()
        return true
    }
    /** Android-only explicit home logout, scoped to the exact foreground UI member. */
    internal suspend fun confirmAndroidLogout(expectedOwner:String,expectedPage:AccountPage,stillCurrent:()->Boolean,
        retryableNetwork:(Exception)->Boolean):AccountSnapshot {
        if(!guard.tryLock())return snapshot("Aguarde a operação em andamento.")
        try {
            fun current()=page==expectedPage && owner?.userId==expectedOwner && stillCurrent() && when(page){
                AccountPage.HOME,AccountPage.LOAD_PROFILE->true
                AccountPage.EDIT_PROFILE,AccountPage.INTERESTS->profile?.onboarded!=true
                else->false
            }
            if(!current())return snapshot("A conta ou tela mudou. Confirme novamente.")
            val result=service.logoutAndroidFor(expectedOwner,::current,retryableNetwork)
            cleared()
            return snapshot(androidLogoutConfirmation(result))
        }catch(e:CancellationException){throw e}
         catch(e:AccountProblem){
            if(clearAndroidAuthoritativeLocalOwner(expectedOwner))return snapshot(ANDROID_LOCAL_CLEAR_UNCONFIRMED)
            if(e.issue==AccountIssue.UNAUTHORIZED && owner!=null && service.currentOwner()!=owner?.userId)cleared()
            return snapshot("Não foi possível confirmar a saída.")
         }catch(_:Exception){
            if(clearAndroidAuthoritativeLocalOwner(expectedOwner))return snapshot(ANDROID_LOCAL_CLEAR_UNCONFIRMED)
            return snapshot("Não foi possível confirmar a saída.")
         }finally{guard.unlock()}
    }
    /** A local clear may commit before suspended cleanup finishes. A retired
     * Android action must not publish its receipt, but an empty authoritative
     * vault must not leave private HOME or delete-form content visible.
     * Never refresh, restore, or affect a replacement installed owner. */
    internal suspend fun reconcileAndroidLocalClear(expectedOwner:String):AccountSnapshot? {
        if(!guard.tryLock())return null
        try {
            if(!clearAndroidAuthoritativeLocalOwner(expectedOwner))return null
            return snapshot()
        } finally {guard.unlock()}
    }
    internal suspend fun confirmAndroidDeletion(expectedOwner:String,accepted:Boolean,stillCurrent:()->Boolean):AccountSnapshot {
        if(!guard.tryLock())return snapshot("Aguarde a operação em andamento.")
        try {
            fun current()=page==AccountPage.DELETE_CONFIRM && owner?.userId==expectedOwner && accepted && stillCurrent()
            if(!current())return snapshot("Confirme novamente na conta atual.")
            val scheduled=service.scheduleAndroidAccountDeletion(expectedOwner,accepted,::current)
            cleared()
            return snapshot(androidDeletionConfirmation(scheduled))
        }catch(e:CancellationException){throw e}
         catch(e:AccountProblem){
            if(clearAndroidAuthoritativeLocalOwner(expectedOwner))return snapshot(ANDROID_LOCAL_CLEAR_UNCONFIRMED)
            if(e.issue==AccountIssue.UNAUTHORIZED && owner!=null && service.currentOwner()!=owner?.userId)cleared()
            return snapshot(ANDROID_DELETION_UNCONFIRMED)
         }catch(_:Exception){
            if(clearAndroidAuthoritativeLocalOwner(expectedOwner))return snapshot(ANDROID_LOCAL_CLEAR_UNCONFIRMED)
            return snapshot(ANDROID_DELETION_UNCONFIRMED)
         }finally{guard.unlock()}
    }
    private suspend fun performInternal(action:AccountAction,fields:AccountFields,expectedSettingsOwner:String?,deletionOwner:String?=null,
        settingsCurrent:(()->Boolean)?=null):AccountSnapshot {
        if(!guard.tryLock()) return snapshot("Aguarde a operação em andamento.")
        try {
            if(deletionOwner!=null && (action!=AccountAction.SUBMIT || page!=AccountPage.DELETE_CONFIRM ||
                    owner?.userId!=deletionOwner || !fields.accepted)) return snapshot("Confirme novamente na conta atual.")
            if(expectedSettingsOwner!=null) {
                if(action !in setOf(AccountAction.CHANGE_PASSWORD,AccountAction.LOGOUT,AccountAction.REQUEST_DELETE) ||
                   page!=AccountPage.HOME || owner?.userId!=expectedSettingsOwner)
                    return snapshot("A conta ou tela mudou. Abra Configurações novamente.")
                if(settingsCurrent==null){
                    if(service.currentOwner()!=expectedSettingsOwner) fail(AccountIssue.UNAUTHORIZED)
                }else{
                    if(!settingsCurrent())return snapshot("A conta ou tela mudou. Abra Configurações novamente.")
                    val localOwner=service.currentOwner()
                    if(!settingsCurrent())return snapshot("A conta ou tela mudou. Abra Configurações novamente.")
                    if(localOwner!=expectedSettingsOwner) fail(AccountIssue.UNAUTHORIZED)
                }
            }
            when(action) {
                AccountAction.RESTORE -> { if(page==AccountPage.RESET_PASSWORD)return snapshot();val u=service.restore();if(u!=null) entered(u) else cleared() }
                AccountAction.BACK -> {
                    service.discardRecovery()
                    if(owner==null) { page=AccountPage.LOGIN;email="" }
                    else if(profile?.onboarded==true) page=AccountPage.HOME else page=AccountPage.EDIT_PROFILE
                }
                AccountAction.REGISTER -> if(owner==null) page=AccountPage.REGISTER
                AccountAction.RECOVER -> if(owner==null) page=AccountPage.RECOVER
                AccountAction.EDIT -> if(owner!=null) page=AccountPage.EDIT_PROFILE
                AccountAction.CHANGE_PASSWORD -> if(owner!=null) page=AccountPage.CHANGE_PASSWORD
                AccountAction.REQUEST_DELETE -> if(owner!=null) page=AccountPage.DELETE_CONFIRM
                AccountAction.LOGOUT -> { service.logoutFor(owner?.userId ?: fail(AccountIssue.UNAUTHORIZED));cleared() }
                AccountAction.RESEND -> {
                    val purpose=when(page) { AccountPage.SIGNUP_CODE -> CodePurpose.SIGNUP; AccountPage.RECOVERY_CODE -> CodePurpose.RECOVERY; else -> return snapshot() }
                    service.sendCode(email,purpose);return snapshot("Confira sua caixa de entrada.",resendConfirmed=true)
                }
                AccountAction.SUBMIT -> when(page) {
                    AccountPage.LOGIN -> {email=AccountRules.email(fields.email);entered(service.login(email,fields.password))}
                    AccountPage.REGISTER -> {
                        if(fields.password!=fields.confirm)return snapshot("As senhas não coincidem.")
                        email=AccountRules.email(fields.email);val u=service.signup(email,fields.password,fields.accepted)
                        if(u==null)page=AccountPage.SIGNUP_CODE else entered(u)
                    }
                    AccountPage.SIGNUP_CODE -> service.verify(email,fields.code,CodePurpose.SIGNUP)?.let { entered(it) }
                    AccountPage.RECOVER -> {email=AccountRules.email(fields.email);service.sendCode(email,CodePurpose.RECOVERY);page=AccountPage.RECOVERY_CODE}
                    AccountPage.RECOVERY_CODE -> {service.verify(email,fields.code,CodePurpose.RECOVERY);page=AccountPage.RESET_PASSWORD}
                    AccountPage.RESET_PASSWORD,AccountPage.CHANGE_PASSWORD -> {
                        if(fields.password!=fields.confirm)return snapshot("As senhas não coincidem.")
                        val isRecovery=page==AccountPage.RESET_PASSWORD
                        val u=service.updatePasswordFor(fields.password,isRecovery,if(isRecovery)null else owner?.userId ?: fail(AccountIssue.UNAUTHORIZED));entered(u)
                    }
                    AccountPage.LOAD_PROFILE -> loadProfile()
                    AccountPage.EDIT_PROFILE -> {profile=service.saveProfileFor(fields.name,fields.bio,fields.location,owner?.userId ?: fail(AccountIssue.UNAUTHORIZED));page=if(profile?.onboarded==true) AccountPage.HOME else AccountPage.INTERESTS}
                    AccountPage.INTERESTS -> {service.onboardFor(fields.interests,owner?.userId ?: fail(AccountIssue.UNAUTHORIZED));loadProfile()}
                    AccountPage.DELETE_CONFIRM -> { if(!fields.accepted)return snapshot("Confirme a exclusão permanente.");val expected=owner?.userId ?: return snapshot();service.deleteAccount(fields.appleCode,expected);cleared() }
                    AccountPage.HOME -> Unit
                }
            }
            return snapshot()
        } catch(e:CancellationException){throw e}
          catch(e:AccountProblem){ if(e.issue==AccountIssue.UNAUTHORIZED && owner!=null && service.currentOwner()!=owner?.userId)cleared(); if(e.issue==AccountIssue.CONFIRM_EMAIL && page==AccountPage.LOGIN)page=AccountPage.SIGNUP_CODE;return snapshot(message(e)) }
          catch(e:Exception){return snapshot("Não foi possível confirmar a operação. Tente novamente.")}
        finally {guard.unlock()}
    }
}
