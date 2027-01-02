package app.hypou.account

import androidx.compose.foundation.layout.*
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import android.os.SystemClock
import kotlinx.coroutines.delay
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag

/** The no-arg screen is explicit offline smoke. Live wiring must inject a configured controller. */
@Composable fun AccountScreen() { AccountForm(null, {}, null, null, null, {}, null, AccountEntry.LOGIN, {}, {}, null, null,null,null,null) }
/** Android-only home destinations. No Market repository is available in Account. */
enum class ProfileCommerceDestination { CREATE, ITEMS, SAVED, WISHES }
class AndroidSocialReceipt(val idToken:String,val nonce:String?,val accessToken:String?,val authorizationCode:String?)
interface AndroidSocialFlow {
    fun supports(provider:SocialProvider):Boolean
    suspend fun authorize(provider:SocialProvider):AndroidSocialReceipt
}
@Composable fun AccountScreen(controller:AccountController,onIdentityChanged:(String?)->Unit={},social:AndroidSocialFlow?=null,settings:SettingsBridge?=null,callbackUrl:String?=null,onCallbackConsumed:()->Unit={},browser:AndroidBrowserSocialFlow?=null,initialEntry:AccountEntry=AccountEntry.LOGIN,onGuestAuthOwner:(String?)->Unit={},onGuestAuthCancelled:()->Unit={},profileStats:ProfileStatsReader?=null,
    onOpenCommerce:((String,ProfileCommerceDestination)->Unit)?=null,
    onAndroidOnboardingCurrent:(()->Boolean)?=null,onAndroidOnboardingCompleted:((AndroidOnboardingCompletion)->Unit)?=null,
    onAndroidProfileEditCurrent:(()->Boolean)?=null) {
    key(controller) { AccountForm(controller, onIdentityChanged, social, settings, callbackUrl, onCallbackConsumed, browser, initialEntry, onGuestAuthOwner, onGuestAuthCancelled, profileStats,onOpenCommerce,onAndroidOnboardingCurrent,onAndroidOnboardingCompleted,onAndroidProfileEditCurrent) }
}

