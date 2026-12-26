import Foundation

/// A single-use media backend: no Supabase, owner lookup, signaling, persistence or logging.
/// connect must not auto-publish a local track. disconnect must tolerate a late connect completion.
@MainActor public protocol IOSRoomDriver: AnyObject {
    func permission(camera: Bool) async throws
    func join(endpoint: String, token: String, event: @escaping @MainActor (IOSRoomEvent)->Void) async throws
    func publish(camera: Bool, enabled: Bool) async throws
    func disconnect() async
}

/// User-visible controls pass through this same adapter. Local permission is not membership or
/// chat consent: KMP validates those before minting a ticket; requireCurrent rechecks the lease.
@MainActor public final class GuardedCallRoom: IOSRoomPort {
    private let driver: any IOSRoomDriver
    private let gate = IOSRoomPrivacyGate()
    private let origin: String
    public init(driver: any IOSRoomDriver, trustedOrigin: String) throws {
        guard let url = URLComponents(string: trustedOrigin),
              url.scheme == "wss", let host = url.host, !host.isEmpty,
              url.user == nil, url.password == nil, url.query == nil, url.fragment == nil,
              url.path.isEmpty else { throw CommsError.unavailable }
        self.driver = driver; self.origin = trustedOrigin
    }
    public func authorize(video: Bool) async throws {
        try gate.requireOpen(); try Task.checkCancellation()
        try await driver.permission(camera: false)
        try Task.checkCancellation(); try gate.grantMicrophone()
        if video {
            try await driver.permission(camera: true)
            try Task.checkCancellation(); try gate.grantCamera()
        }
    }
    public func connect(endpoint: String, token: String, video: Bool,
                        requireCurrent: @escaping @MainActor () async throws -> Void,
                        event: @escaping @MainActor (IOSRoomEvent)->Void) async throws {
        guard endpoint == origin, !token.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else { throw CommsError.forbidden }
        try await requireCurrent(); try Task.checkCancellation(); try gate.begin(video: video)
        do {
            try await driver.join(endpoint: endpoint, token: token) { [weak self] value in
                guard let self, (try? self.gate.requireOpen()) != nil else { return }
                event(value)
            }
            try await set(camera: false, enabled: true, current: requireCurrent)
            if video { try await set(camera: true, enabled: true, current: requireCurrent) }
        } catch {
            await close(); throw error
        }
    }
    private func set(camera: Bool, enabled: Bool, current: @escaping @MainActor () async throws->Void) async throws {
        do {
            try await current(); try Task.checkCancellation(); try gate.requireTrack(video: camera)
            try await driver.publish(camera: camera, enabled: enabled)
            // If the SDK completed *after* close/logout, disconnect again on purpose.
            try await current(); try Task.checkCancellation(); try gate.requireTrack(video: camera)
        } catch {
            await close(); throw error
        }
    }
    public func setMicrophone(_ enabled: Bool, requireCurrent: @escaping @MainActor () async throws->Void) async throws {
        try await set(camera: false, enabled: enabled, current: requireCurrent)
    }
    public func setCamera(_ enabled: Bool, requireCurrent: @escaping @MainActor () async throws->Void) async throws {
        try await set(camera: true, enabled: enabled, current: requireCurrent)
    }
    public func close() async { gate.close(); await driver.disconnect() }
}
