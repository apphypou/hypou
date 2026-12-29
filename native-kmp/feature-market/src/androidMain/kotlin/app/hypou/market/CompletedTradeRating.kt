package app.hypou.market

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** This screen opens only for a completed trade. The signed-in shared service re-reads both
 * participants and any prior rating before accepting a single explicitly confirmed write. */
@Composable internal fun CompletedTradeRating(source:MarketRatingSource,id:String,onBack:()->Unit) {
    val scope=rememberCoroutineScope()
    var revision by remember(source,id){mutableStateOf(0)}
    var loading by remember(source,id){mutableStateOf(true)}
    var busy by remember(source,id){mutableStateOf(false)}
    var selected by remember(source,id){mutableIntStateOf(0)}
    var comment by remember(source,id){mutableStateOf("")}
    var context by remember(source,id){mutableStateOf<MarketRatingContext?>(null)}
    var stored by remember(source,id){mutableStateOf<MarketRating?>(null)}
    var errorText by remember(source,id){mutableStateOf<String?>(null)}
    var confirm by remember(source,id){mutableStateOf(false)}
    LaunchedEffect(source,id,revision){
        loading=true;context=null;stored=null;errorText=null;confirm=false
        try {
            val fresh=source.ratingContext(id)
            require(fresh.match==id && fresh.rater!=fresh.subject)
            fresh.previous?.let { require(it.score in 1..5) }
            context=fresh;stored=fresh.previous
        } catch(e:CancellationException){throw e}
          catch(_:Exception){errorText="Não foi possível conferir a avaliação desta troca."}
        finally { loading=false }
    }
    BackHandler { if(!busy)onBack() }
    val snapshot=context
    val previous=stored
    if(confirm && snapshot!=null && previous==null && selected in 1..5) {
        AlertDialog(onDismissRequest={if(!busy)confirm=false},title={Text("Enviar avaliação?")},
            text={Column{Text("Nota: "+selected+" de 5");if(comment.isNotBlank())Text(comment.trim());Text("A avaliação será registrada para a outra pessoa desta troca.")}},
            dismissButton={TextButton(enabled=!busy,onClick={confirm=false}){Text("Continuar editando")}},
            confirmButton={Button(enabled=!busy,onClick={
                if(!busy){
                    confirm=false;busy=true;errorText=null
                    val score=selected; val text=comment
                    scope.launch {
                        try {
                            val receipt=source.sendRating(snapshot,score,text)
                            check(receipt.score==score && receipt.comment==text.trim().ifBlank{null})
                            // A successful HTTP status alone is not proof of a persisted rating.
                            stored=source.confirmRatingReadback(snapshot,receipt)
                        } catch(e:CancellationException){throw e}
                          catch(_:Exception){
                              // Do not allow a blind second POST if the first response was lost.
                              context=null;errorText="Envio não confirmado. Confira o registro antes de tentar novamente."
                          } finally{busy=false}
                    }
                }
            }){Text("Confirmar envio")}})
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
        TextButton(enabled=!busy,onClick=onBack){Text("Voltar")}
        Text("Avaliação da troca",style=MaterialTheme.typography.headlineSmall)
        when{
            loading -> CircularProgressIndicator()
            previous!=null -> {
                Text("Avaliação registrada",style=MaterialTheme.typography.titleMedium)
                Text("Sua nota: "+previous.score+" de 5")
                previous.comment?.let{Text(it)}
            }
            snapshot!=null -> {
                Text("Qual nota você dá à outra pessoa?",style=MaterialTheme.typography.titleMedium)
                // A range accessible at larger font sizes, without tiny stars or a preselected score.
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                    (1..5).forEach { n -> FilterChip(modifier=Modifier.semantics { contentDescription="$n de 5 estrelas" },selected=selected==n,enabled=!busy,onClick={selected=n},label={Text(n.toString())}) }
                }
                OutlinedTextField(value=comment,onValueChange={if(it.length<=300)comment=it}, enabled=!busy,
                    modifier=Modifier.fillMaxWidth().testTag("market.rating.comment"),label={Text("Comentário opcional")},
                    supportingText={Text("${comment.length}/300")})
                Button(enabled=!busy && selected in 1..5,onClick={confirm=true}){Text("Revisar avaliação")}
            }
            else -> {
                Text(errorText ?: "Avaliação indisponível.")
                TextButton(onClick={revision++}){Text("Conferir registro")}
            }
        }
    }
}
