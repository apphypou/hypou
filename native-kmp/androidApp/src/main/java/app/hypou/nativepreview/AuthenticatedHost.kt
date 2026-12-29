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
import app.hypou.account.AccountEntry
import app.hypou.account.PendingPublicItemAuth
import app.hypou.account.GuestAuthContinuation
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
    // Public UUID + entry only. The transient first-owner fence survives anonymous authentication
    // resets/onboarding but not explicit cancel, logout, replacement, or another public route.
    var guestAuth by remember(graph){mutableStateOf<GuestAuthContinuation?>(null)}
    val tab=journey.tab
    val offerRoute=journey.routeGeneration
    val tradeRoute=journey.routeGeneration
    val voiceRoute=journey.routeGeneration
    fun clear() {
        if(journey.member!=null)guestAuth=null
        journey=journey.clear()
    }
    fun sync(hint:String?) {
        journey=journey.beginRefresh(hint)
        val task=journey.generation
        val request=guestAuth?.request
        jobs.launch {
            try {
                // Read the *current* journey after the suspended graph check returns.
                val next=graph.refresh(hint)
                journey=journey.finishRefresh(task,next)
                if(next!=null && journey.member===next && journey.generation==task) {
                    val item=journey.pendingGuestItem(guestAuth,request,task,next)
                    // A verified Home retires this pending slot even if owner/request mismatch.
                    // Consume before a fresh read; an unavailable item never replays later.
                    guestAuth=null
                    if(item!=null)journey=journey.resumeGuestItem(next,item)
                }
            }
            catch(e:CancellationException){throw e}
            catch(_:Exception){journey=journey.failRefresh(task)}
        }
    }
    DisposableEffect(graph) {
        val obs=graph.observeInvalidation {
            if(journey.member!=null)guestAuth=null
            journey=journey.graphInvalidated()
        }
        onDispose {obs.cancel();journey.member?.close()}
    }
    // Consume exactly once. A public item may use only the present verified member or
    // the guest public reader; the pending guest pulse is discarded on identity transition.
    LaunchedEffect(graph,incoming,callback) {
        val delivery=incoming ?: return@LaunchedEffect
        // Do not queue an item click for replay across a concurrent account exchange.
        if(callback==null) {
            guestAuth=null
            journey=journey.receive(delivery)
        }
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
        if(journey.member==null && journey.browseGuest)return
        // Null means no admitted profile, including recovery or logout. Only the manual
        // Continue action may ask graph.refresh(null) to restore an existing session.
        if(owner==null)clear() else sync(owner)
    }
    fun retireBlocked(origin:HostMember,peer:String) {
        if(journey.member===origin)jobs.launch{
            if(journey.member===origin && graph.retireAfterConfirmedBlock(origin,peer) && journey.member===origin) {
                clear()
                sync(origin.userID)
            }
        }
    }
    val current=journey.member
    if(current==null && journey.browseGuest) {
        val guestRoute=journey.routeGeneration
        val guest=remember(graph){graph.guest()}
        DisposableEffect(guest){onDispose{guest.close()}}
        LaunchedEffect(guest,journey.guestDelivery) {
            val delivery=journey.guestDelivery ?: return@LaunchedEffect
            if(journey.member==null && journey.browseGuest && journey.guestDelivery==delivery) {
                guest.controller.openSharedListing(delivery.id)
                journey=journey.consumeGuest(delivery)
            }
        }
        fun leaveGuest(){guestAuth=null;journey=journey.leaveGuest()}
        BackHandler { leaveGuest() }
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            TextButton(onClick={leaveGuest()}) { Text("Voltar para entrar") }
            ExploreScreen(controller=guest.controller,onGuestAction={ _,id,register ->
                if(journey.member==null && journey.browseGuest && journey.routeGeneration==guestRoute) {
                    val request=PendingPublicItemAuth.create(id,if(register)AccountEntry.REGISTER else AccountEntry.LOGIN)
                    if(request!=null) {
                        guestAuth=GuestAuthContinuation(request)
                        journey=journey.leaveGuest()
                    }
                }
            })
        }
    } else if(current==null) {
        val request=guestAuth?.request
        val accountEntry=journey.accountEntryGeneration
        fun cancelGuest(){guestAuth=null;journey=journey.enterGuest()}
        // Inner AccountScreen's register/recovery BackHandler remains higher priority;
        // top-level anonymous Login Back cancels the public continuation.
        BackHandler(enabled=request!=null && callback==null){cancelGuest()}
        Column(Modifier.fillMaxSize().safeDrawingPadding()) { journey.error?.let { Text(it,modifier=Modifier.padding(12.dp)) }
            // Key the actual form, not just its callbacks: rapid guest→login transitions can
            // coalesce into one recomposition. Never let rememberUpdatedState rebind an old
            // AccountScreen coroutine to the callbacks of a newer account surface.
            Box(Modifier.weight(1f)) { key(accountEntry) {
                AccountScreen(controller=graph.accountController,onIdentityChanged={owner->
                    if(journey.acceptsAnonymousAccount(accountEntry))accountChanged(owner)
                },social=social,browser=browser,
                    callbackUrl=callback?.raw,onCallbackConsumed={callback?.let(callbackConsumed)},
                    initialEntry=request?.entry ?:AccountEntry.LOGIN,
                    onGuestAuthOwner={owner->
                        if(journey.acceptsAnonymousAccount(accountEntry) && request!=null && guestAuth?.request===request)
                            guestAuth=guestAuth?.observedOwner(owner)
                    },
                    onGuestAuthCancelled={
                        if(journey.acceptsAnonymousAccount(accountEntry) && request!=null && guestAuth?.request===request)guestAuth=null
                    })
            } }
            if(request!=null)TextButton(enabled=callback==null,onClick={cancelGuest()}) {Text("Cancelar e voltar a explorar")}
            HostSignInShortcuts(callbackPending=callback!=null || request!=null,
                onRestore={guestAuth=null;sync(null)},onGuest={guestAuth=null;journey=journey.enterGuest()})
        }
    } else key(current) {
        val context=LocalContext.current
        val settings = remember(current, context) { graph.settings(AndroidAccountPreferences(context.applicationContext)) }
        val market=remember(current){AndroidMarketSession(context,installation.market(current))}
        val chatResolver=remember(current) {
            MarketTradeChatResolver(current.userID,current.api) { current.requireCallMember(current.userID) }
        }
        val chat=remember(current){
            val uid=current.userID
            val auth:suspend ()->ChatIdentity={ ChatIdentity(uid,current.accessToken()) }
            val rt=AndroidChatRealtime(current.config.origin.toHttpUrl(),current.config.publishableKey,uid,auth)
            AndroidCommsGateway(current.config.origin,current.config.publishableKey,uid,auth,rt::observe)
        }
        DisposableEffect(current) { onDispose { market.close() } }
        val chatTradeResolver=remember(current) {
            MarketConversationTradeResolver(current.userID,current.api){current.requireCallMember(current.userID)}
        }
        val tradeSlot: @Composable (String,()->Boolean)->Unit = { thread,activeThread ->
            MarketChatTradeEntry(chatTradeResolver,thread,
                stillCurrent={journey.member===current && journey.tab==Tab.CHAT &&
                    journey.routeGeneration==tradeRoute && activeThread()},
                onOpenTrade={receipt->journey=journey.openChatTrade(current,tradeRoute,receipt)})
        }
        val voiceSlot: @Composable (String, () -> Boolean) -> Unit = { thread, activeThread ->
            HostVoicePanel(current,thread,voiceRoute,BuildConfig.HYPOU_ANDROID_LIVEKIT_HOST) {
                journey.member===current && journey.tab==Tab.CHAT && journey.routeGeneration==voiceRoute && activeThread()
            }
        }
        val voiceControls=voiceSlot.takeIf {
            VoiceHostPolicy.enabled(BuildConfig.DEBUG,BuildConfig.HYPOU_STAGING_ENABLED,
                BuildConfig.HYPOU_ANDROID_VOICE_SDK,BuildConfig.HYPOU_ANDROID_VOICE_ENABLED,
                BuildConfig.HYPOU_ANDROID_LIVEKIT_HOST,current.config.origin)
        }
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
                Tab.EXPLORE -> ExploreScreen(controller=current.explore,onOffer={ad->journey=journey.chooseOffer(current,offerRoute,ad)},
                    onSellerBlocked={peer->retireBlocked(current,peer)})
                Tab.TRADES -> {
                    val selected=journey.chatTrade
                    if(selected!=null)MarketChatTradeScreen(market,selected.match,chatResolver=chatResolver,
                        onOpenChat={receipt->journey=journey.openMarketChat(current,tradeRoute,receipt)},
                        onBack={journey=journey.closeChatTrade(current,tradeRoute)})
                    else MarketScreen(session=market,target=journey.offer?.listingID,expectedSeller=journey.offer?.sellerID,
                        chatResolver=chatResolver,onOpenChat={receipt->journey=journey.openMarketChat(current,tradeRoute,receipt)})
                }
                Tab.CHAT -> CommsScreen(service=chat,conversation=journey.chatConversation,fixture=false,
                    onPeerBlocked={peer->retireBlocked(current,peer)},voiceControls=voiceControls,tradeControls=tradeSlot)
                Tab.PROFILE -> AccountScreen(controller=graph.accountController,
                    onIdentityChanged={owner->if(journey.member===current)accountChanged(owner)},settings=settings,social=social,browser=browser,
                    profileStats=current.profileStats)
            }
        }
    }
}


/** Do not manually restore or leave the account surface while an admitted callback is pending. */
@Composable internal fun HostSignInShortcuts(callbackPending:Boolean,onRestore:()->Unit,onGuest:()->Unit) {
    TextButton(onClick=onRestore,enabled=!callbackPending){Text("Continuar com a sessão atual")}
    TextButton(onClick=onGuest,enabled=!callbackPending){Text("Explorar sem entrar")}
}
