import SwiftUI

// Compile ONLY with HypouPreviewWelcome.swift in the clean-room pilot. Not in the Xcode app target.
@main struct WelcomePilot: App {
    @State private var opened = false
    var body: some Scene {
        WindowGroup {
            if opened {
                Text("Demonstração aberta").accessibilityIdentifier("hypou.pilot.opened")
            } else {
                HypouPreviewWelcome { opened = true }
            }
        }
    }
}
