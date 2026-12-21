#if canImport(XCTest)
import XCTest

/// Add only to the separate offline HypouCommsPreview UITests target. Never open the real app here.
final class CommsPreviewUITests:XCTestCase {
    func testManualRetryPreservesDraftAndYieldsOnePresentationReceipt() throws {
        let app=XCUIApplication();app.launch()
        app.buttons["Simular falha no próximo envio"].tap()
        let entry=app.textFields["Sua mensagem"];entry.tap();entry.typeText("Reenvio local")
        app.buttons["Enviar"].tap();XCTAssertTrue(app.staticTexts["Envio sem confirmação."].exists)
        XCTAssertFalse(entry.exists)
        XCTAssertTrue(app.staticTexts["Reenvio local"].exists)
        XCTAssertFalse(app.staticTexts["Recibos locais: 1"].exists)
        app.buttons["Tentar novamente"].tap()
        XCTAssertTrue(app.staticTexts["Reenvio local"].exists);XCTAssertTrue(app.staticTexts["Recibos locais: 1"].exists)
        XCTAssertFalse(app.buttons["Tentar novamente"].exists)
    }
    func testChatRecordingAndCallControls() throws {
        let app=XCUIApplication();app.launch()
        let banner=app.staticTexts["HYPOU · Chat de demonstração"]
        XCTAssertTrue(banner.waitForExistence(timeout:4))
        let field=app.textFields["Sua mensagem"];field.tap();field.typeText("Teste local");app.buttons["Enviar"].tap()
        XCTAssertTrue(app.staticTexts["Teste local"].exists)
        app.buttons["Gravar áudio"].tap();XCTAssertTrue(app.staticTexts["Microfone não autorizado."].exists)
        app.buttons["Permitir microfone simulado"].tap();app.buttons["Gravar áudio"].tap()
        app.buttons["Concluir gravação"].tap();XCTAssertTrue(app.staticTexts["Áudio preparado, não enviado."].exists)
        app.buttons["Descartar áudio"].tap();app.buttons["Simular chamada recebida"].tap()
        XCTAssertTrue(app.staticTexts["Chamada recebida"].exists);app.buttons["Atender"].tap();XCTAssertTrue(app.staticTexts["Em chamada"].exists)
        app.buttons["Encerrar"].tap();app.buttons["Fechar"].tap();XCTAssertTrue(app.buttons["Gravar áudio"].exists)
    }
}
#endif
