#if os(iOS)
import AVFoundation
import Foundation
import HypouComms
import LiveKit

/// Optional, voice-only adapter. Deliberately not registered by the shipping host.
/// It only consumes a validated KMP ticket. Never starts/accepts a second Supabase call.
@MainActor public enum LiveKitVoiceRoom {
    public static func make(trustedOrigin: String) throws -> any IOSRoomPort {
        try GuardedCallRoom(driver: VoiceDriver(), trustedOrigin: trustedOrigin)
    }
}

@MainActor private final class VoiceDriver: NSObject, IOSRoomDriver, RoomDelegate {
    private let room = Room()
    private var event: (@MainActor (IOSRoomEvent)->Void)?
    func permission(camera: Bool) async throws {
        // No camera capture until an owner-bound remote renderer and real-device UX are validated.
        guard !camera,
              let copy = Bundle.main.object(forInfoDictionaryKey: "NSMicrophoneUsageDescription") as? String,
              !copy.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else { throw CommsError.unavailable }
        switch AVCaptureDevice.authorizationStatus(for: .audio) {
        case .authorized: return
        case .notDetermined:
            guard await AVCaptureDevice.requestAccess(for: .audio) else { throw CommsError.forbidden }
        default: throw CommsError.forbidden
        }
    }
    func join(endpoint: String, token: String, event: @escaping @MainActor (IOSRoomEvent)->Void) async throws {
        self.event=event; room.add(delegate: self)
        try await room.connect(url: endpoint, token: token)
        // Participants already present when join completed need not produce a new join event.
        for peer in room.remoteParticipants.values { if let id=peer.identity?.stringValue { event(.peerArrived(id)) } }
    }
    func publish(camera: Bool, enabled: Bool) async throws {
        guard !camera else { throw CommsError.unavailable }
        try await room.localParticipant.setMicrophone(enabled: enabled)
    }
    func disconnect() async {
        event=nil; room.remove(delegate: self); await room.disconnect()
    }
    nonisolated func room(_ room: Room, participantDidConnect participant: RemoteParticipant) {
        guard let id=participant.identity?.stringValue else{return}
        Task { @MainActor [weak self] in self?.event?(.peerArrived(id)) }
    }
    nonisolated func room(_ room: Room, participantDidDisconnect participant: RemoteParticipant) {
        guard let id=participant.identity?.stringValue else{return}
        Task { @MainActor [weak self] in self?.event?(.peerLeft(id)) }
    }
    nonisolated func room(_ room: Room, didUpdateConnectionState state: ConnectionState, from oldState: ConnectionState) {
        Task { @MainActor [weak self] in
            if state == .disconnected { self?.event?(.disconnected) }
            if state == .reconnecting { self?.event?(.reconnecting) }
            if state == .connected, let self {
                for peer in room.remoteParticipants.values { if let id=peer.identity?.stringValue { self.event?(.peerArrived(id)) } }
            }
        }
    }
}
#endif
