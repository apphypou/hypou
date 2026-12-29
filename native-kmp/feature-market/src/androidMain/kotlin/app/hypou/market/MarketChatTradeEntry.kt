package app.hypou.market

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

/** This action only opens the existing private contract. No proposal/confirmation is sent from Chat. */
@Composable
fun MarketChatTradeEntry(resolver:MarketConversationTradeResolver,conversation:String,
    stillCurrent:()->Boolean,onOpenTrade:(MarketChatTradeRoute)->Unit) {
    val scope=rememberCoroutineScope()
    val route=remember(resolver,conversation){MarketDetailRouteGuard()}
    DisposableEffect(route){onDispose{route.leave()}}
    var busy by remember(route){mutableStateOf(false)}
    var error by remember(route){mutableStateOf(false)}
    OutlinedButton(enabled=!busy,onClick={
        if(!busy && stillCurrent()){
            // Capture the originating host generation and thread callback at this explicit tap.
            val current=stillCurrent;val deliver=onOpenTrade
            val token=route.issue()
            if(token!=null){
                busy=true;error=false
                scope.launch{
                    fun alive()=route.accepts(token) && current()
                    try {
                        val receipt=resolver.resolve(conversation,::alive)
                        currentCoroutineContext().ensureActive()
                        if(alive()){
                            if(receipt!=null && receipt.conversation.equals(conversation,true)){
                                route.leave();deliver(receipt)
                            }else error=true
                        }
                    }catch(e:CancellationException){throw e}
                    catch(_:Exception){if(alive())error=true}
                    finally{if(alive())busy=false}
                }
            }
        }
    },modifier=Modifier.fillMaxWidth().heightIn(min=48.dp).testTag("comms.trade.open")){
        Text(if(busy)"Conferindo troca…" else "Ver troca")
    }
    if(error)Text("Não foi possível abrir a troca. Tente novamente.",style=MaterialTheme.typography.bodySmall)
}

/** Same private contract renderer and same reviewed action controls as Market; a fresh read is mandatory. */
@Composable
fun MarketChatTradeScreen(session:AndroidMarketSession,match:String,chatResolver:MarketTradeChatResolver?=null,
    onOpenChat:(MarketConversationRoute)->Unit={},onBack:()->Unit) {
    MarketChatTradeContent(session.service,match,chatResolver,onOpenChat,onBack)
}
@Composable
internal fun MarketChatTradeContent(repository:MarketRepository,match:String,chatResolver:MarketTradeChatResolver?=null,
    onOpenChat:(MarketConversationRoute)->Unit={},onBack:()->Unit) {
    val id=runCatching{MarketRules.uuid(match)}.getOrNull()
    val source=repository as? MarketTradeDetailsSource
    if(id==null || source==null){
        Column{Text("Negociação indisponível nesta conta.");TextButton(onClick=onBack){Text("Voltar")}}
        return
    }
    key(repository,id) {
        var candidate by remember{mutableStateOf<MarketTrade?>(null)}
        var revision by remember{mutableIntStateOf(0)}
        fun selected(rows:List<MarketTrade>):MarketTrade? {
            check(rows.map{it.id}.distinct().size==rows.size)
            return rows.singleOrNull{it.id==id}
        }
        LaunchedEffect(repository,id){
            val issued=revision
            try {
                val fresh=selected(repository.trades())
                currentCoroutineContext().ensureActive()
                if(revision==issued)candidate=fresh
            }catch(e:CancellationException){throw e}
             catch(_:Exception){if(revision==issued)candidate=null}
        }
        MarketContractScreen(source,id,chatResolver=chatResolver,onOpenChat=onOpenChat,actionRepository=repository,
            actionCandidate=candidate,onActionDispatched={revision++;candidate=null},
            onTradesReviewed={revision++;candidate=selected(it)},onBack=onBack)
    }
}
