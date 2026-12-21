import SwiftUI

/// Shared source used by the actual offline preview and the isolated presentation pilot.
/// Nothing in this screen opens a URL, loads a credential or creates a backend connection.
struct HypouPreviewWelcome: View {
    let open: () -> Void
    @Environment(\.accessibilityReduceTransparency) private var reduceTransparency
    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 18) {
                Label("HYPOU", systemImage: "arrow.left.arrow.right")
                    .font(.headline).foregroundStyle(.secondary).accessibilityLabel("Hypou")
                Text("Descubra sua próxima troca")
                    .font(.largeTitle.bold()).accessibilityAddTraits(.isHeader)
                Text("Explore anúncios, propostas e conversas sem entrar na sua conta.")
                    .font(.body)
                Label("Prévia com dados de exemplo", systemImage: "checkmark.shield")
                    .font(.subheadline).foregroundStyle(.secondary)
                action.padding(.top, 6)
            }
            .frame(maxWidth: 480, alignment: .leading)
            .padding(.horizontal, 24).padding(.vertical, 32)
            .frame(maxWidth: .infinity, alignment: .center)
        }.accessibilityIdentifier("hypou.preview.welcome")
    }
    private var tint: Color {
        colorScheme == .dark ? Color(red:0.08,green:0.53,blue:0.51) : Color(red:0.01,green:0.37,blue:0.35)
    }
    private var entry: some View {
        Button(action: open) {
            Text("Abrir demonstração").font(.headline).frame(maxWidth: .infinity, minHeight: 44)
        }
        .accessibilityHint("Abre as quatro abas do Hypou com dados de exemplo.")
    }
    @ViewBuilder private var action: some View {
        #if compiler(>=6.2) && !HYPOU_CLEANROOM
        if #available(iOS 26.0, *), !reduceTransparency {
            entry.buttonStyle(.glassProminent).tint(tint)
        } else { solidAction }
        #else
        solidAction
        #endif
    }
    private var solidAction: some View {
        entry.buttonStyle(.borderedProminent).tint(tint)
    }
}
