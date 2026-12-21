import XCTest

final class HostSmokeTests:XCTestCase {
    func testOfflineTabsAndExplicitDemoEntry() throws {
        continueAfterFailure=false
        let app=XCUIApplication()
        // Debug-only switch disables live configuration BEFORE the graph is initialized.
        app.launchArguments=["--qa-offline-fixtures","-AppleLanguages","(pt-BR)","-AppleLocale","pt_BR"]
        app.launch()
        let start=app.buttons["Abrir demonstração"]
        XCTAssertTrue(start.waitForExistence(timeout:10),"O modo de teste precisa começar sem conta e sem rede.")
        start.tap()
        let bar=app.tabBars.firstMatch
        XCTAssertTrue(bar.waitForExistence(timeout:5))
        for title in ["Explorar","Chat","Perfil","Trocas","Explorar"] {
            let tab=bar.buttons[title]
            XCTAssertTrue(tab.waitForExistence(timeout:3),title)
            tab.tap()
            XCTAssertTrue(tab.isSelected,title)
        }
    }
}
