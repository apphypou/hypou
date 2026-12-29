package app.hypou.account

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

/** Production settings opens Interesses separately. A fresh owner-specific in-memory draft
 * is loaded only after the button is tapped; no blocked-account, avatar or reminder dependency. */
@Composable internal fun AccountInterestSettings(bridge:SettingsBridge,owner:String) {
    key(bridge,owner) {
        var open by remember{mutableStateOf(false)}
        Text("Interesses",style=MaterialTheme.typography.titleMedium)
        OutlinedButton(onClick={open=true},modifier=Modifier.testTag("settings.interests.open")){Text("Editar interesses")}
        if(open)AccountInterestDialog(bridge,owner){open=false}
    }
}
@Composable private fun AccountInterestDialog(bridge:SettingsBridge,owner:String,close:()->Unit) {
    var draft by remember(bridge,owner){mutableStateOf<InterestDraft?>(null)}
    var busy by remember(bridge,owner){mutableStateOf(false)}
    val scope=rememberCoroutineScope()
    fun load() {
        if(busy)return
        busy=true;draft=null
        scope.launch{try{
            val result=bridge.openInterestDraft(owner)
            currentCoroutineContext().ensureActive();draft=result
        }catch(e:CancellationException){throw e}
         finally{busy=false}}
    }
    fun submit() {
        val before=draft ?:return
        if(!interestSettingsPresentation(before,busy).submitEnabled)return
        busy=true
        scope.launch{try{
            val result=bridge.commitInterestDraft(owner,before)
            currentCoroutineContext().ensureActive()
            if(draft===before)draft=result
        }catch(e:CancellationException){throw e}
         finally{busy=false}}
    }
    LaunchedEffect(bridge,owner){load()}
    val current=draft
    val controls=interestSettingsPresentation(current,busy)
    AlertDialog(onDismissRequest={if(!busy)close()},title={Text("Interesses")},
        text={Column(Modifier.heightIn(max=440.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)){
            Text("Escolha o que você quer encontrar nas trocas.")
            if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
            if(controls.showChoices && current!=null){
                bridge.choices().forEach{item->Row(verticalAlignment=Alignment.CenterVertically){
                    Checkbox(checked=item in current.selected,onCheckedChange={checked->
                        if(controls.editEnabled && ((item in current.selected)!=checked) && draft===current)
                            draft=current.toggle(item)
                    },enabled=controls.editEnabled,modifier=Modifier.testTag("settings.interests.choice."+item))
                    Text(item)
                }}
            }
            current?.notice?.takeIf{it.isNotBlank()}?.let{Text(it,Modifier.testTag("settings.interests.notice"))}
            if(controls.retryLoad)TextButton(onClick=::load,modifier=Modifier.testTag("settings.interests.reload")){Text("Tentar carregar novamente")}
        }},
        confirmButton={controls.submitLabel?.let{label->TextButton(onClick=::submit,enabled=controls.submitEnabled,
            modifier=Modifier.testTag("settings.interests.submit")){Text(label)}}},
        dismissButton={TextButton(onClick=close,enabled=!busy,modifier=Modifier.testTag("settings.interests.close")){Text("Voltar")}})
}
