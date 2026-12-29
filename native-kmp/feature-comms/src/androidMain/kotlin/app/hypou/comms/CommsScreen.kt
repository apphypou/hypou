package app.hypou.comms

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.content.Context
import android.content.ContextWrapper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.util.UUID

@Composable fun CommsScreen() { val fixture=remember{CommsFixture()}; CommsScreen(fixture,fixture=true) }
@Composable fun CommsScreen(service:CommsGateway,conversation:String?=null,fixture:Boolean=false,onPeerBlocked:(String)->Unit={},voiceControls:(@Composable (String,()->Boolean)->Unit)?=null,
    tradeControls:(@Composable (String,()->Boolean)->Unit)?=null) {
    val engine=remember(service){CommsSession(service.account)}
    var s by remember(engine){mutableStateOf(engine.snapshot())}
    var text by remember(engine,s.thread){mutableStateOf(s.pending?.content?:"")}
    var notice by remember(engine,s.thread){mutableStateOf("")};var busy by remember(engine,s.thread){mutableStateOf(false)}
    val context=LocalContext.current
    var confirmDelete by remember(engine,s.thread){mutableStateOf<CommsMessage?>(null)}
    var play by remember(engine,s.thread){mutableStateOf<Pair<String,String>?>(null)}
    var showTerms by remember(engine,s.thread){mutableStateOf(false)}
    var showReport by remember(engine,s.thread){mutableStateOf(false)};var showBlock by remember(engine,s.thread){mutableStateOf(false)}
    var reason by remember(engine,s.thread){mutableStateOf("Golpe")};var detail by remember(engine,s.thread){mutableStateOf("")}
    var adminBusy by remember(engine){mutableStateOf(false)};var archiveTab by remember(engine){mutableStateOf(false)}
    val admin=service as? ChatAdministration
    val historySource=service as? AndroidMissedCallHistorySource
    val bulkArchive=service as? AndroidBulkArchiveSource
    var selecting by remember(engine,archiveTab){mutableStateOf(false)}
    var selected by remember(engine,archiveTab){mutableStateOf(emptySet<String>())}
    var confirmArchive by remember(engine,archiveTab){mutableStateOf<List<String>?>(null)}
    fun clearSelection(){selecting=false;selected=emptySet();confirmArchive=null}
    var historyOpen by remember(engine){mutableStateOf(false)}
    var previews by remember(engine){mutableStateOf(emptyMap<String,String?>())}
    var hypeTitles by remember(engine){mutableStateOf(emptyMap<String,String?>())}
    var confirmedOpenings by remember(engine){mutableStateOf(emptySet<String>())}
    var pendingOpening by remember(engine){mutableStateOf<String?>(null)}
    var visible by remember(engine){ mutableStateOf(true) }
    var inboxReady by remember(engine,archiveTab){mutableStateOf(false)}
    var accessDenied by remember(engine,s.thread,archiveTab){mutableStateOf(false)}
    var privateEpoch by remember(engine){mutableIntStateOf(0)}
    // A new owner, thread or private-data retirement always starts a fresh viewport.
    val timeline=key(engine,s.thread,privateEpoch){rememberLazyListState()}
    val guard=remember(engine){AndroidChatContinuations()}
    val stamp=guard.route
    var tradeReady by remember(engine,s.thread,privateEpoch,stamp){mutableStateOf(false)}
    fun current()=guard.currentRoute(stamp)
    fun invalidate(){guard.invalidate();busy=false;adminBusy=false;clearSelection()}
    val scope=key(engine,s.thread,privateEpoch){rememberCoroutineScope()}
    fun forgetPrivateUi(){
        historyOpen=false;previews=emptyMap();hypeTitles=emptyMap();confirmedOpenings=emptySet();pendingOpening=null;tradeReady=false;text="";play=null;confirmDelete=null;showTerms=false
        showBlock=false;showReport=false;detail="";reason="Golpe";notice="";inboxReady=false;invalidate();privateEpoch++
    }
    fun sync(older:Boolean=false){
        val previous=s
        val next=engine.snapshot()
        val sameThread=previous.thread!=null && previous.thread==next.thread
        // Read position before publishing the new rows. A keyed list normally keeps the
        // current visible message when rows are inserted, which is correct in history
        // but would leave the reader one message behind when they were at the tail.
        val follow=sameThread && next.messages.isNotEmpty() &&
            previous.messages.lastOrNull()?.id!=next.messages.last().id &&
            !timeline.canScrollForward && !timeline.isScrollInProgress
        // Loading older pages while the "older" control itself is the first item
        // must keep the first previously loaded message, not the moved control.
        val olderAnchor=if(sameThread && older && previous.mayLoadMessages &&
            timeline.firstVisibleItemIndex==0 && !timeline.isScrollInProgress)
            previous.messages.firstOrNull()?.id else null
        s=next
        val header=if(next.mayLoadMessages)1 else 0
        if(follow) timeline.requestScrollToItem(next.messages.lastIndex+header)
        else if(olderAnchor!=null) {
            val index=next.messages.indexOfFirst{it.id==olderAnchor}
            if(index>=0)timeline.requestScrollToItem(index+header)
        }
    }
    suspend fun refresh(older:Boolean=false){
        if(!current())return
        val id=engine.snapshot().thread
        val p=(if(id==null) engine.inboxPage(older) else engine.messagePage(older))?:return
        val head=if(older)null else guard.beginHead()
        fun latest()=current() && (head==null || guard.currentHead(stamp,head))
        try {
            if(id==null){
                val detail=(service as? AndroidCommsGateway)?.inboxDetails(p.cursor,engine.archived)
                val rows=detail?.map{it.thread} ?: admin?.inboxMode(p.cursor,engine.archived) ?: service.inbox(p.cursor)
                if(!current() || !engine.inboxResult(p,rows))return
                previews=(if(older)previews else emptyMap()) + detail.orEmpty().associate{it.thread.id to it.preview}
                hypeTitles=(if(older)hypeTitles else emptyMap()) + detail.orEmpty().associate{it.thread.id.lowercase() to it.newHypeTitle}
                inboxReady=true
            } else {
                val accepted=if(!older)service.acceptedTerms() else null
                val messages=service.messages(id,p.cursor)
                if(!current() || !engine.messageResult(p,messages))return
                if(accepted!=null)engine.setTerms(accepted)
                if(!older){if(latest())tradeReady=true;sync()
                    // A rejected read-receipt write is not a confirmed read. It does not
                    // retroactively deny the earlier successful authenticated message read.
                    try{service.read(id)}catch(e:CancellationException){throw e}
                    catch(_:Exception){if(latest()){if(pendingOpening==id)pendingOpening=null;accessDenied=false;notice="Não foi possível confirmar a leitura."};return}
                    // Never mark from a mere inbox read, a stale route or an older message page.
                    val gateway=service as? AndroidCommsGateway
                    fun openingCurrent()=latest() && visible && !accessDenied && engine.snapshot().thread==id
                    if(gateway!=null && pendingOpening==id && openingCurrent()){
                        pendingOpening=null
                        // Only the atomic lease crosses into IO; never read Compose state or the session from IO.
                        val openingHead=checkNotNull(head)
                        try{if(gateway.markHypeOpened(id){guard.currentHead(stamp,openingHead)} && openingCurrent())confirmedOpenings=confirmedOpenings+id}
                        catch(e:CancellationException){throw e}
                        catch(_:Exception){if(latest()){accessDenied=false;notice="Não foi possível confirmar a abertura do hype."};return}
                    }
                }
            }
            if(!latest())return
            sync(older);if(!older){accessDenied=false;notice=""}
        } catch(e:CancellationException){engine.fail(p);throw e}
        catch(_:ChatReadDenied){if(current() && engine.denyRead(p)){forgetPrivateUi();accessDenied=true;sync();notice="Sem acesso. Toque para tentar novamente."}}
        catch(_:Exception){engine.fail(p);if(latest()){if(!older && pendingOpening==id)pendingOpening=null;sync();notice="Não foi possível atualizar. Tente novamente."}}
    }
    fun openThread(id:String,markOpening:Boolean){
        if(engine.open(id)){
            historyOpen=false;
            tradeReady=false;pendingOpening=id.lowercase().takeIf{markOpening && service is AndroidCommsGateway}
            invalidate();sync()
        }
    }
    fun back(){pendingOpening=null;tradeReady=false;invalidate();engine.back();sync()}
    BackHandler(s.thread!=null){back()}
    BackHandler(s.thread==null && selecting && !historyOpen){if(!adminBusy)clearSelection()}
    // A host-restored route is not proof that the user tapped a known new Hype.
    LaunchedEffect(engine,conversation){if(conversation!=null)openThread(conversation,false)}
    LaunchedEffect(engine,s.thread,visible,archiveTab){if(visible)refresh()}
    DisposableEffect(engine){onDispose{guard.invalidate();engine.logout()}}
    DisposableEffect(engine,context){
        fun activity(c:Context):Activity? = when(c){is Activity -> c; is ContextWrapper -> if(c.baseContext===c)null else activity(c.baseContext);else->null}
        val own=activity(context)
        val observer=object:Application.ActivityLifecycleCallbacks {
            override fun onActivityStarted(a:Activity){if(a===own && !visible){invalidate();engine.foreground();sync();visible=true}}
            override fun onActivityStopped(a:Activity){if(a===own){pendingOpening=null;clearSelection();guard.invalidate();visible=false}}
            override fun onActivityCreated(a:Activity,b:Bundle?){};override fun onActivityResumed(a:Activity){}
            override fun onActivityPaused(a:Activity){};override fun onActivitySaveInstanceState(a:Activity,b:Bundle){}
            override fun onActivityDestroyed(a:Activity){}
        }
        own?.application?.registerActivityLifecycleCallbacks(observer)
        onDispose{own?.application?.unregisterActivityLifecycleCallbacks(observer)}
    }
    DisposableEffect(engine,s.thread,visible,privateEpoch,accessDenied){
        val id=s.thread;val sub=if(visible && !accessDenied && id!=null)service.subscribe(id){scope.launch{if(current() && visible && engine.snapshot().thread==id)refresh()}} else null
        onDispose{sub?.cancel()}
    }
    if(showBlock && admin!=null)AlertDialog(onDismissRequest={if(!adminBusy)showBlock=false},title={Text("Bloquear este usuário?")},text={Text("Você não verá mais os itens desta pessoa e ela não poderá interagir com os seus.")},
        confirmButton={TextButton(enabled=!adminBusy,onClick={val thread=s.thread;if(thread!=null){adminBusy=true;scope.launch{
            try{val peer=admin.block(thread);if(!current())return@launch;onPeerBlocked(peer);showBlock=false;if(engine.snapshot().thread==thread)back();notice="Usuário bloqueado."}
            catch(e:CancellationException){throw e}catch(_:Exception){if(current())notice="Não foi possível confirmar o bloqueio."}finally{if(current())adminBusy=false}
        }}}){Text("Bloquear")}},dismissButton={TextButton(enabled=!adminBusy,onClick={showBlock=false}){Text("Cancelar")}})
    if(showReport && admin!=null)AlertDialog(onDismissRequest={if(!adminBusy)showReport=false},title={Text("Denunciar usuário")},
        text={Column(Modifier.verticalScroll(rememberScrollState())) {
            ChatSafetyRules().reasons.forEach{r->TextButton(onClick={reason=r}){Text((if(r==reason)"✓ " else "")+r)}}
            OutlinedTextField(detail,{detail=it},label={Text("Detalhes (opcional)")})
        }},confirmButton={TextButton(enabled=!adminBusy,onClick={val thread=s.thread;if(thread!=null){adminBusy=true;scope.launch{
            try{admin.report(thread,reason,detail);if(!current())return@launch;showReport=false;detail="";notice="Denúncia enviada para análise."}
            catch(e:CancellationException){throw e}catch(_:Exception){if(current())notice="Não foi possível confirmar a denúncia."}finally{if(current())adminBusy=false}
        }}}){Text("Enviar denúncia")}},dismissButton={TextButton(enabled=!adminBusy,onClick={showReport=false}){Text("Cancelar")}})
    play?.let{p->PlayMedia(p.first,p.second){play=null}}
    confirmDelete?.let{m->AlertDialog(onDismissRequest={confirmDelete=null},title={Text("Excluir sua mensagem?")},confirmButton={TextButton(onClick={
        confirmDelete=null;scope.launch{try{(service as? AndroidChatFiles)?.deleteMine(m);refresh()}catch(e:CancellationException){throw e}catch(_:Exception){if(current())notice="Não foi possível confirmar a exclusão."}}
    }){Text("Excluir")}},dismissButton={TextButton(onClick={confirmDelete=null}){Text("Cancelar")}})}
    if(showTerms)AlertDialog(onDismissRequest={showTerms=false},title={Text("Termos de uso do chat")},
        text={Text(ChatTermsCopy.text,Modifier.verticalScroll(rememberScrollState()))},confirmButton={TextButton(onClick={showTerms=false;scope.launch{try{service.acceptTerms();refresh()}catch(e:CancellationException){throw e}catch(_:Exception){if(current())notice="Não foi possível salvar seu aceite."}}}){Text("Li e aceito")}},
        dismissButton={TextButton(onClick={showTerms=false}){Text("Cancelar")}})
    val eligible=AndroidArchiveSelection.eligible(s.threads.filterNot{r->
        hypeTitles[r.id.lowercase()]!=null && r.id.lowercase() !in confirmedOpenings
    }.map{it.id})
    LaunchedEffect(eligible){selected=selected.intersect(eligible.toSet());if(eligible.isEmpty() && !adminBusy)clearSelection()}
    confirmArchive?.let{ids->
        AlertDialog(onDismissRequest={if(!adminBusy)confirmArchive=null},
            title={Text("Arquivar ${ids.size} conversa(s)?")},
            text={Text("As conversas ficam guardadas em Arquivadas. Nenhuma mensagem será excluída.")},
            confirmButton={TextButton(enabled=!adminBusy && visible && !accessDenied && !archiveTab &&
                current() && ids.all{it in eligible && it in selected},onClick={
                if(adminBusy || bulkArchive==null || !current() || !visible || accessDenied || archiveTab ||
                    ids.any{it !in eligible || it !in selected})return@TextButton
                confirmArchive=null;adminBusy=true
                scope.launch{
                    try{
                        val result=bulkArchive.archiveSelected(ids){guard.currentRoute(stamp)}
                        if(!current())return@launch
                        clearSelection();refresh()
                        if(current() && !accessDenied)notice=if(result.confirmed==result.total)
                            "${result.confirmed} conversa(s) arquivada(s)."
                        else "${result.confirmed} de ${result.total} confirmadas. Verifique a lista antes de tentar novamente."
                    }catch(e:CancellationException){throw e}
                    catch(_:Exception){if(current()){clearSelection();notice="Não foi possível confirmar o arquivamento."}}
                    finally{if(current())adminBusy=false}
                }
            },modifier=Modifier.testTag("comms.archive-confirm")){Text("Arquivar")}},
            dismissButton={TextButton(enabled=!adminBusy,onClick={confirmArchive=null}){Text("Cancelar")}})
    }
    if(historyOpen && s.thread==null && historySource!=null && !fixture){
        AndroidMissedCallHistoryScreen(historySource,visible && !accessDenied,stamp,{current()},{historyOpen=false})
        return
    }
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        if(fixture)Text("Demonstração local",style=MaterialTheme.typography.labelMedium)
        Text(if(s.thread==null)"Conversas" else s.threads.firstOrNull{it.id==s.thread}?.name?:"Conversa",style=MaterialTheme.typography.headlineMedium)
        if(s.thread==null) {
            if(historySource!=null && !fixture)TextButton(enabled=visible && !accessDenied && !adminBusy && !selecting,onClick={historyOpen=true},
                modifier=Modifier.testTag("comms.calls")){Text("Chamadas")}
            TextButton(onClick={try{context.startActivity(Intent(Intent.ACTION_SENDTO,Uri.parse("mailto:hypouapp@gmail.com")))}catch(_:android.content.ActivityNotFoundException){notice="Contato: hypouapp@gmail.com."}}){Text("Falar com o suporte")}
            if(admin!=null)TextButton(enabled=!adminBusy && !selecting,onClick={if(engine.showArchive(!archiveTab)){invalidate();archiveTab=engine.archived;sync()}}){Text(if(archiveTab)"Voltar para conversas" else "Ver arquivadas")}
            if(inboxReady && s.threads.isEmpty() && !accessDenied){
                Text(if(archiveTab)"Nenhuma conversa arquivada" else "Comece uma conversa por uma troca",style=MaterialTheme.typography.bodyLarge)
            }
            val newHypes=if(archiveTab)emptyList() else s.threads.filter{r->
                hypeTitles[r.id.lowercase()]!=null && r.id.lowercase() !in confirmedOpenings
            }
            val newIds=newHypes.map{it.id}.toSet()
            if(bulkArchive!=null && !fixture && !archiveTab && visible && inboxReady && !accessDenied && eligible.isNotEmpty()){
                if(!selecting)TextButton(enabled=!adminBusy,onClick={selecting=true},modifier=Modifier.testTag("comms.archive-select")){Text("Selecionar conversas")}
                else {
                    Text("${selected.size} selecionada(s)",style=MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                        TextButton(enabled=!adminBusy,onClick={selected=if(eligible.all{it in selected})emptySet() else eligible.toSet()},
                            modifier=Modifier.testTag("comms.archive-select-all")){Text(if(eligible.all{it in selected})"Limpar seleção" else "Selecionar visíveis")}
                        TextButton(enabled=!adminBusy,onClick={clearSelection()}){Text("Cancelar")}
                    }
                    Button(enabled=!adminBusy && selected.isNotEmpty(),onClick={
                        if(current() && !adminBusy)confirmArchive=eligible.filter{it in selected}.takeIf{it.isNotEmpty()}
                    },modifier=Modifier.testTag("comms.archive-selected")){Text("Arquivar (${selected.size})")}
                }
            }
            LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(8.dp)){
                if(newHypes.isNotEmpty())item(key="new-hypes-heading"){Text("Novos hypes",style=MaterialTheme.typography.titleMedium)}
                items(newHypes,key={it.id}){r->
                    OutlinedButton(enabled=!selecting && !adminBusy,onClick={openThread(r.id,true)},modifier=Modifier.fillMaxWidth().testTag("comms.new-hype."+r.id)){
                        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)){
                            Text(hypeTitles[r.id.lowercase()].orEmpty(),style=MaterialTheme.typography.titleMedium)
                            Text(r.name,style=MaterialTheme.typography.bodyMedium,maxLines=1,overflow=TextOverflow.Ellipsis)
                        }
                        if(r.unread>0)Badge{Text(if(r.unread==1)"1 não lida" else "${r.unread} não lidas")}
                    }
                }
                items(s.threads.filterNot{it.id in newIds},key={it.id}){r->Column{
                Surface(shape=MaterialTheme.shapes.large,color=MaterialTheme.colorScheme.surfaceContainer){
                    Row(Modifier.fillMaxWidth().clickable(enabled=!adminBusy && (!selecting || r.id in eligible),role=Role.Button,onClick={
                        if(selecting){selected=if(r.id in selected)selected-r.id else selected+r.id}
                        else openThread(r.id,false)
                    }).padding(14.dp),
                        horizontalArrangement=Arrangement.spacedBy(12.dp),verticalAlignment=Alignment.CenterVertically){
                        if(selecting && r.id in eligible)Checkbox(checked=r.id in selected,enabled=!adminBusy,onCheckedChange={checked->selected=if(checked)selected+r.id else selected-r.id},modifier=Modifier.testTag("comms.archive-choice."+r.id))
                        Column(Modifier.weight(1f)){
                            Text(r.name,style=MaterialTheme.typography.titleMedium,maxLines=1,overflow=TextOverflow.Ellipsis)
                            previews[r.id]?.let{Text(it,style=MaterialTheme.typography.bodyMedium,maxLines=1,overflow=TextOverflow.Ellipsis,color=MaterialTheme.colorScheme.onSurfaceVariant)}
                        }
                        if(r.unread>0)Badge{Text(if(r.unread==1)"1 não lida" else "${r.unread} não lidas")}
                    }
                }
                if(admin!=null && !selecting)TextButton(enabled=!adminBusy,onClick={val archive = !archiveTab;adminBusy=true;scope.launch{try{admin.archive(r.id,archive);refresh()}catch(e:CancellationException){throw e}catch(_:Exception){if(current())notice="Não foi possível confirmar a alteração."}finally{if(current())adminBusy=false}}}){Text(if(archiveTab)"Desarquivar" else "Arquivar")}
            }}
                if(s.mayLoadThreads)item{TextButton(enabled=!adminBusy && !selecting,onClick={scope.launch{refresh(true)}}){Text("Mais conversas")}}}
        } else {
            Row{TextButton(onClick={back()}){Text("Voltar")}
                if(admin!=null){TextButton(onClick={showReport=true}){Text("Denunciar")};TextButton(onClick={showBlock=true}){Text("Bloquear")}}}
            if(tradeReady && !accessDenied && visible){
                val thread=s.thread!!
                key(engine,thread,stamp){tradeControls?.invoke(thread){
                    current() && visible && tradeReady && !accessDenied && engine.snapshot().thread==thread
                }}
            }
            if(!accessDenied && s.terms==true) {
                val thread=s.thread!!
                key(engine,thread,stamp) {
                    voiceControls?.invoke(thread) {
                        current() && engine.snapshot().thread==thread && engine.snapshot().terms==true && !accessDenied
                    }
                }
            }
            LazyColumn(Modifier.weight(1f).testTag("chat.timeline"),state=timeline){
                if(s.mayLoadMessages)item(key="older-messages"){TextButton(onClick={scope.launch{refresh(true)}}){Text("Mensagens anteriores")}}
                items(s.messages,key={it.id}){m->
                    val file=service as? AndroidChatFiles
                    Column {Text(m.caption(),Modifier.padding(vertical=4.dp))
                        if(m.readAt!=null && m.sender.equals(service.account,true))Text("Lida",style=MaterialTheme.typography.labelSmall)
                        if(file!=null && !m.deleted && ChatMediaRules().ownedObject(m.mediaRef,m.thread,m.sender)!=null)TextButton(onClick={
                            scope.launch{try{val url=file.playback(m);if(current() && engine.snapshot().thread==m.thread && !accessDenied)play=url to m.kind}catch(e:CancellationException){throw e}catch(_:Exception){if(current())notice="Não foi possível abrir a mídia."}}
                        }){Text("Abrir mídia")}
                        if(file!=null && ChatMediaRules().canDelete(m,service.account))TextButton(onClick={confirmDelete=m}){Text("Excluir")}
                    }}}
            if(s.terms==false)TextButton(onClick={showTerms=true}){Text("Ler os termos para conversar")}
            if(!accessDenied && service is AndroidChatFiles)key(s.thread,privateEpoch){FilePicker(context,s.thread!!,service.account,service,s.terms==true,visible){refresh()}}
            OutlinedTextField(value=text,onValueChange={text=it},enabled=s.terms==true && s.pending==null,label={Text("Sua mensagem")},modifier=Modifier.fillMaxWidth())
            Button(enabled=!busy && s.terms==true && (s.pending!=null || text.isNotBlank()),onClick={
                val p=engine.retry()?:engine.prepareSend(text,UUID.randomUUID().toString());sync()
                if(p==null)notice="Digite de 1 a 4.000 caracteres." else {busy=true;scope.launch {
                    try { val ack=service.send(p); if(!current())return@launch; if(engine.confirm(p,ack)||engine.snapshot().pending==null){if(engine.snapshot().thread==p.thread)text=""}else{notice="Envio não confirmado."} }
                    catch(e:CancellationException){throw e} catch(_:Exception){if(current())notice="Envio não confirmado. Tente novamente."}finally{if(current()){busy=false;sync()}}
                }}
            }){Text(if(s.pending!=null)"Tentar novamente" else "Enviar")}
        }
        if(notice.isNotBlank()) TextButton(enabled=!adminBusy && !selecting,onClick={scope.launch{refresh()}}){Text(notice)}
    }
}
