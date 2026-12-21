#if os(iOS) && canImport(SwiftUI)
import SwiftUI
import UIKit
import HypouCore

/// Product design tokens from src/index.css, not the admin palette.
/// Bold foreground on brand is dark in both modes. Links use native tint in light mode for contrast.
public enum HypouStyle {
    public static let radius: CGFloat = 16
    public static let brand = Color(red: 0.0576, green: 0.9024, blue: 0.8742)
    public static let pink = Color(red: 0.9664, green: 0.1936, blue: 0.5671)
    public static let violet = Color(red: 0.5532, green: 0.3595, blue: 0.9405)
    public static let background = adapting(light: UIColor(red: 0.952, green: 0.960, blue: 0.968, alpha: 1), dark: UIColor(white: 0.11, alpha: 1))
    public static let card = adapting(light: .white, dark: UIColor(white: 0.15, alpha: 1))
    public static let controlTint = adapting(light: UIColor(red: 0, green: 0.39, blue: 0.38, alpha: 1), dark: UIColor(red: 0.06, green: 0.9, blue: 0.87, alpha: 1))
    public static let brandGradient = LinearGradient(colors: [pink, violet, brand], startPoint: .leading, endPoint: .trailing)
    private static func adapting(light: UIColor, dark: UIColor) -> Color {
        Color(UIColor { $0.userInterfaceStyle == .dark ? dark : light })
    }
}

public struct HypouPrimaryButton: View {
    let title: String
    let action: () -> Void
    @Environment(\.isEnabled) private var enabled
    public init(_ title: String, action: @escaping () -> Void) { self.title = title; self.action = action }
    public var body: some View {
        Button(action: action) {
            Text(title).font(.headline).multilineTextAlignment(.center)
                .padding(.horizontal, 18).padding(.vertical, 10)
                .frame(minHeight: 44).frame(maxWidth: .infinity)
                .foregroundStyle(enabled ? Color.black : Color.secondary)
                .background(enabled ? HypouStyle.brand : HypouStyle.card, in: RoundedRectangle(cornerRadius: HypouStyle.radius))
        }.buttonStyle(.plain)
    }
}

/// Use for a standalone chrome surface; do not layer decorative glass on feed cards.
public struct HypouChrome<Content: View>: View {
    @Environment(\.accessibilityReduceTransparency) private var reduceTransparency
    private let content: Content
    public init(@ViewBuilder content: () -> Content) { self.content = content() }
    @ViewBuilder public var body: some View {
        if reduceTransparency {
            content.padding(12).background(HypouStyle.card, in: RoundedRectangle(cornerRadius: HypouStyle.radius))
        } else {
            #if compiler(>=6.2)
            if #available(iOS 26, *) {
                content.padding(12).glassEffect(.regular, in: RoundedRectangle(cornerRadius: HypouStyle.radius))
            } else { fallback }
            #else
            fallback
            #endif
        }
    }
    private var fallback: some View {
        content.padding(12).background(.regularMaterial, in: RoundedRectangle(cornerRadius: HypouStyle.radius))
    }
}

/// Fixed child positions preserve the exploration context when switching tabs.
/// Children own their navigation stacks, matching restoration policy per feature.
public struct HypouTabs<Explore: View, Trades: View, Chat: View, Profile: View>: View {
    @Binding var selection: HypouTab
    let explore: Explore; let trades: Trades; let chat: Chat; let profile: Profile
    public init(selection: Binding<HypouTab>, @ViewBuilder explore: () -> Explore,
                @ViewBuilder trades: () -> Trades, @ViewBuilder chat: () -> Chat,
                @ViewBuilder profile: () -> Profile) {
        _selection = selection; self.explore = explore(); self.trades = trades()
        self.chat = chat(); self.profile = profile()
    }
    public var body: some View {
        TabView(selection: $selection) {
            explore.tabItem { label(.explore) }.tag(HypouTab.explore)
            trades.tabItem { label(.trades) }.tag(HypouTab.trades)
            chat.tabItem { label(.chat) }.tag(HypouTab.chat)
            profile.tabItem { label(.profile) }.tag(HypouTab.profile)
        }.tint(HypouStyle.controlTint)
    }
    private func label(_ tab: HypouTab) -> some View { Label(tab.title, systemImage: tab.symbol) }
}
#endif
