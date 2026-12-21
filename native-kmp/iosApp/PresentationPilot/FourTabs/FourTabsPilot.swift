import SwiftUI

/// Rendering harness only. Child views contain EXPLICIT local sample states; no replacement KMP module exists.
@main struct FourTabsPilot:App {
    @State private var opened=false
    @State private var selected=0
    var body:some Scene {
        WindowGroup {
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
}
