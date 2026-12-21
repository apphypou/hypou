import SwiftUI
import HypouShared

@main struct HypouKMPApp: App {
    @StateObject private var live = LiveHostState()
    var body: some Scene { WindowGroup {
        if let installation=live.installation { AuthenticatedHostView(installation:installation) } else if let issue=live.issue { Text(issue).padding() } else {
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
            VStack(alignment: .leading, spacing: 16) {
                Text("Hypou • prévia nativa").font(.largeTitle.bold())
                Text("Dados de exemplo. Nada é enviado à sua conta.")
                Button("Abrir demonstração") { enabled = true }.buttonStyle(.borderedProminent)
            }.padding(24)
        }
    }
    private func label(_ index: Int) -> some View {
        Label(tabs[index].0.label, systemImage: tabs[index].1)
    }
}
#endif
