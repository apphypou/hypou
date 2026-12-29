package app.hypou.account

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import java.io.ByteArrayOutputStream
import java.util.UUID
import kotlin.math.*

@Composable internal fun AccountSettingsPanel(bridge:SettingsBridge,owner:String,close:()->Unit) {
    var model by remember(bridge,owner){mutableStateOf<SettingsResult?>(null)}
    var busy by remember {mutableStateOf(false)};var message by remember {mutableStateOf("")}
    var interests by remember(owner){mutableStateOf(setOf<String>())}
    var unblock by remember(owner){mutableStateOf<BlockedAccount?>(null)}
    val scope=rememberCoroutineScope();val resolver=LocalContext.current.contentResolver
    val action: (suspend ()->SettingsResult)->Unit={operation->if(!busy){busy=true;scope.launch {try{
        val r=operation();model=r;interests=r.interests.toSet();message=r.status
    }catch(e:CancellationException){throw e}catch(e:Exception){model=null;message="Não foi possível confirmar as configurações."}finally{busy=false}}} }
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()){uri:Uri?-> if(uri!=null)action {
        val jpeg=withContext(Dispatchers.IO){readAvatar(resolver,uri)}
        bridge.avatar(owner,UUID.randomUUID().toString(),jpeg)
    } }
    LaunchedEffect(bridge,owner){ action {bridge.load(owner)} }
    BackHandler { close() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
        Text("Configurações",style=MaterialTheme.typography.headlineMedium);TextButton(close){Text("Voltar")}
        if(busy)CircularProgressIndicator()
        if(message.isNotEmpty())Text(message)
        AccountDeviceReminder(bridge,owner)
        val r=model
        if(r?.ready==true) {
            Text("Interesses",style=MaterialTheme.typography.titleMedium)
            bridge.choices().forEach{item->Row{Checkbox(item in interests,{on->interests=if(on)interests+item else interests-item},enabled=!busy);Text(item)}}
            Button({action {bridge.interests(owner,interests.toList())}},enabled=!busy){Text("Salvar interesses")}
            OutlinedButton({picker.launch("image/*")},enabled=!busy){Text("Escolher foto de perfil")}
            Text("Pessoas bloqueadas",style=MaterialTheme.typography.titleMedium)
            if(r.blocked.isEmpty())Text("Nenhuma pessoa bloqueada.")
            r.blocked.forEach{user->TextButton({unblock=user},enabled=!busy){Text("Desbloquear "+user.name)}}
        } else if(!busy)Button({action {bridge.load(owner)}}){Text("Atualizar")}
    }
    unblock?.let {user->AlertDialog(onDismissRequest={unblock=null},title={Text("Desbloquear "+user.name+"?")},
        confirmButton={TextButton({unblock=null;action {bridge.unblock(owner,user.id)}}){Text("Desbloquear")}},dismissButton={TextButton({unblock=null}){Text("Cancelar")}})}
}
/** A device-local, owner-scoped preference remains available when remote profile settings fail. */
@Composable private fun AccountDeviceReminder(bridge:SettingsBridge,owner:String) {
    var result by remember(bridge,owner){mutableStateOf<DeviceReminderResult?>(null)}
    var saving by remember(bridge,owner){mutableStateOf(false)}
    var attempt by remember(bridge,owner){mutableStateOf(0)}
    val scope=rememberCoroutineScope()
    LaunchedEffect(bridge,owner,attempt){result=bridge.deviceReminder(owner)}
    val current=result
    if(current?.ready==true) {
        Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
            Switch(current.enabled,{on->if(!saving){saving=true;scope.launch {
                try{result=bridge.updateDeviceReminder(owner,on)}finally{saving=false}
            }}},enabled=!saving)
            Text("Lembrar de montar uma oferta ao voltar ao Explorar")
        }
    } else if(current!=null) {
        TextButton({result=null;attempt++}){Text("Tentar carregar o lembrete deste dispositivo")}
    }
}
/** Size-capped decode, dimension-bounded sampling and re-encoding remove location and EXIF before upload. */
private fun readAvatar(resolver:ContentResolver,uri:Uri):ByteArray {
    require(uri.scheme=="content")
    val mime=resolver.getType(uri)
    require(mime in setOf("image/jpeg","image/png","image/webp","image/heic","image/heif"))
    val limit=if(mime=="image/heic"||mime=="image/heif")15*1024*1024 else 10*1024*1024
    val raw=resolver.openInputStream(uri)!!.use { stream->
        val out=ByteArrayOutputStream(); val buffer=ByteArray(16384)
        while(true){val n=stream.read(buffer);if(n==-1)break;require(out.size()+n<=limit);out.write(buffer,0,n)};out.toByteArray()
    }
    val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true};BitmapFactory.decodeByteArray(raw,0,raw.size,bounds)
    require(bounds.outWidth in 1..65535 && bounds.outHeight in 1..65535)
    var sample=1;while(max(bounds.outWidth,bounds.outHeight)/sample>2048)sample*=2
    val bitmap=requireNotNull(BitmapFactory.decodeByteArray(raw,0,raw.size,BitmapFactory.Options().apply{inSampleSize=sample}))
    try {
        val scale=min(1.0,1280.0/max(bitmap.width,bitmap.height))
        val scaled=if(scale<1.0) Bitmap.createScaledBitmap(bitmap,max(1,(bitmap.width*scale).roundToInt()),max(1,(bitmap.height*scale).roundToInt()),true) else bitmap
        try {val out=ByteArrayOutputStream();check(scaled.compress(Bitmap.CompressFormat.JPEG,82,out));return out.toByteArray()}
        finally{if(scaled!==bitmap)scaled.recycle()}
    }finally{bitmap.recycle()}
}
