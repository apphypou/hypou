import Foundation

public enum IOSRoomEvent: Sendable { case peerArrived(String), peerLeft(String), videoChanged, reconnecting, disconnected }
/// Per-call native SDK object. Never place a room secret in app state, a URL, logs or notifications.
@MainActor public protocol IOSRoomPort: AnyObject {
    func authorize(video:Bool) async throws
    func connect(endpoint:String, token:String, video:Bool, requireCurrent:@escaping @MainActor ()async throws->Void,
                 event:@escaping @MainActor (IOSRoomEvent)->Void) async throws
    func setMicrophone(_ enabled:Bool,requireCurrent:@escaping @MainActor () async throws->Void) async throws
    func setCamera(_ enabled:Bool,requireCurrent:@escaping @MainActor () async throws->Void) async throws
    func close() async
}

#if canImport(SwiftUI)
import SwiftUI
@MainActor public protocol IOSRoomVideo:AnyObject {func remoteVideo(peer:String)->AnyView?}
#endif

/// Shared by the actual LiveKit adapter and deterministic consent/teardown tests.
@MainActor public final class IOSRoomPrivacyGate {
    public enum Failure:Error {case closed, permission, alreadyStarted}
    private var closed=false,started=false,mic=false,camera=false
    public init(){}
    public func requireOpen() throws {if closed {throw Failure.closed}}
    public func grantMicrophone() throws {try requireOpen();mic=true}
    public func grantCamera() throws {try requireOpen();camera=true}
    public func begin(video:Bool) throws {
        try requireOpen();guard !started else{throw Failure.alreadyStarted}
        guard mic && (!video || camera) else{throw Failure.permission};started=true
    }
    public func requireTrack(video:Bool) throws {
        try requireOpen()
        guard started && mic && (!video || camera) else{throw Failure.permission}
    }
    public func close(){closed=true;mic=false;camera=false}
}
