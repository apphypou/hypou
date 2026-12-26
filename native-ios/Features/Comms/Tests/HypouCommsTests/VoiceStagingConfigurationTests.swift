import XCTest
@testable import HypouComms
final class VoiceStagingConfigurationTests:XCTestCase {
    func testRequiresThreeOptInsAndSeparateOrigin() {
        for staging in [true,false] {for voice in [true,false] {for sdk in [true,false] {
            let config=VoiceStagingConfiguration(stagingEnabled:staging,voiceEnabled:voice,sdkLinked:sdk,stagingHost:"account.fixture.invalid",liveKitHost:"media.fixture.invalid")
            XCTAssertEqual(config?.origin,staging && voice && sdk ? "wss://media.fixture.invalid":nil)
        }}}
        XCTAssertNil(VoiceStagingConfiguration(stagingEnabled:true,voiceEnabled:true,sdkLinked:true,stagingHost:"same.fixture.invalid",liveKitHost:"same.fixture.invalid"))
    }
    func testOnlyCanonicalDNSAdmitted() {
        for host in ["","media","https://media.fixture.invalid","media.fixture.invalid/path","user@media.fixture.invalid","media.fixture.invalid:443","Media.fixture.invalid","media..invalid","-media.invalid","media-.invalid","127.0.0.1","media.invalid ","media.invalid.","media.invalid?token=x","média.invalid"] {
            XCTAssertNil(VoiceStagingConfiguration(stagingEnabled:true,voiceEnabled:true,sdkLinked:true,stagingHost:"account.fixture.invalid",liveKitHost:host),host)
        }
    }
}
