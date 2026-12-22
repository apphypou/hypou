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
    var body: some View {
        if enabled {
            HypouTabShell(selection:$selected) {
                ExploreScreen()
            } market: {
                VStack(spacing:0) {
                    Text("Demonstração offline de anúncios e propostas.").font(.footnote).padding(8)
                    MarketScreen()
                }
            } chat: {
                CommsScreen()
            } account: {
                AccountScreen()
            }
        } else {
            HypouPreviewWelcome { enabled = true }
        }
    }
}
#endif
