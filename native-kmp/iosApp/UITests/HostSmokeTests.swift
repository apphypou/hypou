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
    func testBrandedOfflineExploreUsesProductionStage() throws {
        continueAfterFailure=false
        let app=XCUIApplication()
        app.launchArguments=["--qa-offline-fixtures","--qa-brand-explore","-AppleLanguages","(pt-BR)","-AppleLocale","pt_BR"]
        app.launch()
        let start=app.buttons["Abrir demonstração"]
        XCTAssertTrue(start.waitForExistence(timeout:10));start.tap()
        let details=app.buttons["explore.open-detail"]
        XCTAssertTrue(details.waitForExistence(timeout:5))
        XCTAssertTrue(app.buttons["explore.hypou"].exists)
        XCTAssertTrue(app.buttons["explore.flopou"].exists)
        capture(app,"Explore-Production-Stage")
        // Guest fixture must request login directly, never enter details.
        let prompt=app.alerts["Entre na sua conta para fazer uma proposta."]
        app.buttons["explore.hypou"].tap()
        XCTAssertTrue(prompt.waitForExistence(timeout:5))
        XCTAssertFalse(app.staticTexts["explore.detail.title"].exists)
        prompt.buttons["Entendi"].tap()
        XCTAssertTrue(details.waitForExistence(timeout:5))
        // Horizontal drag over the media from left to right uses the same intent.
        let startDrag=app.coordinate(withNormalizedOffset:CGVector(dx:0.20,dy:0.45))
        let endDrag=app.coordinate(withNormalizedOffset:CGVector(dx:0.78,dy:0.45))
        startDrag.press(forDuration:0.08,thenDragTo:endDrag)
        XCTAssertTrue(prompt.waitForExistence(timeout:5))
        XCTAssertFalse(app.staticTexts["explore.detail.title"].exists)
        prompt.buttons["Entendi"].tap()
        XCTAssertTrue(details.waitForExistence(timeout:5))
        details.tap()
        XCTAssertTrue(app.staticTexts["explore.detail.title"].waitForExistence(timeout:5))
        capture(app,"Explore-Detail")
        app.buttons["explore.back.detail"].tap()
        XCTAssertTrue(details.waitForExistence(timeout:5))
        app.buttons["explore.filter"].tap()
        XCTAssertTrue(app.staticTexts["Configurar busca"].waitForExistence(timeout:5))
        capture(app,"Explore-Filter-Sheet")
    }

    func testBrandedOfflineExploreClearsSeededEmptySearch() throws {
        continueAfterFailure=false
        let app=XCUIApplication()
        app.launchArguments=["--qa-offline-fixtures","--qa-brand-explore","--qa-brand-explore-empty","-AppleLanguages","(pt-BR)","-AppleLocale","pt_BR"]
        app.launch()
        let start=app.buttons["Abrir demonstração"]
        XCTAssertTrue(start.waitForExistence(timeout:10));start.tap()
        let clear=app.buttons["explore.empty.clear"]
        XCTAssertTrue(clear.waitForExistence(timeout:5))
        XCTAssertTrue(app.buttons["Ajustar filtros"].exists)
        XCTAssertFalse(app.buttons["explore.open-detail"].exists)
        capture(app,"Explore-Filtered-Empty")
        clear.tap()
        XCTAssertTrue(app.buttons["explore.open-detail"].waitForExistence(timeout:5))
        XCTAssertFalse(clear.exists)
        capture(app,"Explore-After-Clear")
        // Same branded stage, now exercising empty unfiltered member and guest routes
        // with no backend or real account. No extra suite/test count required.
        app.terminate()
        app.launchArguments=["--qa-offline-fixtures","--qa-brand-explore","--qa-brand-explore-member-empty","-AppleLanguages","(pt-BR)","-AppleLocale","pt_BR"]
        app.launch()
        XCTAssertTrue(start.waitForExistence(timeout:10));start.tap()
        let create=app.buttons["Cadastrar meu item"]
        XCTAssertTrue(create.waitForExistence(timeout:5))
        XCTAssertTrue(app.buttons["Convidar amigos"].exists)
        XCTAssertFalse(app.buttons["explore.empty.clear"].exists)
        capture(app,"Explore-Member-Empty")
        XCTAssertTrue(create.isHittable)
        create.tap()
        let heading=app.staticTexts["market.editor.heading"]
        XCTAssertTrue(heading.waitForExistence(timeout:5));XCTAssertEqual(heading.label,"Cadastrar Item")
        capture(app,"Explore-Member-Create")
        app.terminate()
        app.launchArguments=["--qa-offline-fixtures","--qa-brand-explore","--qa-brand-explore-guest-empty","-AppleLanguages","(pt-BR)","-AppleLocale","pt_BR"]
        app.launch()
        XCTAssertTrue(start.waitForExistence(timeout:10));start.tap()
        let guest=app.buttons["Criar conta grátis"]
        XCTAssertTrue(guest.waitForExistence(timeout:5))
        XCTAssertTrue(app.buttons["Já tenho conta"].exists)
        capture(app,"Explore-Guest-Empty")
        XCTAssertTrue(guest.isHittable)
        guest.tap()
        XCTAssertTrue(app.buttons["account.submit"].waitForExistence(timeout:5))
        XCTAssertEqual(app.buttons["account.submit"].label,"Criar conta")
        capture(app,"Explore-Guest-Register")
    }
    // MAC QA ONLY: AccountEntryPreview is the exact local native form, not a signed-in account.
    // These arguments must both be present. Never execute these tests against an authenticated backend.
    private func launchAccountFixture(_ stage:String)->XCUIApplication {
        continueAfterFailure=false
        let app=XCUIApplication()
        app.launchArguments=["--qa-offline-fixtures","--qa-account-stage="+stage,
            "-AppleLanguages","(pt-BR)","-AppleLocale","pt_BR"]
        app.launch()
        let start=app.buttons["Abrir demonstração"]
        XCTAssertTrue(start.waitForExistence(timeout:10),"The DEBUG offline fixture entry must appear.")
        start.tap()
        return app
    }

    private func waitEnabled(_ element:XCUIElement,_ expected:Bool) {
        let condition=XCTNSPredicateExpectation(predicate:NSPredicate(format:"exists == true AND enabled == %@",NSNumber(value:expected)),object:element)
        XCTAssertEqual(XCTWaiter.wait(for:[condition],timeout:5),.completed,"Expected enabled = \(expected) for \(element.identifier)")
    }

    private func tapVisible(_ element:XCUIElement,in app:XCUIApplication) {
        XCTAssertTrue(element.waitForExistence(timeout:5))
        // The existing AccountLookCanvas scroll view may be partly obscured by the native keyboard.
        // Scroll only when necessary so a hidden target is not tapped at an arbitrary coordinate.
        for _ in 0..<4 {
            if element.isHittable {element.tap();return}
            let scroll=app.scrollViews.firstMatch
            if scroll.exists {scroll.swipeUp()} else {app.swipeUp()}
        }
        XCTAssertTrue(element.isHittable,"Expected an accessible, hittable control: \(element.identifier)")
        element.tap()
    }

    private func assertNoOfflineSubmit(_ app:XCUIApplication) {
        let status=app.descendants(matching:.any).matching(identifier:"account.status").firstMatch
        let unexpected=XCTNSPredicateExpectation(predicate:NSPredicate(format:"exists == true"),object:status)
        unexpected.isInverted=true
        XCTAssertEqual(XCTWaiter.wait(for:[unexpected],timeout:1),.completed,"Input alone must not invoke even the local submit handler.")
    }

    private func checkAccountOTP(_ stage:String) {
        let app=launchAccountFixture(stage)
        let field=app.textFields["account.code"]
        let submit=app.buttons["account.submit"]
        XCTAssertTrue(field.waitForExistence(timeout:5))
        waitEnabled(submit,false)
        capture(app,stage+"-Empty")
        let ready=NSPredicate { object,_ in
            guard let input=object as? XCUIElement else {return false}
            return input.exists && input.isHittable
        }
        let hittable=XCTNSPredicateExpectation(predicate:ready,object:field)
        XCTAssertEqual(XCTWaiter.wait(for:[hittable],timeout:5),.completed,"The native OTP field must be accessible before a single tap.")
        field.tap()
        // If keyboard acquisition fails, preserve the actual one-tap state (before any code entry).
        let afterTap=XCTAttachment(screenshot:app.screenshot())
        afterTap.name=stage+"-After-Single-Tap"
        afterTap.lifetime = .deleteOnSuccess
        add(afterTap)
        field.typeText("01234")
        waitEnabled(submit,false)
        XCTAssertTrue(app.staticTexts["Digite os seis números do código."].waitForExistence(timeout:5))
        field.typeText("5")
        waitEnabled(submit,true)
        assertNoOfflineSubmit(app)
        capture(app,stage+"-Six-Not-Submitted")
        field.typeText("6")
        waitEnabled(submit,false)
        XCTAssertTrue(app.staticTexts["O código tem mais de seis dígitos. Apague os números extras."].waitForExistence(timeout:5))
        assertNoOfflineSubmit(app)
        capture(app,stage+"-Seven-Rejected")
        field.typeText(XCUIKeyboardKey.delete.rawValue)
        waitEnabled(submit,true)
        assertNoOfflineSubmit(app)
        tapVisible(submit,in:app)
        let notice=app.descendants(matching:.any).matching(identifier:"account.status").firstMatch
        XCTAssertTrue(notice.waitForExistence(timeout:5),"Only the explicit Confirmar button may show the fixture acknowledgement.")
        let expected="Prévia local: nenhum dado foi enviado."
        XCTAssertTrue(notice.label.contains(expected) || notice.staticTexts[expected].exists || app.staticTexts[expected].exists)
        XCTAssertFalse(app.staticTexts["Minha conta"].exists)
        capture(app,stage+"-Explicit-Local-Submit")
    }

    func testOfflineSignupOTPRequiresSixDigitsAndExplicitConfirmation() {checkAccountOTP("SIGNUP_CODE")}
    func testOfflineRecoveryOTPRequiresSixDigitsAndExplicitConfirmation() {checkAccountOTP("RECOVERY_CODE")}

    // Requires the independent settings-security-HOLD route patch. This exercises its
    // AccountEntryPreview branch and shared security controls, not the live sheet/controller.
    private func openOfflineSettings()->XCUIApplication {
        let app=launchAccountFixture("PROFILE")
        XCTAssertTrue(app.staticTexts["account.profile.name"].waitForExistence(timeout:5))
        XCTAssertFalse(app.buttons["account.settings.password"].exists)
        XCTAssertFalse(app.buttons["account.logout"].exists)
        XCTAssertFalse(app.buttons["account.delete.request"].exists)
        capture(app,"Profile-No-Security-Actions")
        tapVisible(app.buttons["account.settings"],in:app)
        XCTAssertTrue(app.staticTexts["Configurações"].waitForExistence(timeout:5))
        XCTAssertTrue(app.buttons["account.settings.password"].exists)
        XCTAssertTrue(app.buttons["account.logout"].exists)
        XCTAssertTrue(app.buttons["account.delete.request"].exists)
        capture(app,"Settings-Security-Entry")
        return app
    }

    // Same member layout and portfolio controls as the real host, immutable DEBUG fixture source.
    func testOfflineMemberProfileUsesActualPortfolioAndRatings() {
        let app=launchAccountFixture("MEMBER_PROFILE")
        XCTAssertTrue(app.staticTexts["account.profile.name"].waitForExistence(timeout:5))
        XCTAssertTrue(app.buttons["account.profile.createListing"].exists)
        XCTAssertTrue(app.staticTexts["Violão de estudo"].waitForExistence(timeout:5))
        capture(app,"Profile-Member-Items")
        let ratings=app.buttons.matching(identifier:"account.profile.ratings")
        XCTAssertTrue(ratings.firstMatch.waitForExistence(timeout:5));XCTAssertEqual(ratings.count,1)
        tapVisible(ratings.firstMatch,in:app)
        XCTAssertTrue(app.staticTexts["Pessoa de teste 1"].waitForExistence(timeout:5))
        XCTAssertTrue(app.staticTexts["Ótima troca!"].exists)
        XCTAssertTrue(app.staticTexts["Troca envolvendo Violão"].exists)
        capture(app,"Profile-Member-Ratings")
        tapVisible(app.buttons["Fechar"],in:app)
        XCTAssertTrue(app.staticTexts["account.profile.name"].exists)
        tapVisible(app.buttons["account.portfolio.saved"],in:app)
        let listing=app.buttons["account.saved.aaaaaaaa-0000-0000-0000-000000000003"]
        XCTAssertTrue(listing.waitForExistence(timeout:5))
        XCTAssertFalse(app.staticTexts["Violão de estudo"].exists)
        capture(app,"Profile-Member-Saved")
        tapVisible(app.buttons["account.portfolio.wishes"],in:app)
        XCTAssertTrue(app.staticTexts["Fone de ouvido"].waitForExistence(timeout:5))
        XCTAssertFalse(listing.exists)
        capture(app,"Profile-Member-Wishes")
    }

    func testOfflineSettingsLogoutCancellationAndDeletionConsentNeverSubmit() {
        let app=openOfflineSettings()
        tapVisible(app.buttons["account.logout"],in:app)
        let alert=app.alerts["Sair da conta?"]
        XCTAssertTrue(alert.waitForExistence(timeout:5))
        capture(app,"Settings-Logout-Confirmation")
        let cancel=alert.buttons["Continuar na conta"]
        XCTAssertTrue(cancel.exists); cancel.tap()
        XCTAssertTrue(app.staticTexts["Configurações"].waitForExistence(timeout:5))
        XCTAssertFalse(alert.exists)
        XCTAssertFalse(app.staticTexts["Prévia local: saída não executada."].exists)
        tapVisible(app.buttons["account.delete.request"],in:app)
        let consent=app.switches["account.delete.consent"]
        let submit=app.buttons["account.submit"]
        XCTAssertTrue(consent.waitForExistence(timeout:5))
        waitEnabled(submit,false)
        XCTAssertEqual(consent.value as? String,"0")
        capture(app,"Delete-Without-Consent")
        tapVisible(consent,in:app);waitEnabled(submit,true)
        capture(app,"Delete-Consent-Only-No-Submit")
        tapVisible(consent,in:app);waitEnabled(submit,false)
        assertNoOfflineSubmit(app)
        // Crucially do not tap a destructive submit, even in this inert fixture.
    }

    func testOfflineSettingsPasswordNavigationChecksConfirmationWithoutSaving() {
        let app=openOfflineSettings()
        tapVisible(app.buttons["account.settings.password"],in:app)
        let password=app.secureTextFields["account.password"]
        let confirmation=app.secureTextFields["account.confirm"]
        let submit=app.buttons["account.submit"]
        XCTAssertTrue(password.waitForExistence(timeout:5));waitEnabled(submit,false)
        password.tap();password.typeText("FixturePass12")
        tapVisible(confirmation,in:app);confirmation.typeText("FixturePass1")
        waitEnabled(submit,false)
        XCTAssertTrue(app.staticTexts["As senhas não coincidem."].waitForExistence(timeout:5))
        confirmation.typeText("2")
        waitEnabled(submit,true)
        assertNoOfflineSubmit(app)
        // No screenshot of the input state and no password save request.
    }

    func testOfflineAppleDeletionUnavailableRemainsDisabledAfterConsent() {
        let app=launchAccountFixture("DELETE_APPLE")
        let consent=app.switches["account.delete.consent"]
        let submit=app.buttons["account.submit"]
        XCTAssertTrue(consent.waitForExistence(timeout:5));waitEnabled(submit,false)
        tapVisible(consent,in:app);waitEnabled(submit,false)
        assertNoOfflineSubmit(app)
        capture(app,"Apple-Deletion-Unavailable-Consent-Only")
    }

    private func capture(_ app:XCUIApplication,_ name:String) {
        let screenshot=XCTAttachment(screenshot:app.screenshot())
        screenshot.name=name; screenshot.lifetime = .keepAlways; add(screenshot)
    }
}


