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
    private let tabs = [(Tab.explore,"safari"),(Tab.trades,"arrow.left.arrow.right"),
                        (Tab.chat,"bubble.left.and.bubble.right"),(Tab.profile,"person.crop.circle")]
    var body: some View {
        if enabled {
            TabView(selection: $selected) {
                ExploreScreen().tabItem { label(0) }.tag(0)
                VStack(spacing: 0) {
                    Text("Prévia de anúncios e propostas. A lista de matches ainda não está integrada.")
                        .font(.footnote).padding(8)
                    MarketScreen()
                }.tabItem { label(1) }.tag(1)
                CommsScreen().tabItem { label(2) }.tag(2)
                AccountScreen().tabItem { label(3) }.tag(3)
            }
        } else {
            HypouPreviewWelcome { enabled = true }
        }
    }
    private func label(_ index: Int) -> some View {
        Label(tabs[index].0.label, systemImage: tabs[index].1)
    }
}
#endif
