package app.hypou.nativepreview

import androidx.compose.runtime.*
import app.hypou.bridge.HostGraph
import app.hypou.bridge.HostMember
import app.hypou.shared.Tab
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.StateFlow

/** Exact read-only badge scope. A same-tab receipt changes only the read
 * generation. A stale result never publishes a count, including Unavailable. */
internal class NavigationUnreadBadgeLease(
    private val graph:HostGraph,private val member:HostMember,private val tab:Tab,
    private val chatRoute:Long?,private val refresh:Long,private val receipt:Any?,
    private val currentJourney:()->AndroidHostJourney,private val currentRefresh:()->Long,
    private val currentReceipt:()->Any?,private val sourceCurrent:()->Boolean={true}
) {
    init {
        require((tab==Tab.CHAT)==(chatRoute!=null))
        require(tab==Tab.CHAT || receipt==null)
    }
    private fun matches():Boolean {
        val now=currentJourney()
        return sourceCurrent() && now.member===member && now.tab==tab && currentRefresh()==refresh &&
            (tab!=Tab.CHAT || (now.routeGeneration==chatRoute && currentReceipt()===receipt)) && sourceCurrent()
    }
    fun current():Boolean = matches() && graph.isCurrentNavigationReadMember(member,member.userID) && matches()
    suspend fun read():NavCount? {
        currentCoroutineContext().ensureActive()
        if(!current())return null
        val actual=try{NavCount.Known(member.navigationBadges.unreadMessages(member.userID).count)}
            catch(_:TimeoutCancellationException){currentCoroutineContext().ensureActive();NavCount.Unavailable}
            catch(e:CancellationException){throw e}
            catch(_:Exception){NavCount.Unavailable}
        currentCoroutineContext().ensureActive()
        return actual.takeIf{current()}
    }
}

/** The actual Host badge observation and count commit. This observes only the
 * gateway's opaque signal; it never invokes the chat PATCH or a provider. */
@Composable internal fun rememberNavigationUnreadBadge(
    graph:HostGraph,member:HostMember,tab:Tab,routeGeneration:Long,refresh:Long,
    receiptFlow:StateFlow<Any?>,currentJourney:()->AndroidHostJourney,currentRefresh:()->Long
):NavCount? {
    var count by remember(member,graph){mutableStateOf<NavCount?>(null)}
    val observedReceipt by receiptFlow.collectAsState()
    val receiptRefresh=observedReceipt.takeIf{tab==Tab.CHAT}
    val chatRoute=routeGeneration.takeIf{tab==Tab.CHAT}
    // Preserve exact live predicates even when the state changes before an
    // older effect resumes. The flow itself is stable per gateway/member.
    val latestJourney by rememberUpdatedState(currentJourney)
    val latestRefresh by rememberUpdatedState(currentRefresh)
    val latestFlow by rememberUpdatedState(receiptFlow)
    LaunchedEffect(graph,member,tab,refresh,chatRoute,receiptFlow,receiptRefresh) {
        val lease=NavigationUnreadBadgeLease(graph,member,tab,chatRoute,refresh,receiptRefresh,
            {latestJourney()},{latestRefresh()},{receiptFlow.value},{latestFlow===receiptFlow})
        val next=lease.read()
        if(next!=null && latestFlow===receiptFlow && lease.current())count=next
    }
    return count
}