extension HostSmokeTests {
    /// Real DEBUG host and FixtureChatService; no staging account, provider, picker or writes outside runtime memory.
    func testOfflineCommsConsentAndMessageRoundTrip() throws {
        continueAfterFailure=false
        let app=XCUIApplication()
        app.launchArguments=["--qa-offline-fixtures","-AppleLanguages","(pt-BR)","-AppleLocale","pt_BR"]
        let message="Mensagem local de fixture 7391"
        func launchDemoChat() {
            app.launch()
            let start=app.buttons["Abrir demonstração"]
            XCTAssertTrue(start.waitForExistence(timeout:10),"Exige entrada offline explícita; jamais use conta real.")
            start.tap()
            let tab:XCUIElement
            if #available(iOS 16.0,*) {tab=app.buttons["hypou.tab.2"]}
            else {tab=app.tabBars.buttons["Chat"]}
            XCTAssertTrue(tab.waitForExistence(timeout:5));XCTAssertTrue(tab.isHittable);tab.tap()
            let fixture=app.staticTexts.matching(NSPredicate(format:"identifier == %@ OR label == %@","comms.fixture.badge","Demonstração local")).firstMatch
            XCTAssertTrue(fixture.waitForExistence(timeout:5),"Recusar qualquer UI que não seja a demonstração real do app.")
            XCTAssertEqual(fixture.label,"Demonstração local")
        }
        func fixtureBadge()->XCUIElement {
            app.staticTexts.matching(NSPredicate(format:"identifier == %@ OR label == %@","comms.fixture.badge","Demonstração local")).firstMatch
        }
        func openFixtureConversation() {
            let labeled=app.buttons.matching(NSPredicate(format:"label CONTAINS %@","Conversa de demonstração"))
            let row=labeled.firstMatch.waitForExistence(timeout:5) ? labeled : app.buttons.containing(.staticText,identifier:"Conversa de demonstração")
            let open=row.firstMatch
            XCTAssertTrue(open.waitForExistence(timeout:5));XCTAssertEqual(row.count,1)
            XCTAssertTrue(open.isHittable);open.tap()
            XCTAssertTrue(fixtureBadge().waitForExistence(timeout:3));XCTAssertEqual(fixtureBadge().label,"Demonstração local")
        }
        let composer=app.textFields.matching(NSPredicate(format:"label == %@","Digite sua mensagem...")).firstMatch
        let send=app.buttons["Enviar"]
        let terms=app.staticTexts.matching(NSPredicate(format:"identifier == %@ OR label == %@","comms.consent.title","Termos de uso do chat")).firstMatch
        let accept=app.buttons.matching(NSPredicate(format:"identifier == %@ OR label == %@","comms.consent.accept","Aceitar e Continuar")).firstMatch
        let messages=app.descendants(matching:.any).matching(NSPredicate(format:"label == %@ OR (identifier == %@ AND value == %@)",message,"comms.message.body",message))
        func waitEnabled(_ element:XCUIElement,_ enabled:Bool,_ explanation:String) {
            let result=XCTNSPredicateExpectation(predicate:NSPredicate(format:"enabled == %@",NSNumber(value:enabled)),object:element)
            XCTAssertEqual(XCTWaiter.wait(for:[result],timeout:5),.completed,explanation)
        }
        func assertProviderActionsUnavailable() {
            // This fixture has no ChatAttachmentTransport, ChatAdministrationTransport or call provider.
            for label in ["Anexar mídia","Gravar áudio","Ligar","Vídeo","Opções da conversa","Arquivar","Excluir mensagem","comms.trade.read"] {
                XCTAssertFalse(app.buttons[label].exists,"Fixture não oferece ação conectada: "+label)
            }
        }
        let safetyContinue=app.buttons["comms.consent.continue"]
        let checkbox=app.buttons.matching(NSPredicate(format:"identifier == %@ OR label == %@","comms.consent.checkbox","Li e aceito os termos de uso")).firstMatch
        func assertUnconsented() {
            XCTAssertTrue(safetyContinue.waitForExistence(timeout:5))
            XCTAssertFalse(composer.exists,"Compositor oculto antes do aceite local.")
            XCTAssertFalse(send.exists,"Envio indisponível antes do aceite local.")
            XCTAssertFalse(messages.firstMatch.exists)
            XCTAssertFalse(accept.exists,"A primeira etapa não aceita os termos.")
            assertProviderActionsUnavailable()
        }
        launchDemoChat()
        capture(app,"Chat-Offline-Inbox")
        openFixtureConversation();assertUnconsented()
        capture(app,"Chat-Offline-Before-Consent")
        // In iOS 26, SwiftUI propagates the parent comms-screen identifier onto
        // the single native ScrollView (verified in the J25 XCTest hierarchy).
        // Scope the fallback to that exact view, not an arbitrary scroll target.
        let identifiedScroll=app.scrollViews.matching(identifier:"comms.thread.messages")
        let inheritedScroll=app.scrollViews.matching(identifier:"comms-screen")
        let threadScroll:XCUIElement
        if identifiedScroll.firstMatch.exists {
            XCTAssertEqual(identifiedScroll.count,1)
            threadScroll=identifiedScroll.firstMatch
        } else {
            XCTAssertTrue(inheritedScroll.firstMatch.waitForExistence(timeout:3))
            XCTAssertEqual(inheritedScroll.count,1)
            XCTAssertEqual(app.scrollViews.count,1)
            threadScroll=inheritedScroll.firstMatch
        }
        XCTAssertTrue(threadScroll.exists)
        XCTAssertTrue(threadScroll.isHittable)
        func reveal(_ control:XCUIElement) {
            for _ in 0..<8 {
                if control.exists,control.isHittable {break}
                // The terms body may extend below the screen. After scrolling
                // to the confirmation, the checkbox can be above the viewport.
                if control.exists,!control.frame.isEmpty,control.frame.midY < threadScroll.frame.minY {
                    threadScroll.swipeDown()
                } else { threadScroll.swipeUp() }
            }
            XCTAssertTrue(control.waitForExistence(timeout:5));XCTAssertTrue(control.isHittable)
        }
        reveal(safetyContinue);safetyContinue.tap()
        XCTAssertTrue(terms.waitForExistence(timeout:5))
        XCTAssertFalse(composer.exists);XCTAssertFalse(send.exists)
        reveal(checkbox)
        XCTAssertTrue(accept.waitForExistence(timeout:5))
        waitEnabled(accept,false,"Aceite explícito necessário.")
        checkbox.tap();waitEnabled(accept,true,"Checkbox habilita apenas a confirmação.")
        XCTAssertFalse(composer.exists);XCTAssertFalse(send.exists)
        reveal(checkbox);checkbox.tap();waitEnabled(accept,false,"Desmarcar impede confirmação.")
        reveal(checkbox);checkbox.tap();waitEnabled(accept,true,"Marcar não envia por si só.")
        XCTAssertFalse(composer.exists);XCTAssertFalse(send.exists)
        reveal(accept)
        capture(app,"Chat-Offline-Terms-Checked")
        accept.tap()
        XCTAssertTrue(composer.waitForExistence(timeout:5))
        waitEnabled(composer,true,"Aceite do actor local libera edição.")
        let consentGone=XCTNSPredicateExpectation(predicate:NSPredicate(format:"exists == false"),object:accept)
        XCTAssertEqual(XCTWaiter.wait(for:[consentGone],timeout:5),.completed)
        waitEnabled(send,false,"Rascunho vazio não pode enviar.")
        assertProviderActionsUnavailable()
        capture(app,"Chat-Offline-After-Consent")
        XCTAssertTrue(composer.isHittable);composer.tap();composer.typeText(message)
        waitEnabled(send,true,"Texto fictício habilita envio local.")
        XCTAssertTrue(send.isHittable,"O teclado não pode cobrir o botão de enviar no dispositivo Apple.")
        capture(app,"Chat-Offline-Keyboard")
        send.tap()
        let bubble=messages.firstMatch
        XCTAssertTrue(bubble.waitForExistence(timeout:5));XCTAssertEqual(messages.count,1,"Uma única mensagem no actor local.")
        waitEnabled(send,false,"O compositor deve limpar somente após o recibo local.")
        capture(app,"Chat-Offline-Message")
        let back=app.buttons["Voltar"]
        XCTAssertTrue(back.waitForExistence(timeout:5));XCTAssertTrue(back.isHittable);back.tap()
        openFixtureConversation()
        XCTAssertTrue(bubble.waitForExistence(timeout:5));XCTAssertEqual(messages.count,1)
        XCTAssertFalse(accept.exists);assertProviderActionsUnavailable()
        capture(app,"Chat-Offline-Reopened")
        // A new process recreates FixtureChatService. Consent and message must not persist to disk/account.
        app.terminate();launchDemoChat();openFixtureConversation();assertUnconsented()
        capture(app,"Chat-Offline-Relaunch-Reset")
    }
}


