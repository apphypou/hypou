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

/**
 * Optional inline signed-in notice; deliberately not a dialog/overlay and
 * no confirmation/cancellation CTA. Host must pass a real eligible root
 * route and owner generation, never guest/auth/onboarding/nested detail or
 * editing surface. No actual host caller in this candidate.
 *
 * Refresh is driven by explicit owner foreground/root refresh key, not a
 * background poll. Dismissals are in-memory per owner-scoped reader, not
 * persisted or carried to another account.
 */
@Composable
fun PendingTradeConfirmationNoticeCard(reader:PendingTradeConfirmationNoticeReader,
    routeGeneration:Long,refreshKey:Long,eligible:Boolean,stillCurrent:()->Boolean,
    onOpenTrade:(MarketChatTradeRoute)->Unit) {
    val coroutineScope=rememberCoroutineScope()
    val route=remember(reader,routeGeneration,eligible){MarketDetailRouteGuard()}
    DisposableEffect(route){onDispose{route.leave()}}
    val latestEligible by rememberUpdatedState(eligible)
    val latestCurrent by rememberUpdatedState(stillCurrent)
    val dismissed by reader.dismissed.collectAsState()
    var rows by remember(route){mutableStateOf(emptyList<PendingTradeConfirmationNotice>())}
    var busy by remember(route){mutableStateOf(false)}
    var error by remember(route){mutableStateOf(false)}

    LaunchedEffect(route,refreshKey){
        // A fresh route/read cancels delivery from any older explicit tap.
        val token=route.issue() ?:return@LaunchedEffect
        rows=emptyList();busy=false;error=false
        fun alive()=route.accepts(token) && latestEligible && latestCurrent()
        if(!alive())return@LaunchedEffect
        try{
            val fresh=reader.read(::alive)
            currentCoroutineContext().ensureActive()
            if(alive())rows=fresh.orEmpty() // unavailable produces no notice or completion claim
        }catch(e:CancellationException){throw e}
         catch(_:Exception){if(alive())rows=emptyList()}
    }
    if(!eligible || !stillCurrent())return
    val notice=rows.firstOrNull{it.match !in dismissed} ?:return
    ElevatedCard(modifier=Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=6.dp)
        .testTag("market.pending-trade.notice")) {
        Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
            Text("A outra pessoa confirmou a entrega",style=MaterialTheme.typography.titleMedium)
            Text("Confira os detalhes da troca antes de confirmar.",style=MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                Button(enabled=!busy,onClick={
                    if(!busy && latestEligible && latestCurrent()){
                        val token=route.issue() ?:return@Button
                        val deliver=onOpenTrade
                        val tapped=notice
                        busy=true;error=false
                        coroutineScope.launch{
                            fun routeAlive()=route.accepts(token)&&latestEligible&&latestCurrent()
                            fun alive()=routeAlive()&&tapped.match !in dismissed&&rows.any{it==tapped}
                            try{
                                val receipt=reader.open(tapped,::alive)
                                currentCoroutineContext().ensureActive()
                                if(alive()){
                                    if(receipt!=null && receipt.owner==tapped.owner && receipt.match==tapped.match){
                                        reader.dismiss(listOf(tapped))
                                        busy=false
                                        route.leave()
                                        deliver(receipt) // existing fresh trade-contract route only
                                    } else error=true
                                }
                            }catch(e:CancellationException){throw e}
                             catch(_:Exception){if(alive())error=true}
                             finally{if(routeAlive())busy=false}
                        }
                    }
                },modifier=Modifier.heightIn(min=48.dp).testTag("market.pending-trade.open")){
                    Text(if(busy)"Conferindo…" else "Ver troca")
                }
                TextButton(onClick={
                    // Dismiss current visible snapshot, invalidate an in-flight
                    // tap, never write or confirm anything on the backend.
                    route.issue()
                    reader.dismiss(rows)
                    busy=false;error=false
                },modifier=Modifier.heightIn(min=48.dp).testTag("market.pending-trade.dismiss")){
                    Text("Agora não")
                }
            }
            if(error)Text("Não foi possível abrir a troca. Tente novamente.",
                style=MaterialTheme.typography.bodySmall,modifier=Modifier.testTag("market.pending-trade.error"))
        }
    }
}
