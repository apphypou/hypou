import SwiftUI

/// Rendering harness only: no fake shared framework, service or account is constructed.
@main struct FourTabsPilot:App {
    var body:some Scene {WindowGroup {FourTabsRoot()}}
}
private struct FourTabsRoot:View {
    // As in the live host, both bindings belong to the presented View, not to the App singleton.
    @State private var opened=false
    @State private var selected=0
    var body:some View {
        if opened {
            HypouTabShell(selection:$selected) {
                ExploreVisualPilot()
            } market: {
                MarketReviewPilotView()
            } chat: {
                CommsPilotView()
            } account: {
                AccountEntryPreview()
            }
        } else {HypouPreviewWelcome {opened=true}}
    }
}
