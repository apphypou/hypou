import Foundation

public extension SupabaseChatService {
    /// The existing backend sends iOS notifications through APNs (not an FCM registration token).
    /// Never log device tokens. The app records its receipt under the signed-in account
    /// in Keychain, removes it before logout, and retries a failed deregistration.
    func registerAPNs(token: Data) async throws {
        guard !token.isEmpty, token.count <= 128 else { throw CommsError.invalidConfiguration }
        let hex = token.map { String(format:"%02x",$0) }.joined()
        _ = try await data("rest/v1/rpc/register_device_token","POST",body:["p_platform":"ios","p_token":hex])
    }
    func unregisterAPNs(token: Data) async throws {
        guard !token.isEmpty, token.count <= 128 else { throw CommsError.invalidConfiguration }
        let hex = token.map { String(format:"%02x",$0) }.joined()
        _ = try await data("rest/v1/rpc/unregister_device_token","POST",body:["p_token":hex])
    }
}
#if os(iOS)
import UIKit
import UserNotifications

/// Opt-in bridge: no automatic permissions prompt, registration, delegate installation or account action.
/// The host forwards app delegate success to registerAPNs(token:) and notification taps to conversation(from:).
@MainActor public enum CommsNativeNotifications {
    public static func enableFromUserAction() async throws -> Bool {
        let center = UNUserNotificationCenter.current()
        let settings = await center.notificationSettings()
        switch settings.authorizationStatus {
        case .notDetermined:
            guard try await center.requestAuthorization(options:[.alert,.badge,.sound]) else {return false}
        case .authorized,.provisional,.ephemeral: break
        default: return false
        }
        UIApplication.shared.registerForRemoteNotifications();return true
    }
    public static func conversation(from response:UNNotificationResponse)->UUID? {
        guard response.actionIdentifier == UNNotificationDefaultActionIdentifier else {return nil}
        return conversation(from:response.notification.request.content.userInfo)
    }
    public static func conversation(from payload:[AnyHashable:Any])->UUID? {
        guard let type=payload["type"] as? String, let id=payload["conversation_id"] as? String else{return nil}
        return ChatNotification.conversation(type:type,data:["conversation_id":id])
    }
}
#endif
