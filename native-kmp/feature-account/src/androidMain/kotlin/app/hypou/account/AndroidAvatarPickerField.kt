package app.hypou.account

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import java.io.ByteArrayInputStream
import java.io.OutputStream
import java.io.InputStream
import java.lang.ref.WeakReference
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.*
import kotlin.math.*

/** Only the image-byte source may be replaced in instrumentation; the
 * production per-attempt registry path is exercised with a fake registry.
 * No file path, persistent grant or arbitrary URL. */
internal interface AndroidAvatarImageFixture{
    fun mime(uri:Uri):String?
    fun open(uri:Uri):InputStream?
}
internal val LocalAndroidAvatarImageFixture=staticCompositionLocalOf<AndroidAvatarImageFixture?>{null}
/** Only the actual authenticated host provides its exact member/route
 * witness. No fallback based solely on an AccountScreen owner string. */
val LocalAndroidAvatarMemberAdmission=staticCompositionLocalOf<((String)->Boolean)?>{null}

internal class AndroidAvatarLocalTicket {
    private val live=AtomicBoolean(true)
    fun current()=live.get()
    fun retire(){live.set(false)}
}
internal class AndroidAvatarSelection(val draft:AndroidAvatarDraft,val current:()->Boolean)
internal class AndroidPreparedAvatar(val draft:AndroidAvatarDraft,val preview:Bitmap){
    fun destroy(){draft.destroy();if(!preview.isRecycled)preview.recycle()}
}
private class WipeOutput:OutputStream(){
    private val bytes=ByteArray(3*1024*1024)
    private var count=0
    override fun write(b:Int){check(count<bytes.size);bytes[count++]=b.toByte()}
    override fun write(b:ByteArray,off:Int,len:Int){
        check(off>=0 && len>=0 && off<=b.size-len && len<=bytes.size-count)
        b.copyInto(bytes,count,off,off+len);count+=len
    }
    fun toByteArray()=bytes.copyOf(count)
    fun wipe(){bytes.fill(0);count=0}
}
/** Main-only, process-local weak quarantine. If launcher dispatch throws,
 * unregister is not evidence that the OS discarded the request. Never
 * allocate another avatar launch on that exact registry until its exact
 * callback is observed; a replacement registry is separately eligible.
 * No strong Activity/registry reference or user data is retained. */
private object AndroidAvatarRegistryQuarantine {
    private class Entry(registry:ActivityResultRegistry,val key:String){
        val registry=WeakReference(registry)
    }
    private val entries=mutableListOf<Entry>()
    fun held(registry:ActivityResultRegistry):Boolean{
        entries.removeAll{it.registry.get()==null}
        return entries.any{it.registry.get()===registry}
    }
    fun hold(registry:ActivityResultRegistry,key:String){
        if(!held(registry))entries+=Entry(registry,key)
    }
    fun exactResult(registry:ActivityResultRegistry,key:String){
        entries.removeAll{it.registry.get()==null || (it.registry.get()===registry && it.key==key)}
    }
}
private class AndroidAvatarPickerAttempt(val ticket:Any,val admission:()->Boolean){
    val key="account-avatar-"+UUID.randomUUID().toString()
    var dispatchAttempted=false // Main-only; never regress on effect restart.
}
/** Compose keys compare equals(). Explicit identity here prevents an
 * equal-but-replaced registry/activity/source from inheriting an old launch. */
private class AndroidAvatarPickerConfiguration(
    val owner:String,val form:Any,val activity:Any?,val registry:Any?,val resolver:Any,val fixture:Any?
){
    override fun equals(other:Any?)=other is AndroidAvatarPickerConfiguration && owner==other.owner &&
        form===other.form && activity===other.activity && registry===other.registry &&
        resolver===other.resolver && fixture===other.fixture
    override fun hashCode():Int {
        var hash=owner.hashCode()
        for(value in listOf(form,activity,registry,resolver,fixture))hash=31*hash+System.identityHashCode(value)
        return hash
    }
}

/** Raw bytes are bounded and wiped, decoded dimensions sampled, only EXIF
 * orientation read; pixels are re-encoded then all APP/COM metadata removed.
 * The returned preview and JPEG are separately owned, never logged/stored. */
