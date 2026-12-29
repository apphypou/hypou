package app.hypou.explore

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

/** No cached rows survive a route/session change; opening an entry always starts the normal fresh detail read. */
@Composable internal fun SellerActiveCatalog(controller:ExploreController,subject:String){
    var rows by remember{mutableStateOf(emptyList<ExploreSellerCatalogItem>())}
    var phase by remember{mutableStateOf(ExplorePhase.IDLE)}
    var next by remember{mutableStateOf<ExploreSellerCatalogCursor?>(null)}
    var requested by remember{mutableStateOf<ExploreSellerCatalogCursor?>(null)}
    var truncated by remember{mutableStateOf(false)}
    fun load(cursor:ExploreSellerCatalogCursor?){
        requested=cursor;phase=ExplorePhase.LOADING
        if(cursor==null){rows=emptyList();next=null;truncated=false}
        if(!controller.loadSellerCatalog(subject,cursor,{page->
            rows=rows+page.rows;next=page.next;truncated=page.truncated;phase=ExplorePhase.READY
        },{phase=ExplorePhase.FAILED}))phase=ExplorePhase.FAILED
    }
    LaunchedEffect(controller,subject){load(null)}
    Text("Anúncios ativos",style=MaterialTheme.typography.titleLarge)
    for(row in rows) key(row.id){
        OutlinedButton(onClick={controller.openSellerListing(subject,row.id)},
            modifier=Modifier.fillMaxWidth().testTag("explore.seller.listing."+row.id)) {
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)){
                Text(row.name,style=MaterialTheme.typography.titleMedium)
                Text(ExploreRules.formatCents(row.cents));Text(listOf(row.category,row.location).filter{it.isNotBlank()}.joinToString(" · "))
            }
        }
    }
    when(phase){
        ExplorePhase.LOADING->CircularProgressIndicator()
        ExplorePhase.FAILED->{Text("Não foi possível carregar os anúncios.");TextButton(onClick={load(requested)}){Text("Tentar novamente")};if(requested!=null)TextButton(onClick={load(null)}){Text("Atualizar anúncios")}}
        ExplorePhase.READY->if(rows.isEmpty())Text("Nenhum item ativo no momento.") else if(truncated)Text("Limite de exibição atingido.") else next?.let{cursor->
            TextButton(onClick={load(cursor)}){Text("Ver mais anúncios")}
        }
        else->Unit
    }
}
