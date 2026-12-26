import SwiftUI
import HypouShared

@main struct HypouKMPApp: App {
    @StateObject private var live = LiveHostState()
    var body: some Scene { WindowGroup { HypouHostScene(live:live) } }
}

// The accepted callback fences admissions synchronously at the point of delivery.
// SwiftUI may coalesce a URL received and consumed in the same render pass.
@MainActor private struct HypouHostScene:View {
    @ObservedObject var live:LiveHostState
    @StateObject private var callbacks=HostSceneCallbacks()
    var body: some View {
        if let installation=live.installation {
            Group {
                if live.ready {
                    VStack(spacing:0) {
                        if live.linkIssue {Text("Link de acesso indisponível. Use o código por e-mail.").font(.footnote)}
                        AuthenticatedHostView(installation:installation,settings:live.settings,
                            acceptsLinks:live.linksRequested && !live.linkIssue,callbacks:callbacks)
                    }
                } else {ProgressView("Preparando acesso").task {await live.prepare()} }
            }.onChange(of:live.linkIssue) { failed in if failed {callbacks.url=nil} }
            .onOpenURL { url in
                guard live.linksRequested,!live.linkIssue,callbacks.url == nil,
                      installation.graph.accountBridge.acceptsCallback(url:url.absoluteString) else{return}
                callbacks.receive(url)
            }
        } else if let issue=live.issue { Text(issue).padding() } else {
        #if DEBUG
        HypouDemoHost()
        #else
        Text("Esta versão interna não está disponível para uso em produção.").padding()
        #endif
        }
    }
}

#if DEBUG
private struct HypouDemoHost: View {
    @State private var enabled = false
    @State private var selected = 0
    @State private var qaGuestAccountStage:String?
    @State private var qaEmptyComposer=false
    // This fixture is only reachable after the explicit offline launch argument
    // prevented LiveHostState from creating any account services (DEBUG only).
    private var qaAccountStage:String? {
        let args=ProcessInfo.processInfo.arguments
        guard args.contains("--qa-offline-fixtures") else{return nil}
        let prefix="--qa-account-stage="
        guard let argument=args.first(where:{$0.hasPrefix(prefix)}) else{return nil}
        let stage=String(argument.dropFirst(prefix.count))
        return ["SIGNUP_CODE","RECOVERY_CODE","PROFILE","DELETE_APPLE","MEMBER_PROFILE"].contains(stage) ? stage : nil
    }
    var body: some View {
        if enabled,let stage=qaGuestAccountStage ?? qaAccountStage {
            AccountEntryPreview(initialStage:stage)
                // No public links can leave the isolated fixture during automation.
                .environment(\.openURL,OpenURLAction { _ in .discarded })
        } else if enabled {
            HypouTabShell(selection:$selected) {
                if ProcessInfo.processInfo.arguments.contains("--qa-offline-fixtures") &&
                    ProcessInfo.processInfo.arguments.contains("--qa-brand-explore") {
                    let memberEmpty=ProcessInfo.processInfo.arguments.contains("--qa-brand-explore-member-empty")
                    let guestEmpty=ProcessInfo.processInfo.arguments.contains("--qa-brand-explore-guest-empty")
                    ExploreScreen(fixturePageSize:2,brandFixture:true,
                        filteredEmpty:ProcessInfo.processInfo.arguments.contains("--qa-brand-explore-empty"),
                        emptyCatalog:memberEmpty || guestEmpty,
                        onCreateListing:memberEmpty ? {qaEmptyComposer=true} : nil,
                        onGuestAccount:guestEmpty ? {register in qaGuestAccountStage=register ? "REGISTER":"LOGIN"} : nil)
                } else { ExploreScreen() }
            } market: {
                VStack(spacing:0) {
                    Text("Demonstração offline de anúncios e propostas.").font(.footnote).padding(8)
                    if ProcessInfo.processInfo.arguments.contains("--qa-offline-fixtures") &&
                        ProcessInfo.processInfo.arguments.contains("--qa-brand-market") {
                        MarketScreen(fixtureVisual:HypouBrand.marketVisual,onExplore:{selected=0})
                    } else { MarketScreen() }
                }
            } chat: {
                CommsScreen()
            } account: {
                AccountScreen()
            }.sheet(isPresented:$qaEmptyComposer) {
                MarketCreateListingScreen(repository:MarketFixture(),stagePhoto:{_,_ in},visual:HypouBrand.marketVisual)
            }
        } else {
            HypouPreviewWelcome { enabled = true }
        }
    }
}
#endif
