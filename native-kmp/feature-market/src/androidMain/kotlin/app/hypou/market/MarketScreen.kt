package app.hypou.market

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.layout.ContentScale
import java.security.MessageDigest
import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.ByteArrayInputStream
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

private fun uniqueID()=UUID.randomUUID().toString()
private enum class MarketReadPhase { IDLE, LOADING, READY, FAILED }

/** UI-private, owner-composition-bound section read. Latest issued receipt wins;
 * a failed refresh retains only the last confirmed snapshot, never invents
 * emptiness. All callers run on the composition's Main coroutine context.
 */
private class MarketReadSlot<T> {
    var rows by mutableStateOf<List<T>>(emptyList())
        private set
    var phase by mutableStateOf(MarketReadPhase.IDLE)
        private set
    private var generation=0L
    var next by mutableStateOf<MarketCursor?>(null)
        private set
    var appending by mutableStateOf(false)
        private set
    var appendFailed by mutableStateOf(false)
        private set
    private var cursors=emptySet<MarketCursor>()
    val fresh get()=phase==MarketReadPhase.READY
    val loading get()=phase==MarketReadPhase.LOADING || appending
    fun resetScope(){
        generation++;rows=emptyList();phase=MarketReadPhase.IDLE
        next=null;appending=false;appendFailed=false;cursors=emptySet()
    }
    suspend fun refresh(read:suspend ()->List<T>,onFresh:(List<T>)->Unit={}){
        val ticket=++generation
        phase=MarketReadPhase.LOADING
        appending=false;appendFailed=false
        try{
            val confirmed=read().toList()
            currentCoroutineContext().ensureActive()
            if(ticket==generation){
                rows=confirmed
                next=null;cursors=emptySet()
                phase=MarketReadPhase.READY
                onFresh(confirmed)
            }
        }catch(e:CancellationException){
            // A retired composition never publishes. A service-local timeout
            // or cancellation while the caller is still active must not leave
            // this section stuck loading forever.
            currentCoroutineContext().ensureActive()
            if(ticket==generation)phase=MarketReadPhase.FAILED
            throw e
        }catch(_:Exception){
            currentCoroutineContext().ensureActive()
            if(ticket==generation)phase=MarketReadPhase.FAILED
        }
    }
    /** The first page replaces only this scope's previous confirmed snapshot. */
    suspend fun refreshPage(read:suspend ()->Pair<List<T>,MarketCursor?>,onFresh:(List<T>)->Unit){
        val ticket=++generation
        phase=MarketReadPhase.LOADING;appending=false;appendFailed=false
        try{
            val (values,cursor)=read()
            currentCoroutineContext().ensureActive()
            if(ticket==generation){
                rows=values.toList();next=cursor;cursors=setOfNotNull(cursor)
                phase=MarketReadPhase.READY;onFresh(values)
            }
        }catch(e:CancellationException){
            currentCoroutineContext().ensureActive()
            if(ticket==generation)phase=MarketReadPhase.FAILED
            throw e
        }catch(_:Exception){
            currentCoroutineContext().ensureActive()
            if(ticket==generation)phase=MarketReadPhase.FAILED
        }
    }
    /** Failed append retains every confirmed row and the exact retry cursor. */
    suspend fun appendPage(read:suspend (MarketCursor,List<T>)->Pair<List<T>,MarketCursor?>,onFresh:(List<T>)->Unit){
        val before=next ?:return
        if(!fresh || appending)return
        val ticket=++generation;val previous=rows
        appending=true;appendFailed=false
        try{
            val (values,cursor)=read(before,previous)
            currentCoroutineContext().ensureActive()
            if(ticket==generation){
                check(cursor==null || cursor !in cursors)
                rows=previous+values;next=cursor
                if(cursor!=null)cursors=cursors+cursor
                appending=false;onFresh(values)
            }
        }catch(e:CancellationException){
            currentCoroutineContext().ensureActive()
            if(ticket==generation){appending=false;appendFailed=true}
            throw e
        }catch(_:Exception){
            currentCoroutineContext().ensureActive()
            if(ticket==generation){appending=false;appendFailed=true}
        }
    }
    /** Exact read from the existing independently verified detail contract. */
    fun reviewed(confirmed:List<T>){
        generation++;rows=confirmed.toList();phase=MarketReadPhase.READY
        next=null;appending=false;appendFailed=false;cursors=emptySet()
    }
    /** A detail action has an uncertain outcome until its new list read. Older
     * in-flight reads must never clear the existing dispatched-action fence. */
    fun mutationDispatched(){
        generation++;phase=MarketReadPhase.FAILED
        next=null;appending=false;appendFailed=false;cursors=emptySet()
    }
    /** A verified specific mutation may remove its own row, not validate the rest. */
    fun removeConfirmed(keep:(T)->Boolean){
        generation++
        rows=rows.filter(keep)
        if(phase==MarketReadPhase.LOADING)phase=MarketReadPhase.IDLE
    }
}

@Composable private fun MarketSectionReadStatus(slot:MarketReadSlot<*>,loading:String,failure:String,
    empty:String?,isEmpty:Boolean,canRetry:Boolean,retryLabel:String,retry:()->Unit){
    when(slot.phase){
        MarketReadPhase.IDLE,MarketReadPhase.LOADING->{
            Text(loading,style=MaterialTheme.typography.bodySmall)
            if(slot.rows.isNotEmpty())Text("Exibindo a última lista confirmada.",style=MaterialTheme.typography.bodySmall)
        }
        MarketReadPhase.FAILED->{
            Text(failure,style=MaterialTheme.typography.bodySmall)
            if(slot.rows.isNotEmpty())Text("Exibindo a última lista confirmada.",style=MaterialTheme.typography.bodySmall)
            TextButton(enabled=canRetry,onClick=retry){Text(retryLabel)}
        }
        MarketReadPhase.READY->if(isEmpty && empty!=null)Text(empty)
    }
}

/** The source's 30+1 server keyset must advance by creation time and UUID.
 * No guessed timestamps, totals, cross-scope rows or silent duplicate merges. */