internal suspend fun prepareAndroidAvatar(
    uri:Uri,mime:(Uri)->String?,open:(Uri)->InputStream?,ticket:AndroidAvatarLocalTicket,id:String
):AndroidPreparedAvatar {
    suspend fun current(){currentCoroutineContext().ensureActive();require(ticket.current())}
    current();require(uri.scheme=="content" && !uri.authority.isNullOrBlank())
    val type=mime(uri)
    require(type in setOf("image/jpeg","image/png","image/webp","image/heic","image/heif"))
    val limit=if(type=="image/heic" || type=="image/heif")15*1024*1024 else 10*1024*1024
    val input=ByteArray(limit+1)
    var used=0
    try{
        current()
        requireNotNull(open(uri)).use{stream->
            while(used<input.size){
                current()
                val count=stream.read(input,used,min(16384,input.size-used))
                if(count==-1)break
                require(count>0 && count<=input.size-used);used+=count
            }
        }
        require(used in 1..limit);current()
        val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true}
        BitmapFactory.decodeByteArray(input,0,used,bounds)
        require(bounds.outWidth in 1..65535 && bounds.outHeight in 1..65535)
        var sample=1
        while(max(bounds.outWidth,bounds.outHeight)/sample>2048 || 
            (bounds.outWidth.toLong()/sample)*(bounds.outHeight.toLong()/sample)>4_194_304L)sample*=2
        current()
        val decoded=requireNotNull(BitmapFactory.decodeByteArray(input,0,used,BitmapFactory.Options().apply{inSampleSize=sample}))
        try{
            require(decoded.width in 1..4096 && decoded.height in 1..4096 && decoded.width.toLong()*decoded.height<=4_194_304L)
            val orientation=runCatching{ExifInterface(ByteArrayInputStream(input,0,used))
                .getAttributeInt(ExifInterface.TAG_ORIENTATION,ExifInterface.ORIENTATION_NORMAL)}.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
            val matrix=Matrix()
            when(orientation){
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL->matrix.setScale(-1f,1f)
                ExifInterface.ORIENTATION_ROTATE_180->matrix.setRotate(180f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL->{matrix.setRotate(180f);matrix.postScale(-1f,1f)}
                ExifInterface.ORIENTATION_TRANSPOSE->{matrix.setRotate(90f);matrix.postScale(-1f,1f)}
                ExifInterface.ORIENTATION_ROTATE_90->matrix.setRotate(90f)
                ExifInterface.ORIENTATION_TRANSVERSE->{matrix.setRotate(-90f);matrix.postScale(-1f,1f)}
                ExifInterface.ORIENTATION_ROTATE_270->matrix.setRotate(-90f)
            }
            val oriented=if(matrix.isIdentity)decoded else Bitmap.createBitmap(decoded,0,0,decoded.width,decoded.height,matrix,true)
            try{
                current()
                val factor=min(1.0,1280.0/max(oriented.width,oriented.height))
                val scaled=if(factor<1.0)Bitmap.createScaledBitmap(oriented,max(1,(oriented.width*factor).roundToInt()),
                    max(1,(oriented.height*factor).roundToInt()),true) else oriented
                try{
                    current()
                    val output=WipeOutput()
                    try{
                        check(scaled.compress(Bitmap.CompressFormat.JPEG,82,output))
                        val encoded=output.toByteArray()
                        try{
                            current()
                            val draft=requireNotNull(AndroidAvatarDraft.fromReencodedJpeg(id,encoded))
                            var preview:Bitmap?=null
                            try{
                                val sanitized=requireNotNull(draft.copyPayload())
                                try{preview=requireNotNull(BitmapFactory.decodeByteArray(sanitized,0,sanitized.size))}
                                finally{sanitized.fill(0)}
                                current()
                                return AndroidPreparedAvatar(draft,checkNotNull(preview)).also{preview=null}
                            }catch(e:Throwable){draft.destroy();preview?.recycle();throw e}
                        }finally{encoded.fill(0)}
                    }finally{output.wipe()}
                }finally{if(scaled!==oriented)scaled.recycle()}
            }finally{if(oriented!==decoded)oriented.recycle()}
        }finally{decoded.recycle()}
    }finally{input.fill(0)}
}

