import XCTest

/// Add ONLY to the Mac's native iOS UI-test bundle. Launch a Debug host with the setup in UI-VALIDATION.md.
final class ExploreNavigationUITests: XCTestCase {
    func testDeepFeedSellerBackPreservesSelectedRowAndWindowCoordinate() throws {
        continueAfterFailure = false
        let app = XCUIApplication()
        // Set HYPOU_UI_TARGET=visual-pilot on the test runner ONLY for the disconnected target.
        let offline = ProcessInfo.processInfo.environment["HYPOU_UI_TARGET"] == "visual-pilot"
        let mode = offline ? "fixture-visual" : "kmp-linked-fixture"
        app.launchArguments += ["--qa-explore-long-feed"]
        func capture(_ name:String) {
            let attachment=XCTAttachment(screenshot:app.screenshot())
            attachment.name=mode + "-" + name; attachment.lifetime = .keepAlways; add(attachment)
        }
        app.launch()
        XCTAssertTrue(app.staticTexts[offline ? "Prévia visual offline · 15 anúncios fictícios" : "Dados de demonstração"].waitForExistence(timeout: 10))
        let scroll = app.scrollViews["explore.feed"]
        XCTAssertTrue(scroll.waitForExistence(timeout: 5))
        let id = "fixture-12"
        let row = app.buttons["explore.item." + id]
        func visible() -> Bool {
            guard row.exists, row.isHittable else { return false }
            return scroll.frame.insetBy(dx: 0, dy: 6).contains(CGPoint(x: row.frame.midX,y: row.frame.midY))
        }
        XCTAssertFalse(visible(), "A deep item must begin off screen to exercise restoration.")
        var drags = 0
        while !visible() && drags < 48 {
            let start = scroll.coordinate(withNormalizedOffset: CGVector(dx: 0.5,dy: 0.76))
            start.press(forDuration: 0.2, thenDragTo: scroll.coordinate(withNormalizedOffset: CGVector(dx: 0.5,dy: 0.40)))
            drags += 1
        }
        XCTAssertGreaterThan(drags,0);XCTAssertTrue(visible())
        XCTAssertTrue(row.label.contains("Cômoda"),"The accessible listing must identify itself.")
        capture("01-feed-before")
        let before = row.frame
        row.tap()
        XCTAssertTrue(app.staticTexts["explore.detail." + id].waitForExistence(timeout: 4))
        capture("02-item")
        let seller = app.buttons["explore.seller.open"]
        XCTAssertTrue(seller.exists)
        if !seller.isHittable { app.swipeUp() }
        seller.tap()
        XCTAssertTrue(app.staticTexts["explore.seller.fixture-author"].waitForExistence(timeout: 4))
        capture("03-seller")
        app.buttons["explore.back.seller"].tap()
        XCTAssertTrue(app.staticTexts["explore.detail." + id].waitForExistence(timeout: 4))
        app.buttons["explore.back.detail"].tap()
        // Never scroll after return: doing so could make the test pass after a jump to the top.
        let restored = NSPredicate { _,_ in
            visible() && abs(row.frame.minY - before.minY) <= 2 && abs(row.frame.height - before.height) <= 2
        }
        let expectation = XCTNSPredicateExpectation(predicate: restored, object: nil)
        XCTAssertEqual(XCTWaiter.wait(for: [expectation],timeout: 4), .completed)
        capture("04-feed-restored")
    }
}
