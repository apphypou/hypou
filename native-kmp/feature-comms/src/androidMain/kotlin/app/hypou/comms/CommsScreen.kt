package app.hypou.comms

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalView
import android.view.ViewTreeObserver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.util.UUID

@Composable fun CommsScreen() { val fixture=remember{CommsFixture()}; CommsScreen(fixture,fixture=true) }
@Composable fun CommsScreen(service:CommsGateway,conversation:String?=null,fixture:Boolean=false) {
    val engine=remember(service){CommsSession(service.account)}
    var s by remember(engine){mutableStateOf(engine.snapshot())}
    var text by remember(engine,s.thread){mutableStateOf(s.pending?.content?:"")}
    var notice by remember(engine,s.thread){mutableStateOf("")};var busy by remember(engine,s.thread){mutableStateOf(false)}
    val scope=rememberCoroutineScope();val view=LocalView.current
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
    LaunchedEffect(engine,s.thread){refresh()}
    DisposableEffect(engine){onDispose{engine.logout()}}
    DisposableEffect(engine,s.thread,view){
        val id=s.thread;val sub=id?.let{service.subscribe(it){scope.launch{if(engine.snapshot().thread==it)refresh()}}}
        val listener=ViewTreeObserver.OnWindowFocusChangeListener { active-> if(active){engine.foreground();sync();scope.launch{refresh()}} }
        view.viewTreeObserver.addOnWindowFocusChangeListener(listener)
        onDispose{sub?.cancel();if(view.viewTreeObserver.isAlive)view.viewTreeObserver.removeOnWindowFocusChangeListener(listener)}
    }
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        if(fixture)Text("Demonstração local",style=MaterialTheme.typography.labelMedium)
        Text(if(s.thread==null)"Conversas" else s.threads.firstOrNull{it.id==s.thread}?.name?:"Conversa",style=MaterialTheme.typography.headlineMedium)
        if(s.thread==null) {
            LazyColumn(Modifier.weight(1f)){items(s.threads,key={it.id}){r->TextButton(onClick={engine.open(r.id);sync()}){Text(r.name+(if(r.unread>0)" · ${r.unread} não lidas" else ""))}}
                if(s.mayLoadThreads)item{TextButton(onClick={scope.launch{refresh(true)}}){Text("Mais conversas")}}}
        } else {
            TextButton(onClick={back()}){Text("Voltar")}
            LazyColumn(Modifier.weight(1f)){if(s.mayLoadMessages)item{TextButton(onClick={scope.launch{refresh(true)}}){Text("Mensagens anteriores")}}
                items(s.messages,key={it.id}){m->Text(m.caption(),Modifier.padding(vertical=4.dp))}}
            if(s.terms==false){Text(ChatTermsCopy.text);TextButton(onClick={scope.launch{try{service.acceptTerms();refresh()}catch(e:CancellationException){throw e}catch(_:Exception){notice="Não foi possível salvar seu aceite."}}}){Text("Li e aceito os termos do chat")}}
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
