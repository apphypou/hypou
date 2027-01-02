package app.hypou.nativepreview

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.hypou.account.AndroidAccountPreferences
import app.hypou.account.AccountPreferences
import app.hypou.account.AccountScreen
import app.hypou.account.AccountEntry
import app.hypou.account.ProfileCommerceDestination
import app.hypou.account.AndroidOnboardingChoice
import app.hypou.account.AndroidOnboardingCompletion
import app.hypou.account.PendingPublicItemAuth
import app.hypou.account.GuestAuthContinuation
import app.hypou.account.AndroidSocialFlow
import app.hypou.account.AndroidBrowserSocialFlow
import app.hypou.bridge.*
import app.hypou.comms.*
import app.hypou.explore.ExploreScreenWithInternalProfile
import app.hypou.explore.ExploreScreenWithInternalProfileRootNotice
import app.hypou.explore.AndroidOwnProfileAvatar
import app.hypou.account.LocalAndroidProfileAvatar
import app.hypou.account.LocalAndroidAvatarMemberAdmission
import app.hypou.account.AndroidProfileAvatarHome
import app.hypou.explore.ProfileSavedCatalogReader
import app.hypou.explore.ProfileSavedCatalogScreen
import app.hypou.market.*
import app.hypou.shared.Tab
import kotlinx.coroutines.*
import okhttp3.HttpUrl.Companion.toHttpUrl

