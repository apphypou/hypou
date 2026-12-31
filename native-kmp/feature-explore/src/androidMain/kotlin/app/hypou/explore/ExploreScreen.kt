package app.hypou.explore

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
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
    photo:@Composable (String)->Unit = { ExploreThumbnail(it) }, onGuestSeller:((ExploreAd)->Unit)?=null, onGuestOffer:((ExploreAd)->Unit)?=null, onOffer:((ExploreAd)->Unit)?=null,onSellerBlocked:((String)->Unit)?=null,
    onGuestAction:((ExploreGuestIntent,String,Boolean)->Unit)?=null) {
    // Every piece of transient UI (detail scroll, catalog, dialogs, search) belongs to this lease.
    key(controller) { ExploreSurfaceContent(controller,demo,photo,onGuestSeller,onGuestOffer,onOffer,onSellerBlocked,onGuestAction,null,null) }
}

/** Signed-in host root slot only; existing ExploreScreen and guest/demo paths
 * keep their original public signature and never receive a notice.
 */
@Composable fun ExploreScreenWithRootNotice(controller:ExploreController,
    onOffer:((ExploreAd)->Unit)?=null,onSellerBlocked:((String)->Unit)?=null,
    rootNotice:@Composable (()->Boolean)->Unit) {
    key(controller) { ExploreSurfaceContent(controller,false,{ExploreThumbnail(it)},null,null,onOffer,onSellerBlocked,null,rootNotice,null) }
}

/** Additional Android host entry; the original root function remains unchanged
 * for callers without the transient Profile return route. */
@Composable fun ExploreScreenWithRootNotice(controller:ExploreController,
    onOffer:((ExploreAd)->Unit)?=null,onSellerBlocked:((String)->Unit)?=null,
    onProfileSavedBack:(()->Unit)?,rootNotice:@Composable (()->Boolean)->Unit) {
    key(controller) { ExploreSurfaceContent(controller,false,{ExploreThumbnail(it)},null,null,onOffer,onSellerBlocked,null,rootNotice,onProfileSavedBack) }
}

/** Direct app callback identities for instrumentation, before Compose's mutable
 * click-semantics node can retarget them. Only the internal test entry supplies
 * an observer; shipped entry points use the same surface with no observer. */
internal class ExploreSearchActionSnapshot(val mode:(()->Unit)?,val toggle:()->Unit,val submit:(()->Unit)?)

@Composable internal fun ExploreScreenWithSearchActionObserver(controller:ExploreController,
    observe:(ExploreSearchActionSnapshot)->Unit) {
    key(controller) { ExploreSurfaceContent(controller,true,{},null,null,null,null,null,null,null,observe) }
}

