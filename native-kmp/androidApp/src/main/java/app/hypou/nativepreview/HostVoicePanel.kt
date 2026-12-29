package app.hypou.nativepreview

import android.content.Context
import android.content.ContextWrapper
import androidx.activity.ComponentActivity
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import app.hypou.bridge.HostMember
import app.hypou.bridge.InactiveSession
import app.hypou.comms.AndroidVoiceSession
import app.hypou.comms.ForegroundVoicePanel

private fun activityOf(context:Context):ComponentActivity? = when(context) {
    is ComponentActivity -> context
    is ContextWrapper -> if(context.baseContext===context)null else activityOf(context.baseContext)
    else -> null
}

/** Mounted only in Comms' currently authorized detail, keyed by the host and conversation
 * route generations. Native adapter owns explicit permission request/media and local stop. */
@Composable internal fun HostVoicePanel(member:HostMember,thread:String,route:Long,
    mediaHost:String,stillSelected:()->Boolean) {
    val context=LocalContext.current
    val activity=remember(context){activityOf(context)} ?:return
    key(member,thread,route,mediaHost) {
        val scope=rememberCoroutineScope()
        val owner=member.userID
        val allowed=remember(member,thread,route,activity) {
            { activity.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) &&
                !activity.isFinishing && !activity.isDestroyed && stillSelected() }
        }
        // The exact old route closure is intentionally retained; it must never be rebound
        // to a newer conversation via rememberUpdatedState after an async operation.
        val signal=remember(member,mediaHost) { runCatching { member.voiceCallSignaling(owner,mediaHost) }.getOrNull() }
        if(signal!=null) {
            suspend fun verify() {
                if(!allowed())throw InactiveSession()
                member.requireCallMember(owner)
                if(!allowed())throw InactiveSession()
            }
            val call=remember(signal,thread,route) {
                AndroidVoiceSession.open(context,owner,signal,scope,optedIn=true,
                    foreground=allowed,requireOwner={verify()})
            }
            if(call!=null) {
                DisposableEffect(call){onDispose{call.close()}}
                ForegroundVoicePanel(call,thread,incoming={candidateThread ->
                    if(!candidateThread.equals(thread,true))throw InactiveSession()
                    verify()
                    val response=member.api.execute(VoiceHostPolicy.incomingRequest(owner,thread))
                    verify()
                    VoiceHostPolicy.incomingID(owner,thread,response)
                })
            }
        }
    }
}
