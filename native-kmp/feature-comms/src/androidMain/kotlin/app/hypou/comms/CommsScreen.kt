package app.hypou.comms

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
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
@Composable fun CommsScreen(service:CommsGateway,conversation:String?=null,fixture:Boolean=false) {
    val engine=remember(service){CommsSession(service.account)}
    var s by remember(engine){mutableStateOf(engine.snapshot())}
    var text by remember(engine,s.thread){mutableStateOf(s.pending?.content?:"")}
    var notice by remember(engine,s.thread){mutableStateOf("")};var busy by remember(engine,s.thread){mutableStateOf(false)}
    val scope=rememberCoroutineScope();val context=LocalContext.current
    var confirmDelete by remember(engine,s.thread){mutableStateOf<CommsMessage?>(null)}
    var play by remember(engine,s.thread){mutableStateOf<Pair<String,String>?>(null)}
    var showTerms by remember(engine,s.thread){mutableStateOf(false)}
    fun sync(){s=engine.snapshot()}
    suspend fun refresh(older:Boolean=false){
        val id=engine.snapshot().thread
        val p=(if(id==null) engine.inboxPage(older) else engine.messagePage(older))?:return
        try { if(id==null){engine.inboxResult(p,service.inbox(p.cursor))}else{
            if(!older){val ok=service.acceptedTerms();if(engine.snapshot().thread!=id)return;engine.setTerms(ok)}
            if(engine.messageResult(p,service.messages(id,p.cursor)) && !older)service.read(id)
        };sync();notice="" } catch(e:CancellationException){engine.fail(p);throw e} catch(_:Exception){engine.fail(p);sync();notice="Não foi possível atualizar. Tente novamente."}
    }
    fun back(){engine.back();sync()}
    BackHandler(s.thread!=null){back()}
    LaunchedEffect(engine,conversation){if(conversation!=null){engine.open(conversation);sync()}}
    var visible by remember(engine){ mutableStateOf(true) }
    LaunchedEffect(engine,s.thread,visible){if(visible)refresh()}
    DisposableEffect(engine){onDispose{engine.logout()}}
    DisposableEffect(engine,context){
        fun activity(c:Context):Activity? = when(c){is Activity -> c; is ContextWrapper -> if(c.baseContext===c)null else activity(c.baseContext);else->null}
        val own=activity(context)
        val observer=object:Application.ActivityLifecycleCallbacks {
            override fun onActivityStarted(a:Activity){if(a===own && !visible){engine.foreground();sync();visible=true}}
            override fun onActivityStopped(a:Activity){if(a===own)visible=false}
            override fun onActivityCreated(a:Activity,b:Bundle?){};override fun onActivityResumed(a:Activity){}
            override fun onActivityPaused(a:Activity){};override fun onActivitySaveInstanceState(a:Activity,b:Bundle){}
            override fun onActivityDestroyed(a:Activity){}
        }
        own?.application?.registerActivityLifecycleCallbacks(observer)
        onDispose{own?.application?.unregisterActivityLifecycleCallbacks(observer)}
    }
    DisposableEffect(engine,s.thread,visible){
        val id=s.thread;val sub=if(visible && id!=null)service.subscribe(id){scope.launch{if(visible && engine.snapshot().thread==id)refresh()}} else null
        onDispose{sub?.cancel()}
    }
    play?.let{p->PlayMedia(p.first,p.second){play=null}}
    confirmDelete?.let{m->AlertDialog(onDismissRequest={confirmDelete=null},title={Text("Excluir sua mensagem?")},confirmButton={TextButton(onClick={
        confirmDelete=null;scope.launch{try{(service as? AndroidChatFiles)?.deleteMine(m);refresh()}catch(e:CancellationException){throw e}catch(_:Exception){notice="Não foi possível confirmar a exclusão."}}
    }){Text("Excluir")}},dismissButton={TextButton(onClick={confirmDelete=null}){Text("Cancelar")}})}
    if(showTerms)AlertDialog(onDismissRequest={showTerms=false},title={Text("Termos de uso do chat")},
        text={Text(ChatTermsCopy.text,Modifier.verticalScroll(rememberScrollState()))},confirmButton={TextButton(onClick={showTerms=false;scope.launch{try{service.acceptTerms();refresh()}catch(e:CancellationException){throw e}catch(_:Exception){notice="Não foi possível salvar seu aceite."}}}){Text("Li e aceito")}},
        dismissButton={TextButton(onClick={showTerms=false}){Text("Cancelar")}})
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        if(fixture)Text("Demonstração local",style=MaterialTheme.typography.labelMedium)
        Text(if(s.thread==null)"Conversas" else s.threads.firstOrNull{it.id==s.thread}?.name?:"Conversa",style=MaterialTheme.typography.headlineMedium)
        if(s.thread==null) {
            TextButton(onClick={try{context.startActivity(Intent(Intent.ACTION_SENDTO,Uri.parse("mailto:hypouapp@gmail.com")))}catch(_:android.content.ActivityNotFoundException){notice="Contato: hypouapp@gmail.com."}}){Text("Falar com o suporte")}
            LazyColumn(Modifier.weight(1f)){items(s.threads,key={it.id}){r->TextButton(onClick={engine.open(r.id);sync()}){Text(r.name+(if(r.unread>0)" · ${r.unread} não lidas" else ""))}}
                if(s.mayLoadThreads)item{TextButton(onClick={scope.launch{refresh(true)}}){Text("Mais conversas")}}}
        } else {
            TextButton(onClick={back()}){Text("Voltar")}
            LazyColumn(Modifier.weight(1f)){if(s.mayLoadMessages)item{TextButton(onClick={scope.launch{refresh(true)}}){Text("Mensagens anteriores")}}
                items(s.messages,key={it.id}){m->
                    val file=service as? AndroidChatFiles
                    Column {Text(m.caption(),Modifier.padding(vertical=4.dp))
                        if(m.readAt!=null && m.sender.equals(service.account,true))Text("Lida",style=MaterialTheme.typography.labelSmall)
                        if(file!=null && !m.deleted && ChatMediaRules().ownedObject(m.mediaRef,m.thread,m.sender)!=null)TextButton(onClick={
                            scope.launch{try{val url=file.playback(m);if(engine.snapshot().thread==m.thread)play=url to m.kind}catch(e:CancellationException){throw e}catch(_:Exception){notice="Não foi possível abrir a mídia."}}
                        }){Text("Abrir mídia")}
                        if(file!=null && ChatMediaRules().canDelete(m,service.account))TextButton(onClick={confirmDelete=m}){Text("Excluir")}
                    }}}
            if(s.terms==false)TextButton(onClick={showTerms=true}){Text("Ler os termos para conversar")}
            if(service is AndroidChatFiles)key(s.thread){FilePicker(context,s.thread!!,service.account,service,s.terms==true){refresh()}}
            OutlinedTextField(value=text,onValueChange={text=it},enabled=s.terms==true && s.pending==null,label={Text("Sua mensagem")},modifier=Modifier.fillMaxWidth())
            Button(enabled=!busy && s.terms==true && (s.pending!=null || text.isNotBlank()),onClick={
                val p=engine.retry()?:engine.prepareSend(text,UUID.randomUUID().toString());sync()
                if(p==null)notice="Digite de 1 a 4.000 caracteres." else {busy=true;scope.launch {
                    try { val ack=service.send(p); if(engine.confirm(p,ack)||engine.snapshot().pending==null){if(engine.snapshot().thread==p.thread)text=""}else{notice="Envio não confirmado."} }
                    catch(e:CancellationException){throw e} catch(_:Exception){notice="Envio não confirmado. Tente novamente."}finally{busy=false;sync()}
                }}
            }){Text(if(s.pending!=null)"Tentar novamente" else "Enviar")}
        }
        if(notice.isNotBlank()) TextButton(onClick={scope.launch{refresh()}}){Text(notice)}
    }
}
