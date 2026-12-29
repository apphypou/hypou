package app.hypou.explore

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** Material UI only: no claim of device connectivity and no change to feed requests or availability. */
@Composable internal fun ExploreFeedStatus(state:ExploreState,onRetry:()->Unit,onFilters:()->Unit,
                                          onClear:()->Unit,onRefresh:()->Unit) {
    val presentation=ExploreFeedPresentation.from(state)
    if(presentation==ExploreFeedPresentation.CONTENT)return
    Column(Modifier.fillMaxWidth().testTag("explore.status."+presentation.name).semantics{liveRegion=LiveRegionMode.Polite},
        verticalArrangement=Arrangement.spacedBy(4.dp)){
        when(presentation){
            ExploreFeedPresentation.CONTENT -> Unit
            ExploreFeedPresentation.LOADING_EMPTY -> ElevatedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().heightIn(min=160.dp).padding(16.dp),
                    horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
                    CircularProgressIndicator()
                    Spacer(Modifier.height(12.dp));Text("Carregando anúncios…")
                }
            }
            ExploreFeedPresentation.REFRESHING -> LinearProgressIndicator(Modifier.fillMaxWidth())
            ExploreFeedPresentation.ACCESS_UNCONFIRMED -> {
                Text("Acesso não confirmado. Entre novamente ou tente atualizar.")
                TextButton(onClick=onRetry){Text("Tentar novamente")}
            }
            ExploreFeedPresentation.ERROR_EMPTY -> {
                Text("Não foi possível carregar os anúncios.",style=MaterialTheme.typography.titleMedium)
                Button(onClick=onRetry){Text("Tentar novamente")}
                TextButton(onClick=onFilters){Text("Ajustar filtros")}
            }
            ExploreFeedPresentation.STALE_CONTENT -> {
                Text("Sem atualização. Mostrando os anúncios já carregados.")
                TextButton(onClick=onRetry){Text("Tentar novamente")}
            }
            ExploreFeedPresentation.CONTINUATION -> Text("Há outra página para consultar.")
            ExploreFeedPresentation.FILTERED_EMPTY -> {
                Text("Não encontramos itens com esses filtros.",style=MaterialTheme.typography.titleMedium)
                Text("Ajuste seus filtros ou tente uma nova busca.")
                Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                    TextButton(onClick=onFilters){Text("Ajustar filtros")}
                    TextButton(onClick=onClear){Text("Limpar filtros")}
                }
                TextButton(onClick=onRefresh){Text("Atualizar anúncios")}
            }
            ExploreFeedPresentation.EMPTY -> {
                Text("Ainda não há itens por aqui",style=MaterialTheme.typography.titleMedium)
                TextButton(onClick=onRefresh){Text("Atualizar anúncios")}
            }
        }
    }
}
