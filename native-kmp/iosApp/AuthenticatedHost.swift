import Foundation
import SwiftUI
import HypouShared
import HypouComms

@MainActor final class LiveHostState: ObservableObject {
    let installation: InstalledHost?
    let issue: String?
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
            installation=try AppleHosts.shared.open(host:host,key:key,vault:vault);issue=nil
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
    @StateObject private var state:SignedHostState
    @State private var selected=0
    @State private var offer:OfferTarget?
    @State private var guest:GuestExplore?
    init(installation:InstalledHost) {
        self.installation=installation
        _state=StateObject(wrappedValue:SignedHostState(installation:installation))
    }
    var body:some View {
        Group {
            if let current=state.current {
                TabView(selection:$selected) {
                    ExploreScreen(controller:current.member.explore, onOffer: { ad in
                        if let t=current.member.proposalFor(ad:ad),let id=UUID(uuidString:t.listingID),let seller=UUID(uuidString:t.sellerID){offer=OfferTarget(id:id,seller:seller)}
                    }).tabItem{Label("Explorar",systemImage:"safari")}.tag(0)
                    MarketScreen(session:current.market).tabItem{Label("Trocas",systemImage:"arrow.left.arrow.right")}.tag(1)
                    CommsScreen(service:current.chat,onPeerBlocked:{peer in state.blocked(peer,by:current)}).tabItem{Label("Chat",systemImage:"bubble.left.and.bubble.right")}.tag(2)
                    AccountScreen(bridge:installation.graph.accountBridge,onIdentityChanged:state.refresh)
                        .tabItem{Label("Perfil",systemImage:"person.crop.circle")}.tag(3)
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
                    AccountScreen(bridge:installation.graph.accountBridge,onIdentityChanged:state.refresh)
                    Button("Continuar com a sessão atual"){state.refresh(nil)}.padding()
                    Button("Explorar sem entrar"){guest=installation.graph.guest()}.padding()
                }
            }
        }.onAppear {state.start()}.onDisappear {state.stop();guest?.close();guest=nil;offer=nil}
        .onChange(of:state.current?.id) { _ in guest?.close();guest=nil;selected=0;offer=nil }
    }
}
