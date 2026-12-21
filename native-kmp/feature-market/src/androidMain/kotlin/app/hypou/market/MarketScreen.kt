package app.hypou.market

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.UUID

private fun uniqueID()=UUID.randomUUID().toString()
/** Local-only smoke, not a signed-in production route. */
@Composable fun MarketScreen() { val fixture=remember { MarketFixture() }; MarketScreen(fixture,{_,_ -> },true) }
/** stagePhoto puts bytes in the authenticated transport's private upload store, not in navigation/state. */
@Composable fun MarketScreen(service:MarketRepository, stagePhoto:(String,ByteArray)->Unit, fixture:Boolean=false, offerTarget:String?=null,expectedSeller:String?=null) {
    var detailID by remember(service){mutableStateOf<String?>(null)}
    val detailSource=service as? MarketTradeDetailsSource
    if(detailID!=null && detailSource!=null){ContractDetail(detailID!!,detailSource){detailID=null};return}
    val scope=rememberCoroutineScope()
    var listings by remember(service) { mutableStateOf(emptyList<MarketListing>()) }
    var wishes by remember(service) { mutableStateOf(emptyList<MarketWish>()) }
    var trades by remember(service) { mutableStateOf(emptyList<MarketTrade>()) }
    val outbox=service as? DurableMarketplace;var attempts by remember(service){mutableStateOf(emptyList<MarketPendingAttempt>())};var chosen by remember{mutableStateOf<MarketPendingAttempt?>(null)}
    var busy by remember { mutableStateOf(false) }; var message by remember { mutableStateOf("") }
    var edit by remember { mutableStateOf<MarketListing?>(null) }; var creating by remember { mutableStateOf(false) }
    var wish by remember { mutableStateOf<MarketWish?>(null) }; var action by remember { mutableStateOf<Pair<MarketTrade,MarketAction>?>(null) }
    var offer by remember(offerTarget) { mutableStateOf(offerTarget!=null) }
    suspend fun refresh() { attempts=outbox?.pending().orEmpty();listings=service.listings(); wishes=service.wishes(); trades=service.trades() }
    fun run(job:suspend ()->Unit) {
        if(busy) return; busy=true; scope.launch { try { job() } catch(e:CancellationException){throw e} catch(e:Exception){message=e.message ?: "Não foi possível atualizar."} finally{busy=false} }
    }
    LaunchedEffect(service,offerTarget) { if(offerTarget!=null)return@LaunchedEffect;try { refresh() } catch(e:CancellationException){throw e} catch(e:Exception){message="Falha ao atualizar."} }
    if(creating || edit!=null) { ListingForm(service,edit,stagePhoto,onClose={editing -> creating=false; edit=null; if(editing) run {refresh()} });return }
    if(offer && offerTarget!=null) { OfferForm(service,offerTarget,expectedSeller,stagePhoto){offer=false;run {refresh()}};return }
    chosen?.let { attempt-> AlertDialog(onDismissRequest={chosen=null},title={Text(if(attempt.completed)"Limpar comprovante?" else "Retomar envio?")},
        text={Text(if(attempt.completed)"Isso libera os arquivos locais. Não altera o anúncio ou a proposta." else "Você autoriza o reenvio deste pedido e, para anúncios, o uso das fotos e dados salvos na análise por IA.")},
        confirmButton={TextButton(enabled=!busy,onClick={chosen=null;run { if(outbox!=null) {
            if(attempt.completed) outbox.acknowledge(attempt.key) else {val outcome=outbox.resume(attempt.key,true);message=outcome.detail.ifBlank{outcome.state}}
            refresh()
        } }}){Text(if(attempt.completed)"Limpar" else "Confirmar envio")}},dismissButton={TextButton(onClick={chosen=null}){Text("Voltar")}}) }
    val currentWish=wish
    if(currentWish!=null) {
        var name by remember(currentWish.id) { mutableStateOf(currentWish.name) }; var details by remember(currentWish.id) { mutableStateOf(currentWish.details) }
        AlertDialog(onDismissRequest={if(!busy)wish=null},title={Text("Quero na troca")},text={Column{
            OutlinedTextField(name,{name=it},label={Text("Produto desejado")});OutlinedTextField(details,{details=it},label={Text("Detalhes opcionais")});if(message.isNotBlank())Text(message)
        }},confirmButton={TextButton(enabled=!busy,onClick={run {service.saveWish(currentWish.copy(name=name,details=details));wish=null;refresh()}}){Text("Salvar")}},
            dismissButton={TextButton(enabled=!busy,onClick={wish=null}){Text("Voltar")}})
    }
    action?.let { (t,a)-> AlertDialog(onDismissRequest={action=null},title={Text(a.label+"?")},text={Text(t.title)},
        confirmButton={TextButton(enabled=!busy,onClick={action=null;run {try {service.act(a,t)} finally {refresh()} }}){Text("Confirmar")}},
        dismissButton={TextButton(onClick={action=null}){Text("Voltar")}}) }
    LazyColumn(modifier=Modifier.fillMaxSize(),contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
        item { Text("Mercado",style=MaterialTheme.typography.headlineMedium); if(fixture) Text("Demonstração local · sem conexão com sua conta") }
        if(attempts.isNotEmpty())item{Text("Envios neste aparelho",style=MaterialTheme.typography.titleMedium)}
        attempts.forEach{a->item(key="local-"+a.key){TextButton(enabled=!busy,onClick={chosen=a}){Text(a.label+" · "+if(a.completed)"Concluído · limpar" else "Retomar")}}}
        item { Button(onClick={creating=true}) {Text("Criar anúncio")} }
        listings.forEach { l->item(key="listing-"+l.id) { OutlinedButton(onClick={edit=l}){Text(l.name+" · Editar")} } }
        item { Text("Quero na troca",style=MaterialTheme.typography.titleMedium);TextButton(onClick={message="";wish=MarketWish(uniqueID(),"")}){Text("Adicionar desejo")} }
        wishes.forEach { w->item(key="wish-"+w.id){TextButton(onClick={message="";wish=w}){Text(w.name)}} }
        item {Text("Propostas e trocas",style=MaterialTheme.typography.titleMedium)}
        trades.forEach { t -> item(key="trade-"+t.id){ Column { Text(t.title);Text(t.statusLabel()); if(detailSource!=null)TextButton(onClick={detailID=t.id}){Text("Ver detalhes da negociação")};t.actions().forEach{ a->TextButton(enabled=!busy,onClick={action=t to a}){Text(a.label)} } } } }
        item { if(message.isNotBlank())Text(message); TextButton(enabled=!busy,onClick={run {refresh()}}){Text("Atualizar")} }
    }
}
@Composable private fun ListingForm(service:MarketRepository, initial:MarketListing?, stage:(String,ByteArray)->Unit, onClose:(Boolean)->Unit) {
    val scope=rememberCoroutineScope();val resolver=LocalContext.current.contentResolver
    val id=remember { initial?.id ?: uniqueID() };var name by remember { mutableStateOf(initial?.name ?: "") }
    var desc by remember { mutableStateOf(initial?.detailsText ?: "") };var location by remember { mutableStateOf(initial?.location ?: "") }
    var category by remember { mutableStateOf(initial?.category ?: "") };var condition by remember { mutableStateOf(initial?.condition ?: "used") }
    var stock by remember {mutableStateOf((initial?.stock ?: 1).toString())};var price by remember {mutableStateOf(initial?.let{ "${it.priceCents/100},${(it.priceCents%100).toString().padStart(2,'0')}" } ?: "")}
    var down by remember {mutableStateOf((initial?.marginDown ?:10).toString())};var up by remember {mutableStateOf((initial?.marginUp ?:15).toString())}
    var photos by remember { mutableStateOf(initial?.photos ?: emptyList()) };var consent by remember {mutableStateOf(false)}
    var busy by remember {mutableStateOf(false)};var locked by remember {mutableStateOf(false)};var finished by remember {mutableStateOf(false)};var message by remember {mutableStateOf("")}
    var review by remember {mutableStateOf<Pair<MarketListing,String>?>(null)}
    val choose=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri:Uri? -> if(uri!=null && photos.size<10){
        busy=true;scope.launch {try {val bytes=withContext(Dispatchers.IO){loadJPEG(resolver,uri)};val photo=MarketPhoto(uniqueID(),jpegBytes=bytes.size);stage(photo.id,bytes);photos=photos+photo}
            catch(e:CancellationException){throw e} catch(e:Exception){message=e.message ?: "Falha na foto."} finally{busy=false}}
    }}
    var previews by remember(initial?.id){mutableStateOf(emptyMap<String,String>())}
    LaunchedEffect(initial?.id) { if(initial!=null && service is MarketPreviewSource)try {previews=service.previews(initial.id)}catch(e:CancellationException){throw e}catch(e:Exception){message="Não foi possível carregar as prévias."} }
    val editable=!busy && !locked && !finished
    suspend fun save(d:MarketListing) { locked=true;val result=service.save(d);finished=true;message=when(result.state){"approved"->"Anúncio aprovado.";"queued"->"Anúncio enviado para análise.";"saved"->"Alterações salvas.";else->"Anúncio recusado: "+result.reason} }
    fun execute(job:suspend ()->Unit){ if(busy)return;busy=true;scope.launch { try{job()}catch(e:CancellationException){throw e}catch(e:Exception){message=e.message ?: "Falha na publicação."}finally{busy=false} } }
    review?.let { (draft,reason)->AlertDialog(onDismissRequest={review=null},title={Text("Conferir preço")},text={Text(reason)},confirmButton={TextButton(onClick={review=null;execute {save(draft)}}){Text("Confirmo o valor")}},dismissButton={TextButton(onClick={review=null}){Text("Revisar")}}) }
    LazyColumn(contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
        item {Text(if(initial==null)"Criar anúncio" else "Editar anúncio",style=MaterialTheme.typography.headlineSmall)}
        item {Field("Nome",name,editable){name=it};Field("Descrição",desc,editable){desc=it};Field("Localização",location,editable){location=it}}
        item {Options("Categoria",category,MarketRules.categories,editable){category=it};Options("Condição",condition,MarketRules.conditions,editable){condition=it}}
        item {Field("Valor por unidade (R$)",price,editable,KeyboardType.Decimal){price=it};Field("Estoque",stock,editable,KeyboardType.Number){stock=it}}
        item {Field("Margem abaixo (%)",down,editable,KeyboardType.Number){down=it};Field("Margem acima (%)",up,editable,KeyboardType.Number){up=it}}
        item { Text("Fotos: ${photos.size}/10");photos.forEachIndexed { index,p->Row {
            val url=previews[p.id];if(url!=null)MarketRemoteThumbnail(url)
            Text("Foto "+(index+1));TextButton(enabled=editable,onClick={photos=photos.filterNot{it.id==p.id}}){Text("Remover")}
        } };TextButton(enabled=editable && photos.size<10,onClick={choose.launch("image/*")}){Text("Escolher foto")}
            Row {Checkbox(consent,{consent=it},enabled=editable);Text("Autorizo a análise do anúncio por IA")} }
        item { if(message.isNotBlank())Text(message)
            if(!finished) Button(enabled=!busy,onClick={execute {
                val draft=MarketListing(id,name,desc,category,condition,location,MarketRules.cents(price) ?: -1,stock.toIntOrNull() ?:0,photos,consent,down.toIntOrNull() ?: -1,up.toIntOrNull() ?: -1,initial!=null,initial?.editContext)
                draft.validate();val warning=if(locked)null else service.price(draft).warning;if(warning!=null)review=draft to warning else save(draft)
            }}){Text(if(locked)"Tentar novamente" else "Enviar para análise")}
            TextButton(enabled=!busy,onClick={onClose(finished)}){Text(if(finished)"Concluir" else "Voltar")}
        }
    }
}
@Composable private fun Field(label:String,value:String,enabled:Boolean,type:KeyboardType=KeyboardType.Text,set:(String)->Unit) {
    OutlinedTextField(value,set,label={Text(label)},enabled=enabled,keyboardOptions=KeyboardOptions(keyboardType=type),modifier=Modifier.fillMaxWidth())
}
@Composable private fun Options(label:String,value:String,values:List<String>,enabled:Boolean,set:(String)->Unit) {
    var open by remember { mutableStateOf(false) }
    Box {TextButton(enabled=enabled,onClick={open=true}){Text(label+": "+value.ifBlank{"Selecionar"})}
        DropdownMenu(expanded=open,onDismissRequest={open=false}) { values.forEach{v-> DropdownMenuItem(text={Text(v)},onClick={set(v);open=false})} }
    }
}
private fun money(cents:Long)= "R$ "+(cents/100)+","+(cents%100).toString().padStart(2,'0')
@Composable private fun OfferForm(service:MarketRepository,target:String,expectedSeller:String?,stagePhoto:(String,ByteArray)->Unit,close:()->Unit) {
    val scope=rememberCoroutineScope();val source=service as? MarketProposals
    var context by remember(service,target){mutableStateOf<MarketProposalContext?>(null)}
    var amounts by remember(service,target){mutableStateOf(mapOf<String,Int>())};var cash by remember(service,target){mutableStateOf("")}
    var busy by remember(service,target){mutableStateOf(false)};var message by remember(service,target){mutableStateOf("")};var loaded by remember(service,target){mutableStateOf(0)}
    var seller by remember(service,target,expectedSeller){mutableStateOf(expectedSeller)}
    var creating by remember(service,target){mutableStateOf(false)}
    val attempt=remember(service,target,amounts,cash){uniqueID()}
    LaunchedEffect(service,target,expectedSeller,loaded) {
        context=null;busy=true
        try {context=(source ?: error("Entre na sua conta para fazer uma proposta.")).reviewedTarget(target,seller);seller=context?.target?.seller;message=""}
        catch(e:CancellationException){throw e}catch(e:Exception){message=e.message ?: "Não foi possível conferir o anúncio."}finally{busy=false}
    }
    if(creating) {ListingForm(service,null,stagePhoto){creating=false;loaded++};return}
    val reviewed=context;val lines=amounts.map{MarketOfferLine(it.key,it.value)}
    val cents=if(cash.isBlank())0 else MarketRules.cents(cash) ?: -1
    val summary=reviewed?.assess(lines,cents)
    LazyColumn(contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
        item {Text("Fazer proposta",style=MaterialTheme.typography.headlineSmall)
            if(reviewed!=null){Text(reviewed.target.name);Text(money(reviewed.target.priceCents.toLong()));Text("Faixa: "+money(reviewed.target.minCents)+" a "+money(reviewed.target.maxCents))
                if(!reviewed.inventoryAvailable)Text("Não foi possível carregar o estoque. Uma oferta só em dinheiro ainda é possível.")}
        }
        reviewed?.inventory?.forEach{itemRow->item(key=itemRow.id){val n=amounts[itemRow.id]?:0
            Column{Text(itemRow.name+" · "+money(itemRow.unitCents.toLong())+" por unidade");Row{
                Text("Quantidade: "+n+" / "+itemRow.available)
                TextButton(enabled=!busy && n>0,onClick={amounts=if(n==1)amounts-itemRow.id else amounts+(itemRow.id to n-1)}){Text("−")}
                TextButton(enabled=!busy && n<itemRow.available && (n>0 || amounts.size<3),onClick={amounts=amounts+(itemRow.id to n+1)}){Text("+")}
            }}
        }}
        item{ if(reviewed!=null){
            TextButton(enabled=!busy,onClick={creating=true}){Text("Cadastrar um item para oferecer")}
            Field("Dinheiro (R$)",cash,!busy,KeyboardType.Decimal){cash=it}
            Text("O Hypou não processa pagamentos. Este valor fica registrado como combinado.")
            summary?.let{Text("Total: "+money(it.totalCents)+" · "+it.notice)}
            if(amounts.isNotEmpty())TextButton(enabled=!busy,onClick={amounts=emptyMap()}){Text("Limpar itens selecionados")}
        };if(message.isNotBlank())Text(message)
        Button(enabled= !busy && reviewed!=null && summary?.enabled==true,onClick={
            if(reviewed!=null && source!=null){busy=true;scope.launch{try {
                source.confirmProposal(reviewed,MarketOffer(attempt,target,lines,cents));close()
            }catch(e:CancellationException){throw e}catch(e:Exception){message=e.message ?: "Não foi possível enviar."}finally{busy=false}}}
        }){Text("Enviar proposta")};TextButton(enabled=!busy,onClick={loaded++}){Text("Recarregar anúncio")};TextButton(enabled=!busy,onClick=close){Text("Voltar")}
        }
    }
}
private fun loadJPEG(resolver:ContentResolver,uri:Uri):ByteArray {
    require(uri.scheme=="content"){"Fonte da foto inválida."}
    val bytes=resolver.openInputStream(uri)?.use { input ->
        val out=ByteArrayOutputStream();val buf=ByteArray(65536);while(true){val n=input.read(buf);if(n<0)break;require(out.size()+n<=15*1024*1024){"Imagem muito grande."};out.write(buf,0,n)};out.toByteArray()
    } ?: error("Não foi possível abrir a imagem.")
    val bounds=BitmapFactory.Options().apply { inJustDecodeBounds=true };BitmapFactory.decodeByteArray(bytes,0,bytes.size,bounds)
    require(bounds.outWidth>0 && bounds.outHeight>0 && bounds.outMimeType in listOf("image/jpeg","image/png","image/webp","image/heif","image/heic")){"Formato não permitido."}
    require(bounds.outMimeType in listOf("image/heif","image/heic") || bytes.size<=10*1024*1024){"Imagem maior que 10 MB."}
    var sample=1;while(maxOf(bounds.outWidth,bounds.outHeight)/sample>2048)sample*=2
    val bitmap=BitmapFactory.decodeByteArray(bytes,0,bytes.size,BitmapFactory.Options().apply{inSampleSize=sample}) ?: error("Foto inválida.")
    return try {ByteArrayOutputStream().use { out->check(bitmap.compress(Bitmap.CompressFormat.JPEG,82,out));out.toByteArray() }} finally {bitmap.recycle()}
}

