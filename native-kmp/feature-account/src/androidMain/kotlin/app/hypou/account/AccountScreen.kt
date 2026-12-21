package app.hypou.account

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag

/** The no-arg screen is explicit offline smoke. Live wiring must inject a configured controller. */
@Composable fun AccountScreen() { Text("Conta Hypou • prévia sem conexão",modifier=Modifier.padding(24.dp)) }
class AndroidSocialReceipt(val idToken:String,val nonce:String?,val accessToken:String?,val authorizationCode:String?)
interface AndroidSocialFlow {
    fun supports(provider:SocialProvider):Boolean
    suspend fun authorize(provider:SocialProvider):AndroidSocialReceipt
}
@Composable fun AccountScreen(controller:AccountController,onIdentityChanged:(String?)->Unit={},social:AndroidSocialFlow?=null,settings:SettingsBridge?=null,callbackUrl:String?=null,onCallbackConsumed:()->Unit={}) {
    val uri=LocalUriHandler.current
    var state by remember(controller){mutableStateOf(AccountSnapshot(AccountPage.LOGIN,"",null,"",null))}
    var busy by remember(controller){mutableStateOf(false)}
    var settingsOpen by remember(controller,state.userId){mutableStateOf(false)}
    if(settingsOpen && settings!=null && state.userId!=null){AccountSettingsPanel(settings,state.userId!!){settingsOpen=false};return}
    val page=state.page
    var email by remember(page,controller,state.userId){mutableStateOf(state.email)}
    var pw by remember(page,controller,state.userId){mutableStateOf("")};var confirm by remember(page,controller,state.userId){mutableStateOf("")}
    var code by remember(page,controller,state.userId){mutableStateOf("")};var accepted by remember(page,controller,state.userId){mutableStateOf(false)}
    var name by remember(page,controller,state.userId){mutableStateOf(state.profile?.name.orEmpty())};var location by remember(page,controller,state.userId){mutableStateOf(state.profile?.location.orEmpty())};var bio by remember(page,controller,state.userId){mutableStateOf(state.profile?.bio.orEmpty())}
    var interests by remember(page,controller,state.userId){mutableStateOf(listOf<String>())}
    val scope=rememberCoroutineScope()
    val run:(AccountAction)->Unit={ action ->
        if(!busy){busy=true;scope.launch { try {
            val appleCode=if(action==AccountAction.SUBMIT && page==AccountPage.DELETE_CONFIRM && accepted && state.needsApple && social?.supports(SocialProvider.APPLE)==true) social.authorize(SocialProvider.APPLE).authorizationCode else null
            val result=controller.perform(action,AccountFields(email,pw,confirm,code,accepted,name,location,bio,interests,appleCode))
            if(result.userId!=state.userId)onIdentityChanged(result.userId);state=result
        } catch(e:CancellationException){throw e} catch(e:Exception){state=AccountSnapshot(state.page,state.email,state.profile,"Autorização indisponível.",state.userId,state.needsApple)} finally {busy=false} }}
    }
    LaunchedEffect(controller,callbackUrl){busy=true;try{if(callbackUrl!=null){state=controller.callback(callbackUrl);onCallbackConsumed()}else{state=controller.perform(AccountAction.RESTORE,AccountFields())};onIdentityChanged(state.userId)}finally{busy=false}}
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(20.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
        Text(page.title(),style=MaterialTheme.typography.headlineMedium)
        if(page in listOf(AccountPage.LOGIN,AccountPage.REGISTER,AccountPage.RECOVER)) OutlinedTextField(email,{email=it},modifier=Modifier.testTag("account.email"),label={Text("E-mail")},singleLine=true)
        if(page in listOf(AccountPage.LOGIN,AccountPage.REGISTER,AccountPage.RESET_PASSWORD,AccountPage.CHANGE_PASSWORD)) OutlinedTextField(pw,{pw=it},modifier=Modifier.testTag("account.password"),label={Text("Senha")},singleLine=true,visualTransformation=PasswordVisualTransformation())
        if(page in listOf(AccountPage.REGISTER,AccountPage.RESET_PASSWORD,AccountPage.CHANGE_PASSWORD))OutlinedTextField(confirm,{confirm=it},modifier=Modifier.testTag("account.confirm"),label={Text("Confirme a senha")},singleLine=true,visualTransformation=PasswordVisualTransformation())
        if(page in listOf(AccountPage.SIGNUP_CODE,AccountPage.RECOVERY_CODE)){Text("Código enviado para "+state.email);OutlinedTextField(code,{code=it},modifier=Modifier.testTag("account.otp"),label={Text("Código de seis dígitos")},singleLine=true)}
        if(page in listOf(AccountPage.REGISTER,AccountPage.DELETE_CONFIRM)){Row { Checkbox(accepted,{accepted=it}); Text(if(page==AccountPage.REGISTER)"Aceito os Termos de Uso" else "Confirmo a exclusão permanente") }}
        if(page==AccountPage.EDIT_PROFILE){
            OutlinedTextField(name,{name=it},modifier=Modifier.testTag("account.name"),label={Text("Nome")});OutlinedTextField(location,{location=it},label={Text("Localização")});OutlinedTextField(bio,{bio=it},label={Text("Bio")})
        }
        if(page==AccountPage.REGISTER)TextButton({uri.openUri("https://app.hypou.app/termos")}){Text("Ler Termos de Uso")}
        if(page==AccountPage.LOGIN && social!=null) SocialProvider.entries.filter { social.supports(it) }.forEach { provider ->
            OutlinedButton(onClick={if(!busy){busy=true;scope.launch { try {
                val c=social.authorize(provider);val r=controller.signInSocial(provider,c.idToken,c.nonce,c.accessToken)
                if(r.userId!=state.userId)onIdentityChanged(r.userId);state=r
            }catch(e:CancellationException){throw e}catch(e:Exception){state=AccountSnapshot(state.page,state.email,state.profile,"Autorização indisponível.",state.userId,state.needsApple)}finally{busy=false} } }},enabled=!busy){Text("Continuar com "+provider.wire.replaceFirstChar { it.uppercase() })}
        }
        if(page==AccountPage.INTERESTS) AccountRules.interests.forEach { label -> Row { Checkbox(label in interests,{yes->interests=if(yes)interests+label else interests-label});Text(label) } }
        if(page==AccountPage.HOME){Text(state.profile?.name.orEmpty());Text(state.email);if(settings!=null)TextButton({settingsOpen=true}){Text("Preferências e bloqueios")}}
        if(state.status.isNotEmpty())Text(state.status)
        if(busy)CircularProgressIndicator()
        if(page!=AccountPage.HOME)Button({run(AccountAction.SUBMIT)},modifier=Modifier.testTag("account.submit"),enabled=!busy){Text(if(page==AccountPage.DELETE_CONFIRM)"Excluir minha conta" else if(page==AccountPage.LOAD_PROFILE)"Tentar novamente" else "Continuar")}
        val links=when(page){
            AccountPage.LOGIN -> listOf("Criar conta" to AccountAction.REGISTER,"Esqueci a senha" to AccountAction.RECOVER)
            AccountPage.HOME -> listOf("Editar perfil" to AccountAction.EDIT,"Alterar senha" to AccountAction.CHANGE_PASSWORD,"Sair" to AccountAction.LOGOUT,"Excluir conta" to AccountAction.REQUEST_DELETE)
            AccountPage.SIGNUP_CODE,AccountPage.RECOVERY_CODE -> listOf("Reenviar código" to AccountAction.RESEND,"Voltar" to AccountAction.BACK)
            AccountPage.LOAD_PROFILE -> listOf("Sair" to AccountAction.LOGOUT)
            else -> listOf("Voltar" to AccountAction.BACK)
        }
        links.forEach { (label,action)->TextButton({run(action)},enabled=!busy){Text(label)} }
    }
}
private fun AccountPage.title()=when(this){
    AccountPage.LOGIN->"Entre no Hypou";AccountPage.REGISTER->"Crie sua conta";AccountPage.SIGNUP_CODE,AccountPage.RECOVERY_CODE->"Confirme seu e-mail";AccountPage.RECOVER->"Recupere o acesso";AccountPage.RESET_PASSWORD,AccountPage.CHANGE_PASSWORD->"Nova senha";AccountPage.LOAD_PROFILE->"Carregar perfil";AccountPage.EDIT_PROFILE->"Seu perfil";AccountPage.INTERESTS->"Seus interesses";AccountPage.HOME->"Minha conta";AccountPage.DELETE_CONFIRM->"Excluir conta"
}
