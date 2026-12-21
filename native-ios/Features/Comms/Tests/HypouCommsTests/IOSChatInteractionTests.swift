import XCTest
@testable import HypouComms

final class IOSChatInteractionTests: XCTestCase {
    @MainActor func testBackAndReturnToSameThreadRejectsEarlierPlaybackAndUploadContinuation() async throws {
        let s = IOSChatPresentation(), a = UUID(), b = UUID()
        s.open(a); let old = try XCTUnwrap(s.ticket(for: a))
        XCTAssertTrue(s.allows(old)); XCTAssertNil(s.ticket(for: b))
        s.open(nil); s.open(b); s.open(a)
        XCTAssertFalse(s.allows(old)); XCTAssertTrue(s.allows(try XCTUnwrap(s.ticket(for: a))))
    }
    @MainActor func testBackgroundDoesNotAutomaticallyResumeSecondMediaSideEffect() async throws {
        let s = IOSChatPresentation(), a = UUID(); s.open(a)
        let tap = try XCTUnwrap(s.ticket(for: a))
        var uploads = 0, sends = 0
        let afterUpload = { if s.allows(tap) { sends += 1 } }
        uploads += 1; s.setVisible(false)
        XCTAssertNil(s.ticket(for: a)); afterUpload(); s.setVisible(true); afterUpload()
        XCTAssertEqual(uploads, 1); XCTAssertEqual(sends, 0)
        // Explicit renewed user action gets a new ticket; an already issued POST is not undone.
        let next = try XCTUnwrap(s.ticket(for: a)); if s.allows(next) { sends += 1 }; XCTAssertEqual(sends, 1)
    }
    @MainActor func testLateTransportOrOverlappingRefreshCannotEraseNextDraft() async {
        let request1 = UUID().uuidString, request2 = UUID().uuidString
        var draft = "primeira"
        func receive(_ req: String, before: String?, after: String?) {
            if IOSChatPresentation.resolvesComposer(request: req, pendingBeforeMerge: before, pendingAfterMerge: after) { draft = "" }
        }
        receive(request1, before: request1, after: nil); XCTAssertEqual(draft, "")
        draft = "segunda"; receive(request1, before: nil, after: nil); XCTAssertEqual(draft, "segunda")
        receive(request1, before: request2, after: request2); XCTAssertEqual(draft, "segunda")
        receive(request2, before: request2, after: request2); XCTAssertEqual(draft, "segunda")
        receive(request2, before: request2.lowercased(), after: nil); XCTAssertEqual(draft, "")
    }
}
