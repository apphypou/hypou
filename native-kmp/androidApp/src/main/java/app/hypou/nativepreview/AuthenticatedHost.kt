package app.hypou.nativepreview

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.hypou.account.AndroidAccountPreferences
import app.hypou.account.AccountScreen
import app.hypou.account.AndroidSocialFlow
import app.hypou.account.AndroidBrowserSocialFlow
import app.hypou.bridge.*
import app.hypou.comms.*
import app.hypou.explore.ExploreScreen
import app.hypou.market.*
import app.hypou.shared.Tab
import kotlinx.coroutines.*
import okhttp3.HttpUrl.Companion.toHttpUrl

@Composable internal fun AuthenticatedHost(installation:InstalledHost,
    incoming:PublicItemDelivery?=null,onConsumed:(PublicItemDelivery)->Unit={},
    social:AndroidSocialFlow?=null,browser:AndroidBrowserSocialFlow?=null,
    callback:AccountCallbackDelivery?=null,callbackConsumed:(AccountCallbackDelivery)->Unit={}) {
    val graph=installation.graph; val jobs=rememberCoroutineScope()
    var journey by remember(graph) { mutableStateOf(AndroidHostJourney()) }
    val tab=journey.tab
    val offerRoute=journey.routeGeneration
    fun clear() { journey=journey.clear() }
    fun sync(hint:String?) {
        journey=journey.beginRefresh(hint)
        val task=journey.generation
        jobs.launch {
            try {
                // Read the *current* journey after the suspended graph check returns.
                val next=graph.refresh(hint)
                journey=journey.finishRefresh(task,next)
            }
            catch(e:CancellationException){throw e}
            catch(_:Exception){journey=journey.failRefresh(task)}
        }
    }
    DisposableEffect(graph) { val obs=graph.observeInvalidation { clear() };onDispose {obs.cancel();journey.member?.close()} }
    // Consume exactly once. A public item may use only the present verified member or
    // the guest public reader; the pending guest pulse is discarded on identity transition.
    LaunchedEffect(graph,incoming,callback) {
        val delivery=incoming ?: return@LaunchedEffect
        // Do not queue an item click for replay across a concurrent account exchange.
        if(callback==null)journey=journey.receive(delivery)
        onConsumed(delivery)
    }
    LaunchedEffect(graph,callback) {
        val delivery=callback ?:return@LaunchedEffect
        if(journey.member!=null) {
            // No login/recovery callback may interrupt an already verified member.
            callbackConsumed(delivery)
        } else {
            journey=journey.leaveGuest()
        }
    }
    fun accountChanged(owner:String?) {
        // Null means no admitted profile, including recovery or logout. Only the manual
        // Continue action may ask graph.refresh(null) to restore an existing session.
        if(owner==null)clear() else sync(owner)
    }
    val current=journey.member
    if(current==null && journey.browseGuest) {
        val guest=remember(graph){graph.guest()}
        DisposableEffect(guest){onDispose{guest.close()}}
        LaunchedEffect(guest,journey.guestDelivery) {
            val delivery=journey.guestDelivery ?: return@LaunchedEffect
            if(journey.member==null && journey.browseGuest && journey.guestDelivery==delivery) {
                guest.controller.openSharedListing(delivery.id)
                journey=journey.consumeGuest(delivery)
            }
        }
        fun leaveGuest(){journey=journey.leaveGuest()}
        BackHandler { leaveGuest() }
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            TextButton(onClick={leaveGuest()}) { Text("Voltar para entrar") }
            ExploreScreen(controller=guest.controller,onGuestOffer={leaveGuest()},onGuestSeller={leaveGuest()})
        }
    } else if(current==null) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) { journey.error?.let { Text(it,modifier=Modifier.padding(12.dp)) }
            Box(Modifier.weight(1f)) { AccountScreen(controller=graph.accountController,onIdentityChanged={accountChanged(it)},social=social,browser=browser,
                callbackUrl=callback?.raw,onCallbackConsumed={callback?.let(callbackConsumed)}) }
            HostSignInShortcuts(callbackPending=callback!=null,onRestore={sync(null)},onGuest={journey=journey.enterGuest()})
        }
    } else key(current) {
        val context=LocalContext.current
        val settings = remember(current, context) { graph.settings(AndroidAccountPreferences(context.applicationContext)) }
        val market=remember(current){AndroidMarketSession(context,installation.market(current))}
        val chat=remember(current){
            val uid=current.userID
            val auth:suspend ()->ChatIdentity={ ChatIdentity(uid,current.accessToken()) }
            val rt=AndroidChatRealtime(current.config.origin.toHttpUrl(),current.config.publishableKey,uid,auth)
            AndroidCommsGateway(current.config.origin,current.config.publishableKey,uid,auth,rt::observe)
        }
        DisposableEffect(current) { onDispose { market.close() } }
        var chatCount by remember(current) { mutableStateOf<NavCount?>(null) }
        var tradeCount by remember(current) { mutableStateOf<NavCount?>(null) }
        var refreshBadges by remember(current) { mutableStateOf(0L) }
        // Owner-scoped jobs are cancelled when the tab or signed-in graph disappears.
        LaunchedEffect(current,tab,refreshBadges) {
            suspend fun read(block:suspend ()->Long):NavCount = try { NavCount.Known(block()) }
                catch(_:TimeoutCancellationException){currentCoroutineContext().ensureActive();NavCount.Unavailable}
                catch(e:CancellationException){throw e} catch(_:Exception){NavCount.Unavailable}
            launch { chatCount = read { current.navigationBadges.unreadMessages(current.userID).count } }
            launch { tradeCount = read { current.navigationBadges.pendingTrades(current.userID).count } }
        }
        BackHandler(enabled = TabTrail.previous(journey.trail) != null) {
            journey=journey.back()
        }
        HypouScaffold(tab, onTab={dest ->
            if(dest==tab) refreshBadges++ else journey=journey.select(dest)
        }, chatCount=chatCount, tradeCount=tradeCount) {
            when(tab){
                Tab.EXPLORE -> ExploreScreen(controller=current.explore,onOffer={ad->journey=journey.chooseOffer(current,offerRoute,ad)})
                Tab.TRADES -> MarketScreen(session=market,target=journey.offer?.listingID,expectedSeller=journey.offer?.sellerID)
                Tab.CHAT -> CommsScreen(service=chat,fixture=false,onPeerBlocked={ peer ->
                    if(journey.member===current) jobs.launch {
                        if(graph.retireAfterConfirmedBlock(current,peer) && journey.member===current) { clear();sync(current.userID) }
                    }
                })
                Tab.PROFILE -> AccountScreen(controller=graph.accountController,onIdentityChanged={accountChanged(it)},settings=settings,social=social,browser=browser)
            }
        }
    }
}


/** Do not manually restore or leave the account surface while an admitted callback is pending. */
@Composable internal fun HostSignInShortcuts(callbackPending:Boolean,onRestore:()->Unit,onGuest:()->Unit) {
    TextButton(onClick=onRestore,enabled=!callbackPending){Text("Continuar com a sessão atual")}
    TextButton(onClick=onGuest,enabled=!callbackPending){Text("Explorar sem entrar")}
}