/** Short-lived owner-verified URL; do not forward it or persist it. No redirects or external image cache. */
@Composable private fun MarketRemoteThumbnail(url:String) {
    var bitmap by remember(url){mutableStateOf<Bitmap?>(null)}
    LaunchedEffect(url) {
        bitmap=withContext(Dispatchers.IO) {
            val remote=java.net.URL(url);if(remote.protocol!="https")return@withContext null
            val conn=remote.openConnection() as javax.net.ssl.HttpsURLConnection
            try {
                conn.connectTimeout=5000;conn.readTimeout=5000;conn.instanceFollowRedirects=false;conn.useCaches=false
                if(conn.responseCode!=200)return@withContext null
                val bytes=conn.inputStream.use{src->val out=ByteArrayOutputStream();val chunk=ByteArray(16384);while(true){val n=src.read(chunk);if(n<0)break;if(out.size()+n>10*1024*1024)return@withContext null;out.write(chunk,0,n)};out.toByteArray()}
                val b=BitmapFactory.Options().apply{inJustDecodeBounds=true};BitmapFactory.decodeByteArray(bytes,0,bytes.size,b)
                if(b.outWidth<1 || b.outHeight<1)return@withContext null
                var sample=1;while(maxOf(b.outWidth,b.outHeight)/sample>256)sample*=2
                BitmapFactory.decodeByteArray(bytes,0,bytes.size,BitmapFactory.Options().apply{inSampleSize=sample})
            }catch(e:java.io.IOException){null} finally {conn.disconnect()}
        }
    }
    bitmap?.let{Image(it.asImageBitmap(),"Foto existente",Modifier.size(52.dp))}
}