extension HostSmokeTests {
    /// The actual DEBUG HypouDemoHost MarketScreen() uses MarketFixture and the unbranded List/Form.
    /// No test covers the signed-in branded filter/cards path; it is not part of this demo.
    private func openOfflineMarket()->XCUIApplication {
        continueAfterFailure=false
        let app=XCUIApplication()
        app.launchArguments=["--qa-offline-fixtures","-AppleLanguages","(pt-BR)","-AppleLocale","pt_BR"]
        app.launch()
        let start=app.buttons["Abrir demonstração"]
        XCTAssertTrue(start.waitForExistence(timeout:10),"Exige entrada offline explícita.")
        XCTAssertTrue(start.isHittable);start.tap()
        let tab:XCUIElement
        if #available(iOS 16.0,*) {tab=app.buttons["hypou.tab.1"]}
        else {tab=app.tabBars.buttons["Trocas"]}
        XCTAssertTrue(tab.waitForExistence(timeout:5));XCTAssertTrue(tab.isHittable);tab.tap()
        XCTAssertTrue(app.staticTexts["Demonstração offline de anúncios e propostas."].waitForExistence(timeout:5))
        XCTAssertTrue(app.staticTexts["Demonstração local · dados de exemplo"].waitForExistence(timeout:5),"Não testar um Mercado autenticado.")
        return app
    }