@Composable private fun AccountForm(controller: AccountController?, onIdentityChanged:(String?)->Unit,
    social:AndroidSocialFlow?, settings:SettingsBridge?, callbackUrl:String?, onCallbackConsumed:()->Unit, browser:AndroidBrowserSocialFlow?, initialEntry:AccountEntry, onGuestAuthOwner:(String?)->Unit, onGuestAuthCancelled:()->Unit, profileStats:ProfileStatsReader?,onOpenCommerce:((String,ProfileCommerceDestination)->Unit)?,
    onAndroidOnboardingCurrent:(()->Boolean)?,onAndroidOnboardingCompleted:((AndroidOnboardingCompletion)->Unit)?,
    onAndroidProfileEditCurrent:(()->Boolean)?) {
    val preview = controller == null
    val notifyOwner by rememberUpdatedState(onIdentityChanged)
    val consumed by rememberUpdatedState(onCallbackConsumed)
    val observeGuestOwner by rememberUpdatedState(onGuestAuthOwner)
    val cancelGuestAuth by rememberUpdatedState(onGuestAuthCancelled)
    var initial by remember(controller){mutableStateOf(initialEntry)}
    val uri=LocalUriHandler.current
    var state by remember(controller){mutableStateOf(AccountSnapshot(AccountPage.LOGIN,"",null,"",null))}
    val context=LocalContext.current
    val avatarHome=remember(controller,context){ProfileAvatarHomeFence()}
    var avatarEpoch by remember(controller){mutableIntStateOf(0)}
    fun retireAvatar(){avatarHome.retire();avatarEpoch++}
    var busy by remember(controller){mutableStateOf(false)}
    var restored by remember(controller){mutableStateOf(preview)}
    var resendUntil by remember(state.page,state.email,controller){mutableStateOf(0L)}
    var resendSeconds by remember(state.page,state.email,controller){mutableStateOf(0)}
    LaunchedEffect(resendUntil) {
        while(true) {
            resendSeconds = ((resendUntil - SystemClock.elapsedRealtime()).coerceAtLeast(0L).plus(999L) / 1000L).toInt()
            if(resendSeconds == 0) break
            delay(250)
        }
    }
    val splitOnboarding=onAndroidOnboardingCurrent!=null && onAndroidOnboardingCompleted!=null
    fun accept(result:AccountSnapshot, force:Boolean=false,completion:AndroidOnboardingCompletion?=null) {
        val previous=state.hostOwner()
        if(result.page!=AccountPage.HOME || result.hostOwner()!=previous)retireAvatar()
        state=result
        if(result.resendConfirmed) resendUntil=SystemClock.elapsedRealtime()+60_000L
        // Raw owner is not an admitted member. Notify the transient continuation fence first,
        // then let the host perform its independent owner/profile verification.
        observeGuestOwner(result.userId)
        if(completion!=null){
            if(result.hostOwner()==completion.owner)onAndroidOnboardingCompleted?.invoke(completion)
        }else if(force || result.hostOwner()!=previous)notifyOwner(result.hostOwner())
    }
    val avatarMemberAdmission=LocalAndroidAvatarMemberAdmission.current
    var settingsOpen by remember(controller,state.userId,settings){mutableStateOf(false)}
    var settingsVisit by remember(controller,state.userId,settings){mutableStateOf<Any?>(null)}
    var settingsTransfer by remember(controller,state.userId,settings){mutableStateOf<AndroidSettingsSecurityTransfer?>(null)}
    fun closeSettings(){settingsVisit=null;settingsOpen=false}
    val latestSettingsRoute by rememberUpdatedState(onAndroidProfileEditCurrent)
    val page=state.page
    var email by remember(page,controller,state.userId){mutableStateOf(state.email)}
    var pw by remember(page,controller,state.userId){mutableStateOf(TextFieldValue(""))};var confirm by remember(page,controller,state.userId){mutableStateOf(TextFieldValue(""))}
    val visibility=remember(page,controller,state.userId){AccountPasswordVisibility()}
    val activityOwner=remember(context){accountActivity(context) as? LifecycleOwner}
    var avatarForeground by remember(activityOwner){mutableStateOf(activityOwner?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED)==true)}
    val shareRoute=remember(controller,state.userId,activityOwner){OwnProfileShareRoute()}
    val shareLaunch=LocalOwnProfileShareLauncher.current
    val latestCallback by rememberUpdatedState(callbackUrl)
    var shareFailed by remember(controller,state.userId,state.page){mutableStateOf(false)}
    DisposableEffect(activityOwner,visibility,shareRoute){
        val observer=LifecycleEventObserver{_,event->
            if(event in setOf(Lifecycle.Event.ON_PAUSE,Lifecycle.Event.ON_STOP,Lifecycle.Event.ON_DESTROY)){
                visibility.hide();shareRoute.retire()
            }
        }
        activityOwner?.lifecycle?.addObserver(observer)
        onDispose{activityOwner?.lifecycle?.removeObserver(observer);visibility.hide();shareRoute.retire()}
    }
    DisposableEffect(activityOwner,avatarHome){
        val observer=LifecycleEventObserver{_,event->
            if(event==Lifecycle.Event.ON_RESUME)avatarForeground=true
            if(event in setOf(Lifecycle.Event.ON_PAUSE,Lifecycle.Event.ON_STOP,Lifecycle.Event.ON_DESTROY)){
                retireAvatar();avatarForeground=false
            }
        }
        activityOwner?.lifecycle?.addObserver(observer)
        onDispose{activityOwner?.lifecycle?.removeObserver(observer);avatarHome.retire()}
    }
    fun foreground()=activityOwner?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED)==true
    var code by remember(page,controller,state.userId){mutableStateOf("")};var accepted by remember(page,controller,state.userId){mutableStateOf(false)}
    // A deletion consent belongs to one foreground confirmation. Once that
    // route loses foreground, require a new explicit confirmation; a sent
    // request may have reached the server, even if its receipt was lost.
    val deletionForm=remember(activityOwner,page,controller,state.userId){AndroidAccountActionFormLease()}
    val logoutForm=remember(activityOwner,page,controller,state.userId){AndroidAccountActionFormLease()}
    val profileForm=remember(activityOwner,page,controller,state.userId){AndroidAccountActionFormLease()}
    val avatarEditForm=remember(activityOwner,page,controller,state.userId){AndroidAccountActionFormLease()}
    DisposableEffect(activityOwner,deletionForm,logoutForm,profileForm,avatarEditForm){
        val observer=LifecycleEventObserver{_,event->
            if(page==AccountPage.DELETE_CONFIRM && event in setOf(Lifecycle.Event.ON_PAUSE,Lifecycle.Event.ON_STOP,Lifecycle.Event.ON_DESTROY)){
                if(event==Lifecycle.Event.ON_DESTROY)deletionForm.retire() else deletionForm.advance()
                accepted=false
            }
            if(page in setOf(AccountPage.HOME,AccountPage.EDIT_PROFILE) && event in setOf(Lifecycle.Event.ON_PAUSE,Lifecycle.Event.ON_STOP,Lifecycle.Event.ON_DESTROY)){
                if(event==Lifecycle.Event.ON_DESTROY)avatarEditForm.retire() else avatarEditForm.advance()
            }
            if(page==AccountPage.EDIT_PROFILE && event in setOf(Lifecycle.Event.ON_PAUSE,Lifecycle.Event.ON_STOP,Lifecycle.Event.ON_DESTROY)){
                if(event==Lifecycle.Event.ON_DESTROY)profileForm.retire() else profileForm.advance()
            }
            if(page in setOf(AccountPage.HOME,AccountPage.LOAD_PROFILE,AccountPage.EDIT_PROFILE,AccountPage.INTERESTS) &&
                event in setOf(Lifecycle.Event.ON_PAUSE,Lifecycle.Event.ON_STOP,Lifecycle.Event.ON_DESTROY)){
                if(event==Lifecycle.Event.ON_DESTROY)logoutForm.retire() else logoutForm.advance()
            }
        }
        activityOwner?.lifecycle?.addObserver(observer)
        onDispose{activityOwner?.lifecycle?.removeObserver(observer);deletionForm.retire();logoutForm.retire();profileForm.retire();avatarEditForm.retire()}
    }
    var name by remember(page,controller,state.userId){mutableStateOf(state.profile?.name.orEmpty())};var location by remember(page,controller,state.userId){mutableStateOf(state.profile?.location.orEmpty())};var bio by remember(page,controller,state.userId){mutableStateOf(state.profile?.bio.orEmpty())}
    var selectedAvatar by remember(page,controller,state.userId){mutableStateOf<AndroidAvatarSelection?>(null)}
    var avatarSelectionPending by remember(page,controller,state.userId){mutableStateOf(false)}
    var avatarSaveGeneration by remember(page,controller,state.userId){mutableIntStateOf(0)}
    var avatarSaveNotice by remember(page,controller,state.userId){mutableStateOf("")}
    var selectedRegion by remember(page,controller,state.userId){mutableStateOf<AndroidApproximateRegion?>(null)}
    val regionLookup=LocalAndroidRegionLookup.current
    var interests by remember(page,controller,state.userId){mutableStateOf(listOf<String>())}
    var prepared by remember(page,controller,state.userId){mutableStateOf<AndroidOnboardingPreparation?>(null)}
    var finalChoice by remember(prepared){mutableStateOf<AndroidOnboardingChoice?>(null)}
    val scope=rememberCoroutineScope()
    fun onboardingCurrent(expected:String)=splitOnboarding && state.page==AccountPage.INTERESTS &&
        state.userId==expected && latestCallback==null && foreground() && onAndroidOnboardingCurrent?.invoke()==true
    fun finishOnboarding(choice:AndroidOnboardingChoice){
        val currentController=controller ?:return
        val receipt=prepared ?:return
        val expected=state.userId ?:return
        if(!restored || busy || receipt.owner!=expected || !onboardingCurrent(expected) ||
            finalChoice?.let{it!=choice}==true)return
        finalChoice=choice;busy=true
        scope.launch {
            try{
                fun current()=prepared===receipt && onboardingCurrent(expected)
                val result=currentController.finishAndroidOnboarding(receipt,choice,expected,::current)
                if(current())accept(result.snapshot,completion=result.completion)
            }catch(e:CancellationException){throw e}
            catch(_:Exception){if(onboardingCurrent(expected))state=AccountSnapshot(state.page,state.email,state.profile,
                "Não foi possível confirmar a conclusão.",state.userId,state.needsApple)}
            finally{busy=false}
        }
    }
    val fields=AccountFields(email,pw.text,confirm.text,code,accepted,name,location,bio,interests,null)
    fun run(action:AccountAction,transfer:AndroidSettingsSecurityTransfer?=null){
        if(controller==null) {
            val target=when(action) {
                AccountAction.REGISTER->AccountPage.REGISTER
                AccountAction.RECOVER->AccountPage.RECOVER
                AccountAction.BACK->AccountPage.LOGIN
                else->null
            }
            if(target!=null) state=AccountSnapshot(target,"",null,"",null)
        } else if(restored && !busy) {
            val transferTicket=if(transfer==null)null else logoutForm.capture()
            fun transferredCurrent()=transfer==null || (state.hostOwner()==transfer.owner &&
                logoutForm.current(transferTicket) && transfer.current())
            if(!transferredCurrent())return
            if(page==AccountPage.EDIT_PROFILE && action==AccountAction.SUBMIT && avatarSelectionPending)return
            if(page==AccountPage.HOME)retireAvatar()
            if(action==AccountAction.LOGOUT)cancelGuestAuth() // explicit cancellation, irrespective of RPC outcome
            // The tap owns this exact origin route callback; never consult a newer
            // same-owner composition's callback after the write has suspended.
            val editOrigin=onAndroidProfileEditCurrent
            val profileTicket=if(action==AccountAction.SUBMIT && page==AccountPage.EDIT_PROFILE)profileForm.capture() else null
            val profileOwner=state.userId
            val regionAtTap=selectedRegion
            val avatarAtTap=selectedAvatar
            val onboardingOrigin=onAndroidOnboardingCurrent
            val deletionTicket=if(action==AccountAction.SUBMIT && page==AccountPage.DELETE_CONFIRM)deletionForm.capture() else null
            val deletionOwner=state.userId
            val deletionConsent=accepted
            val logoutTicket=if(action==AccountAction.LOGOUT)logoutForm.capture() else null
            val logoutPage=page
            val logoutOwner=state.userId
            visibility.hide();shareRoute.retire();busy=true
            scope.launch { try {
                if(!transferredCurrent())return@launch
                val owner=state.userId
                if(splitOnboarding && page==AccountPage.INTERESTS && owner!=null){
                    if(action==AccountAction.BACK && prepared!=null){
                        val receipt=checkNotNull(prepared)
                        val result=controller.discardAndroidOnboarding(receipt)
                        if(onboardingCurrent(owner)){
                            if(result.status.isEmpty()){prepared=null;finalChoice=null}
                            accept(result)
                        }
                        return@launch
                    }
                    if(action==AccountAction.SUBMIT){
                        if(!onboardingCurrent(owner) || prepared!=null)return@launch
                        val result=controller.prepareAndroidOnboarding(owner,interests){onboardingCurrent(owner)}
                        if(onboardingCurrent(owner)){
                            accept(result.snapshot)
                            if(result.snapshot.page==AccountPage.INTERESTS && result.snapshot.userId==owner)
                                prepared=result.preparation
                        }
                        return@launch
                    }
                }
                if(action==AccountAction.SUBMIT && page==AccountPage.EDIT_PROFILE && owner!=null &&
                    (state.profile?.onboarded!=true || editOrigin!=null)){
                    val established=state.profile?.onboarded==true
                    fun current()=profileForm.current(profileTicket) && state.page==AccountPage.EDIT_PROFILE &&
                        state.userId==owner && profileOwner==owner && (state.profile?.onboarded==true)==established &&
                        selectedRegion==regionAtTap && location==fields.location &&
                        !settingsOpen && latestCallback==null && restored && foreground() &&
                        (!established || editOrigin?.invoke()==true)
                    if(!current())return@launch
                    val edited=if(!established)controller.saveAndroidInitialProfile(owner,fields,regionAtTap,::current)
                        else if(regionAtTap!=null)controller.saveAndroidRegionProfileEdit(owner,fields,regionAtTap,::current)
                        else controller.saveAndroidProfileEdit(owner,fields,::current)
                    var final=edited
                    if(!established && edited.page==AccountPage.INTERESTS && edited.userId==owner &&
                        avatarAtTap!=null && current() && selectedAvatar===avatarAtTap && avatarAtTap.current() && onboardingOrigin?.invoke()==true){
                        val photo=controller.saveAndroidAvatar(owner,avatarAtTap.draft,false){
                            current() && selectedAvatar===avatarAtTap && avatarAtTap.current() && onboardingOrigin.invoke()
                        }
                        if(current())final=AccountSnapshot(edited.page,edited.email,edited.profile,
                            if(photo.confirmed)photo.status else "Perfil salvo. A foto não foi confirmada.",
                            edited.userId,edited.needsApple)
                    }
                    if(current())accept(final)
                    else if(state.userId==owner && latestCallback==null){
                        val reconciled=controller.reconcileAndroidLocalClear(owner)
                            ?:if(!established)controller.reconcileAndroidInitialProfile(owner) else null
                        if(reconciled!=null && state.userId==owner && latestCallback==null)accept(reconciled)
                    }
                    return@launch
                }
                val result=when {
                    action==AccountAction.SUBMIT && page==AccountPage.DELETE_CONFIRM && owner!=null -> {
                        // The Android endpoint explicitly supports scheduled deletion
                        // without an Apple revocation token. Do not attempt provider auth.
                        fun current()=deletionForm.current(deletionTicket) && state.page==AccountPage.DELETE_CONFIRM &&
                            state.userId==owner && owner==deletionOwner && deletionConsent && accepted &&
                            restored && foreground() && !settingsOpen && latestCallback==null
                        if(!current())return@launch
                        val scheduled=controller.confirmAndroidDeletion(owner,deletionConsent,::current)
                        if(current())accept(scheduled)
                        else if(state.userId==owner && latestCallback==null){
                            // Receipt belongs to the retired action; only reconcile
                            // an independently observed local credential clear.
                            val reconciled=controller.reconcileAndroidLocalClear(owner)
                            if(reconciled!=null && state.userId==owner && latestCallback==null)accept(reconciled)
                        }
                        return@launch
                    }
                    action==AccountAction.LOGOUT && owner!=null -> {
                        fun current()=logoutForm.current(logoutTicket) && state.page==logoutPage &&
                            owner==logoutOwner && state.userId==owner && restored && foreground() &&
                            !settingsOpen && latestCallback==null && transferredCurrent()
                        if(!current())return@launch
                        val signedOut=controller.confirmAndroidLogout(owner,logoutPage,::current,::isRetryableAndroidLogoutNetworkFailure)
                        if(current())accept(signedOut)
                        else if(state.userId==owner && latestCallback==null){
                            // Receipt belongs to the retired action; only reconcile
                            // an independently observed local credential clear.
                            val reconciled=controller.reconcileAndroidLocalClear(owner)
                            if(reconciled!=null && state.userId==owner && latestCallback==null)accept(reconciled)
                        }
                        return@launch
                    }
                    page==AccountPage.HOME && owner!=null &&
                        action in setOf(AccountAction.CHANGE_PASSWORD,AccountAction.REQUEST_DELETE) ->
                            if(transfer!=null)controller.performAndroidSettingsNavigation(action,transfer.owner,::transferredCurrent)
                            else controller.performSettings(action,owner)
                    else -> controller.perform(action,fields)
                }
                if(transferredCurrent())accept(result)
            } catch(e:CancellationException){throw e}
              catch(_:Exception){if(transferredCurrent())state=AccountSnapshot(state.page,state.email,state.profile,"Operação indisponível.",state.userId,state.needsApple)}
              finally {if(transfer!=null && settingsTransfer===transfer)settingsTransfer=null;busy=false} }
        }
    }
    LaunchedEffect(controller,callbackUrl) {
        if(controller!=null && (callbackUrl!=null || !restored)) {
            if(state.page==AccountPage.HOME)retireAvatar()
            visibility.hide();shareRoute.retire();busy=true
            try {
                if(callbackUrl!=null){settingsTransfer=null;closeSettings()}
                val selected=initial;initial=AccountEntry.LOGIN
                val result=if(callbackUrl!=null)controller.callback(callbackUrl) else
                    initialAccountEntry(controller,controller.perform(AccountAction.RESTORE,AccountFields()),selected)
                accept(result,true);restored=true
                if(callbackUrl!=null)consumed()
            } finally {busy=false}
        }
    }
    BackHandler(enabled=restored && !busy && page !in setOf(AccountPage.HOME,AccountPage.LOGIN,AccountPage.LOAD_PROFILE)) {run(AccountAction.BACK)}
    val active=restored && !busy && !preview
    val observedTransfer=settingsTransfer
    val transferWitness=observedTransfer?.current()!=false
    SideEffect {
        if(observedTransfer!=null && settingsTransfer===observedTransfer && !transferWitness)settingsTransfer=null
    }
    if(settingsOpen && settings!=null && state.hostOwner()!=null && page==AccountPage.HOME){
        val settingsOwner=checkNotNull(state.hostOwner())
        val visit=checkNotNull(settingsVisit)
        val settingsRoute=onAndroidProfileEditCurrent
        val settingsActions=remember(settings,controller,settingsOwner,visit,activityOwner){AndroidAccountActionFormLease()}
        var settingsActionEpoch by remember(settingsActions){mutableIntStateOf(0)}
        DisposableEffect(activityOwner,settingsActions){
            val observer=LifecycleEventObserver{_,event->
                if(event in setOf(Lifecycle.Event.ON_PAUSE,Lifecycle.Event.ON_STOP,Lifecycle.Event.ON_DESTROY)){
                    if(event==Lifecycle.Event.ON_DESTROY)settingsActions.retire() else settingsActions.advance()
                    settingsActionEpoch++
                }
            }
            activityOwner?.lifecycle?.addObserver(observer)
            onDispose{activityOwner?.lifecycle?.removeObserver(observer);settingsActions.retire()}
        }
        val actionTicket=remember(settingsActions,settingsActionEpoch){settingsActions.capture()}
        fun sameVisit()=settingsOpen && settingsVisit===visit && state.page==AccountPage.HOME &&
            state.hostOwner()==settingsOwner && settingsActions.current(actionTicket)
        fun securityCurrent()=sameVisit() && controller!=null && restored && !busy && foreground() &&
            latestCallback==null && settingsRoute!=null && latestSettingsRoute===settingsRoute && settingsRoute.invoke()
        key(settings,settingsOwner,visit){
            val editor:(@Composable ()->Unit)?=if(controller?.supportsAndroidProfileAvatar()==true && settingsRoute!=null && avatarMemberAdmission?.invoke(settingsOwner)==true){
                {
                    AndroidSettingsAvatarEditor(controller,settingsOwner,activityOwner,
                        routeCurrent={settingsOpen && settingsVisit===visit && state.page==AccountPage.HOME &&
                            state.hostOwner()==settingsOwner && restored && latestCallback==null &&
                            latestSettingsRoute===settingsRoute && settingsRoute.invoke() && avatarMemberAdmission?.invoke(settingsOwner)==true},
                        onConfirmed={if(settingsOpen && settingsVisit===visit)retireAvatar()})
                }
            }else null
            AccountSettingsPanel(settings,settingsOwner,editor,
                accountActionsEnabled=avatarForeground && securityCurrent(),accountActionTicket=actionTicket,onAccountAction={action->
                    if(action in setOf(AccountAction.CHANGE_PASSWORD,AccountAction.LOGOUT,AccountAction.REQUEST_DELETE) &&
                        securityCurrent()){
                        // Transfer this exact explicit tap to the existing AccountForm dispatcher.
                        // Its Android logout path retains the existing lifecycle/owner/receipt guard;
                        // deletion only opens the same separate explicit-consent page.
                        val handoff=Any()
                        val transfer=AndroidSettingsSecurityTransfer(settingsOwner,handoff){
                            settingsTransfer?.token===handoff && !settingsOpen && state.page==AccountPage.HOME &&
                                state.hostOwner()==settingsOwner && restored && foreground() && latestCallback==null &&
                                latestSettingsRoute===settingsRoute && settingsRoute?.invoke()==true
                        }
                        settingsTransfer=transfer
                        closeSettings()
                        run(action,transfer)
                    }
                }){if(settingsOpen && settingsVisit===visit)closeSettings()}
        }
        return
    }
    AccountCanvas(page) {
        if(preview) Text("Prévia offline. Nenhuma credencial é coletada ou enviada.", modifier=Modifier.testTag("account.preview"))
        val finalOnboarding=page==AccountPage.INTERESTS && splitOnboarding && prepared!=null
        Text(if(finalOnboarding)"Tudo pronto!" else page.title(),style=MaterialTheme.typography.headlineMedium)
        if(page in listOf(AccountPage.LOGIN,AccountPage.REGISTER,AccountPage.RECOVER)) OutlinedTextField(email,{email=it},enabled=active,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Email),modifier=Modifier.fillMaxWidth().testTag("account.email"),label={Text("E-mail")},singleLine=true)
        if(page in listOf(AccountPage.LOGIN,AccountPage.REGISTER,AccountPage.RESET_PASSWORD,AccountPage.CHANGE_PASSWORD))
            AccountPasswordField(pw,{pw=it},"Senha","senha","account.password",active,active && activityOwner!=null,
                active && visibility.password){if(active && foreground())visibility.password=!visibility.password}
        if(page in listOf(AccountPage.REGISTER,AccountPage.RESET_PASSWORD,AccountPage.CHANGE_PASSWORD))
            AccountPasswordField(confirm,{confirm=it},"Confirme a senha","confirmação de senha","account.confirm",active,active && activityOwner!=null,
                active && visibility.confirmation){if(active && foreground())visibility.confirmation=!visibility.confirmation}
        if(page in listOf(AccountPage.SIGNUP_CODE,AccountPage.RECOVERY_CODE)){Text("Código enviado para "+state.email);OutlinedTextField(code,{code=normalizedOtp(it)},enabled=active,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.NumberPassword),modifier=Modifier.fillMaxWidth().testTag("account.otp"),label={Text("Código de seis dígitos")},singleLine=true)}
        if(page in listOf(AccountPage.REGISTER,AccountPage.DELETE_CONFIRM)){Row { Checkbox(accepted,{accepted=it},enabled=active); Text(if(page==AccountPage.REGISTER)"Aceito os Termos de Uso" else "Confirmo o pedido de exclusão permanente") }}
        if(page==AccountPage.DELETE_CONFIRM){
            Text("A exclusão será processada após a solicitação. Esta ação não pode ser desfeita.")
            if(state.needsApple){
                Text(ANDROID_APPLE_DELETION_GUIDANCE)
                TextButton({uri.openUri("https://support.apple.com/pt-br/102571")}){Text("Como remover o acesso da Apple")}
            }
        }
        if(page==AccountPage.EDIT_PROFILE){
            if(state.profile?.onboarded!=true)Text(if(splitOnboarding)"Etapa 1 de 3: Perfil" else "Etapa 1 de 2: Perfil")
            val onboardingOwner=state.userId
            val onboardingRoute=onAndroidOnboardingCurrent
            if(controller?.supportsAndroidProfileAvatar()==true && onboardingOwner!=null &&
                state.profile?.onboarded!=true && onboardingRoute!=null){
                AndroidAvatarPickerField(onboardingOwner,avatarEditForm,activityOwner,active,
                    routeCurrent={state.page==AccountPage.EDIT_PROFILE && state.userId==onboardingOwner &&
                        state.profile?.onboarded!=true && restored && !settingsOpen && latestCallback==null && onboardingRoute.invoke()},
                    onSelection={selectedAvatar=it},onSave=null,onboarding=true,onPending={avatarSelectionPending=it})
            }
            OutlinedTextField(name,{name=it},modifier=Modifier.testTag("account.name"),label={Text("Nome")})
            AndroidRegionLocationField(location,selectedRegion,{location=it;selectedRegion=null},
                {region->location=region.label;selectedRegion=region},active,activityOwner,profileForm,
                if(state.profile?.onboarded!=true || onAndroidProfileEditCurrent!=null)regionLookup else null)
            OutlinedTextField(bio,{bio=it},label={Text("Bio")})
        }
        if(page==AccountPage.REGISTER){
            TextButton({uri.openUri("https://app.hypou.app/termos")}){Text("Ler Termos de Uso")}
            TextButton({uri.openUri("https://app.hypou.app/privacidade")}){Text("Política de Privacidade")}
        }
        if(page in setOf(AccountPage.LOGIN,AccountPage.REGISTER) && social!=null && controller!=null) SocialProvider.entries.filter { social.supports(it) }.forEach { provider ->
            OutlinedButton(onClick={if(!busy){visibility.hide();busy=true;scope.launch { try {
                val c=social.authorize(provider);val r=controller.signInSocial(provider,c.idToken,c.nonce,c.accessToken)
                accept(r)
            }catch(e:CancellationException){throw e}catch(e:Exception){state=AccountSnapshot(state.page,state.email,state.profile,"Autorização indisponível.",state.userId,state.needsApple)}finally{busy=false} } }},enabled=active){Text("Continuar com "+provider.wire.replaceFirstChar { it.uppercase() })}
        }
        if(page in setOf(AccountPage.LOGIN,AccountPage.REGISTER) && browser?.supports(SocialProvider.APPLE)==true && controller!=null) {
            OutlinedButton(onClick={if(!busy){visibility.hide();busy=true;scope.launch {
                try {
                    browser.open(SocialProvider.APPLE)
                    state=AccountSnapshot(state.page,state.email,state.profile,"Conclua a autorização no navegador e retorne ao Hypou.",state.userId,state.needsApple)
                } catch(e:CancellationException){throw e}
                  catch(_:Exception){state=AccountSnapshot(state.page,state.email,state.profile,"Autorização indisponível.",state.userId,state.needsApple)}
                finally {busy=false}
            }}},enabled=active){Text("Continuar com Apple")}
        }
        if(page==AccountPage.INTERESTS && !finalOnboarding) Text(if(splitOnboarding)"Etapa 2 de 3: Interesses" else "Etapa 2 de 2: Interesses")
        if(page==AccountPage.INTERESTS && !finalOnboarding) AccountRules.interests.forEach { label -> Row { Checkbox(label in interests,{yes->interests=if(yes)interests+label else interests-label},enabled=active,modifier=Modifier.testTag("account.interest."+label));Text(label) } }
        if(finalOnboarding){
            Text("Etapa 3 de 3")
            Text("Seu perfil está configurado. Agora é hora de descobrir trocas incríveis.")
            AndroidOnboardingChoices(active,finalChoice,::finishOnboarding)
        }
        if(page==AccountPage.HOME){
            val avatarOwner=state.hostOwner()
            val avatarSurface=LocalAndroidProfileAvatar.current
            if(avatarSurface!=null && controller!=null && avatarOwner!=null && restored && !busy &&
                avatarForeground && latestCallback==null && !settingsOpen){
                val home=remember(controller,avatarOwner,avatarHome,avatarEpoch){avatarHome.capture()}
                DisposableEffect(home){onDispose{home.retire()}}
                val displayName=state.profile?.name.orEmpty()
                val binding=remember(home,avatarOwner,displayName){
                    AndroidProfileAvatarHome(avatarOwner,displayName,
                        stillVisible={home.current() && restored && !busy && avatarForeground && foreground() && !settingsOpen &&
                            latestCallback==null && state.page==AccountPage.HOME && state.hostOwner()==avatarOwner},
                        ioCurrent=home::current)
                }
                avatarSurface(binding)
            }
            val homeEditRoute=onAndroidProfileEditCurrent
            if(controller?.supportsAndroidProfileAvatar()==true && avatarOwner!=null && homeEditRoute!=null && avatarMemberAdmission?.invoke(avatarOwner)==true){
                fun routeCurrent()=state.page==AccountPage.HOME && state.hostOwner()==avatarOwner &&
                    restored && !settingsOpen && latestCallback==null && homeEditRoute.invoke() && avatarMemberAdmission?.invoke(avatarOwner)==true
                key(avatarSaveGeneration){
                    AndroidAvatarPickerField(avatarOwner,avatarEditForm,activityOwner,active,
                        routeCurrent=::routeCurrent,onSelection={selectedAvatar=it;if(it!=null)avatarSaveNotice=""},
                        onSave={selection->
                            if(!busy && foreground() && routeCurrent() && selectedAvatar===selection && selection.current()){
                                val ticket=avatarEditForm.capture()
                                fun current()=avatarEditForm.current(ticket) && foreground() && routeCurrent() &&
                                    selectedAvatar===selection && selection.current()
                                retireAvatar();busy=true
                                scope.launch {
                                    try{
                                        val saved=controller.saveAndroidAvatar(avatarOwner,selection.draft,true,::current)
                                        if(current()){
                                            avatarSaveNotice=saved.status
                                            if(saved.confirmed){selectedAvatar=null;avatarSaveGeneration++;retireAvatar()}
                                        }
                                    }catch(e:CancellationException){throw e}
                                    finally{busy=false}
                                }
                            }
                        },onboarding=false,onPending={avatarSelectionPending=it;if(it)avatarSaveNotice=""})
                }
                if(avatarSaveNotice.isNotEmpty())Text(avatarSaveNotice,modifier=Modifier.testTag("account.avatar.status"))
            }
            Text(state.profile?.name.orEmpty(),style=MaterialTheme.typography.titleLarge)
            Text(state.email,style=MaterialTheme.typography.bodyMedium)
            state.profile?.location?.takeIf{it.isNotBlank()}?.let{Text(it,style=MaterialTheme.typography.bodySmall)}
            state.profile?.bio?.takeIf{it.isNotBlank()}?.let{Text(it,style=MaterialTheme.typography.bodyMedium)}
            val readyOwner=state.hostOwner()
            if(controller!=null && readyOwner!=null) {
                TextButton(modifier=Modifier.testTag("account.share.public"),
                    enabled=active && latestCallback==null,onClick={
                    if(busy || !foreground() || latestCallback!=null)return@TextButton
                    val ticket=shareRoute.ticket()
                    fun current()=shareRoute.accepts(ticket) && foreground() && !settingsOpen &&
                        latestCallback==null && state.page==AccountPage.HOME && state.hostOwner()==readyOwner
                    if(!current())return@TextButton
                    retireAvatar();shareFailed=false;busy=true
                    scope.launch {
                        try {
                            val accepted=controller.shareOwnPublicProfile(readyOwner,::current){share->
                                val chooser=ownProfileShareChooser(share)
                                if(shareLaunch!=null)shareLaunch(chooser) else context.startActivity(chooser)
                            }
                            if(current())shareFailed=!accepted
                        } catch(e:CancellationException){throw e}
                          catch(_:Exception){if(current())shareFailed=true}
                        finally{busy=false}
                    }
                }){Text("Compartilhar meu perfil")}
                if(shareFailed)Text("Não foi possível confirmar seu perfil público para compartilhar.")
            }
            if(profileStats!=null && readyOwner!=null)OwnProfileStatsPanel(profileStats,readyOwner)
            if(controller!=null && readyOwner!=null && onOpenCommerce!=null){
                ProfileCommerceActions(active && latestCallback==null){destination->
                    if(active && foreground() && !settingsOpen && latestCallback==null &&
                        state.page==AccountPage.HOME && state.hostOwner()==readyOwner){
                        retireAvatar();shareRoute.retire()
                        onOpenCommerce(readyOwner,destination)
                    }
                }
            }
            if(settings!=null && readyOwner!=null)TextButton({
                if(active && foreground() && latestCallback==null && state.hostOwner()==readyOwner){
                    retireAvatar();shareRoute.retire();visibility.hide();settingsTransfer=null;settingsVisit=Any();settingsOpen=true
                }
            },enabled=active && avatarForeground){Text("Preferências e bloqueios")}
        }
        if(state.status.isNotEmpty())Text(state.status,Modifier.semantics { liveRegion=LiveRegionMode.Polite })
        if(state.status==ANDROID_APPLE_DELETION_SCHEDULED)TextButton({uri.openUri("https://support.apple.com/pt-br/102571")}){Text("Como remover o acesso da Apple")}
        if(busy)CircularProgressIndicator()
        if(page!=AccountPage.HOME && !finalOnboarding)Button({run(AccountAction.SUBMIT)},modifier=Modifier.fillMaxWidth().testTag("account.submit"),
            enabled=(!avatarSelectionPending || page!=AccountPage.EDIT_PROFILE) && active && page.canSubmit(fields)){Text(page.submitLabel())}
        val links=when(page){
            AccountPage.LOGIN -> listOf("Criar conta" to AccountAction.REGISTER,"Esqueci a senha" to AccountAction.RECOVER)
            AccountPage.HOME -> listOf("Editar perfil" to AccountAction.EDIT,"Alterar senha" to AccountAction.CHANGE_PASSWORD,"Sair" to AccountAction.LOGOUT,"Excluir conta" to AccountAction.REQUEST_DELETE)
            AccountPage.SIGNUP_CODE,AccountPage.RECOVERY_CODE -> listOf("Reenviar código" to AccountAction.RESEND,"Voltar" to AccountAction.BACK)
            AccountPage.LOAD_PROFILE -> listOf("Sair" to AccountAction.LOGOUT)
            AccountPage.EDIT_PROFILE,AccountPage.INTERESTS -> if(state.userId!=null && state.profile?.onboarded!=true)
                listOf("Voltar" to AccountAction.BACK,"Sair" to AccountAction.LOGOUT) else listOf("Voltar" to AccountAction.BACK)
            else -> listOf("Voltar" to AccountAction.BACK)
        }
        links.forEach { (label,action)->
            val cooling=action==AccountAction.RESEND && resendSeconds>0
            TextButton({run(action)},enabled=restored && !busy && !cooling){Text(if(cooling)"Reenviar em ${resendSeconds}s" else label)}
        }
    }
}
/** One explicit settings tap, transferred into the existing dispatcher. No new API. */
private class AndroidSettingsSecurityTransfer(val owner:String,val token:Any,val current:()->Boolean)

