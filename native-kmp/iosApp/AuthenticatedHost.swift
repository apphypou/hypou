import Foundation
import SwiftUI
import HypouShared
import HypouComms
import HypouMarket
#if DEBUG && HYPOU_STAGING_VOICE_ADAPTER
import UIKit
import HypouLiveKitRooms
#endif

@MainActor final class LiveHostState: ObservableObject {
    let installation: InstalledHost?
    private(set) var settings: SettingsBridge?
    @Published private(set) var setupFailed=false
    private var preparing=false
    private var pushJournal:NativeAccountVault?
    private(set) var pushEnabled=false
    private var pendingVault: NativeAccountVault?
    private(set) var linksRequested=false
    @Published private(set) var ready=false
    @Published private(set) var linkIssue=false
    let issue: String?
    func prepare() async {
        guard !ready,!preparing else{return};preparing=true;defer{preparing=false}
        if let installation,let pushJournal {
            // Install the journal for logout cleanup even when new enrollment is switched off.
            do {try await installation.graph.account.configurePushJournal(journal:AccountVaultFromCallbacks(callbacks:pushJournal))}
            catch {pushEnabled=false;setupFailed=true;return} // never expose auth UI if cleanup cannot be installed
        }
        if let installation, let pendingVault,linksRequested {
            do {try await installation.graph.enablePreviewLinks(pending:AccountVaultFromCallbacks(callbacks:pendingVault),factory:NativeAccountPKCE())}
            catch {linkIssue=true}
        }
        ready=true
    }
    init(bundle: Bundle = .main) {
        #if DEBUG
        if ProcessInfo.processInfo.arguments.contains("--qa-offline-fixtures") {
            installation=nil; issue=nil; return
        }
        #endif
        guard bundle.object(forInfoDictionaryKey:"HypouStagingEnabled") as? String == "YES" else {
            installation=nil;issue=nil;return
        }
        do {
            guard let host=bundle.object(forInfoDictionaryKey:"HypouStagingHost") as? String,
                  let key=bundle.object(forInfoDictionaryKey:"HypouStagingPublicKey") as? String else {throw HostSetup.invalid}
            let vault=try NativeAccountVault(namespace:host.replacingOccurrences(of:".",with:"_"))
            pushJournal=try NativeAccountVault(namespace:host.replacingOccurrences(of:".",with:"_"),pushJournal:true)
            #if DEBUG
            pushEnabled=bundle.object(forInfoDictionaryKey:"HypouStagingPushEnabled") as? String == "YES"
            #endif
            guard let suite=UserDefaults(suiteName:"app.hypou.preview."+host) else {throw HostSetup.invalid}
            #if DEBUG
            linksRequested=bundle.object(forInfoDictionaryKey:"HypouPreviewEmailLinks") as? Bool == true
            if linksRequested {
                // Project-specific namespaces and non-boundary joins cannot alias the session namespace.
                let slug=host.replacingOccurrences(of:".",with:"_")
                guard slug.count<=61 else {throw HostSetup.invalid}
                pendingVault=try NativeAccountVault(namespace:"_p_"+slug)
            }
            #endif
            let graph=try AppleHosts.shared.open(host:host,key:key,vault:AccountVaultFromCallbacks(callbacks:vault))
            settings=graph.graph.settings(preferences:AccountPreferencesFromCallbacks(callbacks:NativeAccountPreferences(defaults:suite)))
            installation=graph;issue=nil
        } catch {
            installation=nil;issue="Configuração de homologação inválida. Nenhuma conta foi conectada."
        }
    }
}
private enum HostSetup: Error { case invalid }
private final class RejectRedirects: NSObject, URLSessionTaskDelegate {
    func urlSession(_ session:URLSession, task:URLSessionTask,willPerformHTTPRedirection response:HTTPURLResponse,
                    newRequest request:URLRequest, completionHandler:@escaping(URLRequest?)->Void){completionHandler(nil)}
}