    private func revealMarketControl(_ element:XCUIElement,in app:XCUIApplication) {
        // SwiftUI List/Form appear as a UICollectionView on current phones, or UITableView on older OS versions.
        let list:XCUIElement
        if app.collectionViews.firstMatch.exists {list=app.collectionViews.firstMatch}
        else if app.tables.firstMatch.exists {list=app.tables.firstMatch}
        else {list=app.scrollViews.firstMatch}
        for _ in 0..<6 {
            if element.exists && element.isHittable {return}
            XCTAssertTrue(list.exists,"Apenas a lista ou formulário nativo pode rolar para o alvo.")
            list.swipeUp()
        }
        XCTAssertTrue(element.waitForExistence(timeout:3))
        XCTAssertTrue(element.isHittable,"Controle não está acessível: \(element.identifier)")
    }

    // Separate screenshot gate: prove signed-in visual components with the local-only service.
    // Keep the original unbranded behavior test intact below.
    func testBrandedOfflineMarketUsesProductionComposer() {
        continueAfterFailure=false
        let app=XCUIApplication()
        app.launchArguments=["--qa-offline-fixtures","--qa-brand-market","--qa-brand-explore",
            "-AppleLanguages","(pt-BR)","-AppleLocale","pt_BR"]
        app.launch()
        let start=app.buttons["Abrir demonstração"]
        XCTAssertTrue(start.waitForExistence(timeout:10));start.tap()
        let tab=app.buttons["hypou.tab.1"]
        XCTAssertTrue(tab.waitForExistence(timeout:5));tab.tap()
        let title=app.staticTexts["market.proposals.title"]
        XCTAssertTrue(title.waitForExistence(timeout:5));XCTAssertEqual(title.label,"Propostas")
        XCTAssertTrue(app.buttons["market.proposals.filter.received"].waitForExistence(timeout:5))
        XCTAssertTrue(app.staticTexts["Demonstração local · dados de exemplo"].exists)
        capture(app,"Market-Branded-Propostas")
        // One seeded offer belongs to Recebidas; Enviadas must never leak it.
        let card=app.buttons["market.proposals.card.8accf634-9664-443e-8567-2670a44d0001"]
        let received=app.buttons["market.proposals.filter.received"]
        let sent=app.buttons["market.proposals.filter.sent"]
        XCTAssertTrue(card.waitForExistence(timeout:5))
        XCTAssertEqual(card.label,"Abrir proposta: Violão ↔ Bicicleta")
        XCTAssertTrue(received.isHittable);received.tap()
        XCTAssertTrue(received.isSelected);XCTAssertTrue(card.exists)
        XCTAssertTrue(sent.isHittable);sent.tap()
        XCTAssertTrue(app.staticTexts.matching(NSPredicate(format:"label == %@","Nenhuma proposta enviada")).firstMatch.waitForExistence(timeout:5))
        XCTAssertTrue(sent.isSelected);XCTAssertFalse(received.isSelected);XCTAssertFalse(card.exists)
        let discover=app.buttons.matching(NSPredicate(format:"label == %@","Explorar itens")).firstMatch
        XCTAssertTrue(discover.waitForExistence(timeout:5));XCTAssertTrue(discover.isHittable)
        discover.tap()
        XCTAssertTrue(app.buttons["explore.open-detail"].waitForExistence(timeout:5))
        XCTAssertTrue(app.buttons["hypou.tab.0"].isSelected)
        XCTAssertTrue(tab.isHittable);tab.tap()
        XCTAssertTrue(received.waitForExistence(timeout:5));XCTAssertTrue(received.isHittable);received.tap()
        XCTAssertTrue(card.waitForExistence(timeout:5));XCTAssertTrue(received.isSelected)
        let tools=app.buttons["market.proposals.tools"]
        XCTAssertTrue(tools.waitForExistence(timeout:5));XCTAssertTrue(tools.isHittable);tools.tap()
        let create=app.buttons["market.listing.create"]
        XCTAssertTrue(create.waitForExistence(timeout:5));XCTAssertTrue(create.isHittable);create.tap()
        let heading=app.staticTexts["market.editor.heading"]
        XCTAssertTrue(heading.waitForExistence(timeout:5));XCTAssertEqual(heading.label,"Cadastrar Item")
        let photo=app.buttons["market.editor.photo.add"].firstMatch
        XCTAssertTrue(photo.waitForExistence(timeout:5));XCTAssertTrue(photo.isHittable)
        XCTAssertTrue(app.buttons["market.editor.submit"].exists)
        capture(app,"Market-Branded-Cadastrar-Item")
        // No picker, consent change, create or real backend interaction.
    }