@OptIn(ExperimentalTime::class)
private fun checkedTradePage(page:MarketTradePage,filter:TradeFilter,before:MarketCursor?,
    previous:List<MarketTrade>):Pair<List<MarketTrade>,MarketCursor?> {
    val rows=page.trades.toList()
    val ids=rows.map{MarketRules.uuid(it.id).also{canonical->check(canonical==it.id)}}
    check(rows.size<=30 && ids.distinct().size==ids.size && rows.all(filter::includes))
    check(ids.none{next->previous.any{it.id==next}})
    val cursor=page.next
    if(cursor!=null){
        check(rows.size==30 && cursor.id==ids.last())
        fun instant(c:MarketCursor)=Instant.parse(c.timestamp.replace(' ','T').replace('t','T').replace('z','Z'))
        val time=instant(cursor)
        if(before!=null){
            val old=instant(before)
            check(time<old || time==old && cursor.id<before.id)
        }
    }
    return rows to cursor
}

/** Local-only smoke, not a signed-in production route. */
@Composable fun MarketScreen() { val fixture=remember { MarketFixture() }; MarketScreen(fixture,{_,_ -> },true) }
/** stagePhoto puts bytes in the authenticated transport's private upload store, not in navigation/state. */
@Composable fun MarketScreen(service:MarketRepository, stagePhoto:(String,ByteArray)->Unit, fixture:Boolean=false, offerTarget:String?=null,expectedSeller:String?=null,
    chatResolver:MarketTradeChatResolver?=null,onOpenChat:(MarketConversationRoute)->Unit={},
    onOfferLifecycle:(String,MarketOfferLifecycle)->Boolean={_,_->true}) {
    key(service, offerTarget, expectedSeller,chatResolver) { MarketContent(service, stagePhoto, fixture, offerTarget, expectedSeller,chatResolver,onOpenChat,onOfferLifecycle) }
}

