import SwiftUI
import HypouShared
import UIKit
import UserNotifications

// Enrollment is explicit and only reachable through staging Settings. APNs is
// process-scoped: never replace an in-flight request with another member's attempt.
@MainActor private final class NativePushDelegate:NSObject, UIApplicationDelegate {
    func application(_ application:UIApplication,didRegisterForRemoteNotificationsWithDeviceToken data:Data) {
        NativePushEnrollment.shared.finish(.success(data))
    }
    func application(_ application:UIApplication,didFailToRegisterForRemoteNotificationsWithError error:Error) {
        NativePushEnrollment.shared.finish(.failure(PushEnrollmentIssue.unavailable))
    }
}
private enum PushEnrollmentIssue:Error {case unavailable}
@MainActor final class NativePushEnrollment {
    static let shared=NativePushEnrollment()
    private var reservation:UUID?
    private var waiting:CheckedContinuation<Data,Error>?
    private var timeout:Task<Void,Never>?
    func token(stillCurrent:@escaping @MainActor ()->Bool) async throws -> Data {
        guard reservation==nil,stillCurrent() else {throw PushEnrollmentIssue.unavailable}
        let ticket=UUID();reservation=ticket
        let center=UNUserNotificationCenter.current()
        do {
            let settings=await center.notificationSettings()
            guard stillCurrent() else {throw PushEnrollmentIssue.unavailable}
            switch settings.authorizationStatus {
            case .notDetermined:
                guard try await center.requestAuthorization(options:[.alert,.badge,.sound]) else{throw PushEnrollmentIssue.unavailable}
            case .authorized,.provisional,.ephemeral:break
            default:throw PushEnrollmentIssue.unavailable
            }
            guard stillCurrent(),!Task.isCancelled else {throw PushEnrollmentIssue.unavailable}
        } catch {reservation=nil;throw error}
        return try await withCheckedThrowingContinuation { continuation in
            waiting=continuation
            timeout=Task { @MainActor [weak self] in
                do {try await Task.sleep(nanoseconds:25_000_000_000)} catch{return}
                guard let self,self.reservation==ticket else{return}
                let pending=self.waiting;self.waiting=nil
                // The callback has no request id. Retain the slot until it drains or the app restarts.
                pending?.resume(throwing:PushEnrollmentIssue.unavailable)
            }
            UIApplication.shared.registerForRemoteNotifications()
        }
    }
    func finish(_ result:Result<Data,Error>) {
        // Ignore unsolicited OS callbacks, including during the permission prompt.
        guard waiting != nil || timeout != nil else{return}
        timeout?.cancel();timeout=nil;reservation=nil
        let pending=waiting;waiting=nil;pending?.resume(with:result)
    }
}

@main struct HypouKMPApp: App {
    @UIApplicationDelegateAdaptor(NativePushDelegate.self) private var pushDelegate
    @StateObject private var live = LiveHostState()
    var body: some Scene { WindowGroup { HypouHostScene(live:live) } }
}

// The accepted callback fences admissions synchronously at the point of delivery.
// SwiftUI may coalesce a URL received and consumed in the same render pass.
@MainActor private struct HypouHostScene:View {
    @ObservedObject var live:LiveHostState
    @StateObject private var callbacks=HostSceneCallbacks()
    @State private var social=NativeAccountSocial.staging()
    var body: some View {
        if let installation=live.installation {
            Group {
                if live.setupFailed {Text("Não foi possível preparar o armazenamento seguro. Feche e abra o app para tentar novamente.")}
                else if live.ready {
                    VStack(spacing:0) {
                        if live.linkIssue {Text("Link de acesso indisponível. Use o código por e-mail.").font(.footnote)}
                        AuthenticatedHostView(installation:installation,settings:live.settings,
                            acceptsLinks:live.linksRequested && !live.linkIssue,callbacks:callbacks,social:social)
                    }.environment(\.hostPushEnabled,live.pushEnabled)
                } else {ProgressView("Preparando acesso").task {await live.prepare()} }
            }.onChange(of:live.linkIssue) { failed in if failed {callbacks.url=nil} }
            .onOpenURL { url in
                if social?.handleGoogle(url)==true{return}
                guard live.linksRequested,!live.linkIssue,callbacks.url == nil,
                      installation.graph.accountBridge.acceptsCallback(url:url.absoluteString) else{return}
                callbacks.receive(url)
            }
        } else if let issue=live.issue { Text(issue).padding() } else {
        #if DEBUG
        HypouDemoHost()
        #else
        Text("Esta versão interna não está disponível para uso em produção.").padding()
        #endif
        }
    }
}

#if DEBUG
private struct HypouDemoHost: View {
    @State private var enabled = false
    @State private var selected = 0
    @State private var qaGuestAccountStage:String?
    @State private var qaEmptyComposer=false
    // A person opening the offline demo gets the branded screens without launch arguments.
    // Explicit QA journeys retain their existing fixture selection.
    private func brandedDemo(_ flag:String)->Bool {
        let args=ProcessInfo.processInfo.arguments
        return !args.contains("--qa-offline-fixtures") || args.contains(flag)
    }
    // This fixture is only reachable after the explicit offline launch argument
    // prevented LiveHostState from creating any account services (DEBUG only).
    private var qaAccountStage:String? {
        let args=ProcessInfo.processInfo.arguments
        guard args.contains("--qa-offline-fixtures") else{return nil}
        let prefix="--qa-account-stage="
        guard let argument=args.first(where:{$0.hasPrefix(prefix)}) else{return nil}
        let stage=String(argument.dropFirst(prefix.count))
        return ["SIGNUP_CODE","RECOVERY_CODE","PROFILE","DELETE_APPLE","MEMBER_PROFILE"].contains(stage) ? stage : nil
    }
    var body: some View {
        if enabled,let stage=qaGuestAccountStage ?? qaAccountStage {
            AccountEntryPreview(initialStage:stage)
                // No public links can leave the isolated fixture during automation.
                .environment(\.openURL,OpenURLAction { _ in .discarded })
        } else if enabled {
            HypouTabShell(selection:$selected) {
                if brandedDemo("--qa-brand-explore") {
                    let memberEmpty=ProcessInfo.processInfo.arguments.contains("--qa-brand-explore-member-empty")
                    let guestEmpty=ProcessInfo.processInfo.arguments.contains("--qa-brand-explore-guest-empty")
                    ExploreScreen(fixturePageSize:2,brandFixture:true,
                        filteredEmpty:ProcessInfo.processInfo.arguments.contains("--qa-brand-explore-empty"),
                        emptyCatalog:memberEmpty || guestEmpty,
                        onCreateListing:memberEmpty ? {qaEmptyComposer=true} : nil,
                        onGuestAccount:guestEmpty ? {register in qaGuestAccountStage=register ? "REGISTER":"LOGIN"} : nil)
                } else { ExploreScreen() }
            } market: {
                VStack(spacing:0) {
                    Text("Demonstração offline de anúncios e propostas.").font(.footnote).padding(8)
                    if brandedDemo("--qa-brand-market") {
                        MarketScreen(fixtureVisual:HypouBrand.marketVisual,onExplore:{selected=0})
                    } else { MarketScreen() }
                }
            } chat: {
                CommsScreen()
            } account: {
                AccountScreen()
            }.sheet(isPresented:$qaEmptyComposer) {
                MarketCreateListingScreen(repository:MarketFixture(),stagePhoto:{_,_ in},visual:HypouBrand.marketVisual)
            }
        } else {
            HypouPreviewWelcome { enabled = true }
        }
    }
}
#endif