@MainActor final class HostSceneCallbacks:ObservableObject {
    let route=HostSceneRoute()
    @Published var url:URL?
    @Published private(set) var receipt:UInt64=0
    func receive(_ value:URL){
        route.selectAccount()
        receipt=route.revision
        url=value
    }
}

@MainActor final class MemberViews: Identifiable {
    let id=UUID()
    var routeAtAdmission:UInt64?
    var initialChoice:HostJourneyChoice?
    var choiceToReconfirm:HostJourneyChoice?
    let member: HostMember
    let market: MarketDeviceSession
    let chat: SupabaseChatService
    lazy var ingress=IOSChatIngress(authority:chat)
    private let http: URLSession
    init(member: HostMember, installation:InstalledHost) throws {
        guard let uid=UUID(uuidString:member.userID),let url=URL(string:member.config.origin) else { throw HostSetup.invalid }
        self.member=member
        market=try MarketDeviceSession(owner:uid,factory:installation.market(member:member))
        let policy=URLSessionConfiguration.ephemeral
        policy.httpShouldSetCookies=false;policy.httpCookieStorage=nil;policy.urlCache=nil
        http=URLSession(configuration:policy,delegate:RejectRedirects(),delegateQueue:nil)
        chat=try SupabaseChatService(baseURL:url,publishableKey:member.config.publishableKey,userID:uid,session:http) {
            ChatCredentials(userID:uid,accessToken:try await member.accessToken())
        }
    }
    /// Normal builds do not link the SDK or instantiate a call configuration.
    func stagingVoice(stillCurrent:@escaping @MainActor ()->Bool,
                      bundle:Bundle = .main)->CommsCallConfiguration? {
        #if DEBUG && HYPOU_STAGING_VOICE_ADAPTER
        guard let owner=UUID(uuidString:member.userID),
              let stagingHost=bundle.object(forInfoDictionaryKey:"HypouStagingHost") as? String,
              let host=bundle.object(forInfoDictionaryKey:"HypouStagingLiveKitHost") as? String,
              member.config.origin=="https://"+stagingHost,
              let config=VoiceStagingConfiguration(stagingEnabled:bundle.object(forInfoDictionaryKey:"HypouStagingEnabled") as? String=="YES",
                    voiceEnabled:bundle.object(forInfoDictionaryKey:"HypouStagingVoiceEnabled") as? String=="YES",
                    sdkLinked:true,stagingHost:stagingHost,liveKitHost:host),
              let signaling=try? member.voiceCallSignaling(expectedOwner:member.userID,liveKitHost:config.host)
        else{return nil}
        let foreground:@MainActor ()->Bool={stillCurrent() && UIApplication.shared.applicationState == .active}
        return CommsCallConfiguration(account:owner,signal:signaling,
            makeRoom:{try LiveKitVoiceRoom.make(trustedOrigin:config.origin)},
            checkMember:{[member] in
                guard stillCurrent() else{throw CancellationError()}
                try await member.requireCallMember(expectedOwner:owner.uuidString.lowercased())
                guard stillCurrent() else{throw CancellationError()}
            },
            changes:{_ in
                // Poll only while a single call panel is occupied. The model performs scoped reads
                // and cancels the iterator on detach/end; never use this for background discovery.
                AsyncStream(bufferingPolicy:.bufferingNewest(1)){continuation in
                    let task=Task{@MainActor in
                        defer{continuation.finish()}
                        while !Task.isCancelled,foreground(){
                            do{try await Task.sleep(nanoseconds:3_000_000_000)}catch{return}
                            guard !Task.isCancelled,foreground() else{return}
                            continuation.yield(())
                        }
                    }
                    continuation.onTermination={_ in task.cancel()}
                }
            },supportsVideo:false,foreground:foreground)
        #else
        return nil
        #endif
    }
    func close(){ingress.close();http.invalidateAndCancel();market.close();member.close()}
}

