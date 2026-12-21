import Foundation
import SwiftUI
import HypouShared
import HypouComms

@MainActor final class LiveHostState: ObservableObject {
    let installation: InstalledHost?
    private(set) var settings: SettingsBridge?
    private var pendingVault: NativeAccountVault?
    private(set) var linksRequested=false
    @Published private(set) var ready=false
    @Published private(set) var linkIssue=false
    let issue: String?
    func prepare() async {
        guard !ready else{return}
        if let installation, let pendingVault,linksRequested {
            do {try await installation.graph.enablePreviewLinks(pending:pendingVault,factory:NativeAccountPKCE())}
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
            let graph=try AppleHosts.shared.open(host:host,key:key,vault:vault)
            settings=graph.graph.settings(preferences:NativeAccountPreferences(defaults:suite))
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

@MainActor final class MemberViews: Identifiable {
    let id=UUID()
    let member: HostMember
    let market: MarketDeviceSession
    let chat: SupabaseChatService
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
    func close(){http.invalidateAndCancel();market.close();member.close()}
}

@MainActor final class SignedHostState: ObservableObject {
    @Published var current:MemberViews?
    @Published var error:String?
    private let installation:InstalledHost
    private var generation=0
    private var observation:HostObservation?
    init(installation:InstalledHost){self.installation=installation}
    func start(){
        guard observation==nil else{return}
        observation=installation.graph.observeInvalidation { [weak self] in self?.clear() }
    }
    func stop(){observation?.cancel();observation=nil;clear()}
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
        if HostAdmission.shared.dropMember(currentOwner:current?.member.userID,reportedOwner:hint) { clear() }
        guard let hint else { generation += 1; return }
        refresh(hint)
    }
    func refresh(_ hint:String?){
        generation += 1;let stamp=generation
        Task { @MainActor in
            do {
                let next=try await installation.graph.refresh(refreshHint:hint)
                guard stamp==generation else{next?.close();return}
                if let next, let prev=current, prev.member.userID==next.userID { next.close();return }
                current?.close();current=nil;error=nil
                if let next {
                    do {current=try MemberViews(member:next,installation:installation)}
                    catch {next.close();throw error}
                }
            } catch {if stamp==generation {clear();self.error="Não foi possível restaurar a sessão."}}
        }
    }
}
private struct OfferTarget:Identifiable { let id:UUID;let seller:UUID }

@MainActor struct AuthenticatedHostView:View {
    let installation:InstalledHost
    let settings:SettingsBridge?
    let acceptsLinks:Bool
    @Binding var pendingURL:URL?
    @StateObject private var state:SignedHostState
    @State private var selected=0
    @State private var offer:OfferTarget?
    @State private var guest:GuestExplore?
    init(installation:InstalledHost,settings:SettingsBridge?,acceptsLinks:Bool,pendingURL:Binding<URL?>) {
        self.installation=installation;self.settings=settings;self.acceptsLinks=acceptsLinks;self._pendingURL=pendingURL
        _state=StateObject(wrappedValue:SignedHostState(installation:installation))
    }
    var body:some View {
        Group {
            if let current=state.current {
                HypouTabShell(selection:$selected) {
                    ExploreScreen(controller:current.member.explore, onOffer: { ad in
                        if let t=current.member.proposalFor(ad:ad),let id=UUID(uuidString:t.listingID),let seller=UUID(uuidString:t.sellerID){offer=OfferTarget(id:id,seller:seller)}
                    })
                } market: {
                    MarketScreen(session:current.market)
                } chat: {
                    CommsScreen(service:current.chat,onPeerBlocked:{peer in state.blocked(peer,by:current)})
                } account: {
                    AccountScreen(bridge:installation.graph.accountBridge,settings:settings,incomingURL:acceptsLinks ? $pendingURL : .constant(nil),onIdentityChanged:{ hint in if state.current === current {state.identityChanged(hint)} })
                }.id(current.id).sheet(item:$offer) { target in
                    MarketProposalScreen(target:target.id,expectedSeller:target.seller,session:current.market)
                }
            } else if let visitor=guest {
                VStack {
                    Button("Voltar para entrar"){visitor.close();guest=nil}.padding()
                    ExploreScreen(controller:visitor.controller,onGuestSeller:{ _ in visitor.close();guest=nil },onGuestOffer:{ _ in visitor.close();guest=nil })
                }
            } else {
                VStack {
                    if let error=state.error {Text(error).foregroundStyle(.secondary)}
                    AccountScreen(bridge:installation.graph.accountBridge,settings:settings,incomingURL:acceptsLinks ? $pendingURL : .constant(nil),onIdentityChanged:{ hint in if state.current == nil {state.identityChanged(hint)} })
                    Button("Continuar com a sessão atual"){state.refresh(nil)}.padding()
                    Button("Explorar sem entrar"){guest=installation.graph.guest()}.padding()
                }
            }
        }.onAppear {state.start();selectCallbackIfNeeded()}.onDisappear {state.stop();guest?.close();guest=nil;offer=nil}
        .onChange(of:state.current?.id) { _ in guest?.close();guest=nil;selected=pendingURL == nil ? 0 : 3;offer=nil }
        .onChange(of:pendingURL) { _ in selectCallbackIfNeeded() }
    }
    private func selectCallbackIfNeeded() {
        guard acceptsLinks, pendingURL != nil else{return}
        guest?.close();guest=nil;offer=nil;selected=3
    }
}