@Composable private fun MarketContent(service:MarketRepository, stagePhoto:(String,ByteArray)->Unit, fixture:Boolean, offerTarget:String?,expectedSeller:String?,chatResolver:MarketTradeChatResolver?,onOpenChat:(MarketConversationRoute)->Unit,
    onOfferLifecycle:(String,MarketOfferLifecycle)->Boolean,onProfileBack:(()->Unit)?=null) {
    val profileItemsOnly=onProfileBack!=null
    val listingVideoAccess=LocalListingVideoStatusAccess.current
    val scope=rememberCoroutineScope()
    val listingRead=remember(service){MarketReadSlot<MarketListing>()}
    val wishRead=remember(service){MarketReadSlot<MarketWish>()}
    val listings=listingRead.rows
    val wishes=wishRead.rows
    val managedWishes=service as? MarketWishManagement
    var openWishes by remember(service){mutableStateOf(false)}
    var newWishOnOpen by remember(service){mutableStateOf(false)}
    val tradeRead=remember(service){MarketReadSlot<MarketTrade>()}
    val pages=remember(service){(service as? DurableMarketplace)?.tradePages() ?: service as? MarketPages}
    val trades=tradeRead.rows
    val ownership=service as? MarketOwnedListingActions
    var removalReview by remember(service){mutableStateOf<MarketListing?>(null)}
    var pendingRemoval by remember(service){mutableStateOf<MarketListing?>(null)}
    val outbox=service as? DurableMarketplace
    val localRead=remember(service){MarketReadSlot<MarketPendingAttempt>()}
    val attempts=localRead.rows
    var chosen by remember{mutableStateOf<MarketPendingAttempt?>(null)}
    var busy by remember { mutableStateOf(false) }; var message by remember { mutableStateOf("") }
    var edit by remember { mutableStateOf<MarketListing?>(null) }; var creating by remember { mutableStateOf(false) }
    var wish by remember { mutableStateOf<MarketWish?>(null) }; var action by remember { mutableStateOf<Pair<MarketTrade,MarketAction>?>(null) }
    var filter by remember { mutableStateOf(TradeFilter.RECEIVED) }
    var detailId by remember { mutableStateOf<String?>(null) }
    var detailNeedsTradeRead by remember(service){mutableStateOf<Set<String>>(emptySet())}
    // Full-list detail receipts and page snapshots are different read scopes.
    // Keep only the current detail's verified action row from the former.
    var detailFullReviewed by remember{mutableStateOf(false)}
    var detailReviewedCandidate by remember{mutableStateOf<MarketTrade?>(null)}
    var detailPageReload by remember{mutableStateOf(false)}
    fun openDetail(id:String){
        detailFullReviewed=false;detailReviewedCandidate=null;detailPageReload=false;detailId=id
    }
    var offer by remember(offerTarget) { mutableStateOf(offerTarget!=null) }
    fun receivedTrades(latest:List<MarketTrade>){
        detailNeedsTradeRead=detailNeedsTradeRead-latest.groupingBy{it.id}.eachCount().filterValues{it==1}.keys
    }
    suspend fun refreshTrades(){
        val reader=pages
        if(reader==null)tradeRead.refresh(service::trades,::receivedTrades)
        else {
            val selected=filter
            tradeRead.refreshPage({
                checkedTradePage(reader.tradePage(null,MarketScope.valueOf(selected.name)),selected,null,emptyList())
            },::receivedTrades)
        }
    }
    fun changeFilter(next:TradeFilter,read:Boolean=true){
        if(filter==next)return
        filter=next
        if(pages!=null){
            tradeRead.resetScope()
            if(read)scope.launch{if(filter==next)refreshTrades()}
        }
    }
    fun loadMore(){
        val reader=pages ?:return
        if(busy || !tradeRead.fresh || tradeRead.loading || tradeRead.next==null)return
        val selected=filter
        scope.launch{
            if(filter!=selected)return@launch
            tradeRead.appendPage({before,previous->
                checkedTradePage(reader.tradePage(before,MarketScope.valueOf(selected.name)),selected,before,previous)
            },::receivedTrades)
        }
    }
    suspend fun refreshListings()=listingRead.refresh(service::listings)
    suspend fun refreshWishes(){if(managedWishes==null)wishRead.refresh(service::wishes)}
    suspend fun refreshLocal(){if(outbox!=null)localRead.refresh({outbox.pending()})}
    // One unavailable section cannot suppress the other independent confirmed
    // reads. The managed-wishes screen keeps its own typed owner paging.
    suspend fun refresh()=coroutineScope{
        if(!profileItemsOnly)launch{refreshTrades()}
        launch{refreshListings()}
        if(!profileItemsOnly && managedWishes==null)launch{refreshWishes()}
        if(outbox!=null)launch{refreshLocal()}
        Unit
    }
    fun readAgain(slot:MarketReadSlot<*>,job:suspend ()->Unit){
        if(!busy && !slot.loading)scope.launch{job()}
    }
    fun run(job:suspend ()->Unit) {
        if(busy) return; busy=true; scope.launch { try { job() } catch(e:CancellationException){throw e} catch(e:Exception){message=e.message ?: "Não foi possível atualizar."} finally{busy=false} }
    }
    LaunchedEffect(service,offerTarget) { if(offerTarget==null)refresh() }
    if(detailId!=null && service is MarketTradeDetailsSource) {
        val id=requireNotNull(detailId)
        val actionRow=if(pages!=null && detailFullReviewed)detailReviewedCandidate?.takeIf{it.id==id && id !in detailNeedsTradeRead}
            else trades.singleOrNull{tradeRead.fresh && it.id==id && id !in detailNeedsTradeRead}
        MarketContractScreen(service,id,chatResolver=chatResolver,onOpenChat=onOpenChat,
            actionRepository=service,actionCandidate=actionRow,
            onActionDispatched={
                detailNeedsTradeRead=detailNeedsTradeRead+id;tradeRead.mutationDispatched()
                if(pages!=null){detailFullReviewed=true;detailReviewedCandidate=null;detailPageReload=false}
            },
            onTradesReviewed={latest->
                if(pages==null)tradeRead.reviewed(latest)
                else {
                    detailFullReviewed=true;detailReviewedCandidate=latest.singleOrNull{it.id==id}
                    detailPageReload=true
                    tradeRead.mutationDispatched() // Full receipt is not a scoped page.
                }
                if(latest.count{it.id==id}==1)detailNeedsTradeRead=detailNeedsTradeRead-id
            },onBack={
                detailId=null
                // A confirmed full receipt allows a new first-page read, not
                // silent resurrection of an unconfirmed mutation.
                if(pages!=null && detailPageReload)scope.launch{refreshTrades()}
                detailPageReload=false
            })
        return
    }
    if(openWishes && managedWishes!=null) {ManagedWishesScreen(managedWishes,newWishOnOpen){openWishes=false;newWishOnOpen=false};return}
    if(creating || edit!=null) {
        val existing=edit
        val videoBinding=remember(listingVideoAccess,service,existing){
            if(fixture || creating || existing==null)null
            else listingVideoAccess?.bind(service,existing)
        }
        ListingForm(service,existing,stagePhoto,videoStatusBinding=videoBinding,onClose={refreshNeeded ->
            videoBinding?.retire()
            creating=false; edit=null; if(refreshNeeded) run {refresh()}
        });return
    }
    if(offer && offerTarget!=null) { OfferForm(service,offerTarget,expectedSeller,stagePhoto,
        lifecycle={event->onOfferLifecycle(offerTarget,event)}){sent->
            if(!sent && !onOfferLifecycle(offerTarget,MarketOfferLifecycle.CLOSED))false
            else{offer=false;if(sent)changeFilter(TradeFilter.SENT,read=false);run{refresh()};true}
        };return }
    removalReview?.let { target->
        AlertDialog(onDismissRequest={if(!busy)removalReview=null},title={Text("Remover anúncio?")},
            text={Text("O anúncio ${target.name} será removido da busca. A remoção pode encerrar negociações relacionadas; o histórico é preservado.")},
            dismissButton={TextButton(enabled=!busy,onClick={removalReview=null}){Text("Voltar")}},
            confirmButton={Button(enabled=!busy && ownership!=null,onClick={
                if(ownership!=null && !busy){
                    removalReview=null
                    run {
                        message=""
                        try {
                            ownership.removeAndVerify(target.id,true)
                        }catch(e:CancellationException){throw e}
                        catch(_:Exception){
                            pendingRemoval=target
                            message="Remoção não confirmada. Confira o registro antes de repetir."
                            return@run
                        }
                        pendingRemoval=null
                        listingRead.removeConfirmed{it.id!=target.id}
                        message="Anúncio removido."
                        refresh()
                    }
                }
            }){Text("Confirmar remoção")}}
        )
    }
    chosen?.let { attempt-> AlertDialog(onDismissRequest={chosen=null},title={Text(if(attempt.completed)"Limpar comprovante?" else "Retomar envio?")},
        text={Text(if(attempt.completed)"Isso libera os arquivos locais. Não altera o anúncio ou a proposta." else "Você autoriza o reenvio deste pedido e, para anúncios, o uso das fotos e dados salvos na análise por IA.")},
        confirmButton={TextButton(enabled=!busy,onClick={chosen=null;run { if(outbox!=null) {
            if(attempt.completed) outbox.acknowledge(attempt.key) else {val outcome=outbox.resume(attempt.key,true);message=outcome.detail.ifBlank{outcome.state}}
            refresh()
        } }}){Text(if(attempt.completed)"Limpar" else "Confirmar envio")}},dismissButton={TextButton(onClick={chosen=null}){Text("Voltar")}}) }
    val currentWish=wish
    if(currentWish!=null) {
        var name by remember(currentWish.id) { mutableStateOf(currentWish.name) }; var details by remember(currentWish.id) { mutableStateOf(currentWish.details) }
        AlertDialog(onDismissRequest={if(!busy)wish=null},title={Text("Quero na troca")},text={Column{
            OutlinedTextField(name,{name=it},label={Text("Produto desejado")});OutlinedTextField(details,{details=it},label={Text("Detalhes opcionais")});if(message.isNotBlank())Text(message)
        }},confirmButton={TextButton(enabled=!busy,onClick={run {service.saveWish(currentWish.copy(name=name,details=details));wish=null;refresh()}}){Text("Salvar")}},
            dismissButton={TextButton(enabled=!busy,onClick={wish=null}){Text("Voltar")}})
    }
    action?.let { (t,a)-> AlertDialog(onDismissRequest={action=null},title={Text(a.label+"?")},text={Text(if(a==MarketAction.CONFIRM) "Confirme somente se você já entregou a sua parte. A troca termina quando os dois participantes confirmarem." else t.title)},
        confirmButton={TextButton(enabled=!busy,onClick={action=null;run {try {service.act(a,t)} finally {refresh()} }}){Text("Confirmar")}},
        dismissButton={TextButton(onClick={action=null}){Text("Voltar")}}) }
    BackHandler(enabled=profileItemsOnly){if(!busy)onProfileBack?.invoke()}
    LazyColumn(modifier=Modifier.fillMaxSize().testTag("market.root"),contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
        if(profileItemsOnly)item {
            TextButton(enabled=!busy,onClick={onProfileBack?.invoke()}){Text("Voltar ao perfil")}
        }
        if(!profileItemsOnly){
        item { Text("Propostas",style=MaterialTheme.typography.headlineMedium); if(fixture) Text("Demonstração local · sem conexão com sua conta") }
        item { Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)){
            TradeFilter.entries.forEach { tab-> FilterChip(selected=filter==tab,onClick={changeFilter(tab)},label={Text(tab.label)}) }
        } }
        val visible=trades.filter(filter::includes)
        item {MarketSectionReadStatus(tradeRead,"Carregando propostas…","Não foi possível carregar as propostas.",
            "Nenhuma proposta nesta aba.",visible.isEmpty(),!busy,"Tentar propostas novamente"){readAgain(tradeRead,::refreshTrades)}}
        visible.forEach { t->item(key="trade-"+t.id) {
            OutlinedCard(modifier=Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                Text(t.title,style=MaterialTheme.typography.titleMedium)
                t.otherDisplayName?.let{Text(it)}
                Text(t.statusLabel())
                if(service is MarketTradeDetailsSource) TextButton(enabled=!busy,onClick={openDetail(t.id)}){Text("Ver detalhes")}
                if(!tradeRead.fresh || t.id in detailNeedsTradeRead)Text("Atualize a proposta antes de agir novamente.")
                else if(service is MarketTradeDetailsSource || fixture) t.actions().forEach{ a->
                    // Production actions must use the freshly read detail and its explicit review.
                    // The shortcut opens that detail, never a preselected dialog or a write.
                    TextButton(enabled=!busy,onClick={
                        if(service is MarketTradeDetailsSource)openDetail(t.id)
                        else if(fixture)action=t to a
                    }){Text(a.label)}
                }
            } }
        } }
        if(pages!=null && tradeRead.fresh && tradeRead.next!=null)item {
            if(tradeRead.appendFailed)Text("Não foi possível carregar mais propostas. A lista anterior foi mantida.")
            TextButton(enabled=!busy && !tradeRead.appending,onClick={loadMore()},modifier=Modifier.testTag("market.trade.more")){
                Text(if(tradeRead.appending)"Carregando…" else if(tradeRead.appendFailed)"Tentar novamente" else "Carregar mais")
            }
        }
        }
        val shownAttempts=if(profileItemsOnly)attempts.filter{it.kind=="listing"} else attempts
        if(outbox!=null && (shownAttempts.isNotEmpty() || !localRead.fresh))item{
            Text("Envios neste aparelho",style=MaterialTheme.typography.titleMedium)
            MarketSectionReadStatus(localRead,"Conferindo envios neste aparelho…","Não foi possível conferir os envios neste aparelho.",
                null,shownAttempts.isEmpty(),!busy,"Conferir envios locais"){readAgain(localRead,::refreshLocal)}
        }
        shownAttempts.forEach{a->item(key="local-"+a.key){TextButton(enabled=!busy && localRead.fresh,onClick={chosen=a}){Text(a.label+" · "+if(a.completed)"Concluído · limpar" else "Retomar")}}}
        item { Text(if(profileItemsOnly)"Meus Itens" else "Meus anúncios",style=MaterialTheme.typography.titleMedium);Button(enabled=!busy,onClick={creating=true}) {Text(if(profileItemsOnly)"Cadastrar novo item" else "Criar anúncio")} }
        item {MarketSectionReadStatus(listingRead,"Carregando anúncios…","Não foi possível carregar os anúncios.",
            "Nenhum anúncio cadastrado.",listings.isEmpty(),!busy,"Tentar anúncios novamente"){readAgain(listingRead,::refreshListings)}}
        pendingRemoval?.let { pending ->
            item(key="removal-"+pending.id) {
                OutlinedCard(Modifier.fillMaxWidth()) {Column(Modifier.padding(12.dp)){
                    Text("Remoção ainda não confirmada: "+pending.name)
                    TextButton(enabled=!busy && ownership!=null,onClick={
                        if(ownership!=null)run {
                            try {
                                val result=ownership.isOwnedListingRemoved(pending.id)
                                pendingRemoval=null
                                if(result.removed){
                                    listingRead.removeConfirmed{it.id!=pending.id}
                                    message="Anúncio removido."
                                }else message="O anúncio continua cadastrado. Você pode revisar outra remoção."
                                refresh()
                            }catch(e:CancellationException){throw e}
                            catch(_:Exception){message="Não foi possível conferir a remoção."}
                        }
                    }){Text("Conferir remoção")}
                }}
            }
        }
        listings.forEach { l->item(key="listing-"+l.id) {
            OutlinedCard(Modifier.fillMaxWidth()) {Column(Modifier.padding(12.dp)){
                Text(l.name,style=MaterialTheme.typography.titleMedium)
                val labels=l.ownerLabels()
                Text(labels.status,style=MaterialTheme.typography.bodyMedium)
                Text(labels.stock,style=MaterialTheme.typography.bodySmall)
                Text(labels.reserved,style=MaterialTheme.typography.bodySmall)
                Text(labels.available,style=MaterialTheme.typography.bodySmall)
                val waiting=pendingRemoval?.id==l.id
                TextButton(enabled=!busy && listingRead.fresh && !waiting,onClick={edit=l}){Text(l.name+" · Editar")}
                if(ownership!=null)TextButton(enabled=!busy && listingRead.fresh && pendingRemoval==null,onClick={removalReview=l}){Text("Remover anúncio")}
            }}
        } }
        if(!profileItemsOnly){
        item { Text("Quero na troca",style=MaterialTheme.typography.titleMedium);TextButton(onClick={message=""
            if(managedWishes!=null){newWishOnOpen=true;openWishes=true}else if(fixture)wish=MarketWish(uniqueID(),"")
        },enabled=!busy&&(fixture||managedWishes is MarketWishCreation)){Text("Adicionar desejo")} }
        if(managedWishes!=null)item{TextButton(enabled=!busy,onClick={newWishOnOpen=false;openWishes=true}){Text("Gerenciar desejos")}}
        else {
            item {MarketSectionReadStatus(wishRead,"Carregando desejos…","Não foi possível carregar os desejos.",
                "Nenhum desejo cadastrado.",wishes.isEmpty(),!busy,"Tentar desejos novamente"){readAgain(wishRead,::refreshWishes)}}
            wishes.forEach { w->item(key="wish-"+w.id){TextButton(enabled=!busy && wishRead.fresh,onClick={message="";wish=w}){Text(w.name)}} }
        }
        }
        item { if(message.isNotBlank())Text(message); TextButton(enabled=!busy && !tradeRead.loading && !listingRead.loading && !wishRead.loading && !localRead.loading,
            onClick={if(!busy)scope.launch{refresh()}}){Text("Atualizar")} }
    }
}
/** A Profile-owned screen reuses existing listing/edit/removal/outbox and wish
 * controls. It does not create a second repository, proposal path, or write flow. */