/** Ephemeral presentation-only state; no rememberSaveable, storage or credential changes. */
private class AccountPasswordVisibility {
    var password by mutableStateOf(false)
    var confirmation by mutableStateOf(false)
    fun hide(){password=false;confirmation=false}
}
private fun accountActivity(context:Context):Activity?=when(context){
    is Activity->context
    is ContextWrapper->if(context.baseContext===context)null else accountActivity(context.baseContext)
    else->null
}
@Composable private fun AccountPasswordField(value:TextFieldValue,onChange:(TextFieldValue)->Unit,label:String,control:String,tag:String,
    enabled:Boolean,canReveal:Boolean,revealed:Boolean,onReveal:()->Unit){
    val action=if(revealed)"Ocultar" else "Mostrar"
    // Compose Foundation 1.9.0 CoreTextFieldSemanticsModifierNode.updateNodeSemantics
    // does not assign its new isPassword argument. Recreate that node for each mode;
    // keep field value/selection outside the keyed subtree. Both hiding and revealing
    // then construct semantics with the actual transformation, not a stale flag.
    // Do not request focus here: lifecycle/submit/owner hide must not reopen the IME.
    key(revealed){
        OutlinedTextField(value,onChange,enabled=enabled,
            keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Password),
            modifier=Modifier.fillMaxWidth().testTag(tag),label={Text(label)},singleLine=true,
            visualTransformation=if(revealed)VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon={TextButton(onClick=onReveal,enabled=canReveal,
                modifier=Modifier.sizeIn(minWidth=48.dp,minHeight=48.dp).semantics{contentDescription="$action $control"}){
                Text(action)
            }})
    }
}
private fun AccountPage.title()=when(this){
    AccountPage.LOGIN->"Entre no Hypou";AccountPage.REGISTER->"Crie sua conta";AccountPage.SIGNUP_CODE,AccountPage.RECOVERY_CODE->"Confirme seu e-mail";AccountPage.RECOVER->"Recupere o acesso";AccountPage.RESET_PASSWORD,AccountPage.CHANGE_PASSWORD->"Nova senha";AccountPage.LOAD_PROFILE->"Carregar perfil";AccountPage.EDIT_PROFILE->"Seu perfil";AccountPage.INTERESTS->"Seus interesses";AccountPage.HOME->"Minha conta";AccountPage.DELETE_CONFIRM->"Excluir conta"
}

