package app.hypou.explore

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import kotlinx.coroutines.delay
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

/** No-arg variant intentionally shows fixtures and labels them. Release composition injects its own port. */
@Composable fun ExploreScreen() {
    val controller=remember { ExploreController(ExploreFixturePort()) }
    ExploreScreen(controller=controller,demo=true)
}

@Composable fun ExploreScreen(controller:ExploreController, demo:Boolean=false,
    photo:@Composable (String)->Unit = { ExploreThumbnail(it) }, onGuestSeller:((ExploreAd)->Unit)?=null, onGuestOffer:((ExploreAd)->Unit)?=null, onOffer:((ExploreAd)->Unit)?=null) {
    var state by remember(controller){mutableStateOf(controller.state)}
    val context=LocalContext.current
    val prefs=remember(context) { context.getSharedPreferences("hypou.explore.categories-price.v1",0) }
    DisposableEffect(controller) {
        if (!demo && controller.state.feedPhase==ExplorePhase.IDLE) {
            runCatching { controller.restorePreferences(prefs.getStringSet("categories",emptySet()).orEmpty().toList(),
                prefs.getString("minimum","").orEmpty(),prefs.getString("maximum","").orEmpty(),"","recent") }
        }
        controller.attach { state=it }; controller.start(); onDispose { controller.detach() }
    }
    LaunchedEffect(state.criteria, demo, state.feedPhase==ExplorePhase.IDLE) {
        if(!demo && state.feedPhase!=ExplorePhase.IDLE) {
            val q=state.criteria
            prefs.edit().putStringSet("categories",q.categories).putString("minimum",ExploreRules.formatCents(q.min))
                .putString("maximum",if(q.max<0) "" else ExploreRules.formatCents(q.max)).apply()
        }
    }
    val feed = rememberLazyListState()
    val detail = rememberScrollState()
    // A reorder during detail or seller navigation invalidates a saved numeric index.
    LaunchedEffect(controller,state.surface) {
        if (state.surface==ExploreSurface.FEED) {
            val target=controller.restoreViewport()
            if(target!=null) feed.scrollToItem(target.index,target.offset)
        }
    }
    var input by remember(controller){mutableStateOf(state.criteria.term)}
    var showFilters by remember { mutableStateOf(false) }
    var loginPrompt by remember(controller) { mutableStateOf<String?>(null) }
    val view=LocalView.current
    var focused by remember(view){mutableStateOf(view.hasWindowFocus())}
    DisposableEffect(view) {
        val listener=android.view.ViewTreeObserver.OnWindowFocusChangeListener{focused=it}
        view.viewTreeObserver.addOnWindowFocusChangeListener(listener)
        onDispose {if(view.viewTreeObserver.isAlive)view.viewTreeObserver.removeOnWindowFocusChangeListener(listener)}
    }
    val visibleId=if(state.surface==ExploreSurface.FEED) state.rows.getOrNull(feed.firstVisibleItemIndex)?.id else state.active?.id
    LaunchedEffect(controller,visibleId,focused){
        if(focused && visibleId!=null) while(true){if(view.isShown)controller.revalidateVisible(visibleId);delay(30_000L)}
    }
    BackHandler(enabled=state.surface != ExploreSurface.FEED) { controller.back() }
    Column(Modifier.fillMaxSize().padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
        when(state.surface) {
            ExploreSurface.FEED -> {
                Text("Explorar",style=MaterialTheme.typography.headlineLarge)
                if(demo) Text("Dados de demonstração",style=MaterialTheme.typography.labelMedium)
                OutlinedTextField(input,{input=it},singleLine=true,label={Text("Buscar anúncios")},modifier=Modifier.fillMaxWidth())
                Row { TextButton(onClick={controller.search(input)}){Text("Buscar")}
                    TextButton(onClick={showFilters=true}){Text("Filtros")}
                    TextButton(onClick={controller.refresh()}){Text("Atualizar")} }
                if(state.feedPhase==ExplorePhase.LOADING) LinearProgressIndicator(Modifier.fillMaxWidth())
                if(state.feedPhase==ExplorePhase.FAILED) {
                    Text(if(state.accessDenied) "Acesso não confirmado. Entre novamente ou tente atualizar." else if(state.rows.isEmpty()) "Não foi possível carregar os anúncios." else "Sem atualização. Mostrando os anúncios já carregados.")
                    TextButton(onClick={controller.retry()}){Text("Tentar novamente")}
                }
                if(state.rows.isEmpty() && state.feedPhase==ExplorePhase.READY) Text("Nenhum anúncio por aqui.")
                LazyColumn(modifier=Modifier.testTag("explore.feed"),state=feed,verticalArrangement=Arrangement.spacedBy(10.dp)) {
                    items(state.rows,key={it.id}) { item ->
                        ElevatedCard(Modifier.fillMaxWidth().testTag("explore.item."+item.id)) {
                            Column(Modifier.fillMaxWidth().testTag("explore.open."+item.id).clickable {
                                state.rows.getOrNull(feed.firstVisibleItemIndex)?.let { controller.anchor(it.id,feed.firstVisibleItemScrollOffset) }
                                controller.openListing(item.id)
                            }.padding(12.dp)) {
                                item.imageUrls.firstOrNull()?.let { photo(it) }
                                Text(item.name,style=MaterialTheme.typography.titleLarge)
                                Text(ExploreRules.formatCents(item.cents)); Text(item.category + " · " + item.location)
                            }
                            TextButton(onClick={controller.dismiss(item.id)}) { Text("Não tenho interesse") }
                        }
                    }
                    if(state.cursor!=null && state.feedPhase==ExplorePhase.READY)
                        item { Button(onClick={controller.more()}){Text("Ver mais anúncios")} }
                }
            }
            ExploreSurface.DETAIL, ExploreSurface.SELLER -> {
                TextButton(modifier=Modifier.testTag("explore.back"),onClick={controller.back()}){Text("Voltar")}
                when(state.surfacePhase) {
                    ExplorePhase.LOADING, ExplorePhase.IDLE -> CircularProgressIndicator()
                    ExplorePhase.MISSING -> Text(if(state.surface==ExploreSurface.DETAIL) "Anúncio indisponível." else "Perfil indisponível.")
                    ExplorePhase.FAILED -> { Text("Não foi possível carregar."); TextButton(onClick={controller.retry()}){Text("Tentar novamente")} }
                    ExplorePhase.READY -> if(state.surface==ExploreSurface.DETAIL) {
                        state.active?.let { item ->
                            LaunchedEffect(item.id,state.surface){ detail.scrollTo(state.detailScrollOffset) }
                            Column(Modifier.testTag("explore.detail."+item.id).verticalScroll(detail),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                                Text(item.name,style=MaterialTheme.typography.headlineLarge); item.imageUrls.forEach { photo(it) }
                                item.video?.let { ExploreVideoPreview(it,photo) }
                                Text(ExploreRules.formatCents(item.cents)); Text(item.category); Text(item.location); Text(item.description)
                                Button(modifier=Modifier.testTag("explore.seller.open"),onClick={controller.requestSeller(detail.value){ if(onGuestSeller!=null) onGuestSeller(it) else loginPrompt="Entre na sua conta para ver o perfil do anunciante." }}){Text("Ver perfil do anunciante")}
                                if(onOffer!=null || onGuestOffer!=null) Button(modifier=Modifier.testTag("explore.offer"),enabled=state.offerPhase!=ExplorePhase.LOADING,onClick={
                                    controller.requestOffer({onOffer?.invoke(it)},{if(onGuestOffer!=null) onGuestOffer(it) else loginPrompt="Entre na sua conta para fazer uma proposta."})
                                }) { Text(if(state.offerPhase==ExplorePhase.LOADING) "Verificando anúncio…" else "Fazer proposta") }
                                if(state.offerPhase==ExplorePhase.FAILED) Text("Não foi possível verificar o anúncio. Tente fazer a proposta novamente.")
                            }
                        }
                    } else state.seller?.let { seller ->
                        Text(seller.name,modifier=Modifier.testTag("explore.seller."+seller.id),style=MaterialTheme.typography.headlineLarge); Text(seller.location); Text(seller.bio)
                        state.reputation?.let { r -> Text(r.label()); r.completed?.let { Text(if(it==1) "1 troca" else "$it trocas") } }
                        if(state.reputationPhase==ExplorePhase.FAILED) TextButton(onClick={controller.retryReputation()}) {Text("Tentar carregar resumo das avaliações")}
                        if(state.reputationPhase==ExplorePhase.LOADING) Text("Carregando resumo…")
                    }
                }
            }
        }
    }
    if(loginPrompt!=null) AlertDialog(onDismissRequest={loginPrompt=null},text={Text(loginPrompt.orEmpty())},
        confirmButton={TextButton(onClick={loginPrompt=null}){Text("Entendi")}})
    if(showFilters) ExploreFilters(controller,state.criteria) {showFilters=false}
}