enum class MarketProfileDestination { CREATE, ITEMS, WISHES }
@Composable fun MarketProfileCommerceScreen(session:AndroidMarketSession,entry:MarketProfileDestination,onBack:()->Unit){
    MarketProfileCommerceContent(session.service,session.service::stagePhoto,entry,onBack)
}
@Composable internal fun MarketProfileCommerceContent(service:MarketRepository,stagePhoto:(String,ByteArray)->Unit,
    entry:MarketProfileDestination,onBack:()->Unit){
    key(service,entry){
        when(entry){
            MarketProfileDestination.CREATE->ListingForm(service,null,stagePhoto){onBack()}
            MarketProfileDestination.ITEMS->MarketContent(service,stagePhoto,false,null,null,null,{},{_,_->true},onBack)
            MarketProfileDestination.WISHES->{
                val management=service as? MarketWishManagement
                if(management!=null)ManagedWishesScreen(management,onBack=onBack)
                else{
                    BackHandler(onBack=onBack)
                    Column(Modifier.padding(16.dp)){
                        Text("Desejos indisponíveis nesta conta.")
                        TextButton(onClick=onBack){Text("Voltar")}
                    }
                }
            }
        }
    }
}

@Composable internal fun ListingForm(service:MarketRepository, initial:MarketListing?, stage:(String,ByteArray)->Unit,
    videoStatusBinding:ListingFormVideoStatusBinding?=null,
    localVideoInspection:ListingFormLocalVideoInspectionBinding?=null,onClose:(refreshNeeded:Boolean)->Unit) {
    val scope=rememberCoroutineScope();val resolver=LocalContext.current.contentResolver
    val id=remember { initial?.id ?: uniqueID() };var name by remember { mutableStateOf(initial?.name ?: "") }
    var desc by remember { mutableStateOf(initial?.detailsText ?: "") };var location by remember { mutableStateOf(initial?.location ?: "") }
    var category by remember { mutableStateOf(initial?.category ?: "") };var condition by remember { mutableStateOf(initial?.condition ?: "used") }
    // This explicitly injected local-only form can NEVER enter the ordinary
    // photo-only Save, even if the binding is denied, revoked or has no preview.
    // Admission is sticky for this form instance. A replacement or withheld
    // binding never downgrades an inspection to the ordinary Save path.
    val inspectionAtEntry=remember { localVideoInspection?.takeIf{it.explicitLocalInspection} }
    // A late explicit request on an existing ordinary form is rejected for
    // admission, but permanently locks out any *new* ordinary Save. Capture
    // this monotonic non-observable guard even in previously created callbacks.
    // It cannot undo an ordinary submission that already started.
    val inspectionLatch=remember { AtomicBoolean(inspectionAtEntry!=null) }
    if(localVideoInspection?.explicitLocalInspection==true)inspectionLatch.set(true)
    val localInspection=inspectionLatch.get()
    val localBinding=remember { inspectionAtEntry?.claim(service,initial,id) }
    DisposableEffect(inspectionAtEntry,localVideoInspection,service,initial){
        if(localVideoInspection!==inspectionAtEntry)localVideoInspection?.retire()
        onDispose{inspectionAtEntry?.retire()}
    }
    val stockPolicy=remember(initial){listingStockPolicy(initial)}
    var stock by remember {mutableStateOf(stockPolicy.initial.toString())};var price by remember {mutableStateOf(initial?.let{ "${it.priceCents/100},${(it.priceCents%100).toString().padStart(2,'0')}" } ?: "")}
    var down by remember {mutableStateOf((initial?.marginDown ?:10).toString())};var up by remember {mutableStateOf((initial?.marginUp ?:15).toString())}
    var photos by remember { mutableStateOf(initial?.photos ?: emptyList()) };var consent by remember {mutableStateOf(false)}
    var busy by remember {mutableStateOf(false)};var locked by remember {mutableStateOf(false)};var finished by remember {mutableStateOf(false)};var message by remember {mutableStateOf("")}
    var review by remember {mutableStateOf<Pair<MarketListing,String>?>(null)}
    // This baseline represents unsaved form data only. Once a submission has been
    // attempted, the existing durable receipt/retry path owns its outcome.
    val originalFields=remember { listOf(name,desc,location,category,condition,stock,price,down,up) }
    val originalPhotos=remember { photos.map{it.id} }
    var discardOpen by remember { mutableStateOf(false) }
    fun requestClose() {
        if(busy)return
        val changed=listOf(name,desc,location,category,condition,stock,price,down,up)!=originalFields ||
            photos.map{it.id}!=originalPhotos || consent || localInspection
        // A locked send may already have a nonterminal local receipt. Refresh,
        // not resend or report success, before showing the parent again.
        if(finished || locked || !changed)onClose(finished || locked)
        else discardOpen=true
    }
    BackHandler { requestClose() }
    if(discardOpen) AlertDialog(
        onDismissRequest={discardOpen=false},title={Text("Descartar alterações?")},
        text={Text(if(localInspection)"A inspeção será encerrada. O anúncio não será enviado." else "Os dados que você ainda não salvou serão perdidos.")},
        confirmButton={TextButton(onClick={discardOpen=false;inspectionAtEntry?.retire();onClose(false)}){Text("Descartar")}},
        dismissButton={TextButton(onClick={discardOpen=false}){Text("Continuar editando")}}
    )
    var selected by remember {mutableStateOf(emptyMap<String,AndroidDraftPhoto>())}
    val choose=rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri:Uri? -> if(!inspectionLatch.get() && uri!=null && photos.size<10){
        busy=true;scope.launch {try {val prepared=withContext(Dispatchers.IO){prepareDraftPhoto(resolver,uri)}
            currentCoroutineContext().ensureActive()
            val photo=MarketPhoto(uniqueID(),jpegBytes=prepared.length);selected=selected+(photo.id to prepared);photos=photos+photo}
            catch(e:CancellationException){throw e} catch(e:Exception){message=e.message ?: "Falha na foto."} finally{busy=false}}
    }}
    var previews by remember(service,initial?.id){mutableStateOf(emptyMap<String,String>())}
    LaunchedEffect(service,initial?.id,localInspection) { if(!localInspection && initial!=null && service is MarketPreviewSource)try {
        val values=service.previews(initial.id);currentCoroutineContext().ensureActive();previews=values.filterKeys { key-> initial.photos.any{it.id==key && it.existing} }
    }catch(e:CancellationException){throw e}catch(e:Exception){message="Não foi possível carregar as prévias."} }
    val editable=!busy && !locked && !finished
    // Synthetic opt-in only. Ordinary callers pass no binding. This metadata read
    // is independent of all photo/draft/price/save/back state and never dirties it.
    val admittedVideo=if(localInspection)null else videoStatusBinding?.takeIf{it.admits(service,initial)}
    var videoState by remember(videoStatusBinding,service,initial){mutableStateOf(
        admittedVideo?.controller?.state ?: ListingVideoOwnerStatus.State.DISABLED)}
    DisposableEffect(admittedVideo){
        onDispose{admittedVideo?.retire()}
    }
    LaunchedEffect(admittedVideo,service,initial) {
        val binding=admittedVideo ?:return@LaunchedEffect
        snapshotFlow{binding.observesCurrent(service,initial)}.collect{current->
            if(!current){binding.retire();videoState=ListingVideoOwnerStatus.State.RETIRED}
        }
    }
    fun checkVideo(){
        val binding=admittedVideo ?:return
        if(inspectionLatch.get() || !editable || videoState==ListingVideoOwnerStatus.State.CHECKING || !binding.admits(service,initial))return
        videoState=ListingVideoOwnerStatus.State.CHECKING
        // Reanchor only this callback to the regular Main dispatcher; a test or
        // caller's Unconfined context cannot publish from a transport worker.
        scope.launch(Dispatchers.Main){
            try{binding.controller.check()}
            finally{
                if(binding.admits(service,initial))videoState=binding.controller.state
                else{binding.retire();videoState=ListingVideoOwnerStatus.State.RETIRED}
            }
        }
    }
    suspend fun save(d:MarketListing) {
        check(!inspectionLatch.get()) { "A inspeção local não publica anúncios." }
        // No photo bytes are staged before explicit submission. A changed selection requires review.
        if(!locked) withContext(Dispatchers.IO) {
            d.photos.filterNot{it.existing}.forEach { photo ->
                val source=selected.getValue(photo.id)
                val bytes=loadJPEG(resolver,source.uri)
                require(bytes.size==photo.jpegBytes && source.sha.contentEquals(MessageDigest.getInstance("SHA-256").digest(bytes))) {
                    "A foto mudou. Remova e selecione a imagem novamente."
                }
                currentCoroutineContext().ensureActive()
                stage(photo.id,bytes)
            }
        }
        locked=true
        message=service.save(d).receiptText()
        finished=true
    }
    fun execute(job:suspend ()->Unit){ if(busy)return;busy=true;scope.launch { try{job()}catch(e:CancellationException){throw e}catch(e:Exception){message=e.message ?: "Falha na publicação."}finally{busy=false} } }
    if(!localInspection) review?.let { (draft,reason)->AlertDialog(onDismissRequest={review=null},title={Text("Conferir preço")},text={Text(reason)},confirmButton={TextButton(onClick={review=null;execute {save(draft)}}){Text("Confirmo o valor")}},dismissButton={TextButton(onClick={review=null}){Text("Revisar")}}) }
    val formContent:@Composable ()->Unit = {
    LazyColumn(contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
        item {Text(if(initial==null)"Criar anúncio" else "Editar anúncio",style=MaterialTheme.typography.headlineSmall)}
        item {Field("Nome",name,editable){name=it};Field("Descrição",desc,editable){desc=it};Field("Localização",location,editable){location=it}}
        item {Options("Categoria",category,MarketRules.categories,editable){category=it};Options("Condição",condition,MarketRules.conditions,editable){condition=it}}
        item {Field("Valor por unidade (R$)",price,editable,KeyboardType.Decimal){price=it};ListingStockQuantityField(stock,stockPolicy,editable){stock=it}}
        item {Field("Margem abaixo (%)",down,editable,KeyboardType.Number){down=it};Field("Margem acima (%)",up,editable,KeyboardType.Number){up=it}}
        item {
            Text("Fotos: ${photos.size}/10")
            photos.forEachIndexed { index,p ->
                key(p.id) {
                    Column(verticalArrangement=Arrangement.spacedBy(2.dp)){
                        Row {
                            val url=previews[p.id];if(p.existing && url!=null && initial!=null) MarketRemoteThumbnail(url,initial.id)
                            else if(p.existing) Text("Prévia indisponível")
                            selected[p.id]?.let { Image(it.thumbnail.asImageBitmap(),"Prévia da foto "+(index+1),Modifier.size(56.dp),contentScale=ContentScale.Crop) }
                            Text(if(index==0 && initial==null) "Foto 1 · Capa" else "Foto "+(index+1))
                        }
                        Row {
                            if(initial==null && index>0) TextButton(enabled=editable,onClick={photos=makeDraftCover(photos,p.id,false)}){Text("Usar como capa")}
                            TextButton(enabled=editable,onClick={photos=photos.filterNot{it.id==p.id};selected=selected-p.id}){Text("Remover")}
                        }
                    }
                }
            }
            TextButton(enabled=!localInspection && editable && photos.size<10,onClick={if(!inspectionLatch.get())choose.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))}){Text("Escolher foto")}
            Row {Checkbox(consent,{consent=it},enabled=editable);Text("Autorizo a análise do anúncio por IA")} }
        if(admittedVideo!=null) item { ListingFormVideoStatus(videoState,editable,::checkVideo) }
        item { if(message.isNotBlank())Text(message)
            if(!finished && !localInspection) Button(enabled=!busy && stockPolicy.quantity(stock)!=null,onClick={execute {
                check(!inspectionLatch.get())
                val quantity=stockPolicy.quantity(stock) ?:error("Confira a quantidade em estoque.")
                val draft=MarketListing(id,name,desc,category,condition,location,MarketRules.cents(price) ?: -1,quantity,photos,consent,down.toIntOrNull() ?: -1,up.toIntOrNull() ?: -1,initial!=null,initial?.editContext)
                draft.validate();val warning=if(locked)null else service.price(draft).warning;if(warning!=null)review=draft to warning else save(draft)
            }}){Text(if(locked)"Tentar novamente" else "Enviar para análise")}
            TextButton(enabled=!busy,onClick={requestClose()}){Text(if(finished)"Concluir" else "Voltar")}
        }
    }
    }
    if(localInspection) Column {
        // Keep the owner scope mounted outside the virtualized list.
        ListingFormLocalVideoInspection(localBinding,editable)
        formContent()
    } else formContent()
}
@Composable private fun Field(label:String,value:String,enabled:Boolean,type:KeyboardType=KeyboardType.Text,set:(String)->Unit) {
    OutlinedTextField(value,set,label={Text(label)},enabled=enabled,keyboardOptions=KeyboardOptions(keyboardType=type),modifier=Modifier.fillMaxWidth())
}
@Composable private fun Options(label:String,value:String,values:List<String>,enabled:Boolean,set:(String)->Unit) {
    var open by remember { mutableStateOf(false) }
    Box {TextButton(enabled=enabled,onClick={open=true}){Text(label+": "+value.ifBlank{"Selecionar"})}
        DropdownMenu(expanded=open,onDismissRequest={open=false}) { values.forEach{v-> DropdownMenuItem(text={Text(v)},onClick={set(v);open=false})} }
    }
}
private fun money(cents:Long)= "R$ "+(cents/100)+","+(cents%100).toString().padStart(2,'0')
@Composable private fun OfferForm(service:MarketRepository,target:String,expectedSeller:String?,stagePhoto:(String,ByteArray)->Unit,
    lifecycle:(MarketOfferLifecycle)->Boolean,close:(Boolean)->Boolean) {
    val scope=rememberCoroutineScope();val source=service as? MarketProposals
    var context by remember(service,target){mutableStateOf<MarketProposalContext?>(null)}
    var amounts by remember(service,target){mutableStateOf(mapOf<String,Int>())};var cash by remember(service,target){mutableStateOf("")}
    var busy by remember(service,target){mutableStateOf(false)};var message by remember(service,target){mutableStateOf("")};var loaded by remember(service,target){mutableStateOf(0)}
    var seller by remember(service,target,expectedSeller){mutableStateOf(expectedSeller)}
    var creating by remember(service,target){mutableStateOf(false)}
    val attempt=remember(service,target,amounts,cash){uniqueID()}
    LaunchedEffect(service,target,expectedSeller,loaded) {
        context=null;busy=true
        try {context=(source ?: error("Entre na sua conta para fazer uma proposta.")).reviewedTarget(target,seller);seller=context?.target?.seller;message=""}
        catch(e:CancellationException){throw e}catch(e:Exception){message=e.message ?: "Não foi possível conferir o anúncio."}finally{busy=false}
    }
    if(creating) {ListingForm(service,null,stagePhoto){creating=false;loaded++};return}
    val reviewed=context;val lines=amounts.map{MarketOfferLine(it.key,it.value)}
    val cents=if(cash.isBlank())0 else MarketRules.cents(cash) ?: -1
    val summary=reviewed?.assess(lines,cents)
    var confirm by remember(reviewed,attempt){mutableStateOf(false)}
    var receipt by remember(service,target){mutableStateOf<String?>(null)}
    fun closeOffer(sent:Boolean){if(!close(sent))message="Não foi possível descartar o lembrete. Tente novamente."}
    BackHandler { if(!busy) closeOffer(receipt!=null) }
    if(receipt!=null) {
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text("Proposta enviada",style=MaterialTheme.typography.headlineSmall)
            Text("Aguardando resposta da outra pessoa.")
            Text("Comprovante: "+receipt)
            Button(onClick={closeOffer(true)}){Text("Ver propostas")}
        }
        return
    }
    if(confirm && reviewed!=null && source!=null && summary?.enabled==true) {
        AlertDialog(onDismissRequest={if(!busy)confirm=false},title={Text("Revisar proposta")},text={Column{
            Text(reviewed.target.name)
            lines.forEach{line->Text(line.quantity.toString()+" × "+reviewed.inventory.single{it.id==line.id}.name)}
            if(cents>0)Text("Dinheiro: "+money(cents.toLong()))
            Text("Total: "+money(summary.totalCents))
            Text("O valor é combinado entre as duas pessoas. Não há pagamento no aplicativo.")
        }},dismissButton={TextButton(enabled=!busy,onClick={confirm=false}){Text("Revisar itens")}},
        confirmButton={Button(enabled=!busy,onClick={
            if(!busy) {busy=true;confirm=false;scope.launch{
                try {
                    check(lifecycle(MarketOfferLifecycle.DISPATCHED)){"Não foi possível preparar o estado do lembrete. Tente novamente."}
                    receipt=MarketRules.uuid(source.confirmProposal(reviewed,MarketOffer(attempt,target,lines,cents)))
                    lifecycle(MarketOfferLifecycle.CONFIRMED)
                }
                catch(e:CancellationException){throw e}catch(e:Exception){message=e.message ?: "Não foi possível confirmar a proposta."}
                finally{busy=false}
            }}
        }){Text("Confirmar proposta")}})
    }
    LazyColumn(contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
        item {Text("Fazer proposta",style=MaterialTheme.typography.headlineSmall)
            if(reviewed!=null){Text(reviewed.target.name);Text(money(reviewed.target.priceCents.toLong()));Text("Faixa: "+money(reviewed.target.minCents)+" a "+money(reviewed.target.maxCents))
                if(!reviewed.inventoryAvailable)Text("Não foi possível carregar o estoque. Uma oferta só em dinheiro ainda é possível.")}
        }
        reviewed?.inventory?.forEach{itemRow->item(key=itemRow.id){val n=amounts[itemRow.id]?:0
            Column{Text(itemRow.name+" · "+money(itemRow.unitCents.toLong())+" por unidade");Row{
                Text("Quantidade: "+n+" / "+itemRow.available)
                TextButton(enabled=!busy && n>0,onClick={amounts=if(n==1)amounts-itemRow.id else amounts+(itemRow.id to n-1)}){Text("−")}
                TextButton(enabled=!busy && n<itemRow.available && (n>0 || amounts.size<3),onClick={amounts=amounts+(itemRow.id to n+1)}){Text("+")}
            }}
        }}
        item{ if(reviewed!=null){
            TextButton(enabled=!busy,onClick={creating=true}){Text("Cadastrar um item para oferecer")}
            Field("Dinheiro (R$)",cash,!busy,KeyboardType.Decimal){cash=it}
            Text("O Hypou não processa pagamentos. Este valor fica registrado como combinado.")
            summary?.let{Text("Total: "+money(it.totalCents)+" · "+it.notice)}
            if(amounts.isNotEmpty())TextButton(enabled=!busy,onClick={amounts=emptyMap()}){Text("Limpar itens selecionados")}
        };if(message.isNotBlank())Text(message)
        Button(enabled=!busy && source!=null && reviewed!=null && summary?.enabled==true,onClick={confirm=true}){Text("Enviar proposta")};TextButton(enabled=!busy,onClick={loaded++}){Text("Recarregar anúncio")};TextButton(enabled=!busy,onClick={closeOffer(false)}){Text("Voltar")}
        }
    }
}
private class AndroidDraftPhoto(val uri:Uri,val length:Int,val sha:ByteArray,val thumbnail:Bitmap)
private suspend fun prepareDraftPhoto(resolver:ContentResolver,uri:Uri):AndroidDraftPhoto {
    val jpeg=loadJPEG(resolver,uri)
    require(jpeg.size in 1..(10*1024*1024)){"Imagem maior que 10 MB."}
    val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true}
    BitmapFactory.decodeByteArray(jpeg,0,jpeg.size,bounds)
    var sample=1;while(maxOf(bounds.outWidth,bounds.outHeight)/sample>192)sample*=2
    val thumb=BitmapFactory.decodeByteArray(jpeg,0,jpeg.size,BitmapFactory.Options().apply{inSampleSize=sample}) ?: error("Prévia indisponível.")
    return AndroidDraftPhoto(uri,jpeg.size,MessageDigest.getInstance("SHA-256").digest(jpeg),thumb)
}
private suspend fun loadJPEG(resolver:ContentResolver,uri:Uri):ByteArray {
    require(uri.scheme=="content"){"Fonte da foto inválida."}
    val bytes=resolver.openInputStream(uri)?.use { input ->
        val out=ByteArrayOutputStream();val buf=ByteArray(65536);while(true){currentCoroutineContext().ensureActive();val n=input.read(buf);if(n<0)break;require(out.size()+n<=15*1024*1024){"Imagem muito grande."};out.write(buf,0,n)};out.toByteArray()
    } ?: error("Não foi possível abrir a imagem.")
    val bounds=BitmapFactory.Options().apply { inJustDecodeBounds=true };BitmapFactory.decodeByteArray(bytes,0,bytes.size,bounds)
    require(bounds.outWidth in 1..32768 && bounds.outHeight in 1..32768 && bounds.outMimeType in listOf("image/jpeg","image/png","image/webp","image/heif","image/heic")){"Formato não permitido."}
    require(bounds.outMimeType in listOf("image/heif","image/heic") || bytes.size<=10*1024*1024){"Imagem maior que 10 MB."}
    var sample=1;while(maxOf(bounds.outWidth,bounds.outHeight)/sample>2048)sample*=2
    val bitmap=BitmapFactory.decodeByteArray(bytes,0,bytes.size,BitmapFactory.Options().apply{inSampleSize=sample}) ?: error("Foto inválida.")
    return try {
        val orientation=try {
            ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(ExifInterface.TAG_ORIENTATION,ExifInterface.ORIENTATION_NORMAL)
        }catch(_:java.io.IOException){ExifInterface.ORIENTATION_NORMAL}
        catch(_:IllegalArgumentException){ExifInterface.ORIENTATION_NORMAL}
        currentCoroutineContext().ensureActive()
        val matrix=Matrix().apply{setValues(exifTransform(orientation))}
        val upright=Bitmap.createBitmap(bitmap,0,0,bitmap.width,bitmap.height,matrix,true)
        try {
            currentCoroutineContext().ensureActive()
            ByteArrayOutputStream().use { out->check(upright.compress(Bitmap.CompressFormat.JPEG,82,out));out.toByteArray() }
        } finally { if(upright!==bitmap)upright.recycle() }
    } finally { bitmap.recycle() }
}

