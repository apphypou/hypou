package app.hypou.market

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

/** Private detail. Optional trade actions reuse the owner-bound repository and explicit review. */
@Composable internal fun MarketContractScreen(source:MarketTradeDetailsSource,id:String,chatResolver:MarketTradeChatResolver?=null,
    onOpenChat:(MarketConversationRoute)->Unit={},actionRepository:MarketRepository?=null,
    actionCandidate:MarketTrade?=null,onActionDispatched:()->Unit={},onTradesReviewed:(List<MarketTrade>)->Unit={},
    onBack:()->Unit) {
    var detail by remember(source,id){mutableStateOf<MarketTradeDetail?>(null)}
    var errorText by remember(source,id){mutableStateOf<String?>(null)}
    var revision by remember(source,id){mutableStateOf(0)}
    val scope=rememberCoroutineScope()
    val route=remember(source,id,chatResolver,actionRepository,revision){MarketDetailRouteGuard()}
    DisposableEffect(route){onDispose{route.leave()}}
    LaunchedEffect(route){
        val token=route.issue() ?: return@LaunchedEffect
        detail=null;errorText=null
        try {
            val current=source.tradeDetail(id)
            currentCoroutineContext().ensureActive()
            if(route.accepts(token)){
                if(current?.id==id)detail=current else errorText="Negociação indisponível nesta conta."
            }
        }catch(e:CancellationException){throw e}
        catch(_:Exception){if(route.accepts(token))errorText="Não foi possível carregar a negociação."}
    }
    var actionBusy by remember(source,id,actionRepository){mutableStateOf(false)}
    var actionNeedsRead by remember(source,id,actionRepository){mutableStateOf(false)}
    var actionMessage by remember(source,id,actionRepository){mutableStateOf("")}
    var actionReview by remember(source,id,actionRepository){mutableStateOf<Pair<MarketTrade,MarketAction>?>(null)}
    var refreshing by remember(route){mutableStateOf(false)}
    var openingChat by remember(route){mutableStateOf(false)}
    var chatError by remember(route){mutableStateOf(false)}
    // Explicit private metadata only; do not use Explore or accept an arbitrary item route.
    val readItems:(suspend (String,()->Boolean)->List<MarketTradeItemPreview>?)?=remember(source){
        when(source){
            is DurableMarketplace->if(source.supportsTradeItemPreviews)source::tradeItemPreviews else null
            is ScopedProposalMarket->source::tradeItemPreviews
            is RemoteMarketplace->source::tradeItemPreviews
            else->null
        }
    }
    var previewOpen by remember(route){mutableStateOf(false)}
    var previewLoading by remember(route){mutableStateOf(false)}
    var previewRows by remember(route){mutableStateOf<List<MarketTradeItemPreview>?>(null)}
    var previewFailed by remember(route){mutableStateOf(false)}
    fun closePreview(){
        if(!previewOpen)return
        route.issue() // retire even a non-cooperative, delayed source response
        previewOpen=false;previewLoading=false;previewRows=null;previewFailed=false
    }
    fun showPreview(){
        val reader=readItems ?:return
        val shown=detail?.takeIf{it.id==id} ?:return
        if(actionBusy || refreshing || openingChat || actionReview!=null || previewLoading)return
        val token=route.issue() ?:return
        previewOpen=true;previewLoading=true;previewRows=null;previewFailed=false
        scope.launch {
            fun alive()=route.accepts(token) && previewOpen && detail===shown
            try {
                val fresh=reader(id,::alive)
                currentCoroutineContext().ensureActive()
                if(alive()){
                    if(fresh==null)previewFailed=true else previewRows=fresh
                }
            }catch(e:CancellationException){throw e}
            catch(_:Exception){if(alive())previewFailed=true}
            finally{if(alive())previewLoading=false}
        }
    }
    fun leave(){
        if(previewOpen){closePreview();return}
        if(!actionBusy){route.leave();onBack()}
    }
    fun reloadDetail(){
        // Retire the current detail token before a fresh private read.
        detail=null;errorText=null;route.leave();revision++
    }
    fun reviewable(row:MarketTradeDetail?,trade:MarketTrade?):Boolean =
        row!=null && trade!=null && row.id==id && trade.id==id && row.status==trade.status &&
            row.mineConfirmed==trade.mineConfirmed && row.otherConfirmed==trade.otherConfirmed
    fun sameActionState(old:MarketTrade,now:MarketTrade):Boolean =
        old.id==now.id && old.title==now.title && old.sideA==now.sideA && old.status==now.status &&
            old.mineConfirmed==now.mineConfirmed && old.otherConfirmed==now.otherConfirmed
    fun checkedList(value:List<MarketTrade>):List<MarketTrade>{
        check(value.map{it.id}.distinct().size==value.size)
        return value
    }
    fun refreshContract(){
        if(actionBusy || refreshing || openingChat || previewOpen)return
        val token=route.issue() ?: return
        actionReview=null
        val repository=actionRepository?.takeIf{it===source}
        if(repository==null){
            // Chat/notice detail may have no action list. Re-read only the exact contract.
            reloadDetail();return
        }
        refreshing=true
        scope.launch {
            var reload=false
            try {
                val latest=checkedList(repository.trades())
                currentCoroutineContext().ensureActive()
                if(route.accepts(token)){
                    onTradesReviewed(latest);actionNeedsRead=false;actionMessage="";reload=true
                }
            }catch(e:CancellationException){throw e}
            catch(_:Exception){if(route.accepts(token)){actionNeedsRead=true;actionMessage="Não foi possível conferir a proposta."}}
            finally {
                if(route.accepts(token)){refreshing=false;if(reload)reloadDetail()}
            }
        }
    }
    fun confirmAction(reviewed:MarketTrade,action:MarketAction){
        val repository=actionRepository?.takeIf{it===source} ?: return
        val reviewedDetail=detail ?: return
        if(actionBusy || refreshing || openingChat || previewOpen || actionNeedsRead || !reviewable(reviewedDetail,reviewed) || action !in reviewed.actions())return
        val token=route.issue() ?: return
        actionBusy=true;actionReview=null;actionMessage=""
        scope.launch {
            var reload=false
            try {
                // The list is read under the SAME owner-bound repository immediately
                // before acting. A changed role/state never inherits prior confirmation.
                val before=checkedList(repository.trades())
                currentCoroutineContext().ensureActive()
                if(!route.accepts(token))return@launch
                val latest=before.singleOrNull{it.id==id}
                if(latest==null || !sameActionState(reviewed,latest) || action !in latest.actions()){
                    onTradesReviewed(before);actionMessage="A proposta mudou. Confira os dados antes de agir.";reload=true
                    return@launch
                }
                val currentDetail=source.tradeDetail(id)
                currentCoroutineContext().ensureActive()
                if(!route.accepts(token))return@launch
                if(currentDetail!=reviewedDetail || !reviewable(currentDetail,latest)){
                    onTradesReviewed(before);actionMessage="A proposta mudou. Confira os dados antes de agir.";reload=true
                    return@launch
                }
                onActionDispatched() // Parent must not expose stale actions if readback fails.
                try {
                    repository.act(action,latest)
                    currentCoroutineContext().ensureActive()
                }catch(e:CancellationException){throw e}
                catch(_:Exception){
                    if(route.accepts(token)){
                        actionNeedsRead=true
                        actionMessage="Alteração não confirmada. Atualize a proposta antes de agir novamente."
                    }
                }
                currentCoroutineContext().ensureActive()
                if(!route.accepts(token))return@launch
                try {
                    val after=checkedList(repository.trades())
                    currentCoroutineContext().ensureActive()
                    if(route.accepts(token)){
                        val observed=after.singleOrNull{it.id==id}
                        val advanced=observed!=null && observed.sideA==reviewed.sideA && when(action){
                            MarketAction.ACCEPT->observed.status in listOf("accepted","completed")
                            MarketAction.REJECT->observed.status=="rejected"
                            MarketAction.CANCEL->observed.status=="cancelled"
                            MarketAction.CONFIRM->observed.status in listOf("accepted","completed") && observed.mineConfirmed
                        }
                        onTradesReviewed(after)
                        if(!advanced){
                            onActionDispatched();actionNeedsRead=true
                            actionMessage="Não foi possível conferir o resultado. Atualize a proposta."
                        }
                        reload=true
                    }
                }catch(e:CancellationException){throw e}
                catch(_:Exception){if(route.accepts(token)){
                    actionNeedsRead=true;actionMessage="Não foi possível conferir o resultado. Atualize a proposta."
                }}
            }catch(e:CancellationException){throw e}
            catch(_:Exception){if(route.accepts(token)){
                actionNeedsRead=true;actionMessage="Não foi possível conferir a proposta."
            }}
            finally {
                if(route.accepts(token)){actionBusy=false;if(reload)reloadDetail()}
            }
        }
    }
    var ratingOpen by remember(source,id){mutableStateOf(false)}
    if(ratingOpen && source is MarketRatingSource && detail?.status=="completed") {
        CompletedTradeRating(source,id){ratingOpen=false}
        return
    }
    actionReview?.let{(trade,action)->
        AlertDialog(onDismissRequest={actionReview=null},title={Text(action.label+"?")},
            text={Text(if(action==MarketAction.CONFIRM)"Confirme somente se você já entregou a sua parte. A troca termina quando os dois participantes confirmarem." else trade.title)},
            dismissButton={TextButton(onClick={actionReview=null}){Text("Voltar")}},
            confirmButton={TextButton(enabled=!actionBusy,onClick={confirmAction(trade,action)}){Text("Confirmar")}})
    }
    if(previewOpen){
        AlertDialog(onDismissRequest={closePreview()},title={Text("Itens da negociação")},
            text={
                Column(Modifier.testTag("market.contract.preview.dialog").heightIn(max=420.dp)
                    .verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
                    when{
                        previewLoading->CircularProgressIndicator()
                        previewFailed || previewRows==null->{
                            Text("Não foi possível conferir os itens desta negociação.")
                            TextButton(onClick={showPreview()}){Text("Tentar novamente")}
                        }
                        previewRows.orEmpty().isEmpty()->Text("Nenhum item disponível.")
                        else->previewRows.orEmpty().forEach{item->
                            OutlinedCard(Modifier.fillMaxWidth().testTag("market.contract.preview.item")) {
                                Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                                    Text(if(item.mine)"Sua parte" else "Parte da outra pessoa",style=MaterialTheme.typography.labelMedium)
                                    Text(item.quantity.toString()+" × "+item.name,style=MaterialTheme.typography.titleMedium)
                                    if(!item.unavailable){
                                        item.unitCents?.let{cents->detail?.let{d->Text("Valor atual por unidade: "+d.money(cents))}}
                                        item.category?.let{Text(it)}
                                        item.condition?.let{Text(when(it){
                                            "new"->"Novo";"like_new"->"Como novo";"used"->"Usado";"worn"->"Bem usado";else->it
                                        })}
                                        item.location?.let{Text(it)}
                                        item.description?.let{Text(it)}
                                    }
                                }
                            }
                        }
                    }
                }
            },confirmButton={TextButton(onClick={closePreview()}){Text("Fechar")}})
    }
    BackHandler(onBack={leave()})
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
        item {TextButton(enabled=!actionBusy,onClick={leave()}){Text("Voltar")};Text("Detalhes da proposta",style=MaterialTheme.typography.headlineSmall)}
        if(actionMessage.isNotBlank())item {Text(actionMessage)}
        val row=detail
        if(row==null){
            item {if(errorText==null)CircularProgressIndicator() else {Text(errorText.orEmpty());TextButton(onClick={reloadDetail()}){Text("Tentar novamente")}}}
        }else {
            item { Text(row.statusText,style=MaterialTheme.typography.titleMedium) }
            if(readItems!=null)item {
                OutlinedButton(enabled=!actionBusy && !refreshing && !openingChat && !previewOpen && actionReview==null,
                    onClick={showPreview()},modifier=Modifier.testTag("market.contract.preview.open")){
                    Text("Ver itens da negociação")
                }
            }
            if(row.status in listOf("proposal","accepted") || actionRepository===source && actionNeedsRead)item {
                if(actionBusy || refreshing)Text("Conferindo proposta…")
                else {
                    TextButton(enabled=!openingChat && !previewOpen,onClick={refreshContract()}){Text("Atualizar proposta")}
                    if(actionRepository===source && !actionNeedsRead && reviewable(row,actionCandidate)){
                        actionCandidate?.let{candidate->candidate.actions().forEach{action->
                            TextButton(enabled=!openingChat && !previewOpen,onClick={actionReview=candidate to action}){Text(action.label)}
                        }}
                    }
                }
            }
            if(row.status=="accepted" && chatResolver!=null) item {
                OutlinedButton(enabled=!openingChat && !actionBusy && !refreshing && !previewOpen,onClick={
                    if(!openingChat && !actionBusy && !refreshing && !previewOpen){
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
                OutlinedButton(enabled=!previewOpen,onClick={if(!previewOpen)ratingOpen=true}) { Text("Avaliar a troca") }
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