@MainActor final class SignedHostState: ObservableObject {
    @Published var current:MemberViews?
    @Published var error:String?
    private let installation:InstalledHost
    private var generation=0
    private var observation:HostObservation?
    let route:HostSceneRoute
    init(installation:InstalledHost,route:HostSceneRoute){self.installation=installation;self.route=route}
    func start(){
        guard observation==nil else{return}
        observation=installation.graph.observeInvalidation { [weak self] in self?.clear() }
    }
    private var retry=HostJourneyRetry()
    private var retryRoute:UInt64?
    func discardChoice(){retry.discard();retryRoute=nil}
    func chooseGuest(){
        guard current == nil else{return}
        route.selectGuest();generation += 1;discardChoice();error=nil
    }
    func stop(){discardChoice();observation?.cancel();observation=nil;clear()}
    func clear(){generation += 1;current?.close();current=nil}
    func blocked(_ peer:UUID, by prior:MemberViews) {
        guard current === prior else{return}
        Task { @MainActor in
            if (try? await installation.graph.retireAfterConfirmedBlock(member:prior.member,peerID:peer.uuidString.lowercased()))==true,
               current === prior { clear();refresh(prior.member.userID) }
        }
    }
    // Treat a UI identity as a deactivation hint, never as authorization to show member data.
    // Drop the prior view/requests locally BEFORE awaiting account.restore/network. A nil signal
    // from AccountScreen is sign-out, unlike the explicit "continuar" button's refresh(nil).
    func identityChanged(_ hint:String?) {
        retry.identityChanged(hint)
        if HostAdmission.shared.dropMember(currentOwner:current?.member.userID,reportedOwner:hint) { clear() }
        guard let hint else { generation += 1; return }
        refresh(hint)
    }
    func refresh(_ hint:String?, choice:HostJourneyChoice?=nil,explicitRetry:Bool=false){
        guard !route.isGuest else{return}
        let sceneStamp=route.revision
        if retryRoute != sceneStamp { discardChoice() }
        if let choice { retry.remember(choice);retryRoute=sceneStamp }
        generation += 1;let stamp=generation
        Task { @MainActor in
            do {
                let next=try await installation.graph.refresh(refreshHint:hint)
                guard stamp==generation,route.accepts(sceneStamp) else{next?.close();return}
                if let next, let prev=current, prev.member.userID==next.userID { next.close();return }
                current?.close();current=nil;error=nil
                if let next {
                    do {let v=try MemberViews(member:next,installation:installation);v.routeAtAdmission=sceneStamp;v.initialChoice=choice?.verified(for:next.userID);v.choiceToReconfirm=retry.consume(for:next.userID,explicit:explicitRetry);current=v}
                    catch {discardChoice();next.close();throw error}
                } else {discardChoice()}
            } catch {if stamp==generation,route.accepts(sceneStamp) {clear();self.error="Não foi possível restaurar a sessão."}}
        }
    }
}
private enum MemberSheetKind {case offer(UUID,UUID),wishes,create,confirmCreate}
private struct MemberSheet:Identifiable {let id=UUID();let scope:UUID;let kind:MemberSheetKind}