    func testOfflineMarketTradeConfirmationsCancelWithoutChangingState() {
        let app=openOfflineMarket()
        let title=app.staticTexts["Violão ↔ Bicicleta"]
        let received=app.staticTexts["Proposta recebida"]
        let accept=app.buttons["Aceitar proposta"]
        let reject=app.buttons["Recusar proposta"]
        revealMarketControl(accept,in:app)
        XCTAssertTrue(title.exists);XCTAssertTrue(received.exists)
        XCTAssertTrue(reject.exists)
        XCTAssertFalse(app.buttons["Ver detalhes da negociação"].exists,"MarketFixture não disponibiliza detalhes assinados.")
        capture(app,"Market-Offline-Received")
        for (action,confirmation) in [(accept,"Aceitar proposta?"),(reject,"Recusar proposta?")] {
            XCTAssertTrue(action.isHittable);action.tap()
            let dialog=app.alerts[confirmation]
            XCTAssertTrue(dialog.waitForExistence(timeout:5))
            XCTAssertTrue(dialog.staticTexts["Violão ↔ Bicicleta"].exists)
            XCTAssertTrue(dialog.buttons["Confirmar"].exists,"Mudança exige confirmação explícita.")
            capture(app,"Market-Offline-"+confirmation)
            let cancel=dialog.buttons["Voltar"]
            XCTAssertTrue(cancel.isHittable);cancel.tap()
            XCTAssertTrue(received.waitForExistence(timeout:5))
            let gone=XCTNSPredicateExpectation(predicate:NSPredicate(format:"exists == false"),object:dialog)
            XCTAssertEqual(XCTWaiter.wait(for:[gone],timeout:5),.completed)
            XCTAssertTrue(accept.exists);XCTAssertTrue(reject.exists)
            XCTAssertFalse(app.buttons["Confirmar entrega"].exists)
        }
        capture(app,"Market-Offline-Trade-Unchanged")
    }

