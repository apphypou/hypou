package app.hypou.nativepreview

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import app.hypou.account.DeviceReminderResult
import app.hypou.market.MarketProposalContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

/** Only fresh owner-bound target metadata is shown. Tapping Resume rechecks again; it opens a draft, not a submission. */
@Composable internal fun PendingProposalReminderCard(draft:PendingProposalReminder,expectedOwner:String,
    readSetting:suspend ()->DeviceReminderResult?,stillCurrent:()->Boolean,
    review:suspend ()->MarketProposalContext,onResume:(MarketProposalContext)->Unit,onDiscard:()->Boolean,onPending:()->Unit) {
    val scope=rememberCoroutineScope()
    var ready by remember(draft){mutableStateOf(false)}
    var title by remember(draft){mutableStateOf<String?>(null)}
    var error by remember(draft){mutableStateOf("")}
    var busy by remember(draft){mutableStateOf(true)}
    var revision by remember(draft){mutableIntStateOf(0)}
    LaunchedEffect(draft,revision){
        busy=true;ready=false;title=null;error=""
        try{
            val pref=readSetting()
            currentCoroutineContext().ensureActive()
            if(!stillCurrent())return@LaunchedEffect
            if(pref?.ready!=true){error="Não foi possível conferir o lembrete.";return@LaunchedEffect}
            if(!pref.enabled){if(!onDiscard())error="Não foi possível descartar o lembrete.";return@LaunchedEffect}
            if(draft.attempted){ready=true;return@LaunchedEffect}
            val fresh=review()
            currentCoroutineContext().ensureActive()
            if(stillCurrent()){
                check(fresh.buyer==expectedOwner && fresh.target.id==draft.target.listingID && fresh.target.seller==draft.target.sellerID)
                title=fresh.target.name;ready=true
            }
        }catch(e:CancellationException){throw e}
         catch(_:Exception){if(stillCurrent())error="Não foi possível conferir a oferta. Tente novamente ou descarte o lembrete."}
        finally{if(stillCurrent())busy=false}
    }
    if(busy && title==null && !ready)return // never show unverified target metadata
    OutlinedCard(Modifier.fillMaxWidth().padding(horizontal=12.dp,vertical=4.dp)) {
        Column(Modifier.padding(8.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
            if(ready && draft.attempted){
                Text("Confira os envios pendentes em Trocas. A oferta não será reenviada automaticamente.")
                TextButton(enabled=!busy,onClick={if(stillCurrent())onPending()},modifier=Modifier.testTag("proposal.reminder.pending")){Text("Ver propostas")}
            }else if(ready && title!=null){
                Button(enabled=!busy,onClick={
                    if(!busy && stillCurrent()){
                        busy=true;error="";scope.launch{
                            try {
                                // Recheck owner-bound setting before the fresh target read, and again
                                // after suspension. A stale visible reminder cannot open a composer.
                                val pref=readSetting()
                                currentCoroutineContext().ensureActive()
                                if(!stillCurrent())return@launch
                                if(pref?.ready!=true || !pref.enabled){
                                    ready=false;title=null
                                    if(pref?.ready==true && !pref.enabled){if(!onDiscard())error="Não foi possível descartar o lembrete."}
                                    else error="Não foi possível conferir o lembrete."
                                    return@launch
                                }
                                val fresh=review()
                                currentCoroutineContext().ensureActive()
                                if(!stillCurrent())return@launch
                                val after=readSetting()
                                currentCoroutineContext().ensureActive()
                                if(stillCurrent()){
                                    if(after?.ready!=true || !after.enabled){
                                        ready=false;title=null
                                        if(after?.ready==true && !after.enabled){if(!onDiscard())error="Não foi possível descartar o lembrete."}
                                        else error="Não foi possível conferir o lembrete."
                                    }else{
                                        check(fresh.buyer==expectedOwner && fresh.target.id==draft.target.listingID && fresh.target.seller==draft.target.sellerID)
                                        onResume(fresh)
                                    }
                                }
                            }catch(e:CancellationException){throw e}
                             catch(_:Exception){if(stillCurrent()){ready=false;title=null;error="Não foi possível conferir a oferta. Tente novamente ou descarte o lembrete."}}
                            finally{if(stillCurrent())busy=false}
                        }
                    }
                },modifier=Modifier.testTag("proposal.reminder.resume")){Text("Retomar oferta por "+title.orEmpty())}
            }
            if(error.isNotBlank()){Text(error,style=MaterialTheme.typography.bodySmall)
                TextButton(enabled=!busy,onClick={revision++},modifier=Modifier.testTag("proposal.reminder.retry")){Text("Tentar novamente")}
            }
            TextButton(enabled=!busy,onClick={if(stillCurrent() && !onDiscard())error="Não foi possível descartar o lembrete."},
                modifier=Modifier.testTag("proposal.reminder.discard")){Text("Descartar lembrete")}
        }
    }
}
