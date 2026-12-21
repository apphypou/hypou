import XCTest

/// Add to Xcode UI-test bundle only; run on offline debug host routed to CommsScreen().
/// Requires visible fixture badge before performing any action. Never points at a real account.
final class CommsFixtureUITests:XCTestCase {
    func testNoSendUntilConsentThenExactlyOneMessageAfterReopening() {
        continueAfterFailure=false
        let app=XCUIApplication()
        app.launchArguments += ["--qa-comms-fixture"]
        app.launch()
        let chat=app.tabBars.buttons["Chat"];if chat.exists {chat.tap()}
        XCTAssertTrue(app.staticTexts["Demonstração local"].waitForExistence(timeout:5),"Refusing a non-fixture session")
        let conversation=app.buttons.containing(.staticText,identifier:"Conversa de demonstração").first
        XCTAssertTrue(conversation.waitForExistence(timeout:5));conversation.tap()
        let accept=app.buttons["Li e aceito os termos do chat"]
        XCTAssertTrue(accept.waitForExistence(timeout:5))
        let field=app.textFields["Sua mensagem"];let send=app.buttons["Enviar"]
        XCTAssertFalse(field.isEnabled);XCTAssertFalse(send.isEnabled)
        if !accept.isHittable {app.swipeUp()};accept.tap()
        XCTAssertTrue(field.isEnabled)
        let text="Mensagem de fixture sem rede"
        field.tap();field.typeText(text);send.tap()
        XCTAssertTrue(app.staticTexts[text].waitForExistence(timeout:4))
        app.buttons["Voltar"].tap()
        XCTAssertTrue(conversation.waitForExistence(timeout:4));conversation.tap()
        XCTAssertTrue(app.staticTexts[text].waitForExistence(timeout:4))
        XCTAssertEqual(app.staticTexts.matching(identifier:text).count,1)
    }
}