@MainActor struct AuthenticatedHostView:View {
    let installation:InstalledHost
    let settings:SettingsBridge?
    let social:NativeAccountSocial?
    let acceptsLinks:Bool
    @ObservedObject private var callbacks:HostSceneCallbacks
    @StateObject private var state:SignedHostState
    @State private var selected=0
    @Environment(\.scenePhase) private var badgeScenePhase
    @State private var badgeState=HostBadgePolicy()
    @State private var badgeRetryTask:Task<Void,Never>?
    @State private var offer:MemberSheet?
    @State private var profileCreateScope:UUID?
    @State private var profilePortfolioRefresh=UUID()
    @State private var chatID=UUID()
    @State private var conversation:UUID?
    @State private var guest:GuestExplore?
    @State private var guestRegistrationRequested=false
    init(installation:InstalledHost,settings:SettingsBridge?,acceptsLinks:Bool,callbacks:HostSceneCallbacks,social:NativeAccountSocial?=nil) {
        self.social=social
        self.installation=installation;self.settings=settings;self.acceptsLinks=acceptsLinks;self.callbacks=callbacks
        _state=StateObject(wrappedValue:SignedHostState(installation:installation,route:callbacks.route))
    }
    var body:some View {
        let renderedRoute=callbacks.route.revision
        let badgeKey=badgeRefreshKey
        return Group {
            if let current=state.current {
                HypouTabShell(selection:$selected,badges:badgeKey.active ? badgeState.counts(for:badgeKey.scope):[:],
                    badgeErrors:badgeKey.active ? badgeState.errors(for:badgeKey.scope):[],
                    retryBadge:{raw in retryNavigationBadge(raw:raw,key:badgeKey)}) {
                    ExploreScreen(controller:current.member.explore, onOffer: { ad in
                        if let t=current.member.proposalFor(ad:ad),let id=UUID(uuidString:t.listingID),let seller=UUID(uuidString:t.sellerID){if state.current === current && selected == 0 {offer=MemberSheet(scope:current.id,kind:.offer(id,seller))}}
                    },onCreateListing:{
                        guard state.current === current,selected == 0,callbacks.route.accepts(renderedRoute),
                              offer == nil,badgeScenePhase == .active else{return}
                        guard let owner=UUID(uuidString:current.member.userID) else{return}
                        do {try current.market.service.requireActiveOwner(expectedOwner:owner.uuidString.lowercased())}
                        catch {return}
                        offer=MemberSheet(scope:current.id,kind:.create)
                    })
                } market: {
                    MarketScreen(session:current.market,visual:HypouBrand.marketVisual,onExplore:{if state.current === current && selected == 1 { selected=0 }})
                } chat: {
                    CommsScreen(service:current.chat,conversation:conversation,onPeerBlocked:{peer in state.blocked(peer,by:current)},
                                calls:current.stagingVoice(stillCurrent:{state.current === current && selected == 2 && callbacks.route.accepts(renderedRoute)}),
                                onExplore:{if state.current === current && selected == 2 { selected=0 }},
                                tradeHostCurrent:{state.current === current && selected == 2 && callbacks.route.accepts(renderedRoute)},
                                buildTradeReview:{ target in
                        AnyView(marketTradeReadReview(session:current.market,owner:target.receipt.owner,
                                                     match:target.receipt.match,isCurrent:target.isCurrent))
                    }).id(chatID)
                } account: {
                    AccountScreen(bridge:installation.graph.accountBridge,social:social,settings:settings,incomingURL:acceptsLinks ? $callbacks.url : .constant(nil),onOpenWishes:{
                        guard state.current === current,selected==3,callbacks.route.accepts(renderedRoute),offer==nil else{return}
                        do {try current.market.service.requireActiveOwner(expectedOwner:current.member.userID.lowercased())} catch {return}
                        offer=MemberSheet(scope:current.id,kind:.wishes)
                    },
                            onCreateListing:{ owner in
                                guard let id=HostProfileCreateGate.authorizedOwner(requested:owner,member:current.member.userID,
                                    sameMember:state.current === current,selectedTab:selected,routeCurrent:callbacks.route.accepts(renderedRoute),sheetOccupied:offer != nil) else{return}
                                do {try current.market.service.requireActiveOwner(expectedOwner:id.uuidString.lowercased())} catch {return}
                                profileCreateScope=current.id
                                offer=MemberSheet(scope:current.id,kind:.create)
                            },portfolioRefreshID:profilePortfolioRefresh,
                            portfolio:AccountProfilePortfolio(owner:current.member.userID,scope:current.id,
                                market:current.market.service,stats:current.member.profileStats,member:current.member,
                                onOpenSaved:{ listing in
                                    guard state.current === current,selected==3,callbacks.route.accepts(renderedRoute),offer==nil else{return}
                                    current.ingress.cancelPending()
                                    if current.member.explore.openSharedListing(id:listing){selected=0}
                                },stillCurrent:{
                                    state.current === current && selected == 3 && callbacks.route.accepts(renderedRoute)
                                }),
                            onIdentityChanged:{ hint in if state.current === current {state.identityChanged(hint)} })
                }.environment(\.hostPushAction, { owner,enable in
                    let isCurrent: @MainActor ()->Bool = {
                        state.current === current && current.member.userID == owner &&
                        callbacks.route.accepts(renderedRoute) && selected == 3
                    }
                    guard isCurrent() else{throw HostSetup.invalid}
                    if enable {
                        let data=try await NativePushEnrollment.shared.token(stillCurrent:isCurrent)
                        guard isCurrent(),!data.isEmpty,data.count<=128 else{throw HostSetup.invalid}
                        let hex=data.map{String(format:"%02x",$0)}.joined()
                        try await installation.graph.account.registerNativePush(expectedOwner:owner,tokenHex:hex)
                    } else {
                        try await installation.graph.account.disableNativePush(expectedOwner:owner)
                    }
                    guard isCurrent() else{throw HostSetup.invalid}
                }).id(current.id).sheet(item:$offer,onDismiss:{
                    guard profileCreateScope==current.id else{return}
                    profileCreateScope=nil
                    if state.current === current && callbacks.route.accepts(renderedRoute) {
                        // A dismissed form is not a success receipt. Refresh the owner-scoped read only.
                        profilePortfolioRefresh=UUID()
                    }
                }) { target in
                    if target.scope==current.id && state.current === current {
                        switch target.kind {
                        case let .offer(id,seller):MarketProposalScreen(target:id,expectedSeller:seller,session:current.market,visual:HypouBrand.marketVisual)
                        case .wishes:NavigationView{MarketWishesScreen(repository:current.market.service).toolbar{Button("Fechar"){offer=nil}}}.navigationViewStyle(.stack)
                        case .create:MarketCreateListingScreen(session:current.market,visual:HypouBrand.marketVisual)
                        case .confirmCreate:NavigationView { VStack(spacing:20){Text("Deseja continuar criando seu anúncio?");Button("Criar anúncio"){if state.current === current {offer=MemberSheet(scope:current.id,kind:.create)}};Button("Voltar para Explorar"){offer=nil;selected=0}}.navigationTitle("Continuar cadastro") }.navigationViewStyle(.stack)
                        }
                    }
                }.onContinueUserActivity(NSUserActivityTypeBrowsingWeb){activity in
                    guard let url=activity.webpageURL else{return}
                    if let listing=HostPublicItemLink.id(url), state.current === current {
                        current.ingress.cancelPending()
                        if current.member.explore.openSharedListing(id:listing){offer=nil;selected=0};return
                    }
                    guard let intent=IOSChatIngressIntent.link(url,associatedHosts:["app.hypou.app"]) else{return}
                    Task { @MainActor in
                        guard callbacks.route.acceptsChatNavigation(renderedRoute,sameMember:state.current === current) else{return}
                        let result=await current.ingress.resolve(intent)
                        guard callbacks.route.acceptsChatNavigation(renderedRoute,sameMember:state.current === current),case let .destination(destination)=result else{return}
                        switch destination {case .inbox:conversation=nil;case let .conversation(id):conversation=id;case .inspectIncomingCall:return}
                        offer=nil;chatID=UUID();selected=2
                    }
                }
            } else if let visitor=guest {
                VStack {
                    Button("Voltar para entrar"){leaveGuest(visitor)}.padding()
                    ExploreScreen(controller:visitor.controller,onGuestSeller:{ _ in leaveGuest(visitor) },
                        onGuestOffer:{ _ in leaveGuest(visitor) },onGuestAccount:{ register in leaveGuest(visitor,register:register) })
                }.onContinueUserActivity(NSUserActivityTypeBrowsingWeb){ activity in
                    guard let url=activity.webpageURL,let id=HostPublicItemLink.id(url),guest === visitor else{return};_=visitor.controller.openSharedListing(id:id)
                }
            } else {
                VStack {
                    if let error=state.error {Text(error).foregroundStyle(.secondary)}
                    AccountScreen(bridge:installation.graph.accountBridge,social:social,settings:settings,incomingURL:acceptsLinks ? $callbacks.url : .constant(nil),
                        initialGuestRegistration:guestRegistrationRequested, onGuestRegistrationConsumed:{guestRegistrationRequested=false},onOnboardingDestination:{ owner,destination in
                        guard callbacks.route.accepts(renderedRoute),state.current==nil,let choice=HostJourneyChoice(owner:owner,create:destination == .createItem) else{return}
                        state.refresh(owner,choice:choice)
                    },onIdentityChanged:{ hint in if callbacks.route.accepts(renderedRoute),state.current == nil {state.identityChanged(hint)} })
                    Button("Continuar com a sessão atual"){if callbacks.route.accepts(renderedRoute){state.refresh(nil,explicitRetry:true)}}.padding()
                    Button("Explorar sem entrar"){if state.current == nil,callbacks.route.accepts(renderedRoute){guestRegistrationRequested=false;state.chooseGuest();guest=installation.graph.guest()}}.padding()
                }
            }
        }.background { if let social {AccountSocialWindowReader(social:social).frame(width:0,height:0).accessibilityHidden(true)} }
        .onAppear {state.start();if callbacks.url != nil {openCallback()}}
        .onDisappear {badgeRetryTask?.cancel();badgeRetryTask=nil;badgeState.bind(nil)
            state.stop();guest?.close();guest=nil;offer=nil}
        .task(id:badgeKey) {await refreshNavigationBadges(key:badgeKey)}
        .onChange(of:badgeKey){_ in badgeRetryTask?.cancel();badgeRetryTask=nil}
        .onChange(of:state.current?.id) { _ in if !callbacks.route.isGuest {guest?.close();guest=nil};conversation=nil;chatID=UUID();selected=callbacks.url == nil ? 0 : 3;offer=nil
            if callbacks.url == nil,let v=state.current,v.routeAtAdmission==callbacks.route.revision {
                if v.initialChoice?.create==true {selected=1;offer=MemberSheet(scope:v.id,kind:.create)}
                else if v.choiceToReconfirm?.create==true {offer=MemberSheet(scope:v.id,kind:.confirmCreate)}
            }
        }.onChange(of:selected){ _ in state.current?.ingress.cancelPending() }
        .onChange(of:callbacks.receipt) { receipt in if receipt==callbacks.route.revision {openCallback()} }
    }
    private var badgeRefreshKey:HostBadgeRefreshKey {
        let route=callbacks.route.revision
        let scope=(!callbacks.route.isGuest && callbacks.route.accepts(route)) ? state.current.map{HostBadgeScope(member:$0.id,route:route)} : nil
        return HostBadgeRefreshKey(scope:scope,active:badgeScenePhase == .active,selected:selected,modal:offer != nil)
    }
    private func refreshNavigationBadges(key:HostBadgeRefreshKey) async {
        guard badgeRefreshKey==key else{return}
        badgeState.bind(key.scope)
        badgeState.cancelPending() // retire work from the previous visible-key before kicking the new task
        guard key.active,!key.modal,let scope=key.scope,let member=state.current,member.id==scope.member else {
            badgeState.cancelPending();return
        }
        // React uses realtime invalidations; until the bridge supports equivalent
        // match events, reconcile conservatively on the visible, active member.
        // No overlapping loop or poll for guests, inactive scenes or host modals.
        while !Task.isCancelled,badgeRefreshKey==key,state.current === member,key.active,!key.modal {
            let ordered=[HostBadgeTab(rawValue:key.selected),.trades,.chat].compactMap{$0}
            var visited=Set<HostBadgeTab>()
            for tab in ordered where visited.insert(tab).inserted {
                if Task.isCancelled || badgeRefreshKey != key{return}
                await readNavigationBadge(tab:tab,key:key,member:member,retry:false)
            }
            guard !Task.isCancelled,badgeRefreshKey==key,state.current === member else{return}
            do {try await Task.sleep(nanoseconds:30_000_000_000)} catch {return}
        }
    }
    private func retryNavigationBadge(raw:Int,key:HostBadgeRefreshKey) {
        guard badgeRefreshKey==key,key.active,!key.modal,key.selected==raw,
              let tab=HostBadgeTab(rawValue:raw),let scope=key.scope,let member=state.current,member.id==scope.member else{return}
        // Relevant tab only, and pure policy gates duplicate taps and retries.
        guard badgeState.errors(for:scope).contains(raw) else{return}
        badgeRetryTask?.cancel()
        badgeRetryTask=Task { @MainActor in await readNavigationBadge(tab:tab,key:key,member:member,retry:true) }
    }
    private func readNavigationBadge(tab:HostBadgeTab,key:HostBadgeRefreshKey,member:MemberViews,retry:Bool) async {
        guard !Task.isCancelled,badgeRefreshKey==key,state.current === member,key.active,!key.modal,
              let scope=key.scope,member.id==scope.member,
              let ticket=badgeState.begin(tab,scope:scope,now:ProcessInfo.processInfo.systemUptime,retry:retry) else{return}
        defer {badgeState.cancel(ticket)}
        do {
            let owner=member.member.userID
            let result:NavigationBadgeTotal
            switch tab {
            case .chat:result=try await member.member.navigationBadges.unreadMessages(expectedOwner:owner)
            case .trades:result=try await member.member.navigationBadges.pendingTrades(expectedOwner:owner)
            }
            guard !Task.isCancelled,badgeRefreshKey==key,state.current === member else{return}
            guard let count=Int(exactly:result.count),count>=0 else {
                badgeState.finish(ticket,receipt:.unavailable);return
            }
            badgeState.finish(ticket,receipt:.exact(count))
        } catch {
            guard !Task.isCancelled,badgeRefreshKey==key,state.current === member else{return}
            badgeState.finish(ticket,receipt:.unavailable)
        }
    }
    private func leaveGuest(_ visitor:GuestExplore,register:Bool=false){
        guard guest === visitor,callbacks.route.isGuest else{return}
        guestRegistrationRequested=register
        callbacks.route.selectAccount();visitor.close();guest=nil
    }
    private func openCallback() {
        guard acceptsLinks,!callbacks.route.isGuest else{return}
        state.current?.ingress.cancelPending()
        state.discardChoice();guest?.close();guest=nil;offer=nil;selected=3
    }
}

