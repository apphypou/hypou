import XCTest
@testable import HypouComms

@MainActor private final class VoiceFixture: IOSRoomDriver {
    var steps=[String](), onJoin:(() async -> Void)?, onPublish:(() async -> Void)?
    var event: (@MainActor (IOSRoomEvent)->Void)?
    func permission(camera: Bool) async throws { steps.append(camera ? "requestCamera":"requestMic") }
    func join(endpoint:String, token:String, event:@escaping @MainActor (IOSRoomEvent)->Void) async throws {
        steps.append("join");self.event=event;await onJoin?()
    }
    func publish(camera:Bool,enabled:Bool) async throws {
        steps.append((camera ? "camera:":"mic:")+(enabled ? "on":"off"));await onPublish?()
    }
    func disconnect() async {steps.append("disconnect")}
}
final class GuardedCallRoomTests:XCTestCase {
    let origin="wss://fixture.invalid"
    @MainActor func testNoPermissionNoConnectionAndWrongOriginNeverSeesToken() async throws {
        let f=VoiceFixture(), r=try GuardedCallRoom(driver:f,trustedOrigin:origin)
        do {try await r.connect(endpoint:origin,token:"fake",video:false,requireCurrent:{},event:{_ in});XCTFail()}catch{}
        XCTAssertEqual(f.steps,[])
        try await r.authorize(video:false)
        do {try await r.connect(endpoint:"wss://other.invalid",token:"fake",video:false,requireCurrent:{},event:{_ in});XCTFail()}catch{}
        XCTAssertEqual(f.steps,["requestMic"])
    }
    @MainActor func testValidVoiceUsesOneJoinAndNoCamera() async throws {
        let f=VoiceFixture(), r=try GuardedCallRoom(driver:f,trustedOrigin:origin)
        try await r.authorize(video:false)
        var events=0
        try await r.connect(endpoint:origin,token:"fake",video:false,requireCurrent:{},event:{_ in events+=1})
        f.event?(.peerArrived("fixture"))
        try await r.setMicrophone(false,requireCurrent:{})
        await r.close(); f.event?(.peerLeft("fixture"))
        XCTAssertEqual(f.steps,["requestMic","join","mic:on","mic:off","disconnect"]); XCTAssertEqual(events,1)
    }
    @MainActor func testLogoutDuringJoinCannotPublish() async throws {
        let f=VoiceFixture(), r=try GuardedCallRoom(driver:f,trustedOrigin:origin)
        var current=true; f.onJoin={current=false}
        try await r.authorize(video:true)
        do {
            try await r.connect(endpoint:origin,token:"fake",video:true,
                                requireCurrent:{if !current {throw CancellationError()}},event:{_ in});XCTFail()
        } catch{}
        XCTAssertFalse(f.steps.contains("mic:on"));XCTAssertFalse(f.steps.contains("camera:on"))
        XCTAssertEqual(f.steps.last,"disconnect")
    }
    @MainActor func testCloseDuringPublishDisconnectsAgainAndDropsLateEvents() async throws {
        let f=VoiceFixture(), r=try GuardedCallRoom(driver:f,trustedOrigin:origin)
        f.onPublish={await r.close()}
        try await r.authorize(video:true)
        do {
            try await r.connect(endpoint:origin,token:"fake",video:true,requireCurrent:{},event:{_ in XCTFail("stale event")})
            XCTFail()
        } catch {}
        f.event?(.disconnected);XCTAssertFalse(f.steps.contains("camera:on"))
        XCTAssertGreaterThanOrEqual(f.steps.filter{$0=="disconnect"}.count,2)
        f.onPublish=nil
    }
}
