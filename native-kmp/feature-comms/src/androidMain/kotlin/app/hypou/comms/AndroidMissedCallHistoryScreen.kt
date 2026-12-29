package app.hypou.comms

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.util.concurrent.atomic.AtomicBoolean

private sealed interface MissedCallUi {
    data object Loading:MissedCallUi
    data object Unavailable:MissedCallUi
    data class Ready(val rows:List<AndroidMissedCall>):MissedCallUi
}

/**
 * Read-only local route for authenticated Comms. Parent must supply current member's
 * source and active lifecycle gate; no provider action or avatar fetch in this view.
 * No persistent state, synthetic rows or callback.
 */
@Composable
internal fun AndroidMissedCallHistoryScreen(
    source:AndroidMissedCallHistorySource,
    active:Boolean,
    routeEpoch:Long,
    ownerRouteCurrent:()->Boolean,
    onBack:()->Unit,
    modifier:Modifier=Modifier
) {
    var attempt by remember(source,active,routeEpoch){mutableIntStateOf(0)}
    val permit=remember(source,active,routeEpoch,attempt){AtomicBoolean(active)}
    var state by remember(source,active,routeEpoch,attempt){mutableStateOf<MissedCallUi>(MissedCallUi.Loading)}
    DisposableEffect(permit){onDispose{permit.set(false)}}
    LaunchedEffect(source,active,routeEpoch,attempt,permit) {
        if(!active)return@LaunchedEffect
        try {
            val rows=source.missedCallHistory{permit.get() && ownerRouteCurrent()}
            currentCoroutineContext().ensureActive()
            check(rows.size<=50 && rows.map{it.id}.distinct().size==rows.size)
            if(permit.get() && ownerRouteCurrent())state=MissedCallUi.Ready(rows)
        }catch(e:CancellationException){throw e}
        catch(_:Exception){if(permit.get() && ownerRouteCurrent())state=MissedCallUi.Unavailable}
    }
    fun back(){permit.set(false);onBack()}
    fun retry(){permit.set(false);attempt++}
    BackHandler(enabled=active){back()}
    // Never display private prior rows if app/member route is no longer active.
    if(!active)return
    Column(modifier.fillMaxSize().padding(16.dp).testTag("calls.history")) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            TextButton(onClick={back()},modifier=Modifier.testTag("calls.back")){Text("Voltar")}
            Text("Chamadas",style=MaterialTheme.typography.headlineMedium,modifier=Modifier.weight(1f))
            TextButton(onClick={retry()},modifier=Modifier.testTag("calls.refresh")){Text("Atualizar")}
        }
        when(val current=state){
            MissedCallUi.Loading->Box(Modifier.fillMaxWidth().weight(1f).testTag("calls.loading"),contentAlignment=Alignment.Center){
                Text("Carregando…",color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
            MissedCallUi.Unavailable->Column(Modifier.fillMaxWidth().weight(1f).testTag("calls.unavailable"),
                horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
                Text("Não foi possível carregar as chamadas.")
                Button(onClick={retry()},modifier=Modifier.testTag("calls.retry")){Text("Tentar novamente")}
            }
            is MissedCallUi.Ready->if(current.rows.isEmpty()) {
                Column(Modifier.fillMaxWidth().weight(1f).testTag("calls.empty"),
                    horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
                    Text("Nenhuma chamada perdida",style=MaterialTheme.typography.titleLarge)
                    Text("Chamadas de áudio e vídeo perdidas ou recusadas aparecem aqui quando você não atender.",
                        color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }else {
                Text("Retornar chamadas não está disponível nesta versão.",
                    color=MaterialTheme.colorScheme.onSurfaceVariant,style=MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(8.dp))
                LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(8.dp)){
                    items(current.rows,key={it.id}){row->
                        Card(Modifier.fillMaxWidth().testTag("calls.row")) {
                            Row(Modifier.padding(12.dp),verticalAlignment=Alignment.CenterVertically,
                                horizontalArrangement=Arrangement.spacedBy(12.dp)){
                                Surface(shape=CircleShape, color=MaterialTheme.colorScheme.surfaceVariant,
                                    modifier=Modifier.size(48.dp)){
                                    Box(contentAlignment=Alignment.Center){
                                        Text(row.callerName.take(1).uppercase(),style=MaterialTheme.typography.titleMedium)
                                    }
                                }
                                Column(Modifier.weight(1f)){
                                    Text(row.callerName,maxLines=1,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.titleMedium)
                                    Text(row.kindLabel+" · "+row.statusLabel+" · "+missedCallWhen(row.startedMicros,System.currentTimeMillis()),
                                        color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
