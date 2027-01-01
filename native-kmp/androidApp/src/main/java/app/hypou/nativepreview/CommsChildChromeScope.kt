package app.hypou.nativepreview

import androidx.compose.runtime.*
import app.hypou.shared.Tab

/** Presentation-only exact host scope. A retired reporter cannot change the
 * new member/tab/route, and hiding navigation must not remount the child. */
internal class CommsChildChromeScope(
    private val selected:Tab,
    private val stillCurrent:()->Boolean
){
    private var live=true
    var focused by mutableStateOf(false)
        private set
    fun report(value:Boolean){
        if(live && selected==Tab.CHAT && stillCurrent())focused=value
    }
    fun retire(){live=false;focused=false}
}

private class ChromeOwnerIdentity(private val owner:Any){
    override fun equals(other:Any?)=other is ChromeOwnerIdentity && other.owner===owner
    override fun hashCode()=System.identityHashCode(owner)
}

@Composable internal fun rememberCommsChildChrome(owner:Any,selected:Tab,route:Long,
    stillCurrent:()->Boolean):CommsChildChromeScope {
    // The callback retains the exact original owner/route closure, not a
    // rememberUpdatedState of a newer route's comparator.
    val scope=remember(ChromeOwnerIdentity(owner),selected,route){CommsChildChromeScope(selected,stillCurrent)}
    DisposableEffect(scope){onDispose{scope.retire()}}
    return scope
}
