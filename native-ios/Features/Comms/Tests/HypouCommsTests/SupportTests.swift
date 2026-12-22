import XCTest
@testable import HypouComms
final class SupportTests:XCTestCase {
    func testContactDoesNotTransmitContextOrPretendToCreateATicket(){
        for t in HypouSupportContact.allCases{
            let c=URLComponents(url:t.mailURL,resolvingAgainstBaseURL:false)!
            XCTAssertEqual(c.scheme,"mailto");XCTAssertEqual(c.path,"hypouapp@gmail.com")
            XCTAssertNil(c.host);XCTAssertNil(c.fragment)
            if t == .account{XCTAssertEqual(c.queryItems,[.init(name:"subject",value:"Solicitação de exclusão - Hypou")])}
            else{XCTAssertNil(c.queryItems)}
        }
    }
    func testReportUnknownHasOnlyReadOnlyChecksNotAnotherWrite(){
        var progress=ChatReportProgress();XCTAssertTrue(progress.beginWrite());XCTAssertFalse(progress.beginWrite())
        progress.unknown();XCTAssertFalse(progress.beginWrite());XCTAssertTrue(progress.beginCheck());XCTAssertFalse(progress.beginCheck())
        progress.resolve(.none);XCTAssertEqual(progress.stage,.missing);XCTAssertFalse(progress.beginWrite())
        XCTAssertTrue(progress.beginCheck());progress.resolve(.matching);XCTAssertEqual(progress.stage,.accepted)
        XCTAssertFalse(progress.beginCheck());XCTAssertFalse(progress.beginWrite())
    }
    func testDifferentPendingAndDeniedNeverClaimNewDetailsWereSent(){
        for denied in [false,true] {
            var p=ChatReportProgress();XCTAssertTrue(p.beginWrite())
            if denied{p.deny()}else{p.resolve(.different)}
            XCTAssertEqual(p.stage,denied ? .denied:.different);XCTAssertNotEqual(p.stage,.accepted)
            XCTAssertFalse(p.beginWrite());XCTAssertFalse(p.beginCheck())
            if !denied{XCTAssertTrue(p.feedback.contains("não foram enviados"))}
        }
    }
}
