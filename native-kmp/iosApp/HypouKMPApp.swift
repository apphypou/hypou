import SwiftUI
import HypouShared

@main struct HypouKMPApp: App {
    @StateObject private var live = LiveHostState()
    @State private var pendingURL:URL?
    var body: some Scene { WindowGroup {
        if let installation=live.installation {
            Group {
                if live.ready {
                    VStack(spacing:0) {
                        if live.linkIssue {Text("Link de acesso indisponível. Use o código por e-mail.").font(.footnote)}
                        AuthenticatedHostView(installation:installation,settings:live.settings,
                            acceptsLinks:live.linksRequested && !live.linkIssue,pendingURL:$pendingURL)
                    }
                } else {ProgressView("Preparando acesso").task {await live.prepare()} }
            }.onChange(of:live.linkIssue) { failed in if failed {pendingURL=nil} }
            .onOpenURL { url in
                guard live.linksRequested,!live.linkIssue,pendingURL == nil,
                      installation.graph.accountBridge.acceptsCallback(url:url.absoluteString) else{return}
                pendingURL=url
            }
        } else if let issue=live.issue { Text(issue).padding() } else {
        #if DEBUG
        HypouDemoHost()
        #else
        Text("Esta versão interna não está disponível para uso em produção.").padding()
        #endif
        }
    } }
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