    /// Actual SwiftUI -> Swift adapter -> KMP MarketFixture -> refreshed UI.
    /// All state stays in this DEBUG demo's in-memory repository.
    func testOfflineReceivedOfferAcceptAndSingleParticipantDelivery() {
        let app=openOfflineMarket()
        let accept=app.buttons["Aceitar proposta"]
        let delivery=app.buttons["Confirmar entrega"]
        let cancel=app.buttons["Cancelar negociação"]
        let received=app.staticTexts["Proposta recebida"]
        let accepted=app.staticTexts["Aguardando entrega"]
        let waiting=app.staticTexts["Aguardando a outra pessoa"]
        func confirm(_ action:XCUIElement,_ title:String) {
            revealMarketControl(action,in:app);XCTAssertTrue(action.isHittable);action.tap()
            let dialog=app.alerts[title]
            XCTAssertTrue(dialog.waitForExistence(timeout:5))
            XCTAssertTrue(dialog.staticTexts["Violão ↔ Bicicleta"].exists)
            let submit=dialog.buttons["Confirmar"]
            XCTAssertTrue(submit.isHittable);submit.tap()
        }
        revealMarketControl(accept,in:app);XCTAssertTrue(received.exists)
        XCTAssertFalse(delivery.exists)
        confirm(accept,"Aceitar proposta?")
        XCTAssertTrue(accepted.waitForExistence(timeout:5))
        XCTAssertFalse(received.exists);XCTAssertFalse(accept.exists);XCTAssertFalse(app.buttons["Recusar proposta"].exists)
        confirm(delivery,"Confirmar entrega?")
        XCTAssertTrue(waiting.waitForExistence(timeout:5))
        XCTAssertFalse(delivery.exists,"A mesma pessoa não pode confirmar entrega duas vezes.")
        XCTAssertFalse(app.staticTexts["Concluída"].exists,"Falta a confirmação da outra pessoa.")
        XCTAssertTrue(cancel.exists)
        capture(app,"Market-Offline-Delivery-Waits-For-Partner")
        // A real process restart must seed the original demo again, never persist the local transaction.
        app.terminate()
        let relaunched=openOfflineMarket()
        let freshAccept=relaunched.buttons["Aceitar proposta"]
        revealMarketControl(freshAccept,in:relaunched)
        XCTAssertTrue(relaunched.staticTexts["Proposta recebida"].exists)
        XCTAssertFalse(relaunched.staticTexts["Aguardando a outra pessoa"].exists)
        XCTAssertFalse(relaunched.buttons["Confirmar entrega"].exists)
    }