@Composable private fun ExploreSurfaceContent(controller:ExploreController, demo:Boolean,
    photo:@Composable (String)->Unit, onGuestSeller:((ExploreAd)->Unit)?, onGuestOffer:((ExploreAd)->Unit)?, onOffer:((ExploreAd)->Unit)?,onSellerBlocked:((String)->Unit)?,onGuestAction:((ExploreGuestIntent,String,Boolean)->Unit)?,
    rootNotice:(@Composable (()->Boolean)->Unit)?,onProfileSavedBack:(()->Unit)?,
    observeSearchActions:((ExploreSearchActionSnapshot)->Unit)?=null) {
    var saved by remember { mutableStateOf(controller.savedItems.state) }
    var catalogOpen by remember { mutableStateOf(false) }
    var returnToCatalog by remember { mutableStateOf<String?>(null) }
    var savedCatalogAnchor by remember { mutableStateOf<String?>(null) }
    var matches by remember { mutableStateOf(controller.wishMatches.state) }
    var matchesOpen by remember { mutableStateOf(false) }
    // A submitted nonblank search has a results list, not a discovery deck.
    // Keep the ordinary Explore view preference separately; clearing a search restores it.
    var ordinaryList by remember { mutableStateOf(false) }
    var searchMounted by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    // The same criterion may return after another query; likewise a panel may
    // close and reopen without changing its criterion. Old UI actions belong
    // to the exact criterion object and this distinct panel generation.
    var searchVersion by remember { mutableStateOf(Any()) }
    val focusManager=LocalFocusManager.current
    var state by remember(controller){mutableStateOf(controller.state)}
    val useList=ordinaryList || state.criteria.term.isNotBlank()
    val context=LocalContext.current
    val prefs=remember(context) { context.getSharedPreferences("hypou.explore.categories-price.v1",0) }
    DisposableEffect(controller) {
        searchMounted=true
        if (!demo && controller.state.feedPhase==ExplorePhase.IDLE) {
            runCatching { controller.restorePreferences(prefs.getStringSet("categories",emptySet()).orEmpty().toList(),
                prefs.getString("minimum","").orEmpty(),prefs.getString("maximum","").orEmpty(),"","recent") }
        }
        controller.savedItems.attach {
            saved=it
            if (!it.enabled) { catalogOpen=false; returnToCatalog=null; savedCatalogAnchor=null }
        }
        controller.wishMatches.attach {matches=it;if(!it.enabled)matchesOpen=false}
        controller.attach { state=it }
        controller.start()
        controller.savedItems.refresh()
        onDispose {
            searchMounted=false
            controller.cancelFeedOffer()
            controller.wishMatches.detach()
            controller.savedItems.detach()
            controller.savedItems.closeCatalog()
            controller.detach()
        }
    }
    LaunchedEffect(state.criteria, demo, state.feedPhase==ExplorePhase.IDLE) {
        if(!demo && state.feedPhase!=ExplorePhase.IDLE) {
            val q=state.criteria
            prefs.edit().putStringSet("categories",q.categories).putString("minimum",ExploreRules.formatCents(q.min))
                .putString("maximum",if(q.max<0) "" else ExploreRules.formatCents(q.max)).apply()
        }
    }
    // A different applied query owns a different scroll position. Detail/Back
    // retain the same query and its measured list anchor.
    val feed = key(state.criteria){rememberLazyListState()}
    val detail = rememberScrollState()
    // A reorder during detail or seller navigation invalidates a saved numeric index.
    LaunchedEffect(controller,state.surface,useList) {
        if (useList && state.surface==ExploreSurface.FEED) {
            val target=controller.restoreViewport()
            if(target!=null) feed.scrollToItem(target.index,target.offset)
        }
    }
    var input by remember(controller){mutableStateOf(state.criteria.term)}
    var showFilters by remember(state.surface,state.accessDenied) { mutableStateOf(false) }
    var loginPrompt by remember(controller,state.surface,state.active?.id,state.accessDenied) { mutableStateOf<String?>(null) }
    var guestPrompt by remember(controller,state.surface,state.active?.id,state.criteria,state.accessDenied) {
        mutableStateOf<Pair<ExploreGuestIntent,ExploreGuestTicket>?>(null)
    }
    fun chooseGuest(id:String,intent:ExploreGuestIntent,fallback:()->Unit) {
        if(onGuestAction==null)fallback()
        else controller.guestTicket(id)?.let {guestPrompt=intent to it}
    }
    fun continueGuest(create:Boolean) {
        val choice=guestPrompt ?: return
        guestPrompt=null
        if(controller.acceptsGuest(choice.second))onGuestAction?.invoke(choice.first,choice.second.itemId,create)
    }
    LaunchedEffect(state,guestPrompt) {
        if(guestPrompt?.second?.let(controller::acceptsGuest)==false)guestPrompt=null
    }
    fun searchCurrent(expected:ExploreCriteria,version:Any,allowDeniedClose:Boolean=false):Boolean {
        val live=controller.state
        return searchMounted && searchVersion===version &&
            state.surface==ExploreSurface.FEED && live.surface==ExploreSurface.FEED &&
            (allowDeniedClose || !state.accessDenied && !live.accessDenied) &&
            state.criteria===expected && live.criteria===expected &&
            !catalogOpen && !matchesOpen && !showFilters && loginPrompt==null && guestPrompt==null
    }
    fun submitSearch(expected:ExploreCriteria,version:Any) {
        if(!showSearch || !searchCurrent(expected,version))return
        controller.search(input)
        input=controller.state.criteria.term
        focusManager.clearFocus()
    }
    fun clearSearch(expected:ExploreCriteria,version:Any) {
        if(expected.term.isBlank() || !searchCurrent(expected,version))return
        controller.search("")
        input=""
        focusManager.clearFocus()
    }
    val view=LocalView.current
    var focused by remember(view){mutableStateOf(view.hasWindowFocus())}
    DisposableEffect(view) {
        val listener=android.view.ViewTreeObserver.OnWindowFocusChangeListener{focused=it;if(!it)controller.cancelFeedOffer()}
        view.viewTreeObserver.addOnWindowFocusChangeListener(listener)
        onDispose {if(view.viewTreeObserver.isAlive)view.viewTreeObserver.removeOnWindowFocusChangeListener(listener)}
    }
    // The same owner controller survives tab changes. A previously confirmed zero or old count must
    // not suppress new matches after the user returns from another tab. One fresh read per mount;
    // retain the existing in-flight request and never refresh on recomposition or inside the sheet.
    var refreshMatchesOnMount by remember { mutableStateOf(true) }
    LaunchedEffect(matches.enabled,state.accessDenied,state.feedPhase==ExplorePhase.READY) {
        if(matches.enabled && !state.accessDenied && state.feedPhase==ExplorePhase.READY &&
            (refreshMatchesOnMount || matches.phase==ExplorePhase.IDLE)) {
            refreshMatchesOnMount=false
            if(matches.phase!=ExplorePhase.LOADING) controller.wishMatches.open()
        }
    }
    LaunchedEffect(state.surface,state.active?.id,state.accessDenied) {
        if(state.surface!=ExploreSurface.FEED || state.accessDenied) {
            matchesOpen=false
            if(catalogOpen) {catalogOpen=false;controller.savedItems.closeCatalog()}
            if(state.accessDenied || state.surface==ExploreSurface.DETAIL && returnToCatalog!=state.active?.id){
                returnToCatalog=null;savedCatalogAnchor=null
            }
        }
        if (returnToCatalog!=null && state.surface==ExploreSurface.FEED) {
            savedCatalogAnchor=returnToCatalog;returnToCatalog=null
            if (saved.enabled && !state.accessDenied) { controller.savedItems.openCatalog(); catalogOpen=true }
        }
    }
    val visibleId=if(state.surface==ExploreSurface.FEED)
        state.rows.getOrNull(if(useList)feed.firstVisibleItemIndex else 0)?.id else state.active?.id
    LaunchedEffect(controller,visibleId,focused){
        if(focused && visibleId!=null) while(true){if(view.isShown)controller.revalidateVisible(visibleId);delay(30_000L)}
    }
    // Renderer-local eligibility: do not guess from the host tab alone.
    // Check latest controller state as well as Compose state after a suspended tap.
    fun noticeRoot():Boolean {
        val live=controller.state
        return !demo && onGuestAction==null &&
            state.surface==ExploreSurface.FEED && live.surface==ExploreSurface.FEED &&
            !state.accessDenied && !live.accessDenied &&
            state.criteria.term.isBlank() && live.criteria.term.isBlank() &&
            state.feedPhase==ExplorePhase.READY && live.feedPhase==ExplorePhase.READY &&
            state.offerPhase!=ExplorePhase.LOADING && live.offerPhase!=ExplorePhase.LOADING &&
            !catalogOpen && !matchesOpen && !showSearch && !showFilters &&
            loginPrompt==null && guestPrompt==null && focused && view.hasWindowFocus()
    }
    fun leaveCurrentSurface(){
        // A seller page still returns to the existing detail. Only the detail
        // entered from Profile's explicit saved-item tap returns to Profile.
        if(controller.state.surface==ExploreSurface.DETAIL && onProfileSavedBack!=null)onProfileSavedBack()
        else controller.back()
    }
    BackHandler(enabled=state.surface != ExploreSurface.FEED) { leaveCurrentSurface() }
    Column(Modifier.fillMaxSize().padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
        when(state.surface) {
            ExploreSurface.FEED -> {
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,
                    verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
                    Text("Explorar",Modifier.weight(1f),style=MaterialTheme.typography.headlineLarge)
                    if (saved.enabled && !state.accessDenied)
                        TextButton(modifier=Modifier.testTag("explore.saved.open"),onClick={
                            controller.cancelFeedOffer();savedCatalogAnchor=null;controller.savedItems.openCatalog(); catalogOpen=true
                        }) { Text("Itens salvos") }
                }
                val matchAction=ExploreMatchesAction.from(matches)
                if(!state.accessDenied && matchAction!=null)
                    TextButton(onClick={
                        controller.cancelFeedOffer();matchesOpen=true
                        if(matches.phase==ExplorePhase.FAILED)controller.wishMatches.retry()
                        else if(matchAction.refreshOnOpen)controller.wishMatches.open()
                    },modifier=Modifier.testTag("explore.matches.open")) { Text(matchAction.title) }
                if(demo) Text("Dados de demonstração",style=MaterialTheme.typography.labelMedium)
                val applied=state.criteria
                val panelVersion=searchVersion
                val panelOpen=showSearch
                val modeAction:()->Unit={
                    if(searchCurrent(applied,panelVersion) && applied.term.isBlank()){
                        controller.cancelFeedOffer();ordinaryList=!ordinaryList
                    }
                }
                val toggleAction:()->Unit={
                    if(panelOpen && showSearch && searchCurrent(applied,panelVersion,allowDeniedClose=true)){
                        // Closing an unapplied draft cannot change the submitted query.
                        input=applied.term;showSearch=false;searchVersion=Any();focusManager.clearFocus()
                    }else if(!panelOpen && !showSearch && searchCurrent(applied,panelVersion)){
                        controller.cancelFeedOffer();input=applied.term;showSearch=true;searchVersion=Any()
                    }
                }
                val submitAction:()->Unit={submitSearch(applied,panelVersion)}
                if(observeSearchActions!=null) SideEffect {
                    observeSearchActions(ExploreSearchActionSnapshot(
                        modeAction.takeIf{applied.term.isBlank()},toggleAction,submitAction.takeIf{panelOpen}))
                }
                Row(horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                    if(applied.term.isBlank())TextButton(enabled=!state.accessDenied,onClick=modeAction,
                        modifier=Modifier.testTag("explore.viewMode")) {
                        Text(if(ordinaryList)"Ver cartão" else "Ver lista")
                    }
                    TextButton(enabled=!state.accessDenied || panelOpen,onClick=toggleAction) {Text(if(panelOpen)"Fechar busca" else "Busca")}
                    TextButton(onClick={controller.cancelFeedOffer();showFilters=true}){Text("Filtros")}
                }
                if(showSearch) OutlinedTextField(input,{input=it},enabled=!state.accessDenied,singleLine=true,
                    keyboardOptions=KeyboardOptions(imeAction=ImeAction.Search),
                    keyboardActions=KeyboardActions(onSearch={submitSearch(applied,panelVersion)}),
                    label={Text("Buscar anúncios")},modifier=Modifier.fillMaxWidth().testTag("explore.search"))
                if(showSearch) TextButton(enabled=!state.accessDenied,onClick=submitAction,
                    modifier=Modifier.testTag("explore.search.submit")){Text("Buscar")}
                if(applied.term.isNotBlank()){
                    Row(Modifier.fillMaxWidth(),verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
                        Text("Busca aplicada: "+applied.term,Modifier.weight(1f).testTag("explore.search.applied"),
                            style=MaterialTheme.typography.bodyMedium,maxLines=2,overflow=TextOverflow.Ellipsis)
                        TextButton(enabled=!state.accessDenied,onClick={clearSearch(applied,panelVersion)},
                            modifier=Modifier.testTag("explore.search.clear")){Text("Limpar busca")}
                    }
                }
                ExploreFeedStatus(state,onRetry={controller.retry()},onFilters={showFilters=true},
                    onClear={input="";controller.filters("",emptyList(),"","","","recent")},onRefresh={controller.refresh()})
                // The slot owns its inline rendering; the live predicate also
                // becomes false on local overlays/search/focus loss while in FEED.
                rootNotice?.invoke(::noticeRoot)
                if(!useList) {
                    val first=state.rows.firstOrNull()
                    if(first!=null) key(first.id){
                        ExploreDiscoveryDeck(ad=first, saved=saved, controller=controller,
                            canOffer=(onOffer!=null || onGuestOffer!=null || onGuestAction!=null) && state.offerPhase!=ExplorePhase.LOADING && state.feedPhase==ExplorePhase.READY,
                            offer={
                                controller.requestFeedOffer(first.id, {onOffer?.invoke(it)}, {
                                    chooseGuest(it.id,ExploreGuestIntent.OFFER){if(onGuestOffer!=null) onGuestOffer(it) else loginPrompt="Entre na sua conta para fazer uma proposta."}
                                })
                            },
                            saveGuest={chooseGuest(first.id,ExploreGuestIntent.SAVED){loginPrompt="Entre na sua conta para salvar este item."}},allowShare=!demo,shareState=state)
                    } else if(state.cursor!=null && state.feedPhase==ExplorePhase.READY) {
                        Button(onClick={controller.more()}){Text("Ver mais anúncios")}
                    }
                    if(state.offerPhase==ExplorePhase.FAILED)Text("Não foi possível verificar o anúncio. Tente novamente.")
                } else LazyColumn(modifier=Modifier.testTag("explore.feed"),state=feed,verticalArrangement=Arrangement.spacedBy(10.dp)) {
                    items(state.rows,key={it.id}) { item ->
                        ElevatedCard(Modifier.fillMaxWidth().testTag("explore.item."+item.id)) {
                            Column(Modifier.fillMaxWidth().testTag("explore.open."+item.id).clickable {
                                state.rows.getOrNull(feed.firstVisibleItemIndex)?.let { controller.anchor(it.id,feed.firstVisibleItemScrollOffset) }
                                controller.openListing(item.id)
                            }.padding(12.dp)) {
                                item.imageUrls.firstOrNull()?.let { photo(it) }
                                Text(item.name,style=MaterialTheme.typography.titleLarge)
                                Text(ExploreRules.formatCents(item.cents)); Text(listOf(item.category,item.location).filter { it.isNotBlank() }.joinToString(" · "))
                                item.compatibility?.let { Text(it.label,style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.primary) }
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.SpaceBetween) {
                                TextButton(onClick={controller.dismiss(item.id)}) { Text("Não tenho interesse") }
                                if(saved.enabled) SaveItemButton(item.id,saved,controller)
                                else if(onGuestAction!=null && controller.guestTicket(item.id)!=null)
                                    TextButton(onClick={chooseGuest(item.id,ExploreGuestIntent.SAVED){}}){Text("Salvar item")}
                            }
                            if(!demo)ExploreItemShareAction(controller,state,item.id,ExploreSurface.FEED)
                        }
                    }
                    if(state.cursor!=null && state.feedPhase==ExplorePhase.READY)
                        item { Button(onClick={controller.more()}){Text("Ver mais anúncios")} }
                }
            }
            ExploreSurface.DETAIL, ExploreSurface.SELLER -> {
                TextButton(modifier=Modifier.testTag("explore.back"),onClick={leaveCurrentSurface()}){Text("Voltar")}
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
                                item.compatibility?.let { Text(it.label,color=MaterialTheme.colorScheme.primary) }
                                if(saved.enabled) SaveItemButton(item.id,saved,controller)
                                else if(onGuestAction!=null && controller.guestTicket(item.id)!=null)
                                    TextButton(onClick={chooseGuest(item.id,ExploreGuestIntent.SAVED){}}){Text("Salvar item")}
                                if(!demo)ExploreItemShareAction(controller,state,item.id,ExploreSurface.DETAIL)
                                Button(modifier=Modifier.testTag("explore.seller.open"),onClick={controller.requestSeller(detail.value){ chooseGuest(it.id,ExploreGuestIntent.SELLER){if(onGuestSeller!=null) onGuestSeller(it) else loginPrompt="Entre na sua conta para ver o perfil do anunciante."} }}){Text("Ver perfil do anunciante")}
                                if(onOffer!=null || onGuestOffer!=null || onGuestAction!=null) Button(modifier=Modifier.testTag("explore.offer"),enabled=state.offerPhase!=ExplorePhase.LOADING,onClick={
                                    controller.requestOffer({onOffer?.invoke(it)},{chooseGuest(it.id,ExploreGuestIntent.OFFER){if(onGuestOffer!=null) onGuestOffer(it) else loginPrompt="Entre na sua conta para fazer uma proposta."}})
                                }) { Text(if(state.offerPhase==ExplorePhase.LOADING) "Verificando anúncio…" else "Fazer proposta") }
                                if(state.offerPhase==ExplorePhase.FAILED) Text("Não foi possível verificar o anúncio. Tente fazer a proposta novamente.")
                            }
                        }
                    } else state.seller?.let { seller ->
                      Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                        Text(seller.name,modifier=Modifier.testTag("explore.seller."+seller.id),style=MaterialTheme.typography.headlineLarge); Text(seller.location); Text(seller.bio)
                        if(!demo)ExploreSellerShareAction(controller,state,seller.id)
                        state.reputation?.let { r -> Text(r.label()); r.completed?.let { Text(if(it==1) "1 troca" else "$it trocas") } }
                        if(state.reputationPhase==ExplorePhase.FAILED) TextButton(onClick={controller.retryReputation()}) {Text("Tentar carregar resumo das avaliações")}
                        if(state.reputationPhase==ExplorePhase.LOADING) Text("Carregando resumo…")
                        if(controller.canManageSeller(seller.id)) key(seller.id) {
                            SellerSafetyActions(controller,seller,onSellerBlocked)
                        }
                        if(controller.supportsSellerCatalog(seller.id))key(seller.id){ SellerActiveCatalog(controller,seller.id) }
                      }
                    }
                }
            }
        }
    }
    if(catalogOpen && saved.enabled && !state.accessDenied && state.surface==ExploreSurface.FEED) {
        SavedCatalog(saved=saved, close={catalogOpen=false;savedCatalogAnchor=null;controller.savedItems.closeCatalog()},
            retry={controller.savedItems.openCatalog()}, open={id->
                controller.openSavedListing(id)
                if(controller.state.surface==ExploreSurface.DETAIL) {
                    catalogOpen=false;returnToCatalog=id;controller.savedItems.closeCatalog()
                }
            },toggle={controller.toggleSaved(it)},restoreID=savedCatalogAnchor)
    }
    if(matchesOpen && matches.enabled && !state.accessDenied && state.surface==ExploreSurface.FEED)
        WishMatchesCatalog(matches=matches,close={matchesOpen=false},more={controller.wishMatches.more()},refresh={controller.wishMatches.open()},
            retry={controller.wishMatches.retry()},open={id->
                if(controller.openWishMatch(id))matchesOpen=false
            })
    if(guestPrompt?.second?.let(controller::acceptsGuest)==true) AlertDialog(
        onDismissRequest={guestPrompt=null},title={Text("Entre no Hypou")},
        text={Text("Entre ou crie uma conta para continuar com este anúncio.")},
        dismissButton={TextButton(onClick={guestPrompt=null}){Text("Cancelar")}},
        confirmButton={Column {
            Button(onClick={continueGuest(false)},modifier=Modifier.testTag("explore.guest.login")){Text("Entrar")}
            TextButton(onClick={continueGuest(true)},modifier=Modifier.testTag("explore.guest.register")){Text("Criar conta")}
        }})
    if(loginPrompt!=null) AlertDialog(onDismissRequest={loginPrompt=null},text={Text(loginPrompt.orEmpty())},
        confirmButton={TextButton(onClick={loginPrompt=null}){Text("Entendi")}})
    if(showFilters) ExploreFilters(controller,state.criteria) {showFilters=false}
}

