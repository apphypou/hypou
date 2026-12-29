package app.hypou.market

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

/** A private read, not a payment or a mutation. Each navigation/session starts from an empty state. */
@Composable internal fun MarketContractScreen(source:MarketTradeDetailsSource,id:String,chatResolver:MarketTradeChatResolver?=null,
    onOpenChat:(MarketConversationRoute)->Unit={},onBack:()->Unit) {
    var detail by remember(source,id){mutableStateOf<MarketTradeDetail?>(null)}
    var errorText by remember(source,id){mutableStateOf<String?>(null)}
    var revision by remember(source,id){mutableStateOf(0)}
    LaunchedEffect(source,id,revision){
        detail=null;errorText=null
        try {
            val current=source.tradeDetail(id)
            if(current?.id==id)detail=current else errorText="Negociação indisponível nesta conta."
        }catch(e:CancellationException){throw e}catch(_:Exception){errorText="Não foi possível carregar a negociação."}
    }
    val scope=rememberCoroutineScope()
    val route=remember(source,id,chatResolver,revision){MarketDetailRouteGuard()}
    DisposableEffect(route){onDispose{route.leave()}}
    fun leave(){route.leave();onBack()}
    var openingChat by remember(route){mutableStateOf(false)}
    var chatError by remember(route){mutableStateOf(false)}
    var ratingOpen by remember(source,id){mutableStateOf(false)}
    if(ratingOpen && source is MarketRatingSource && detail?.status=="completed") {
        CompletedTradeRating(source,id){ratingOpen=false}
        return
    }
    BackHandler(onBack={leave()})
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
        item {TextButton(onClick={leave()}){Text("Voltar")};Text("Detalhes da proposta",style=MaterialTheme.typography.headlineSmall)}
        val row=detail
        if(row==null){
            item {if(errorText==null)CircularProgressIndicator() else {Text(errorText.orEmpty());TextButton(onClick={route.leave();revision++}){Text("Tentar novamente")}}}
        }else {
            item { Text(row.statusText,style=MaterialTheme.typography.titleMedium) }
            if(row.status=="accepted" && chatResolver!=null) item {
                OutlinedButton(enabled=!openingChat,onClick={
                    if(!openingChat){
                        val token=route.issue()
                        if(token!=null){
                            openingChat=true;chatError=false
                            scope.launch {
                                try {
                                    val receipt=chatResolver.resolve(row.id)
                                    currentCoroutineContext().ensureActive()
                                    if(route.accepts(token)){
                                        if(receipt!=null && receipt.match==row.id){
                                            route.leave() // a successful route pulse can be delivered only once
                                            onOpenChat(receipt)
                                        } else chatError=true
                                    }
                                }catch(e:CancellationException){throw e}
                                catch(_:Exception){if(route.accepts(token))chatError=true}
                                finally{if(route.accepts(token))openingChat=false}
                            }
                        }
                    }
                }){Text(if(openingChat)"Conferindo conversa…" else "Abrir conversa")}
                if(chatError)Text("Conversa indisponível nesta negociação. Confira novamente.")
            }
            if(row.status=="completed" && source is MarketRatingSource) item {
                OutlinedButton(onClick={ratingOpen=true}) { Text("Avaliar a troca") }
            }
            for(mine in listOf(true,false)){
                val lines=if(mine)row.mine else row.theirs
                val cash=if(mine)row.myCash else row.theirCash
                item {OutlinedCard(Modifier.fillMaxWidth()){Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                    Text(if(mine)"Sua parte" else "Parte da outra pessoa",style=MaterialTheme.typography.titleMedium)
                    lines.forEach { line->Text(row.describe(line)) }
                    if(cash>0)Text("Em dinheiro: "+row.money(cash.toLong()))
                    if(lines.isEmpty() && cash==0)Text("Sem itens ou valor em dinheiro nesta parte.")
                    Text(row.subtotalText(mine))
                }}}
            }
            if(row.unassignedCash>0)item{Text("Dinheiro sem pagador identificado: "+row.money(row.unassignedCash.toLong()))}
            row.confirmations?.let{item{Text(it)}}
            row.closure?.let{item{Text(it)}}
            item{Text("O Hypou não processa pagamentos.",style=MaterialTheme.typography.bodySmall)}
        }
    }
}