    func testOfflineMarketIncompleteDraftCannotPublishAndReopensEmpty() {
        let app=openOfflineMarket()
        let create=app.buttons["market.listing.create"]
        let close=app.buttons["market.listing.close"]
        let name=app.textFields["market.listing.name"]
        let consent=app.switches["market.listing.consent"]
        let submit=app.buttons["market.listing.submit"]
        let validation=app.staticTexts["Informe um valor válido, por exemplo 125,90."]
        let published=app.buttons.matching(NSPredicate(format:"identifier BEGINSWITH %@","market.listing.edit."))
        func assertEmptyName() {
            XCTAssertTrue(name.waitForExistence(timeout:5))
            // Empty native UITextField exposes either its placeholder or an empty accessibility value.
            let value=name.value as? String ?? ""
            XCTAssertTrue(value.isEmpty || value=="Nome")
        }
        XCTAssertTrue(create.waitForExistence(timeout:5));XCTAssertTrue(create.isHittable)
        XCTAssertEqual(published.count,0);create.tap()
        assertEmptyName()
        capture(app,"Market-Offline-Empty-Draft")
        revealMarketControl(consent,in:app)
        XCTAssertEqual(consent.value as? String,"0","Novo rascunho nunca autoriza análise por padrão.")
        // XCTest on iOS 26 reports the full labeled row as the Switch element.
        // A center tap hit the text rather than the trailing native control in J23.
        func toggleConsent(to expected:String) {
            XCTAssertTrue(consent.isEnabled);XCTAssertTrue(consent.isHittable)
            consent.coordinate(withNormalizedOffset:CGVector(dx:0.90,dy:0.5)).tap()
            let state=XCTNSPredicateExpectation(predicate:NSPredicate(format:"value == %@",expected),object:consent)
            XCTAssertEqual(XCTWaiter.wait(for:[state],timeout:5),.completed)
            XCTAssertEqual(consent.value as? String,expected)
        }
        toggleConsent(to:"1")
        toggleConsent(to:"0")
        revealMarketControl(submit,in:app)
        // This intentionally invalid local form has no price, photo, name or consent. Validation
        // must reject BEFORE the service's review/save; no picker and no valid publication are attempted.
        XCTAssertTrue(submit.isHittable);submit.tap()
        XCTAssertTrue(validation.waitForExistence(timeout:5))
        XCTAssertFalse(app.staticTexts["Anúncio enviado para análise."].exists)
        XCTAssertFalse(app.staticTexts["Anúncio aprovado."].exists)
        capture(app,"Market-Offline-Invalid-Draft-Blocked")
        XCTAssertTrue(close.waitForExistence(timeout:5));XCTAssertTrue(close.isHittable);close.tap()
        XCTAssertTrue(create.waitForExistence(timeout:5));XCTAssertEqual(published.count,0)
        XCTAssertTrue(create.isHittable);create.tap()
        assertEmptyName();XCTAssertFalse(validation.exists)
        revealMarketControl(consent,in:app);XCTAssertEqual(consent.value as? String,"0")
        capture(app,"Market-Offline-Reopened-Empty")
        XCTAssertTrue(close.isHittable);close.tap()
        XCTAssertTrue(create.waitForExistence(timeout:5));XCTAssertEqual(published.count,0)
    }
}
