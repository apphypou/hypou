package app.hypou.explore

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

/** All previews and counts come from the current owner's read-only RPC. A preview is not a listing. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun WishMatchesCatalog(matches:ExploreWishMatchesState,close:()->Unit,
                                           more:()->Unit,refresh:()->Unit,retry:()->Unit,open:(String)->Unit) {
    ModalBottomSheet(onDismissRequest=close) {
        Column(Modifier.fillMaxWidth().padding(horizontal=16.dp).testTag("explore.matches.catalog")) {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                Text("Matches realizados",Modifier.weight(1f),style=MaterialTheme.typography.headlineSmall)
                TextButton(onClick=close){Text("Fechar")}
            }
            if(matches.phase==ExplorePhase.READY && matches.total==null)
                TextButton(onClick=refresh,modifier=Modifier.testTag("explore.matches.refresh")){Text("Atualizar matches")}
            if(matches.knownEmpty)Text("Ainda não há itens que combinem com seus desejos.")
            LazyColumn(Modifier.weight(1f,fill=false)){
                items(matches.items,key={it.itemId}){item->
                    Row(Modifier.fillMaxWidth().clickable{open(item.itemId)}.testTag("explore.match."+item.itemId)
                        .padding(vertical=8.dp),verticalAlignment=Alignment.CenterVertically,
                        horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        item.thumbnail?.let { thumb->Box(Modifier.size(64.dp)){ExploreThumbnail(thumb)} }
                        Column(Modifier.weight(1f)){
                            Text(item.name,style=MaterialTheme.typography.titleMedium);Text(ExploreRules.formatCents(item.cents))
                            item.location?.takeIf{it.isNotBlank()}?.let{Text(it,style=MaterialTheme.typography.bodySmall)}
                        }
                    }
                }
                if(matches.phase==ExplorePhase.LOADING) item {LinearProgressIndicator(Modifier.fillMaxWidth());Text("Carregando…")}
                if(matches.phase==ExplorePhase.FAILED) item {
                    Text("Não foi possível atualizar os matches.")
                    TextButton(onClick=retry){Text("Tentar novamente")}
                }
                if(matches.hasMore) item {TextButton(onClick=more,modifier=Modifier.testTag("explore.matches.more")){Text("Ver mais")}}
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}
