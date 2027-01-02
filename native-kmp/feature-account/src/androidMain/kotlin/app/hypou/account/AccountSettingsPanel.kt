package app.hypou.account

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*

@Composable internal fun AccountSettingsPanel(bridge:SettingsBridge,owner:String,avatarEditor:(@Composable ()->Unit)?=null,
    accountActionsEnabled:Boolean=false,onAccountAction:((AccountAction)->Unit)?=null,
    accountActionTicket:Any?=null,close:()->Unit) {
    // Each resource has its own result. A failed blocked-user read must not prevent an
    // interest edit, local reminder or avatar action; no success based on another endpoint.
    var blocked by remember(bridge,owner){mutableStateOf<SettingsResult?>(null)}
    var blockedBusy by remember(bridge,owner){mutableStateOf(false)}
    var unblock by remember(bridge,owner){mutableStateOf<BlockedAccount?>(null)}
    val scope=rememberCoroutineScope()
    fun blockedAction(operation:suspend ()->SettingsResult){
        if(blockedBusy)return
        blockedBusy=true
        scope.launch {try{
            val r=operation();currentCoroutineContext().ensureActive();blocked=r
        }catch(e:CancellationException){throw e}
         catch(_:Exception){blocked=SettingsResult(false,emptyList(),emptyList(),false,"Não foi possível confirmar as pessoas bloqueadas.")}
         finally{blockedBusy=false}}
    }
    BackHandler { close() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
        Text("Configurações",style=MaterialTheme.typography.headlineMedium);TextButton(close){Text("Voltar")}
        Text("Conta",style=MaterialTheme.typography.titleMedium)
        // Foundation clickable semantics calls the node's mutable onClick field.
        // An old captured semantics action must not retarget to a fresh foreground lease.
        // Recreate only the security controls, not this panel, its scroll or other settings.
        if(onAccountAction!=null)key(accountActionTicket){
            TextButton({onAccountAction(AccountAction.CHANGE_PASSWORD)},
                enabled=accountActionsEnabled,modifier=Modifier.testTag("settings.security.password")){Text("Alterar senha")}
        }
        Text("Pessoas bloqueadas",style=MaterialTheme.typography.titleMedium)
        val r=blocked
        if(blockedBusy)CircularProgressIndicator()
        if(r?.ready==true){
            if(r.blocked.isEmpty())Text("Nenhuma pessoa bloqueada.")
            r.blocked.forEach{user->TextButton({unblock=user},enabled=!blockedBusy){Text("Desbloquear "+user.name)}}
        }else if(!blockedBusy){
            if(r!=null)Text(r.status)
            TextButton({blockedAction {bridge.blockedPeople(owner)}}){Text(if(r==null)"Ver pessoas bloqueadas" else "Atualizar pessoas bloqueadas")}
        }
        HorizontalDivider()
        Text("Preferências",style=MaterialTheme.typography.titleMedium)
        AccountDeviceReminder(bridge,owner)
        AccountInterestSettings(bridge,owner)
        if(avatarEditor!=null)avatarEditor()
        else OutlinedButton(close){Text("Escolher foto de perfil")}
        HorizontalDivider()
        key(bridge,owner){AccountInformationSettings()}
        if(onAccountAction!=null)key(accountActionTicket){
            OutlinedButton({onAccountAction(AccountAction.LOGOUT)},enabled=accountActionsEnabled,
                modifier=Modifier.fillMaxWidth().testTag("settings.security.logout")){Text("Sair da conta")}
            TextButton({onAccountAction(AccountAction.REQUEST_DELETE)},enabled=accountActionsEnabled,
                modifier=Modifier.testTag("settings.security.delete"),
                colors=ButtonDefaults.textButtonColors(contentColor=MaterialTheme.colorScheme.error)){Text("Excluir conta")}
        }
    }
    unblock?.let {user->AlertDialog(onDismissRequest={unblock=null},title={Text("Desbloquear "+user.name+"?")},
        confirmButton={TextButton({unblock=null;blockedAction {bridge.confirmUnblock(owner,user.id)}},enabled=!blockedBusy){Text("Desbloquear")}},
        dismissButton={TextButton({unblock=null}){Text("Cancelar")}})}
}
/** A device-local, owner-scoped preference remains available when remote profile settings fail. */
@Composable private fun AccountDeviceReminder(bridge:SettingsBridge,owner:String) {
    var result by remember(bridge,owner){mutableStateOf<DeviceReminderResult?>(null)}
    var saving by remember(bridge,owner){mutableStateOf(false)}
    var attempt by remember(bridge,owner){mutableStateOf(0)}
    val scope=rememberCoroutineScope()
    LaunchedEffect(bridge,owner,attempt){result=bridge.deviceReminder(owner)}
    val current=result
    if(current?.ready==true) {
        Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
            Switch(current.enabled,{on->if(!saving){saving=true;scope.launch {
                try{result=bridge.updateDeviceReminder(owner,on)}finally{saving=false}
            }}},enabled=!saving)
            Text("Lembrar de montar uma oferta ao voltar ao Explorar")
        }
    } else if(current!=null) {
        TextButton({result=null;attempt++}){Text("Tentar carregar o lembrete deste dispositivo")}
    }
}