/** Short-lived owner-verified URL; do not forward it or persist it. No redirects or external image cache. */
@Composable private fun MarketRemoteThumbnail(url:String,itemId:String) {
    var bitmap by remember(url,itemId){mutableStateOf<Bitmap?>(null)}
    LaunchedEffect(url,itemId) {
        bitmap=null
        bitmap=withContext(Dispatchers.IO) {
            val remote=runCatching{java.net.URI(url)}.getOrNull() ?:return@withContext null
            // Marketplace.previews verifies origin, owner, item & signing response upstream.
            if(remote.scheme!="https" || remote.rawUserInfo!=null || remote.rawFragment!=null || remote.host.isNullOrBlank())return@withContext null
            val parts=remote.rawPath.orEmpty().removePrefix("/storage/v1/object/sign/item-images/").split('/')
            if(!remote.rawPath.orEmpty().startsWith("/storage/v1/object/sign/item-images/") || parts.size!=3 ||
                runCatching{MarketRules.uuid(parts[0])}.getOrNull()!=parts[0] || parts[1]!=itemId ||
                !Regex("[A-Za-z0-9_-]+\\.[A-Za-z0-9]+").matches(parts[2]) ||
                !Regex("token=[A-Za-z0-9._~%-]+").matches(remote.rawQuery.orEmpty()))return@withContext null
            val conn=remote.toURL().openConnection() as? javax.net.ssl.HttpsURLConnection ?:return@withContext null
            try {
                conn.connectTimeout=5000;conn.readTimeout=5000;conn.instanceFollowRedirects=false;conn.useCaches=false
                if(conn.responseCode!=200)return@withContext null
                val bytes=conn.inputStream.use{src->val out=ByteArrayOutputStream();val chunk=ByteArray(16384);while(true){currentCoroutineContext().ensureActive();val n=src.read(chunk);if(n<0)break;if(out.size()+n>10*1024*1024)return@withContext null;out.write(chunk,0,n)};out.toByteArray()}
                val b=BitmapFactory.Options().apply{inJustDecodeBounds=true};BitmapFactory.decodeByteArray(bytes,0,bytes.size,b)
                if(b.outWidth !in 1..32768 || b.outHeight !in 1..32768)return@withContext null
                var sample=1;while(maxOf(b.outWidth,b.outHeight)/sample>256)sample*=2
                BitmapFactory.decodeByteArray(bytes,0,bytes.size,BitmapFactory.Options().apply{inSampleSize=sample})
            }catch(e:java.io.IOException){null} finally {conn.disconnect()}
        }
    }
    bitmap?.let{Image(it.asImageBitmap(),"Foto existente",Modifier.size(52.dp))} ?: Text("Prévia indisponível")
}
