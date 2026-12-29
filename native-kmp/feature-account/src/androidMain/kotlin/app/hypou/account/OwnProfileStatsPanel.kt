package app.hypou.account

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

/** Only mounted with HostMember.profileStats and a verified matching HOME owner. Data is
 * held in a composition key, never saved across identity/route changes. The shared reader
 * independently validates the owner and all response rows. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun OwnProfileStatsPanel(reader:ProfileStatsReader,owner:String) {
    key(reader,owner) {
        var stats by remember {mutableStateOf<ProfileStats?>(null)}
        var failed by remember {mutableStateOf(false)}
        var revision by remember {mutableIntStateOf(0)}
        var reviewsOpen by remember {mutableStateOf(false)}
        LaunchedEffect(reader,owner,revision) {
            stats=null;failed=false
            try {
                val loaded=reader.load(owner)
                currentCoroutineContext().ensureActive()
                stats=loaded
            }catch(e:TimeoutCancellationException){currentCoroutineContext().ensureActive();failed=true}
             catch(e:CancellationException){throw e}
             catch(_:Exception){failed=true}
        }
        val current=stats
        Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Text("Sua atividade",style=MaterialTheme.typography.titleMedium)
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                ProfileCount("Trocas",current?.totalTrades?.toString() ?: "—",Modifier.weight(1f).testTag("profile.stats.trades"))
                ProfileCount("Avaliações",current?.ratingLabel() ?: "—",Modifier.weight(1f).testTag("profile.stats.rating"))
                ProfileCount("Propostas",current?.totalProposals?.toString() ?: "—",Modifier.weight(1f).testTag("profile.stats.proposals"))
            }
            if(current!=null)Text("${current.ratingCount} avaliações recebidas",style=MaterialTheme.typography.bodySmall)
            if(failed) {
                Text("Não foi possível carregar sua atividade.",style=MaterialTheme.typography.bodySmall)
                TextButton(onClick={revision++}){Text("Atualizar atividade")}
            }else if(current==null) LinearProgressIndicator(Modifier.fillMaxWidth())
            OutlinedButton(onClick={reviewsOpen=true},modifier=Modifier.fillMaxWidth()){Text("Avaliações recebidas")}
        }
        if(reviewsOpen)ModalBottomSheet(onDismissRequest={reviewsOpen=false},
            sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true)) {
            OwnRatingsSheet(reader,owner,onClose={reviewsOpen=false})
        }
    }
}

@Composable private fun ProfileCount(label:String,value:String,modifier:Modifier=Modifier) {
    Surface(modifier=modifier.semantics(mergeDescendants=true){},shape=MaterialTheme.shapes.medium,color=MaterialTheme.colorScheme.surfaceVariant) {
        Column(Modifier.fillMaxWidth().padding(horizontal=6.dp,vertical=12.dp),
            horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(4.dp)) {
            Text(value,style=MaterialTheme.typography.titleMedium,textAlign=TextAlign.Center)
            Text(label,style=MaterialTheme.typography.labelMedium,textAlign=TextAlign.Center)
        }
    }
}

/** Opening reviews is a normal owner-scoped read. More pages are fetched only by explicit
 * tap; failures keep the previously confirmed page and do not append untrusted partial rows. */
@Composable private fun OwnRatingsSheet(reader:ProfileStatsReader,owner:String,onClose:()->Unit) {
    var history by remember(reader,owner){mutableStateOf(OwnRatingsHistory())}
    var loading by remember(reader,owner){mutableStateOf(false)}
    var error by remember(reader,owner){mutableStateOf(false)}
    val scope=rememberCoroutineScope()
    fun nextPage() {
        if(loading || (history.loaded && history.next==null))return
        val request=history;val cursor=request.next
        loading=true;error=false
        scope.launch {
            try {
                val page=reader.receivedRatings(owner,cursor)
                currentCoroutineContext().ensureActive()
                if(history===request)history=request.append(cursor,page) ?: kotlin.error("Página inválida.")
            }catch(e:TimeoutCancellationException){currentCoroutineContext().ensureActive();if(history===request)error=true}
             catch(e:CancellationException){throw e}
             catch(_:Exception){if(history===request)error=true}
             finally{loading=false}
        }
    }
    LaunchedEffect(reader,owner){nextPage()}
    Column(Modifier.fillMaxWidth().heightIn(max=620.dp).padding(horizontal=20.dp,vertical=12.dp),
        verticalArrangement=Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Text("Avaliações recebidas",style=MaterialTheme.typography.titleLarge,modifier=Modifier.weight(1f))
            TextButton(onClick=onClose){Text("Fechar")}
        }
        if(loading)LinearProgressIndicator(Modifier.fillMaxWidth())
        if(history.loaded && history.rows.isEmpty())Text("Você ainda não recebeu avaliações.")
        if(history.rows.isNotEmpty())LazyColumn(Modifier.weight(1f,fill=false),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            items(history.rows,key={it.id}) { rating ->
                OutlinedCard(Modifier.fillMaxWidth().testTag("profile.review."+rating.id)) {
                    Column(Modifier.fillMaxWidth().padding(12.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                        Text(rating.raterName?.takeIf{it.isNotBlank()} ?: "Usuário do Hypou",style=MaterialTheme.typography.titleMedium)
                        Text("${rating.score} de 5 estrelas",style=MaterialTheme.typography.bodyMedium)
                        rating.itemName?.takeIf{it.isNotBlank()}?.let {Text("Item: "+it,style=MaterialTheme.typography.bodySmall)}
                        rating.comment?.takeIf{it.isNotBlank()}?.let {Text(it)}
                    }
                }
            }
        }
        if(error)Text("Não foi possível carregar as avaliações.")
        if(!loading && (error || history.next!=null))Button(onClick={nextPage()},modifier=Modifier.fillMaxWidth()){
            Text(if(error)"Tentar novamente" else "Carregar mais avaliações")
        }
    }
}
