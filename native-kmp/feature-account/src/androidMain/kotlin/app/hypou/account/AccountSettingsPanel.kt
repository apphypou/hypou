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
    // Each resource has its own result. A failed blocked-user read must not prevent an
    // interest edit, local reminder or avatar action; no success based on another endpoint.
    var blocked by remember(bridge,owner){mutableStateOf<SettingsResult?>(null)}
    var blockedBusy by remember(bridge,owner){mutableStateOf(false)}
    var unblock by remember(bridge,owner){mutableStateOf<BlockedAccount?>(null)}
    var avatarBusy by remember(bridge,owner){mutableStateOf(false)}
    var avatarMessage by remember(bridge,owner){mutableStateOf("")}
    val scope=rememberCoroutineScope();val resolver=LocalContext.current.contentResolver
    fun blockedAction(operation:suspend ()->SettingsResult){
        if(blockedBusy)return
        blockedBusy=true
        scope.launch {try{
            val r=operation();currentCoroutineContext().ensureActive();blocked=r
        }catch(e:CancellationException){throw e}
         catch(_:Exception){blocked=SettingsResult(false,emptyList(),emptyList(),false,"Não foi possível confirmar as pessoas bloqueadas.")}
         finally{blockedBusy=false}}
    }
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()){uri:Uri?->
        if(uri!=null && !avatarBusy){
            avatarBusy=true;avatarMessage=""
            scope.launch{
                try{
                    val jpeg=withContext(Dispatchers.IO){readAvatar(resolver,uri)}
                    val r=bridge.updateAvatarOnly(owner,UUID.randomUUID().toString(),jpeg)
                    currentCoroutineContext().ensureActive()
                    avatarMessage=if(r.ready)"Foto de perfil atualizada." else r.status
                }catch(e:CancellationException){throw e}
                 catch(_:Exception){avatarMessage="Não foi possível confirmar a foto de perfil."}
                 finally{avatarBusy=false}
            }
        }
    }
    BackHandler { close() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
        Text("Configurações",style=MaterialTheme.typography.headlineMedium);TextButton(close){Text("Voltar")}
        AccountDeviceReminder(bridge,owner)
        AccountInterestSettings(bridge,owner)
        if(avatarBusy)CircularProgressIndicator()
        OutlinedButton({picker.launch("image/*")},enabled=!avatarBusy){Text("Escolher foto de perfil")}
        if(avatarMessage.isNotEmpty())Text(avatarMessage)
        Text("Pessoas bloqueadas",style=MaterialTheme.typography.titleMedium)
        val r=blocked
        if(blockedBusy)CircularProgressIndicator()
        if(r?.ready==true){
            if(r.blocked.isEmpty())Text("Nenhuma pessoa bloqueada.")
            r.blocked.forEach{user->TextButton({unblock=user},enabled=!blockedBusy){Text("Desbloquear "+user.name)}}
        }else if(!blockedBusy){
            if(r!=null)Text(r.status)
            TextButton({blockedAction {bridge.blockedPeople(owner)}}){Text(if(r==null)"Ver pessoas bloqueadas" else "Atualizar pessoas bloqueadas")}
        }
        key(bridge,owner){AccountInformationSettings()}
    }
    unblock?.let {user->AlertDialog(onDismissRequest={unblock=null},title={Text("Desbloquear "+user.name+"?")},
        confirmButton={TextButton({unblock=null;blockedAction {bridge.confirmUnblock(owner,user.id)}},enabled=!blockedBusy){Text("Desbloquear")}},
        dismissButton={TextButton({unblock=null}){Text("Cancelar")}})}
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
