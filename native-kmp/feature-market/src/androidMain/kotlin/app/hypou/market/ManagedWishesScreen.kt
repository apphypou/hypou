package app.hypou.market

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

/** Existing native typed management only: no fake create receipt or owner switch persistence. */
@Composable internal fun ManagedWishesScreen(service:MarketWishManagement,onBack:()->Unit){
    key(service){WishManagementContent(service,onBack)}
}
@Composable private fun WishManagementContent(service:MarketWishManagement,onBack:()->Unit){
    val scope=rememberCoroutineScope()
    var rows by remember{mutableStateOf(emptyList<MarketWishRow>())}
    var next by remember{mutableStateOf<MarketCursor?>(null)}
    var loaded by remember{mutableStateOf(false)}
    var busy by remember{mutableStateOf(false)}
    var notice by remember{mutableStateOf("")}
    var review by remember{mutableStateOf<ManagedWishChange?>(null)}
    var pending by remember{mutableStateOf<ManagedWishChange?>(null)}
    var editor by remember{mutableStateOf<MarketWishRow?>(null)}
    suspend fun page(append:Boolean){
        val result=service.wishPage(if(append)next else null)
        currentCoroutineContext().ensureActive()
        require(result.rows.size<=500 && result.rows.distinctBy{it.id}.size==result.rows.size)
        if(append)require(result.next!=next && result.rows.none{new->rows.any{it.id==new.id}})
        result.rows.forEach{require(MarketRules.uuid(it.id)==it.id);MarketCursor(it.version,it.id)}
        if(result.next!=null)require(result.rows.isNotEmpty())
        rows=if(append)rows+result.rows else result.rows
        next=result.next;loaded=true
    }
    fun run(job:suspend ()->Unit){
        if(busy)return
        busy=true
        scope.launch{try{job()}catch(e:CancellationException){throw e}
          catch(_:Exception){notice="Não foi possível carregar os desejos. Tente novamente."}finally{busy=false}}
    }
    LaunchedEffect(service){busy=true;try{page(false)}catch(e:CancellationException){throw e}
        catch(_:Exception){notice="Não foi possível carregar os desejos. Tente novamente."}finally{busy=false}}
    suspend fun finish(change:ManagedWishChange,receipt:ManagedWishReceipt){
        when(receipt){
            ManagedWishReceipt.CONFIRMED->{
                pending=null
                if(change.operation==ManagedWishOperation.DELETE)rows=rows.filterNot{it.id==change.previous.id}
                notice=when(change.operation){
                    ManagedWishOperation.EDIT->"Desejo atualizado."
                    ManagedWishOperation.ACTIVATE->"Desejo ativado."
                    ManagedWishOperation.PAUSE->"Desejo pausado."
                    ManagedWishOperation.DELETE->"Desejo excluído."
                }
                try{page(false)}catch(e:CancellationException){throw e}
                catch(_:Exception){loaded=false;rows=emptyList();next=null;notice+=" Não foi possível recarregar a lista."}
            }
            ManagedWishReceipt.CHANGED->{
                pending=null;notice="O desejo mudou ou não foi confirmado. Confira a lista antes de fazer outra alteração."
                try{page(false)}catch(e:CancellationException){throw e}
                catch(_:Exception){loaded=false;rows=emptyList();next=null;notice+=" Não foi possível recarregar a lista."}
            }
            ManagedWishReceipt.UNKNOWN->{pending=change;notice="Alteração não confirmada. Confira o registro antes de tentar novamente."}
        }
    }
    fun leave(){if(!busy)onBack()}
    BackHandler{leave()}
    editor?.let { target ->
        var newName by remember(target){mutableStateOf(target.name)}
        var newDetails by remember(target){mutableStateOf(target.details)}
        val draft=ManagedWishChange(target,ManagedWishOperation.EDIT,newName,newDetails)
        val valid=runCatching{draft.validate()}.isSuccess
        AlertDialog(onDismissRequest={if(!busy)editor=null},title={Text("Editar desejo")},
            text={Column{
                OutlinedTextField(newName,{newName=it},label={Text("Produto desejado")},modifier=Modifier.testTag("market.wish.name"),enabled=!busy,singleLine=true)
                OutlinedTextField(newDetails,{newDetails=it},label={Text("Detalhes opcionais")},modifier=Modifier.testTag("market.wish.details"),enabled=!busy)
            }},dismissButton={TextButton(enabled=!busy,onClick={editor=null}){Text("Voltar")}},
            confirmButton={Button(enabled=!busy&&valid,onClick={editor=null;review=draft}){Text("Revisar alterações")}})
    }
    review?.let { change->
        val title=when(change.operation){
            ManagedWishOperation.EDIT->"Salvar alterações?"
            ManagedWishOperation.ACTIVATE->"Ativar desejo?"
            ManagedWishOperation.PAUSE->"Pausar desejo?"
            ManagedWishOperation.DELETE->"Excluir desejo?"
        }
        AlertDialog(onDismissRequest={if(!busy)review=null},title={Text(title)},text={Column{
            Text(change.previous.name)
            when(change.operation){
                ManagedWishOperation.EDIT->{Text("Novo nome: "+change.name.trim());Text(change.details.trim().ifBlank{"Sem detalhes"})}
                ManagedWishOperation.ACTIVATE->Text("Seu desejo voltará a participar dos matches.")
                ManagedWishOperation.PAUSE->Text("Seu desejo ficará salvo, mas não participará dos novos matches.")
                ManagedWishOperation.DELETE->Text("O desejo será removido da sua lista.")
            }
        }},dismissButton={TextButton(enabled=!busy,onClick={review=null}){Text("Cancelar")}},
            confirmButton={Button(enabled=!busy,onClick={
                if(!busy){review=null;run{finish(change,service.applyReviewedWish(change,true))}}
            }){Text("Confirmar alteração")}})
    }
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
        item {TextButton(enabled=!busy,onClick={leave()}){Text("Voltar")};Text("Meus desejos",style=MaterialTheme.typography.headlineSmall)
            if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
            if(notice.isNotBlank())Text(notice)}
        pending?.let { change->item{
            TextButton(enabled=!busy,onClick={run{finish(change,service.confirmReviewedWish(change))}}){Text("Conferir alteração")}
        }}
        if(loaded&&rows.isEmpty())item{Text("Nenhum desejo cadastrado.")}
        rows.forEach{ target->item(key=target.id){
            val enabled=!busy&&pending==null
            OutlinedCard(Modifier.fillMaxWidth()){Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(2.dp)){
                Text(target.name,style=MaterialTheme.typography.titleMedium)
                Text(if(target.active)"Ativo" else "Pausado")
                if(target.details.isNotBlank())Text(target.details)
                TextButton(enabled=enabled,onClick={editor=target}){Text("Editar desejo")}
                TextButton(enabled=enabled,onClick={review=ManagedWishChange(target,if(target.active)ManagedWishOperation.PAUSE else ManagedWishOperation.ACTIVATE)}){Text(if(target.active)"Pausar desejo" else "Ativar desejo")}
                TextButton(enabled=enabled,onClick={review=ManagedWishChange(target,ManagedWishOperation.DELETE)}){Text("Excluir desejo")}
            }}
        }}
        if(next!=null)item{Button(enabled=!busy&&pending==null,onClick={run{page(true)}}){Text("Ver mais desejos")}}
        item{TextButton(enabled=!busy&&pending==null,onClick={run{page(false)}}){Text("Atualizar desejos")}}
    }
}
