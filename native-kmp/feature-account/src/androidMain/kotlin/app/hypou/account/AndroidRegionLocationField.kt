package app.hypou.account

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** An internal Android-only test boundary. No implementation, provider URL,
 * GPS permission, production credentials or network call is installed. */
internal interface AndroidRegionLookupPort {
    suspend fun searchCityOrNeighborhood(query:String):String
}
internal val LocalAndroidRegionLookup=staticCompositionLocalOf<AndroidRegionLookupPort?>{null}

@Composable internal fun AndroidRegionLocationField(
    value:String,selected:AndroidApproximateRegion?,onText:(String)->Unit,
    onRegion:(AndroidApproximateRegion)->Unit,enabled:Boolean,activity:LifecycleOwner?,
    formKey:Any,lookup:AndroidRegionLookupPort?
){
    val fence=remember(formKey,lookup,activity){AndroidRegionQueryFence()}
    val scope=rememberCoroutineScope()
    var search by remember(fence){mutableStateOf<Job?>(null)}
    var loading by remember(fence){mutableStateOf(false)}
    var results by remember(fence){mutableStateOf<List<AndroidApproximateRegion>>(emptyList())}
    var searched by remember(fence){mutableStateOf(false)}
    var resultTicket by remember(fence){mutableStateOf<Any?>(null)}
    var resultQuery by remember(fence){mutableStateOf<String?>(null)}
    val latestValue by rememberUpdatedState(value)
    val latestEnabled by rememberUpdatedState(enabled)
    fun retireQuery(){
        fence.advance();resultTicket=null;resultQuery=null;search?.cancel();search=null;loading=false;results=emptyList();searched=false
    }
    fun foreground()=activity?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED)==true
    DisposableEffect(fence,activity){
        val observer=LifecycleEventObserver{_,event->
            if(event in setOf(Lifecycle.Event.ON_PAUSE,Lifecycle.Event.ON_STOP,Lifecycle.Event.ON_DESTROY))retireQuery()
        }
        activity?.lifecycle?.addObserver(observer)
        onDispose{activity?.lifecycle?.removeObserver(observer);fence.retire();search?.cancel()}
    }
    Column(verticalArrangement=Arrangement.spacedBy(6.dp)){
        OutlinedTextField(value,{next->
            if(enabled && next.length<=100 && next.none{it.isISOControl()}){
                retireQuery()
                onText(next)
            }
        },enabled=enabled,singleLine=true,modifier=Modifier.fillMaxWidth().testTag("account.region.text"),
            label={Text("Localização")},placeholder={Text("Cidade, Estado")})
        Text("Informe apenas a cidade ou o bairro. Usamos uma região aproximada para mostrar trocas próximas.",
            style=MaterialTheme.typography.bodySmall)
        if(selected!=null && selected.label==value)
            Text("Região aproximada selecionada",modifier=Modifier.testTag("account.region.selected"),
                style=MaterialTheme.typography.bodySmall)
        if(lookup!=null){
            Text("Ao buscar, somente o texto informado será enviado à busca de regiões. Não informe seu endereço completo.",
                style=MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick={
                val query=value.trim()
                if(!enabled || !foreground() || query.length !in 3..100 || query.any{it.isISOControl()})return@OutlinedButton
                retireQuery();val ticket=fence.advance();loading=true
                search=scope.launch {
                    try{
                        if(!fence.current(ticket) || !foreground() || !latestEnabled || latestValue.trim()!=query)return@launch
                        val raw=lookup.searchCityOrNeighborhood(query)
                        if(fence.current(ticket) && foreground() && latestEnabled && latestValue.trim()==query){
                            results=AndroidRegionSuggestions.decode(raw);resultTicket=ticket;resultQuery=query;searched=true
                        }
                    }catch(e:CancellationException){throw e}
                    catch(_:Exception){
                        if(fence.current(ticket) && foreground() && latestEnabled && latestValue.trim()==query){
                            results=emptyList();searched=true
                        }
                    }finally{if(fence.current(ticket))loading=false}
                }
            },enabled=enabled && !loading && value.trim().length>=3,modifier=Modifier.testTag("account.region.search")){
                Text(if(loading)"Buscando regiões..." else "Buscar cidade ou bairro")
            }
            if(searched && results.isEmpty())Text("Nenhuma região encontrada. Você pode informar a cidade ou bairro como texto.",
                modifier=Modifier.testTag("account.region.empty"),style=MaterialTheme.typography.bodySmall)
            val displayedTicket=resultTicket;val displayedQuery=resultQuery
            for(region in results){
                TextButton(onClick={
                    if(!fence.current(displayedTicket) || displayedTicket!==resultTicket || displayedQuery!=resultQuery ||
                        !latestEnabled || !foreground() || latestValue.trim()!=displayedQuery || region !in results)return@TextButton
                    retireQuery();onRegion(region)
                },enabled=enabled,modifier=Modifier.fillMaxWidth().testTag("account.region.result")){
                    Text(region.label)
                }
            }
        }
    }
}