@Composable private fun ExploreFilters(controller:ExploreController,q:ExploreCriteria,close:()->Unit) {
    var selected by remember{mutableStateOf(q.categories)}
    var minimum by remember{mutableStateOf(if(q.min==0L) "" else ExploreRules.formatCents(q.min))}
    var maximum by remember{mutableStateOf(if(q.max<0) "" else ExploreRules.formatCents(q.max))}
    var condition by remember{mutableStateOf(q.condition)};var order by remember{mutableStateOf(q.order)}
    var attempted by remember{mutableStateOf(false)}
    var applyFailed by remember{mutableStateOf(false)}
    val validation=ExploreFilterValidation.from(minimum,maximum)
    AlertDialog(onDismissRequest=close,title={
        Column{
            Text("Filtros")
            if(attempted&&!validation.valid)Text("Confira a faixa de valores.",
                Modifier.testTag("explore.filter.error").semantics{liveRegion=LiveRegionMode.Polite},
                color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodyMedium)
            else if(applyFailed)Text("Não foi possível aplicar os filtros.",color=MaterialTheme.colorScheme.error,
                style=MaterialTheme.typography.bodyMedium)
        }
    },text={
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Text("Categorias",style=MaterialTheme.typography.titleSmall)
            ExploreRules.categories.forEach { label ->
                val checked=label in selected
                Row(Modifier.fillMaxWidth().heightIn(min=48.dp).testTag("explore.filter.category."+label)
                    .toggleable(checked,role=Role.Checkbox,onValueChange={value->selected=if(value)selected+label else selected-label}),
                    verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
                    Checkbox(checked,null);Spacer(Modifier.width(6.dp));Text(label)
                }
            }
            OutlinedTextField(minimum,{minimum=it;applyFailed=false},label={Text("Mínimo (R$)")},singleLine=true,
                modifier=Modifier.fillMaxWidth().testTag("explore.filter.minimum"),
                keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal,imeAction=ImeAction.Next),
                isError=attempted&&validation.minimumError!=null,
                supportingText={Text(if(attempted)validation.minimumError?:"Ex.: 1.250,50" else "Ex.: 1.250,50",
                    Modifier.testTag("explore.filter.minimum.support"))})
            OutlinedTextField(maximum,{maximum=it;applyFailed=false},label={Text("Máximo (sem limite)")},singleLine=true,
                modifier=Modifier.fillMaxWidth().testTag("explore.filter.maximum"),
                keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal,imeAction=ImeAction.Done),
                isError=attempted&&validation.maximumError!=null,
                supportingText={Text(if(attempted)validation.maximumError?:"Deixe em branco para não limitar." else "Deixe em branco para não limitar.",
                    Modifier.testTag("explore.filter.maximum.support"))})
            Text("Condição",style=MaterialTheme.typography.titleSmall)
            Column(Modifier.selectableGroup()){
                listOf("" to "Todas as condições","new" to "Novo","like_new" to "Seminovo","used" to "Usado","worn" to "Bem usado").forEach { (id,title) ->
                    Row(Modifier.fillMaxWidth().heightIn(min=48.dp).testTag("explore.filter.condition."+id.ifEmpty{"all"})
                        .selectable(condition==id,role=Role.RadioButton,onClick={condition=id}),
                        verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
                        RadioButton(condition==id,null);Spacer(Modifier.width(6.dp));Text(title)
                    }
                }
            }
            Text("Ordenar",style=MaterialTheme.typography.titleSmall)
            Column(Modifier.selectableGroup()){
                listOf("recent" to "Recentes","price_asc" to "Menor valor","price_desc" to "Maior valor").forEach { (id,title) ->
                    Row(Modifier.fillMaxWidth().heightIn(min=48.dp).testTag("explore.filter.order."+id)
                        .selectable(order==id,role=Role.RadioButton,onClick={order=id}),
                        verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
                        RadioButton(order==id,null);Spacer(Modifier.width(6.dp));Text(title)
                    }
                }
            }
        }
    },confirmButton={
        // Resolve the dialog's own focus/IME locals inside its composition.
        // Applying a draft must leave validation feedback visible, not obscured by the keypad.
        val focus=LocalFocusManager.current
        val keyboard=LocalSoftwareKeyboardController.current
        TextButton(onClick={
            focus.clearFocus()
            keyboard?.hide()
            attempted=true;applyFailed=false
            if(validation.valid){
                if(controller.filters(q.term,selected.toList(),minimum,maximum,condition,order))close()
                else applyFailed=true
            }
        }){Text("Aplicar")}
    },dismissButton={TextButton(onClick=close){Text("Cancelar")}})
}
