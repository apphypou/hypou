package app.hypou.explore

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

@Composable internal fun SellerSafetyActions(controller:ExploreController,seller:Advertiser,onBlocked:((String)->Unit)?) {
    var dialog by remember(seller.id){mutableStateOf<SellerSafetyAction?>(null)}
    var reason by remember(seller.id){mutableStateOf("")}
    var desc by remember(seller.id){mutableStateOf("")}
    var pending by remember(seller.id){mutableStateOf(false)}
    var message by remember(seller.id){mutableStateOf("")}
    val notifyBlock by rememberUpdatedState(onBlocked)
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
        OutlinedButton(onClick={dialog=SellerSafetyAction.REPORT;reason="";desc="";message=""},
            enabled=!pending,modifier=Modifier.testTag("explore.seller.report")){Text("Denunciar")}
        if(onBlocked!=null)OutlinedButton(onClick={dialog=SellerSafetyAction.BLOCK;message=""},
            enabled=!pending,modifier=Modifier.testTag("explore.seller.block")){Text("Bloquear")}
    }
    if(pending)LinearProgressIndicator(Modifier.fillMaxWidth())
    if(message.isNotBlank())Text(message)
    val action=dialog ?: return
    AlertDialog(onDismissRequest={if(!pending)dialog=null},
        title={Text(if(action==SellerSafetyAction.BLOCK)"Bloquear anunciante?" else "Denunciar anunciante")},
        text={Column(Modifier.verticalScroll(rememberScrollState())){
            Text(seller.name)
            if(action==SellerSafetyAction.BLOCK)Text("Você não verá mais os anúncios desta pessoa nem poderá conversar com ela.")
            else {
                ExploreSellerRules.reasons.forEach {option->
                    TextButton(onClick={reason=option},enabled=!pending){
                        RadioButton(reason==option,null);Text(option)
                    }
                }
                OutlinedTextField(desc,{if(it.length<=1000)desc=it},enabled=!pending,label={Text("Descrição opcional")},maxLines=4)
                Text("A denúncia será enviada para análise.")
            }
        }},dismissButton={TextButton(onClick={dialog=null},enabled=!pending){Text("Cancelar")}},
        confirmButton={TextButton(modifier=Modifier.testTag("explore.seller.confirm"),
            enabled=!pending && (action==SellerSafetyAction.BLOCK && onBlocked!=null ||
                action==SellerSafetyAction.REPORT && ExploreSellerRules.validReport(reason,desc)),
            onClick={
                if(pending)return@TextButton
                pending=true;dialog=null
                val accepted=controller.confirmSellerAction(seller.id,action,reason,desc,onDone={receipt->
                    pending=false
                    message=when(receipt){
                        SellerSafetyReceipt.CONFIRMED -> "Denúncia enviada para análise."
                        SellerSafetyReceipt.CONFLICT -> "Já existe uma denúncia em análise. Os novos detalhes não foram enviados."
                        SellerSafetyReceipt.NOT_CURRENT -> "Perfil indisponível. Volte e atualize antes de tentar novamente."
                        SellerSafetyReceipt.UNAVAILABLE -> "Não foi possível confirmar o envio. Confira o estado antes de tentar novamente."
                    }
                },onBlocked={peer->pending=false;notifyBlock?.invoke(peer)})
                if(!accepted){pending=false;message="Não foi possível iniciar esta ação."}
            }){Text(if(action==SellerSafetyAction.BLOCK)"Confirmar bloqueio" else "Enviar denúncia")}})
}