/** Pick and preview locally; never send a photo merely because the OS picker
 * returned. An explicit Save or onboarding Continue is a separate lease. */
@Composable internal fun AndroidAvatarPickerField(
    owner:String,formKey:Any,activity:LifecycleOwner?,enabled:Boolean,routeCurrent:()->Boolean,
    onSelection:(AndroidAvatarSelection?)->Unit,onSave:((AndroidAvatarSelection)->Unit)?,
    onboarding:Boolean,onPending:(Boolean)->Unit={}
) {
    val fixture=LocalAndroidAvatarImageFixture.current
    val registry=LocalActivityResultRegistryOwner.current?.activityResultRegistry
    val resolver:ContentResolver=LocalContext.current.contentResolver
    val configuration=AndroidAvatarPickerConfiguration(owner,formKey,activity,registry,resolver,fixture)
    val selectionFence=remember(configuration){AndroidRegionQueryFence()}
    val latestFence by rememberUpdatedState(selectionFence)
    var launched by remember(selectionFence){mutableStateOf<AndroidAvatarPickerAttempt?>(null)}
    var pending by remember(selectionFence){mutableStateOf<Pair<AndroidAvatarPickerAttempt,Uri>?>(null)}
    var prepared by remember(selectionFence){mutableStateOf<AndroidPreparedAvatar?>(null)}
    var acceptedSelection by remember(selectionFence){mutableStateOf<AndroidAvatarSelection?>(null)}
    var preparing by remember(selectionFence){mutableStateOf(false)}
    var message by remember(selectionFence){mutableStateOf("")}
    var foreground by remember(activity){mutableStateOf(activity?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED)==true)}
    val localPreparation=remember(selectionFence){arrayOfNulls<AndroidAvatarLocalTicket>(1)}
    val latestRoute by rememberUpdatedState(routeCurrent)
    val latestEnabled by rememberUpdatedState(enabled)
    fun deliver(attempt:AndroidAvatarPickerAttempt,uri:Uri?){
        if(latestFence!==selectionFence || !selectionFence.current(attempt.ticket) || attempt!==launched || !attempt.admission() || !latestRoute())return
        launched=null
        if(uri!=null && uri.scheme=="content" && !uri.authority.isNullOrBlank()){
            pending=attempt to uri;message=""
        }else onPending(false)
    }
    // The registry key and result callback are minted for ONE immutable
    // launch. An old OS result cannot inherit a newly selected form/ticket.
    val registered=launched
    DisposableEffect(registered,registry,fixture,selectionFence){
        var launcher:ActivityResultLauncher<String>?=null
        if(latestFence===selectionFence && registered!=null && !registered.dispatchAttempted && selectionFence.current(registered.ticket) && registered===launched){
            if(registry==null || !foreground || !latestEnabled || !registered.admission() || !latestRoute()){
                launched=null;onPending(false);message="Não foi possível abrir o seletor de fotos."
            }else if(AndroidAvatarRegistryQuarantine.held(registry)){
                launched=null;onPending(false);message="Há uma seleção não confirmada. Feche e reabra para tentar novamente."
            }else{
                try{
                    launcher=registry.register(registered.key,ActivityResultContracts.GetContent()){uri:Uri?->
                        AndroidAvatarRegistryQuarantine.exactResult(registry,registered.key)
                        deliver(registered,uri)
                    }
                }catch(_:Exception){
                    // Registration failed before any launcher was invoked.
                    if(launched===registered){launched=null;onPending(false);message="Não foi possível abrir o seletor de fotos."}
                }
                if(latestFence===selectionFence && launcher!=null && launched===registered && selectionFence.current(registered.ticket) &&
                    foreground && latestEnabled && registered.admission() && latestRoute()){
                    registered.dispatchAttempted=true
                    try{launcher.launch("image/*")}
                    catch(_:Exception){
                        // Dispatch outcome is unknown. Do not reuse this key
                        // or enable a second launch; its exact result or route
                        // disposal is the only retirement.
                        if(launched===registered){
                            AndroidAvatarRegistryQuarantine.hold(registry,registered.key)
                            message="Não foi possível confirmar a abertura. Feche e reabra para tentar novamente."
                        }
                    }
                }else if(launched===registered){
                    // The registered launcher was never invoked.
                    launched=null;onPending(false)
                }
            }
        }
        onDispose{launcher?.unregister()}
    }
    DisposableEffect(selectionFence,activity){
        // A new exact configuration starts with no draft or pending claim.
        // Old cleanup may release resources but cannot reset the new state.
        if(latestFence===selectionFence){onPending(false);onSelection(null)}
        val observer=LifecycleEventObserver{_,event->
            if(event==Lifecycle.Event.ON_RESUME)foreground=true
            if(event in setOf(Lifecycle.Event.ON_PAUSE,Lifecycle.Event.ON_STOP,Lifecycle.Event.ON_DESTROY)){
                foreground=false
                // The native picker itself temporarily pauses the Activity.
                // Preserve only its outstanding selection; never a read/save
                // preparation already running when foreground is lost.
                if(localPreparation[0]!=null){localPreparation[0]?.retire();localPreparation[0]=null;pending=null;preparing=false
                    if(latestFence===selectionFence)onPending(false)}
                if(event==Lifecycle.Event.ON_DESTROY){selectionFence.retire();launched=null;pending=null
                    if(latestFence===selectionFence)onPending(false)}
            }
        }
        activity?.lifecycle?.addObserver(observer)
        onDispose{
            activity?.lifecycle?.removeObserver(observer);selectionFence.retire()
            localPreparation[0]?.retire();localPreparation[0]=null
            if(latestFence===selectionFence){onPending(false);onSelection(null)}
        }
    }
    val displayed=prepared
    DisposableEffect(displayed){onDispose{displayed?.destroy()}}
    LaunchedEffect(pending,foreground,selectionFence){
        val candidate=pending ?:return@LaunchedEffect
        if(latestFence!==selectionFence || !foreground || !latestEnabled || !latestRoute() || !selectionFence.current(candidate.first.ticket) || !candidate.first.admission())return@LaunchedEffect
        val ticket=AndroidAvatarLocalTicket();localPreparation[0]=ticket;preparing=true
        val handoff=AtomicReference<AndroidPreparedAvatar?>(null)
        try{
            val owned=withContext(Dispatchers.IO){
                prepareAndroidAvatar(candidate.second,
                    {if(fixture!=null)fixture.mime(it) else resolver.getType(it)},
                    {if(fixture!=null)fixture.open(it) else resolver.openInputStream(it)},
                    ticket,UUID.randomUUID().toString()).also{handoff.set(it)}
            }
            if(latestFence===selectionFence && ticket.current() && foreground && latestEnabled && latestRoute() && selectionFence.current(candidate.first.ticket) && candidate.first.admission()){
                if(handoff.compareAndSet(owned,null)){
                    prepared=owned
                    val selection=AndroidAvatarSelection(owned.draft){
                        latestFence===selectionFence && selectionFence.current(candidate.first.ticket) && candidate.first.admission() &&
                            latestRoute() && prepared===owned
                    }
                    acceptedSelection=selection;onSelection(selection)
                }
            }
        }catch(e:CancellationException){throw e}
        catch(_:Exception){
            if(latestFence===selectionFence && ticket.current() && foreground && latestRoute() && selectionFence.current(candidate.first.ticket) && candidate.first.admission())message="Não foi possível preparar a foto."
        }finally{
            handoff.getAndSet(null)?.destroy()
            if(localPreparation[0]===ticket){localPreparation[0]=null;preparing=false;pending=null
                if(latestFence===selectionFence)onPending(false)}
        }
    }
    Column(verticalArrangement=Arrangement.spacedBy(6.dp)){
        val current=prepared
        if(current!=null){
            Image(bitmap=current.preview.asImageBitmap(),contentDescription="Prévia da foto de perfil",
                modifier=Modifier.size(88.dp).clip(CircleShape).testTag("account.avatar.preview"),contentScale=ContentScale.Crop)
        }
        OutlinedButton(onClick={
            if(latestFence!==selectionFence || !foreground || !enabled || !latestRoute() || launched!=null || preparing || pending!=null)return@OutlinedButton
            if(registry!=null && AndroidAvatarRegistryQuarantine.held(registry)){
                message="Há uma seleção não confirmada. Feche e reabra para tentar novamente."
                return@OutlinedButton
            }
            // A fresh explicit selection retires the previous draft before
            // dispatch. An unresolved picker can never save the old image.
            prepared=null;acceptedSelection=null;onSelection(null);onPending(true)
            val attempt=AndroidAvatarPickerAttempt(selectionFence.advance(),routeCurrent);launched=attempt

        },enabled=enabled && !preparing && launched==null && pending==null,modifier=Modifier.testTag("account.avatar.pick")){
            Text(if(onboarding)"Adicionar foto (opcional)" else "Alterar foto de perfil")
        }
        if(preparing)CircularProgressIndicator()
        if(current!=null){
            Text(if(onboarding)"A foto será enviada ao continuar." else "A foto será enviada somente ao salvar.",style=MaterialTheme.typography.bodySmall)
            TextButton(onClick={
                if(latestFence!==selectionFence || !enabled || !foreground || !latestRoute() || launched!=null || pending!=null || preparing)return@TextButton
                prepared=null;acceptedSelection=null;onSelection(null)
            },enabled=enabled && launched==null && pending==null && !preparing,modifier=Modifier.testTag("account.avatar.remove")){Text("Remover seleção")}
            if(onSave!=null){
                val selection=acceptedSelection
                Button(onClick={
                    if(enabled && foreground && latestRoute() && prepared===current && selection!=null &&
                        acceptedSelection===selection && selection.current() && launched==null && pending==null && !preparing)onSave(selection)
                },enabled=enabled && selection?.current()==true && !preparing && launched==null && pending==null,
                    modifier=Modifier.testTag("account.avatar.save")){Text("Salvar foto")}
            }
        }
        if(message.isNotEmpty())Text(message)
    }
}