@Composable internal fun AuthenticatedHost(installation:InstalledHost,
    incoming:PublicItemDelivery?=null,onConsumed:(PublicItemDelivery)->Unit={},
    social:AndroidSocialFlow?=null,browser:AndroidBrowserSocialFlow?=null,
    callback:AccountCallbackDelivery?=null,callbackConsumed:(AccountCallbackDelivery)->Unit={},
    globalIncomingRead:HostGlobalIncomingReadCapability?=null) {
    val graph=installation.graph; val jobs=rememberCoroutineScope()
    val appContext=LocalContext.current.applicationContext
    val reminderStore=remember(graph,appContext){PendingProposalStore(appContext)}
    val avatarJourney=remember(graph){AvatarHostJourneyState(AndroidHostJourney(),
        listingVideoEnabled=BuildConfig.DEBUG && BuildConfig.HYPOU_STAGING_ENABLED && BuildConfig.HYPOU_ANDROID_LISTING_VIDEO_STATUS &&
            installation.androidListingVideoCredentialRevision!=null)}
    var journey by avatarJourney
    var reminderNotice by remember(graph){mutableStateOf("")}
    var reminderBinding by remember(graph){mutableStateOf<Pair<HostMember,String>?>(null)}
    fun reminderSession(origin:HostMember)=reminderBinding?.takeIf{it.first===origin}?.second
    // Public UUID + entry only. The transient first-owner fence survives anonymous authentication
    // resets/onboarding but not explicit cancel, logout, replacement, or another public route.
    var guestAuth by remember(graph){mutableStateOf<GuestAuthContinuation?>(null)}
    val tab=journey.tab
    val offerRoute=journey.routeGeneration
    val tradeRoute=journey.routeGeneration
    val voiceRoute=journey.routeGeneration
    fun transition(next:AndroidHostJourney){
        val previous=journey.member
        if(previous!=null && previous!==next.member){
            reminderStore.retire(previous.userID,reminderSession(previous));reminderBinding=null;reminderNotice=""
        }
        journey=next
    }
    fun clear() {
        if(journey.member!=null)guestAuth=null
        transition(journey.clear())
    }
    fun sync(hint:String?,onboarding:AndroidOnboardingCompletion?=null,onboardingEntry:Long?=null) {
        if(onboarding!=null && (onboardingEntry==null || hint!=onboarding.owner ||
                !journey.acceptsAnonymousAccount(onboardingEntry)))return
        transition(journey.beginRefresh(hint))
        val task=journey.generation
        val request=guestAuth?.request
        jobs.launch {
            try {
                // Read the *current* journey after the suspended graph check returns.
                val next=graph.refresh(hint)
                val eligibleOnboarding=onboarding!=null && onboardingEntry!=null &&
                    journey.generation==task && journey.acceptsAnonymousAccount(onboardingEntry)
                transition(journey.finishRefresh(task,next))
                if(next!=null && journey.member===next && journey.generation==task) {
                    val firstListing=eligibleOnboarding && onboarding?.choice==AndroidOnboardingChoice.FIRST_LISTING
                    val item=if(firstListing)null else journey.pendingGuestItem(guestAuth,request,task,next)
                    // A verified Home retires this pending slot even if owner/request mismatch.
                    // An explicit first-listing choice outranks the old guest route; Explore
                    // retains its exact same-request, same-owner continuation behavior.
                    guestAuth=null
                    if(firstListing){
                        val completed=checkNotNull(onboarding)
                        val admittedRoute=journey.routeGeneration
                        journey=journey.openOnboardingFirstListing(next,task,checkNotNull(onboardingEntry),admittedRoute,completed.owner,completed.choice)
                    }else if(item!=null){
                        val before=journey;val opened=before.resumeGuestItem(next,item)
                        if(journey===before)journey=opened
                    }
                }
            }
            catch(e:CancellationException){throw e}
            catch(_:Exception){transition(journey.failRefresh(task))}
        }
    }
    DisposableEffect(graph) {
        val obs=graph.observeInvalidation {
            if(journey.member!=null)guestAuth=null
            transition(journey.graphInvalidated())
        }
        onDispose {avatarJourney.retire();obs.cancel();journey.member?.close()}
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
            ExploreScreenWithInternalProfile(controller=guest.controller,onGuestAction={ _,id,register ->
                if(journey.member==null && journey.browseGuest && journey.routeGeneration==guestRoute) {
                    val request=PendingPublicItemAuth.create(id,if(register)AccountEntry.REGISTER else AccountEntry.LOGIN)
                    if(request!=null) {
                        guestAuth=GuestAuthContinuation(request)
                        journey=journey.leaveGuest()
                    }
                }
            },onInternalProfile={subject->
                if(callback==null && journey.member==null && journey.browseGuest && journey.routeGeneration==guestRoute &&
                    avatarJourney.openInternalPublicProfile(null,guestRoute,subject) is PublicProfilePlan.SignInRequired){
                    // Explicit login, never a saved profile delivery or cross-owner replay.
                    leaveGuest()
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
                    },
                    onAndroidOnboardingCurrent={journey.acceptsAnonymousAccount(accountEntry)},
                    onAndroidOnboardingCompleted={completion->
                        if(journey.acceptsAnonymousAccount(accountEntry))sync(completion.owner,completion,accountEntry)
                    })
            } }
            if(request!=null)TextButton(enabled=callback==null,onClick={cancelGuest()}) {Text("Cancelar e voltar a explorar")}
            HostSignInShortcuts(callbackPending=callback!=null || request!=null,
                onRestore={guestAuth=null;sync(null)},onGuest={guestAuth=null;journey=journey.enterGuest()})
        }
    } else key(current) {
        val context=LocalContext.current
        val preferences=remember(current,context) {
            val backing=AndroidAccountPreferences(context.applicationContext)
            object:AccountPreferences by backing {
                override fun setReminderDisabled(disabled:Boolean){
                    // Atomic setting+slot removal: a later re-enable cannot expose an old record.
                    val committed=reminderStore.setReminderDisabled(disabled)
                    jobs.launch(Dispatchers.Main.immediate){journey=journey.clearReminder(current)}
                    check(committed)
                }
                override fun clearPendingProposal(){
                    backing.clearPendingProposal()
                    jobs.launch(Dispatchers.Main.immediate){journey=journey.clearReminder(current)}
                }
            }
        }
        val settings=remember(current,preferences){graph.settings(preferences)}
        LaunchedEffect(current){
            // This uses the already admitted member's scoped credential source. Parsing
            // session_id only correlates a local draft; it does not authenticate the member.
            val session=try{proposalReminderSession(current.accessToken(),current.userID)}
                catch(e:CancellationException){throw e}catch(_:Exception){null}
            currentCoroutineContext().ensureActive()
            if(journey.member===current && session!=null){
                reminderBinding=current to session
                if(journey.offer==null)journey=journey.restoreReminder(current,reminderStore.load(current.userID,session))
            }
        }
        suspend fun readReminderSetting():app.hypou.account.DeviceReminderResult? {
            val session=reminderSession(current) ?: return null
            val proof=proposalReminderSession(current.accessToken(),current.userID)
            if(journey.member!==current || reminderSession(current)!=session || proof!=session || reminderStore.enabled()==null)return null
            return settings?.deviceReminder(current.userID)
        }
        val market=remember(current){AndroidMarketSession(context,installation.market(current))}
        val listingVideoTicket=avatarJourney.captureListingVideo(current,journey.routeGeneration)
        val listingVideoAccess=rememberListingVideoHostAccess(installation,current,listingVideoTicket,market)
        val chatResolver=remember(current) {
            MarketTradeChatResolver(current.userID,current.api) { current.requireCallMember(current.userID) }
        }
        val textCheckpoint=remember(current,installation){
            installation.chatTextRecovery?.let{journal->
                AndroidChatTextCheckpoint(journal,current.config.origin,current.userID,{token->proposalReminderSession(token,current.userID)}){
                    proposalReminderSession(current.accessToken(),current.userID)
                }
            }
        }
        val chat=remember(current){
            val uid=current.userID
            val auth:suspend ()->ChatIdentity={ ChatIdentity(uid,current.accessToken()) }
            val rt=AndroidChatRealtime(current.config.origin.toHttpUrl(),current.config.publishableKey,uid,auth)
            AndroidCommsGateway.withLocalAttachmentCredential(current.config.origin,current.config.publishableKey,uid,auth,rt::observe){bearer->
                current.matchesLocalCredential(uid,bearer)
            }
        }
        DisposableEffect(current) { onDispose { market.close() } }
        val pendingTradeReader=remember(current) {
            PendingTradeConfirmationNoticeReader(current.userID,current.api){current.requireCallMember(current.userID)}
        }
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
        val chromeRoute=journey.routeGeneration
        val childChrome=rememberCommsChildChrome(current,tab,chromeRoute) {
            val now=journey
            CommsChildChromeWitness(now.member,now.tab,now.routeGeneration)
        }
        val reportChildChrome=remember(childChrome){childChrome::report}
        var tradeCount by remember(current) { mutableStateOf<NavCount?>(null) }
        var refreshBadges by remember(current) { mutableStateOf(0L) }
        val chatCount=rememberNavigationUnreadBadge(graph,current,tab,journey.routeGeneration,refreshBadges,
            chat.unreadReceiptRefresh,currentJourney={journey},currentRefresh={refreshBadges})
        // Trade badge behavior remains independent of the chat receipt.
        LaunchedEffect(current,tab,refreshBadges) {
            suspend fun read(block:suspend ()->Long):NavCount = try { NavCount.Known(block()) }
                catch(_:TimeoutCancellationException){currentCoroutineContext().ensureActive();NavCount.Unavailable}
                catch(e:CancellationException){throw e} catch(_:Exception){NavCount.Unavailable}
            launch { tradeCount = read { current.navigationBadges.pendingTrades(current.userID).count } }
        }
        BackHandler(enabled = journey.onboardingFirstListing || journey.profileCommerce!=null || journey.profileSavedDetail!=null || TabTrail.previous(journey.trail) != null) {
            val before=journey
            val next=before.back()
            // A synchronous lease invalidation during a controller callback
            // must not be overwritten by an older navigation snapshot.
            if(journey===before)journey=next
        }
        val profileCommerce=journey.profileCommerce
        if(tab==Tab.EXPLORE && journey.onboardingFirstListing){
            val firstRoute=journey.routeGeneration
            Column(Modifier.fillMaxSize().safeDrawingPadding()){
                MarketProfileCommerceScreen(market,MarketProfileDestination.CREATE){
                    journey=journey.closeOnboardingFirstListing(current,firstRoute)
                }
            }
        }else if(tab==Tab.PROFILE && profileCommerce!=null){
            // The focused Profile flow has no bottom tab bar. Child listing/wish Back
            // handlers retain existing busy/unsaved review semantics before host Back.
            val profileRoute=journey.routeGeneration
            Column(Modifier.fillMaxSize().safeDrawingPadding()){
                if(profileCommerce==ProfileCommerceDestination.SAVED){
                    val reader=remember(current,profileRoute){
                        ProfileSavedCatalogReader(current.userID,profileRoute){current.profileSavedCatalog(current.userID)}
                    }
                    fun savedCurrent()=journey.member===current && journey.tab==Tab.PROFILE &&
                        journey.routeGeneration==profileRoute && journey.profileCommerce==ProfileCommerceDestination.SAVED
                    ProfileSavedCatalogScreen(reader,stillCurrent={savedCurrent()},
                        onOpen={receipt->
                            val before=journey
                            val next=before.openProfileSavedItem(current,profileRoute,receipt)
                            if(journey===before)journey=next
                        },
                        onBack={journey=journey.closeProfileCommerce(current,profileRoute)})
                }else{
                    val destination=when(profileCommerce){
                        ProfileCommerceDestination.CREATE->MarketProfileDestination.CREATE
                        ProfileCommerceDestination.ITEMS->MarketProfileDestination.ITEMS
                        ProfileCommerceDestination.WISHES->MarketProfileDestination.WISHES
                        ProfileCommerceDestination.SAVED->error("Saved Profile catalog has its own read-only renderer.")
                    }
                    CompositionLocalProvider(LocalListingVideoStatusAccess provides
                        listingVideoAccess.takeIf{destination==MarketProfileDestination.ITEMS}){
                        MarketProfileCommerceScreen(market,destination){
                            journey=journey.closeProfileCommerce(current,profileRoute)
                        }
                    }
                }
            }
        }else HypouScaffold(tab, onTab={dest ->
            if(dest==tab) refreshBadges++ else journey=journey.select(dest)
        }, chatCount=chatCount, tradeCount=tradeCount, hideChrome=childChrome.focused) {
            HostGlobalIncomingCallRoot(graph,current,globalIncomingRead,currentJourney={journey},
                routeEligible={
                    val now=journey
                    callback==null && now.member===current && !childChrome.focused && !now.onboardingFirstListing &&
                        now.profileCommerce==null && now.profileSavedDetail==null && now.offer==null && now.chatTrade==null
                },onJourney={before,next->if(journey===before)journey=next}){
            when(tab){
                Tab.EXPLORE -> Column(Modifier.fillMaxSize()) {
                    if(reminderNotice.isNotBlank())Text(reminderNotice)
                    val pending=journey.pendingReminder
                    if(pending!=null && journey.profileSavedDetail==null)key(pending) {
                        PendingProposalReminderCard(pending,current.userID,readSetting={readReminderSetting()},
                            stillCurrent={journey.member===current && journey.tab==Tab.EXPLORE &&
                                journey.routeGeneration==offerRoute && journey.pendingReminder===pending},
                            review={market.service.reviewedTarget(pending.target.listingID,pending.target.sellerID)},
                            onResume={fresh->
                                if(reminderSession(current)!=null && reminderStore.enabled()==true)
                                    journey=journey.resumeReminder(current,offerRoute,pending,fresh)
                            },
                            onDiscard={
                                if(journey.member===current && journey.tab==Tab.EXPLORE && journey.routeGeneration==offerRoute &&
                                    journey.pendingReminder===pending && reminderStore.clear(current.userID,reminderSession(current))){
                                    journey=journey.discardReminder(current,offerRoute,pending);true
                                }else false
                            },
                            onPending={if(journey.member===current && journey.tab==Tab.EXPLORE &&
                                journey.routeGeneration==offerRoute && journey.pendingReminder===pending)journey=journey.select(Tab.TRADES)})
                    }
                    Box(Modifier.weight(1f)) {
                        ExploreScreenWithInternalProfileRootNotice(controller=current.explore,onOffer={ad->
                            val chosen=journey.chooseOffer(current,offerRoute,ad)
                            if(chosen!==journey){
                                val draft=checkNotNull(chosen.pendingReminder)
                                val reminderEnabled=reminderStore.enabled()
                                if(reminderEnabled==true && reminderStore.save(current.userID,reminderSession(current),draft)){
                                    reminderNotice="";journey=chosen
                                }else if(reminderStore.clear(current.userID,reminderSession(current))){
                                    reminderNotice=if(reminderEnabled==true)"Não foi possível guardar o lembrete neste dispositivo." else ""
                                    journey=chosen.clearReminder(current)
                                }else reminderNotice="Não foi possível preparar o lembrete. Tente novamente."
                            }
                        },onSellerBlocked={peer->retireBlocked(current,peer)},
                            onProfileSavedBack=if(journey.profileSavedDetail!=null) { {
                                val before=journey
                                val next=before.closeProfileSavedDetail(current,tradeRoute)
                                if(journey===before)journey=next
                            } } else null,
                            onInternalProfile=if(journey.profileSavedDetail==null) { {subject->
                                if(callback==null && journey.member===current && journey.tab==Tab.EXPLORE &&
                                    journey.routeGeneration==offerRoute && journey.profileSavedDetail==null)
                                    avatarJourney.openInternalPublicProfile(current,offerRoute,subject)
                            } } else null,
                            onInternalProfileBack={avatarJourney.closeInternalPublicProfile(current,offerRoute)},
                            rootNotice={stillRoot->
                            fun noticeCurrent()=journey.member===current && journey.tab==Tab.EXPLORE &&
                                journey.routeGeneration==tradeRoute && journey.pendingReminder==null && journey.profileSavedDetail==null &&
                                journey.offer==null && journey.chatConversation==null && journey.chatTrade==null &&
                                reminderSession(current)!=null && reminderNotice.isBlank() && stillRoot()
                            PendingTradeConfirmationNoticeCard(pendingTradeReader,tradeRoute,refreshBadges,
                                eligible=noticeCurrent(),stillCurrent={noticeCurrent()}){receipt->
                                if(noticeCurrent())journey=journey.openPendingTradeNotice(current,tradeRoute,receipt)
                            }
                        })
                    }
                }
                Tab.TRADES -> {
                    val selected=journey.chatTrade
                    if(selected!=null)MarketChatTradeScreen(market,selected.match,chatResolver=chatResolver,
                        onOpenChat={receipt->journey=journey.openMarketChat(current,tradeRoute,receipt)},
                        onBack={journey=journey.closeChatTrade(current,tradeRoute)})
                    else CompositionLocalProvider(LocalListingVideoStatusAccess provides listingVideoAccess){
                        MarketScreen(session=market,target=journey.offer?.listingID,expectedSeller=journey.offer?.sellerID,
                        chatResolver=chatResolver,onOpenChat={receipt->journey=journey.openMarketChat(current,tradeRoute,receipt)},
                        onOfferLifecycle={target,event->
                            if(journey.member!==current || journey.tab!=Tab.TRADES || journey.routeGeneration!=tradeRoute || journey.offer?.listingID!=target)false
                            else {
                                val next=journey.offerLifecycle(current,tradeRoute,target,event)
                                when(event){
                                    MarketOfferLifecycle.DISPATCHED->{
                                        val marked=next.pendingReminder
                                        if(marked!=null && marked.target===journey.offer && marked.attempted && reminderStore.save(current.userID,reminderSession(current),marked)) {journey=next;true}
                                        else if(reminderStore.clear(current.userID,reminderSession(current))){
                                            if(marked!=null)reminderNotice="O envio será acompanhado em Trocas; lembrete indisponível."
                                            journey=next.clearReminder(current);true
                                        }else false
                                    }
                                    MarketOfferLifecycle.CONFIRMED->{reminderStore.clear(current.userID,reminderSession(current));journey=next;true}
                                    MarketOfferLifecycle.CLOSED->{if(reminderStore.clear(current.userID,reminderSession(current))){journey=next;true}else false}
                                }
                            }
                        })
                    }
                }
                Tab.CHAT -> CompositionLocalProvider(LocalAndroidCommsChildChrome provides reportChildChrome){
                    AndroidChatCaptureHost(owner=current.userID,enabled=false){
                        CommsScreen(service=chat,conversation=journey.chatConversation,fixture=false,
                            onPeerBlocked={peer->retireBlocked(current,peer)},voiceControls=voiceControls,tradeControls=tradeSlot,textCheckpoint=textCheckpoint,
                            conversationRouteSignal=journey.incomingCallRouteSignal)
                    }
                }
                Tab.PROFILE -> {
                    val editRoute=journey.routeGeneration
                    val avatarRoute=remember(current,editRoute){avatarJourney.capture(current,editRoute)}
                    val avatarSurface:@Composable (AndroidProfileAvatarHome)->Unit={ home ->
                        // Keep the original exact member/route and HOME ticket.
                        // No late callback can inherit a newer same-owner route.
                        if(home.owner==current.userID)key(home){
                            AndroidOwnProfileAvatar(home.owner,current.config.origin,current.api,editRoute,home.displayName,
                                stillCurrent={avatarRoute?.invoke()==true && home.stillVisible()},
                                ioCurrent={avatarRoute?.invoke()==true && home.ioCurrent()},
                                memberCurrent={graph.isCurrentAvatarReadMember(current,home.owner)})
                        }
                    }
                    CompositionLocalProvider(LocalAndroidProfileAvatar provides avatarSurface,
                        LocalAndroidAvatarMemberAdmission provides { owner ->
                            owner==current.userID && avatarRoute?.invoke()==true &&
                                journey.member===current && journey.tab==Tab.PROFILE &&
                                journey.routeGeneration==editRoute && journey.profileCommerce==null &&
                                graph.isCurrentAvatarReadMember(current,owner)
                        }){
                        AccountScreen(controller=graph.accountController,
                        onIdentityChanged={owner->if(journey.member===current)accountChanged(owner)},settings=settings,social=social,browser=browser,
                        profileStats=current.profileStats,onOpenCommerce={owner,destination->
                            journey=journey.openProfileCommerce(current,tradeRoute,owner,destination)
                        },onAndroidProfileEditCurrent={journey.member===current && journey.tab==Tab.PROFILE &&
                            journey.routeGeneration==editRoute && journey.profileCommerce==null})
                    }
                }
            }
        }
        }
    }
}


/** Do not manually restore or leave the account surface while an admitted callback is pending. */
@Composable internal fun HostSignInShortcuts(callbackPending:Boolean,onRestore:()->Unit,onGuest:()->Unit) {
    TextButton(onClick=onRestore,enabled=!callbackPending){Text("Continuar com a sessão atual")}
    TextButton(onClick=onGuest,enabled=!callbackPending){Text("Explorar sem entrar")}
}
