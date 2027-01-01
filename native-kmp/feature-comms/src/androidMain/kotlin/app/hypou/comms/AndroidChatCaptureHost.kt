package app.hypou.comms

import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

private val captureOwnerUUID=Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")

private fun componentActivity(context:Context):ComponentActivity? {
    var candidate=context
    repeat(16){
        if(candidate is ComponentActivity)return candidate as ComponentActivity
        val wrapper=candidate as? ContextWrapper ?:return null
        val next=wrapper.baseContext ?:return null
        if(next===candidate)return null
        candidate=next
    }
    return null
}

/** Construction is not registration, a permission prompt, a recorder or an
 * Activity launch. The production wrapper always uses the stock contracts.
 * Internal test-only contracts can explicitly target a synthetic Activity. */
internal fun createAndroidChatCaptureHost(activity:ComponentActivity,owner:String,enabled:Boolean,
    cameraContract:ActivityResultContract<Uri,Boolean> = ChatPhotoTakePicture(),
    galleryContract:ActivityResultContract<Array<String>,Uri?> = ActivityResultContracts.OpenDocument()
):ChatCaptureHostConfig? {
    check(Looper.myLooper()===Looper.getMainLooper())
    if(!enabled || !captureOwnerUUID.matches(owner) || activity.isFinishing || activity.isDestroyed)return null
    val registry=activity.activityResultRegistry
    return ChatCaptureHostConfig(
        cameraPort=ChatCameraRegistryPort(registry,cameraContract),
        lifecycle=AndroidChatCaptureLifecycle(activity),
        voiceFactory={AndroidBoundVoicePort(activity,registry)},
        galleryPort=AndroidChatGalleryRegistryPort(registry,galleryContract)
    )
}

/** Native host boundary. Disabled unless a separately reviewed caller opts
 * in. Do not look up Activity/registry when disabled; no external launch,
 * provider access or microphone operation is caused by mounting. Exact
 * Activity+owner identity replacement produces a new configuration, which
 * the CommsScreen capture scope retires rather than sharing old callbacks. */
@Composable fun AndroidChatCaptureHost(owner:String,enabled:Boolean=false,content:@Composable ()->Unit){
    val context=LocalContext.current
    val activity=if(enabled)componentActivity(context) else null
    val config=remember(activity,owner,enabled){
        activity?.let{createAndroidChatCaptureHost(it,owner,enabled)}
    }
    CompositionLocalProvider(LocalChatCaptureHost provides config,content=content)
}