/** Only the verified HOME renderer can expose these navigation actions. */
@Composable internal fun ProfileCommerceActions(enabled:Boolean,onOpen:(ProfileCommerceDestination)->Unit){
    Button(onClick={onOpen(ProfileCommerceDestination.CREATE)},enabled=enabled,
        modifier=Modifier.fillMaxWidth().heightIn(min=48.dp).testTag("account.commerce.create")){
        Text("Cadastrar novo item")
    }
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
        OutlinedButton(onClick={onOpen(ProfileCommerceDestination.ITEMS)},enabled=enabled,
            modifier=Modifier.weight(1f).heightIn(min=48.dp).testTag("account.commerce.items")){Text("Meus Itens")}
        OutlinedButton(onClick={onOpen(ProfileCommerceDestination.WISHES)},enabled=enabled,
            modifier=Modifier.weight(1f).heightIn(min=48.dp).testTag("account.commerce.wishes")){Text("Meus desejos")}
    }
    OutlinedButton(onClick={onOpen(ProfileCommerceDestination.SAVED)},enabled=enabled,
        modifier=Modifier.fillMaxWidth().heightIn(min=48.dp).testTag("account.commerce.saved")){Text("Itens Salvos")}
}

/** Native final-step controls; no completion occurs until one explicit tap. */
@Composable internal fun AndroidOnboardingChoices(enabled:Boolean,selected:AndroidOnboardingChoice?,
    choose:(AndroidOnboardingChoice)->Unit){
    Button(onClick={choose(AndroidOnboardingChoice.EXPLORE)},enabled=enabled && (selected==null || selected==AndroidOnboardingChoice.EXPLORE),
        modifier=Modifier.fillMaxWidth().heightIn(min=48.dp).testTag("account.onboarding.explore")){
        Text("Explorar trocas")
    }
    OutlinedButton(onClick={choose(AndroidOnboardingChoice.FIRST_LISTING)},enabled=enabled && (selected==null || selected==AndroidOnboardingChoice.FIRST_LISTING),
        modifier=Modifier.fillMaxWidth().heightIn(min=48.dp).testTag("account.onboarding.firstListing")){
        Text("Cadastrar meu primeiro item")
    }
}
