package app.hypou.explore

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

/** Never infer membership from a tap; the identity-scoped shared store owns receipts and retries. */
@Composable internal fun SaveItemButton(id:String,saved:ExploreSavedState,controller:ExploreController) {
    val known=saved.phase==ExplorePhase.READY
    TextButton(modifier=Modifier.testTag("explore.save.$id"),
        enabled=saved.enabled && saved.busyId==null && saved.phase!=ExplorePhase.LOADING,
        onClick={ controller.toggleSaved(id) }) {
        Text(when {
            saved.busyId==id -> "Aguarde…"
            !known && saved.phase==ExplorePhase.FAILED -> "Atualizar salvos"
            !known -> "Carregando…"
            id in saved.ids -> "Remover dos salvos"
            else -> "Salvar item"
        })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun SavedCatalog(saved:ExploreSavedState, close:()->Unit, retry:()->Unit,
                                     open:(String)->Unit, toggle:(String)->Unit, restoreID:String?=null) {
    ModalBottomSheet(onDismissRequest=close) {
        SavedCatalogContent(saved,close,retry,open,toggle,restoreID,"Fechar","explore.saved")
    }
}

/** Shared presentation only. Profile passes no mutation callback, and owns
 * its independent read and route lifetime; Explore's modal keeps its toggle. */
@Composable internal fun SavedCatalogContent(saved:ExploreSavedState,close:()->Unit,retry:()->Unit,
    open:(String)->Unit,toggle:((String)->Unit)?,restoreID:String?=null,closeLabel:String="Fechar",
    tagPrefix:String="explore.saved"){
    val list=rememberLazyListState()
    var restored by remember(restoreID){mutableStateOf(false)}
    LaunchedEffect(saved.phase,saved.catalogPhase,restoreID){
        if(!restored && restoreID!=null && saved.phase==ExplorePhase.READY && saved.catalogPhase==ExplorePhase.READY){
            // Reopen using fresh owner-scoped membership and the selected item's identity.
            // Never reuse the prior index when order changed or the saved item disappeared.
            val index=saved.catalog.indexOfFirst{it.id==restoreID}
            if(index>=0)list.scrollToItem(index)
            restored=true
        }
    }
    Column(Modifier.fillMaxWidth().padding(horizontal=16.dp).testTag("$tagPrefix.catalog"),
            verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Text("Itens salvos",Modifier.weight(1f),style=MaterialTheme.typography.headlineSmall)
                TextButton(onClick=close){Text(closeLabel)}
            }
            when {
                saved.phase==ExplorePhase.FAILED || saved.catalogPhase==ExplorePhase.FAILED -> {
                    Text(saved.message.ifBlank{"Não foi possível carregar os itens salvos."})
                    TextButton(onClick=retry){Text("Tentar novamente")}
                }
                saved.phase!=ExplorePhase.READY || saved.catalogPhase!=ExplorePhase.READY -> {
                    LinearProgressIndicator(Modifier.fillMaxWidth());Text("Carregando salvos…")
                }
                saved.catalog.isEmpty() -> Text("Nenhum anúncio ativo nos seus salvos.")
                else -> LazyColumn(Modifier.weight(1f,fill=false).testTag("$tagPrefix.list"),state=list,verticalArrangement=Arrangement.spacedBy(4.dp)) {
                    items(saved.catalog,key={it.id}) { ad ->
                        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                            Column(Modifier.weight(1f).clickable{open(ad.id)}.testTag("$tagPrefix.item."+ad.id).padding(8.dp)) {
                                Text(ad.name,style=MaterialTheme.typography.titleMedium)
                                Text(ExploreRules.formatCents(ad.cents),color=MaterialTheme.colorScheme.primary)
                            }
                            if(toggle!=null)TextButton(onClick={toggle(ad.id)},enabled=saved.busyId==null){Text("Remover")}
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
}