@Composable private fun ExploreFilters(controller:ExploreController,q:ExploreCriteria,close:()->Unit) {
    var selected by remember{mutableStateOf(q.categories)}
    var minimum by remember{mutableStateOf(if(q.min==0L) "" else ExploreRules.formatCents(q.min))}
    var maximum by remember{mutableStateOf(if(q.max<0) "" else ExploreRules.formatCents(q.max))}
    var condition by remember{mutableStateOf(q.condition)}; var order by remember{mutableStateOf(q.order)}
    var error by remember{mutableStateOf(false)}
    AlertDialog(onDismissRequest=close,title={Text("Filtros")},text={
        Column(Modifier.verticalScroll(rememberScrollState())) {
            ExploreRules.categories.forEach { label ->
                Row(Modifier.fillMaxWidth().clickable { selected=if(label in selected) selected-label else selected+label }) {
                    Checkbox(label in selected,null); Spacer(Modifier.width(6.dp)); Text(label)
                }
            }
            OutlinedTextField(minimum,{minimum=it},label={Text("Mínimo (R$)")},singleLine=true)
            OutlinedTextField(maximum,{maximum=it},label={Text("Máximo (sem limite)")},singleLine=true)
            listOf("" to "Todas as condições","new" to "Novo","like_new" to "Seminovo","used" to "Usado","worn" to "Bem usado").forEach { (id,title) ->
                Row(Modifier.fillMaxWidth().clickable{condition=id}.padding(5.dp)){RadioButton(condition==id,null);Text(title)}
            }
            listOf("recent" to "Recentes","price_asc" to "Menor valor","price_desc" to "Maior valor").forEach { (id,title) ->
                Row(Modifier.fillMaxWidth().clickable{order=id}.padding(5.dp)){RadioButton(order==id,null);Text(title)}
            }
            if(error) Text("Confira a faixa de valores.",color=MaterialTheme.colorScheme.error)
        }
    },confirmButton={TextButton(onClick={if(controller.filters(q.term,selected.toList(),minimum,maximum,condition,order)) close() else error=true}){Text("Aplicar")}},
    dismissButton={TextButton(onClick=close){Text("Cancelar")}})
}