// J7: adapt brand tokens to the market's presentation-only Swift package.
// The marketplace repository, owner lease and write paths are not part of this adapter.
@MainActor extension HypouBrand {
    static var marketVisual:MarketVisualTheme {
        let proposals=MarketProposalPalette(background:.clear,card:card,muted:secondary,foreground:text,
                subtle:muted,primary:primary,selectedText:onPrimary,
                amber:hsl(38,0.92,0.50),success:hsl(142,0.71,0.45),cancelled:hsl(0,0.842,0.602),
                font:{size,weight in marketFont(size,weight)})
        let composers=MarketComposerVisualStyle(background:background,card:card,secondary:secondary,
                primary:primary,foreground:text,muted:muted,ink:onPrimary,success:hsl(142,0.71,0.45),
                pink:pink,destructive:hsl(0,0.842,0.602),font:{size,weight in marketFont(size,weight)},
                measureChip:{label in measureText(label,size:14,weight:.medium)})
        return MarketVisualTheme(proposals:proposals,composers:composers)
    }
    static func marketFont(_ size:CGFloat,_ w:Font.Weight)->Font {
        let weight:HypouBrand.Weight
        switch w {
        case .heavy,.black:weight = .extraBold
        case .bold:weight = .bold
        case .semibold:weight = .semibold
        case .medium:weight = .medium
        default:weight = .regular
        }
        return font(size:size,weight:weight)
    }
}
