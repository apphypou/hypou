#if os(iOS)
import Foundation
import SwiftUI
import AVFoundation
import HypouComms
import LiveKit

/// Media only. KMP owns accepted/declined/missed/ended receipts and caller vs callee rules.
@MainActor public final class NativeCall: NSObject, IOSRoomPort, IOSRoomVideo, RoomDelegate {
    public let room=Room()
    private var closed=false
    private let privacy=IOSRoomPrivacyGate()
    private var handler:(@MainActor (IOSRoomEvent)->Void)?
    public override init(){super.init();room.add(delegate:self)}
    private func permission(_ media:AVMediaType,key:String) async throws {
        guard !closed, !(Bundle.main.object(forInfoDictionaryKey:key) as? String ?? "").isEmpty else{throw CommsError.forbidden}
        let status=AVCaptureDevice.authorizationStatus(for:media)
        let ok:Bool
        if status == .notDetermined {ok=await AVCaptureDevice.requestAccess(for:media)} else {ok=status == .authorized}
        try Task.checkCancellation();guard ok && !closed else{throw CommsError.forbidden}
    }
    public func authorize(video:Bool) async throws {
        try await permission(.audio,key:"NSMicrophoneUsageDescription");try privacy.grantMicrophone()
        if video {try await permission(.video,key:"NSCameraUsageDescription");try privacy.grantCamera()}
    }
    public func connect(endpoint:String,token:String,video:Bool,requireCurrent:@escaping @MainActor ()async throws->Void,
                        event:@escaping @MainActor (IOSRoomEvent)->Void) async throws {
        try privacy.begin(video:video);handler=event
        func check() async throws {try await requireCurrent();try Task.checkCancellation();try privacy.requireOpen()}
        do {
            try await check();try await room.connect(url:endpoint,token:token)
            try await check();try await room.localParticipant.setMicrophone(enabled:true)
            if video {try await check();try await room.localParticipant.setCamera(enabled:true)}
            try await check()
            for identity in room.remoteParticipants.keys {event(.peerArrived(identity.stringValue))}
        }catch{await close();throw error}
    }
    public func setMicrophone(_ enabled:Bool,requireCurrent:@escaping @MainActor ()async throws->Void) async throws {
        if enabled {try await requireCurrent();try privacy.requireTrack(video:false)}
        try await room.localParticipant.setMicrophone(enabled:enabled)
        if enabled {do{try await requireCurrent();try privacy.requireOpen()}catch{await close();throw error}}
    }
    public func setCamera(_ enabled:Bool,requireCurrent:@escaping @MainActor ()async throws->Void) async throws {
        if enabled {try await requireCurrent();try privacy.requireTrack(video:true);guard AVCaptureDevice.authorizationStatus(for:.video) == .authorized else{throw CommsError.forbidden}}
        try await room.localParticipant.setCamera(enabled:enabled)
        if enabled {do{try await requireCurrent();try privacy.requireOpen()}catch{await close();throw error}}
    }
    public func close() async {closed=true;privacy.close();handler=nil;room.remove(delegate:self);await room.disconnect()}
    public func remoteVideo(peer:String)->AnyView? {
        guard !closed,let participant=room.remoteParticipants.first(where:{$0.key.stringValue.caseInsensitiveCompare(peer) == .orderedSame})?.value,
              let track=participant.videoTracks.compactMap({$0.track as? VideoTrack}).first else{return nil}
        return AnyView(SwiftUIVideoView(track).accessibilityLabel("Vídeo da outra pessoa"))
    }
    nonisolated public func room(_ room:Room,participant:RemoteParticipant,didSubscribeTrack publication:RemoteTrackPublication) {
        Task{@MainActor in self.handler?(.videoChanged)}
    }
    nonisolated public func room(_ room:Room,participant:RemoteParticipant,didUnsubscribeTrack publication:RemoteTrackPublication) {
        Task{@MainActor in self.handler?(.videoChanged)}
    }
    nonisolated public func room(_ room:Room,participantDidConnect p:RemoteParticipant) {
        guard let id=p.identity?.stringValue else{return};Task{@MainActor in self.handler?(.peerArrived(id))}
    }
    nonisolated public func room(_ room:Room,participantDidDisconnect p:RemoteParticipant) {
        guard let id=p.identity?.stringValue else{return};Task{@MainActor in self.handler?(.peerLeft(id))}
    }
    nonisolated public func room(_ room:Room,didStartReconnectWithMode mode:ReconnectMode) {Task{@MainActor in self.handler?(.reconnecting)}}
    nonisolated public func room(_ room:Room,didCompleteReconnectWithMode mode:ReconnectMode) {
        Task{@MainActor in for id in room.remoteParticipants.keys{self.handler?(.peerArrived(id.stringValue))}}
    }
    nonisolated public func room(_ room:Room,didDisconnectWithError error:LiveKitError?) {Task{@MainActor in self.handler?(.disconnected)}}
}
#endif
