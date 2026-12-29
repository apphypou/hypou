package app.hypou.comms

import android.content.Context
import kotlinx.coroutines.CoroutineScope

/** Default preview has no SDK and no callable media factory. */
@Suppress("UNUSED_PARAMETER")
object AndroidVoiceSession {
    fun open(context:Context, owner:String, signal:CallSignaling, scope:CoroutineScope,
             optedIn:Boolean, foreground:()->Boolean, requireOwner:suspend ()->Unit):AndroidForegroundVoice? = null
}
