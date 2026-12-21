import SwiftUI
import HypouCore
import HypouDesign

/// Isolated developer target; no production bundle ID, signing keys or live endpoint.
@main
struct HypouNativeApp: App {
    @State private var selected: HypouTab = .explore
    var body: some Scene {
        WindowGroup {
            HypouTabs(selection: $selected) {
                UnwiredFeature(.explore)
            } trades: {
                UnwiredFeature(.trades)
            } chat: {
                UnwiredFeature(.chat)
            } profile: {
                UnwiredFeature(.profile)
            }
        }
    }
}

// Fail closed until the feature products and their services are actually linked.
private struct UnwiredFeature: View {
    let tab: HypouTab
    init(_ tab: HypouTab) { self.tab = tab }
    var body: some View {
        NavigationView {
            VStack(spacing: 12) {
                Image(systemName: tab.symbol).font(.largeTitle).accessibilityHidden(true)
                Text("Integração pendente").font(.headline)
                Text("Esta compilação não acessa a sua conta.").font(.body).foregroundStyle(.secondary)
            }.multilineTextAlignment(.center).padding()
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .background(HypouStyle.background).navigationTitle(tab.title)
        }.navigationViewStyle(.stack)
    }
}
