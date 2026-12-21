#if os(iOS)
import AVFoundation
import HypouComms
import LiveKit

/// One controller per presentation. The host supplies privacy usage descriptions.
@MainActor public final class NativeCall {
    public let room = Room()
    private let service: SupabaseChatService
    private var ticket: ChatCallTicket?
    private var busy = false
    public init(service: SupabaseChatService) { self.service = service }
    public func start(conversation: UUID, kind: ChatCallKind) async throws {
        guard !busy, ticket == nil else { throw CommsError.unavailable }
        busy = true; defer { busy = false }
        guard await Self.allowed(.audio) else { throw CommsError.forbidden }
        if kind == .video { guard await Self.allowed(.video) else { throw CommsError.forbidden } }
        try await connect(service.startCall(in:conversation, kind:kind), incoming:false)
    }
    public func join(session: UUID) async throws {
        guard !busy, ticket == nil else { throw CommsError.unavailable }
        busy = true; defer { busy = false }
        let result = try await service.joinCall(id: session)
        guard await Self.allowed(.audio) else { throw CommsError.forbidden }
        if result.kind == .video { guard await Self.allowed(.video) else { throw CommsError.forbidden } }
        try await connect(result, incoming:true)
    }
    private static func allowed(_ type: AVMediaType) async -> Bool {
        switch AVCaptureDevice.authorizationStatus(for:type) {
        case .authorized: return true
        case .notDetermined: return await AVCaptureDevice.requestAccess(for:type)
        default: return false
        }
    }
    private func connect(_ result: ChatCallTicket, incoming: Bool) async throws {
        ticket = result
        do {
            try Task.checkCancellation()
            try await room.connect(url: result.url.absoluteString, token: result.token)
            try await room.localParticipant.setMicrophone(enabled:true)
            if result.kind == .video { try await room.localParticipant.setCamera(enabled:true) }
            if incoming { try await service.transition(result.call_session_id, to:.accepted) }
        } catch {
            await room.disconnect()
            do { try await service.transition(result.call_session_id, to:.ended); ticket = nil } catch { /* retain for an explicit end retry */ }
            throw error
        }
    }
    public func end() async throws {
        guard !busy else { throw CommsError.unavailable }
        busy = true; defer { busy = false }
        await room.disconnect()
        if let ticket { try await service.transition(ticket.call_session_id, to:.ended); self.ticket = nil }
    }
}
#endif
