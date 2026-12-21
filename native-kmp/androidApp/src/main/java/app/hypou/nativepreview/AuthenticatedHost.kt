package app.hypou.nativepreview

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.hypou.account.AccountScreen
import app.hypou.bridge.*
import app.hypou.comms.*
import app.hypou.explore.ExploreScreen
import app.hypou.market.*
import app.hypou.shared.Tab
import kotlinx.coroutines.*
import okhttp3.HttpUrl.Companion.toHttpUrl

@Composable fun AuthenticatedHost(installation:InstalledHost) {
    val graph=installation.graph; val jobs=rememberCoroutineScope()
    var member by remember(graph) { mutableStateOf<HostMember?>(null) }
    var generation by remember(graph) { mutableStateOf(0L) }
    var tab by remember(graph) { mutableStateOf(Tab.PROFILE) }
    var browseGuest by remember(graph) { mutableStateOf(false) }
    var offer by remember(graph) { mutableStateOf<ProposalTarget?>(null) }
    var error by remember(graph) { mutableStateOf<String?>(null) }
    fun clear() { generation++; member?.close();member=null;offer=null;browseGuest=false;tab=Tab.PROFILE }
    fun sync(hint:String?) {
        val task=++generation
        jobs.launch {
            try { val next=graph.refresh(hint)
                if(task!=generation) { next?.close();return@launch }
                val old=member
                if(old!=null && next!=null && old.userID==next.userID){next.close();return@launch}
                old?.close();member=next;offer=null;browseGuest=false;error=null;tab=if(next==null) Tab.PROFILE else Tab.EXPLORE
            } catch(e:CancellationException){throw e}
              catch(_:Exception){if(task==generation){clear();error="Não foi possível restaurar a sessão."}}
        }
    }
    DisposableEffect(graph) { val obs=graph.observeInvalidation { clear() };onDispose {obs.cancel();member?.close()} }
    val current=member
    if(current==null && browseGuest) {
        val guest=remember(graph){graph.guest()}
        DisposableEffect(guest){onDispose{guest.close()}}
        Column {
            TextButton(onClick={browseGuest=false}) { Text("Voltar para entrar") }
            ExploreScreen(controller=guest.controller,onGuestOffer={browseGuest=false},onGuestSeller={browseGuest=false})
        }
    } else if(current==null) {
        Column { error?.let { Text(it,modifier=Modifier.padding(12.dp)) }
            Box(Modifier.weight(1f)) { AccountScreen(controller=graph.accountController,onIdentityChanged={ sync(it) }) }
            TextButton(onClick={sync(null)}) { Text("Continuar com a sessão atual") }
            TextButton(onClick={browseGuest=true}) { Text("Explorar sem entrar") }
        }
    } else key(current) {
        val context=LocalContext.current
        val market=remember(current){AndroidMarketSession(context,installation.market(current))}
        val chat=remember(current){
            val uid=current.userID
            val auth:suspend ()->ChatIdentity={ ChatIdentity(uid,current.accessToken()) }
            val rt=AndroidChatRealtime(current.config.origin.toHttpUrl(),current.config.publishableKey,uid,auth)
            AndroidCommsGateway(current.config.origin,current.config.publishableKey,uid,auth,rt::observe)
        }
        DisposableEffect(current) { onDispose { market.close() } }
        Scaffold(bottomBar={NavigationBar { Tab.entries.forEach { dest ->
            NavigationBarItem(selected=tab==dest,onClick={tab=dest;if(dest!=Tab.TRADES)offer=null},
                icon={Text(when(dest){Tab.EXPLORE->"◎";Tab.TRADES->"⇄";Tab.CHAT->"◌";Tab.PROFILE->"○"})},
                label={Text(dest.label)})
        } } }) { padding -> Box(Modifier.fillMaxSize().padding(padding)) {
            when(tab){
                Tab.EXPLORE -> ExploreScreen(controller=current.explore,onOffer={ad->current.proposalFor(ad)?.let{offer=it;tab=Tab.TRADES}})
                Tab.TRADES -> MarketScreen(session=market,target=offer?.listingID,expectedSeller=offer?.sellerID)
                Tab.CHAT -> CommsScreen(service=chat,fixture=false,onPeerBlocked={ peer ->
                    if(member===current) jobs.launch {
                        if(graph.retireAfterConfirmedBlock(current,peer) && member===current) { clear();sync(current.userID) }
                    }
                })
                Tab.PROFILE -> AccountScreen(controller=graph.accountController,onIdentityChanged={sync(it)})
            }
        } }
    }
}
