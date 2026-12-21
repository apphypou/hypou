import SwiftUI
import HypouShared

/// Development-only host linked to the shared Kotlin framework. No WebView, credentials or production bundle.
@main struct HypouKMPApp: App {
    var body: some Scene { WindowGroup { HypouKMPHost() } }
}
private struct HypouKMPHost: View {
    @State private var selected = 0
    private let tabs = [(Tab.explore,"safari"),(Tab.trades,"arrow.left.arrow.right"),
                        (Tab.chat,"bubble.left.and.bubble.right"),(Tab.profile,"person.crop.circle")]
    var body: some View {
        TabView(selection:$selected) {
            ForEach(tabs.indices, id:\.self) { index in
                NavigationView {
                    VStack(spacing:12) {
                        Text("Integração pendente").font(.headline)
                        Text("Esta compilação não acessa a sua conta.").foregroundStyle(.secondary)
                    }.padding().navigationTitle(tabs[index].0.label)
                }.navigationViewStyle(.stack)
                .tabItem { Label(tabs[index].0.label,systemImage:tabs[index].1) }.tag(index)
            }
        }
    }
}