/** Settings reuses the same explicitly confirmed Android avatar lane. The
 * older picker callback no longer bypasses this owner/form write hold. */
@Composable internal fun AndroidSettingsAvatarEditor(
    controller:AccountController,owner:String,activity:LifecycleOwner?,routeCurrent:()->Boolean,onConfirmed:()->Unit
){
    val scope=rememberCoroutineScope()
    val form=remember(controller,owner,activity){AndroidAccountActionFormLease()}
    var selected by remember(form){mutableStateOf<AndroidAvatarSelection?>(null)}
    var busy by remember(form){mutableStateOf(false)}
    var notice by remember(form){mutableStateOf("")}
    var generation by remember(form){mutableIntStateOf(0)}
    fun foreground()=activity?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED)==true
    DisposableEffect(form,activity){
        val observer=LifecycleEventObserver{_,event->
            if(event in setOf(Lifecycle.Event.ON_PAUSE,Lifecycle.Event.ON_STOP,Lifecycle.Event.ON_DESTROY)){
                if(event==Lifecycle.Event.ON_DESTROY)form.retire() else form.advance()
            }
        }
        activity?.lifecycle?.addObserver(observer)
        onDispose{activity?.lifecycle?.removeObserver(observer);form.retire()}
    }
    key(generation){
        AndroidAvatarPickerField(owner,form,activity,!busy,routeCurrent,
            onSelection={selected=it;if(it!=null)notice=""},onSave={selection->
                if(!busy && foreground() && routeCurrent() && selected===selection && selection.current()){
                    val ticket=form.capture()
                    fun current()=form.current(ticket) && foreground() && routeCurrent() && selected===selection && selection.current()
                    busy=true
                    scope.launch{
                        try{
                            val result=controller.saveAndroidAvatar(owner,selection.draft,true,::current)
                            if(current()){
                                notice=result.status
                                if(result.confirmed){selected=null;generation++;onConfirmed()}
                            }
                        }catch(e:CancellationException){throw e}
                        finally{busy=false}
                    }
                }
            },onboarding=false,onPending={if(it)notice=""})
    }
    if(notice.isNotEmpty())Text(notice,modifier=Modifier.testTag("account.avatar.status"))
}