/** This view only reads; action confirmation remains explicit in the row after returning. */
@Composable private fun ContractDetail(id:String,source:MarketTradeDetailsSource,close:()->Unit){
    var result by remember(id,source){mutableStateOf<MarketTradeDetail?>(null)}
    var message by remember(id,source){mutableStateOf("Carregando negociação…")};var retry by remember(id,source){mutableStateOf(0)}
    LaunchedEffect(id,source,retry){result=null;message="Carregando negociação…"
        try {result=source.tradeDetail(id);message=if(result==null)"Negociação não encontrada." else ""}
        catch(e:CancellationException){throw e}catch(e:Exception){message="Não foi possível carregar a negociação."}}
    val d=result
    LazyColumn(contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
        item {Text("Detalhes da negociação",style=MaterialTheme.typography.headlineSmall);TextButton(onClick=close){Text("Voltar")}}
        if(message.isNotEmpty())item{Text(message)}
        if(d!=null){
            item{Text(d.statusText,style=MaterialTheme.typography.titleMedium)}
            for(mine in listOf(true,false)){
                val items=if(mine)d.mine else d.theirs;val cash=if(mine)d.myCash else d.theirCash
                item{Text(if(mine)"Sua parte" else "Parte da outra pessoa",style=MaterialTheme.typography.titleMedium)}
                items.forEach{entry->item{Text(d.describe(entry))}}
                if(cash>0)item{Text("Dinheiro combinado: "+d.money(cash.toLong()))}
                item{Text(d.subtotalText(mine))}
                if(items.isEmpty() && cash==0)item{Text("Nenhum item ou valor identificado.")}
            }
            if(d.unassignedCash>0)item{Text("Valor sem pagador identificado: "+d.money(d.unassignedCash.toLong()))}
            d.confirmations?.let{item{Text(it)}};d.closure?.let{item{Text(it)}}
        }
        item {TextButton(onClick={retry++}){Text("Recarregar detalhes")}}
    }
}
