package app.hypou.comms

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Process
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope

/** Actual SDK factory only exists in the explicitly enabled build. An independently configured
 * staging operator flag must still be true before any voice control can appear. */
object AndroidVoiceSession {
    fun open(context:Context, owner:String, signal:CallSignaling, scope:CoroutineScope,
             optedIn:Boolean, foreground:()->Boolean, requireOwner:suspend ()->Unit):AndroidForegroundVoice? {
        if(!optedIn)return null
        val app=context.applicationContext
        return AndroidForegroundVoice(owner,signal,true,foreground,
            {app.checkPermission(Manifest.permission.RECORD_AUDIO,Process.myPid(),Process.myUid())==PackageManager.PERMISSION_GRANTED},
            SystemClock::elapsedRealtime,requireOwner,liveKitForegroundMedia(app,owner,scope))
    }
}
