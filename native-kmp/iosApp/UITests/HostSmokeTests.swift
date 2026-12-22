import XCTest

final class HostSmokeTests:XCTestCase {
    func testOfflineTabsAndExplicitDemoEntry() throws {
        continueAfterFailure=false
        let app=XCUIApplication()
        app.launchArguments=["--qa-offline-fixtures","-AppleLanguages","(pt-BR)","-AppleLocale","pt_BR"]
        app.launch()
        let start=app.buttons["Abrir demonstração"]
        XCTAssertTrue(start.waitForExistence(timeout:10),"O modo de teste precisa começar sem conta e sem rede.")
        let welcomeCapture=XCTAttachment(screenshot:app.screenshot())
        welcomeCapture.name="00-Entrada"; welcomeCapture.lifetime = .keepAlways; add(welcomeCapture)
        start.tap()
        let journey=[(0,"Explorar"),(2,"Chat"),(3,"Perfil"),(1,"Trocas"),(0,"Explorar")]
        if #available(iOS 16.0,*) {
            let chrome=app.descendants(matching:.any).matching(identifier:"hypou.bottomNavigation").firstMatch
            XCTAssertTrue(chrome.waitForExistence(timeout:5),"A navegação da marca deve estar visível.")
            for (index,title) in journey {
                let selector=app.buttons.matching(identifier:"hypou.tab."+String(index))
                let button=selector.firstMatch
                XCTAssertTrue(button.waitForExistence(timeout:3),title)
                XCTAssertEqual(selector.count,1,"Deve haver apenas um botão interativo para "+title)
                XCTAssertTrue(button.isHittable,title)
                button.tap()
                let next=XCTNSPredicateExpectation(predicate:NSPredicate(format:"selected == true"),object:button)
                XCTAssertEqual(XCTWaiter.wait(for:[next],timeout:3),.completed,title)
                let capture=XCTAttachment(screenshot:app.screenshot())
                capture.name="Tab-\(index)-\(title)"
                capture.lifetime = .keepAlways; add(capture)
                for (other,_) in journey where other != index {
                    XCTAssertFalse(app.buttons["hypou.tab."+String(other)].isSelected)
                }
            }
        } else {
            let bar=app.tabBars.firstMatch
            XCTAssertTrue(bar.waitForExistence(timeout:5),"Fallback iOS 15 usa TabView nativa.")
            for (_,title) in journey {
                let button=bar.buttons[title]
                XCTAssertTrue(button.waitForExistence(timeout:3),title)
                XCTAssertTrue(button.isHittable,title)
                button.tap()
                XCTAssertTrue(button.isSelected,title)
            }
        }
    }
}
