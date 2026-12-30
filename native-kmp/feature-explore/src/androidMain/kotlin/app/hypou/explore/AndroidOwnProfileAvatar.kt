package app.hypou.explore

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import app.hypou.shared.ApiTransport
import kotlinx.coroutines.CancellationException

/** Android-only renderer. The host must pass its verified HostMember
 * owner/config.origin/guarded api, key the slot on that exact member and route,
 * and capture an immutable visible Profile route predicate. Unmount when
 * leaving Profile or opening Settings so an accepted avatar change refetches.
 * No bearer, disk cache, provider, upload or arbitrary image URL here. */
@Composable
fun AndroidOwnProfileAvatar(owner:String, origin:String, api:ApiTransport, route:Long,
    displayName:String, stillCurrent:()->Boolean,ioCurrent:()->Boolean,
    memberCurrent:()->Boolean) {
    key(owner,origin,api,route) {
        val reader=remember{runCatching{OwnProfileAvatarReader(owner,origin,api)}.getOrNull()}
        var bitmap by remember{mutableStateOf<Bitmap?>(null)}
        // Both the effect and displayed bitmap belong to this immutable
        // origin callback, never a replacement same-owner route.
        val admission=remember{stillCurrent}
        val ioAdmission=remember{ioCurrent}
        val memberAdmission=remember{memberCurrent}
        fun admittedMember()=try{memberAdmission()}catch(e:CancellationException){throw e}catch(_:Exception){false}
        LaunchedEffect(reader,route){
            if(!admission() || !ioAdmission() || !admittedMember())return@LaunchedEffect
            var candidate:Bitmap?=null
            try{
                val loaded=reader?.read(owner,admission){url->
                    loadExploreBitmapScoped(url,ioAdmission,::admittedMember).also{candidate=it}
                }
                // Reader timeout/retirement can discard a transferred bitmap
                // before this point. Keep ownership until visible admission.
                if(loaded!=null && loaded===candidate && admission() && ioAdmission() && admittedMember() &&
                    admission() && ioAdmission()){
                    bitmap=loaded;candidate=null
                }
            }finally{candidate?.let{if(!it.isRecycled)it.recycle()}}
        }
        val photo=bitmap?.takeIf{admission() && ioAdmission() && admittedMember()}
        Surface(modifier=Modifier.size(80.dp).testTag("account.profile.avatar"),
            shape=CircleShape,color=MaterialTheme.colorScheme.secondaryContainer) {
            Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center){
                if(photo!=null)Image(photo.asImageBitmap(),"Foto de perfil",Modifier.fillMaxSize(),
                    contentScale=ContentScale.Crop)
                else {
                    val trimmed=displayName.trim()
                    val initial=if(trimmed.isEmpty())"?" else
                        String(Character.toChars(trimmed.codePointAt(0))).uppercase()
                    Text(initial,style=MaterialTheme.typography.headlineMedium,
                        color=MaterialTheme.colorScheme.onSecondaryContainer)
                }
            }
        }
    }
}
