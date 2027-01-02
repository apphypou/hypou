package app.hypou.nativepreview

import androidx.compose.runtime.*
import app.hypou.shared.Tab

/** Presentation-only exact host scope. A retired reporter cannot change the
 * new member/tab/route, and hiding navigation must not remount the child. */
internal class CommsChildChromeWitness(val owner:Any?,val selected:Tab,val route:Long)

internal class CommsChildChromeScope(
    private val owner:Any,
    private val selected:Tab,
    private val route:Long,
    private val current:()->CommsChildChromeWitness
){
    private var live=true
    var focused by mutableStateOf(false)
        private set
    fun report(value:Boolean){
        if(!live || selected!=Tab.CHAT)return
        val now=current()
        if(live && now.owner===owner && now.selected==selected && now.route==route)focused=value
    }
    fun retire(){live=false;focused=false}
}

private class ChromeOwnerIdentity(private val owner:Any){
    override fun equals(other:Any?)=other is ChromeOwnerIdentity && other.owner===owner
    override fun hashCode()=System.identityHashCode(owner)
}

@Composable internal fun rememberCommsChildChrome(owner:Any,selected:Tab,route:Long,
    current:()->CommsChildChromeWitness):CommsChildChromeScope {
    // Keep the exact expected identity inside this scope, not in a caller's
    // lambda capture: strong skipping can reuse a stable equal-owner capture.
    // The caller supplies only a live snapshot, independent of expected identity.
    val scope=remember(ChromeOwnerIdentity(owner),selected,route){CommsChildChromeScope(owner,selected,route,current)}
    DisposableEffect(scope){onDispose{scope.retire()}}
    return scope
}
