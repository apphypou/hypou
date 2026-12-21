import XCTest
@testable import HypouComms

final class IOSRoomPrivacyTests:XCTestCase {
    @MainActor func testPermissionsAreIndependentAndCannotStartTwice() async throws {
        let audio=IOSRoomPrivacyGate();XCTAssertThrowsError(try audio.begin(video:false))
        try audio.grantMicrophone();XCTAssertThrowsError(try audio.requireTrack(video:false));try audio.begin(video:false)
        try audio.requireTrack(video:false);XCTAssertThrowsError(try audio.requireTrack(video:true))
        XCTAssertThrowsError(try audio.begin(video:false))
        let video=IOSRoomPrivacyGate();try video.grantCamera()
        XCTAssertThrowsError(try video.begin(video:true));try video.grantMicrophone();try video.begin(video:true)
    }
    @MainActor func testLatePermissionCannotReenableClosedOrReplacedRoom() async throws {
        let a=IOSRoomPrivacyGate();try a.grantMicrophone();a.close();a.close()
        XCTAssertThrowsError(try a.grantCamera());XCTAssertThrowsError(try a.requireOpen())
        XCTAssertThrowsError(try a.begin(video:false))
        let b=IOSRoomPrivacyGate();XCTAssertThrowsError(try b.begin(video:false))
    }
}
