import Foundation
import XCTest
@testable import HypouReview
final class MarketProposalReviewTests:XCTestCase {
    private func ticket()->MarketProposalTicket{MarketProposalTicket(id:UUID(),target:UUID(),seller:"seller",buyer:"me",quantities:["item":2],cash:2000,itemTitle:"Controle",lines:["2 × Jogo","R$ 20,00"],total:"R$ 100,00")}
    func testOpenAndReturnHaveNoWrite(){var f=MarketProposalReviewFlow();let t=ticket();XCTAssertNil(f.begin());f.open(t);XCTAssertEqual(f.phase,.review);f.edit();XCTAssertNil(f.ticket);XCTAssertNil(f.begin());XCTAssertNil(f.receipt)}
    func testDoubleTapStartsOnlyOnce(){var f=MarketProposalReviewFlow();let t=ticket();f.open(t);XCTAssertEqual(f.begin(),t);XCTAssertNil(f.begin());f.edit();XCTAssertEqual(f.phase,.sending)}
    func testLostResponseReusesExactPayloadEvenAfterAnEditIsAttempted(){var f=MarketProposalReviewFlow();let t=ticket();f.open(t);_=f.begin();f.failed(t.id);f.edit();f.open(ticket());XCTAssertEqual(f.phase,.uncertain);XCTAssertEqual(f.begin(),t);f.finish(t.id,receipt:"existing");XCTAssertEqual(f.receipt,"existing");XCTAssertNil(f.begin())}
    func testLateConfirmationForOtherAttemptCannotComplete(){var f=MarketProposalReviewFlow();let t=ticket();f.open(t);_=f.begin();f.finish(UUID(),receipt:"wrong");f.failed(UUID());XCTAssertEqual(f.phase,.sending);XCTAssertNil(f.receipt);f.failed(t.id);XCTAssertEqual(f.phase,.uncertain)}
    func testReceiptPreventsFurtherWritesAndNewReview(){var f=MarketProposalReviewFlow();let t=ticket();f.open(t);_=f.begin();f.finish(t.id,receipt:"trade");f.open(ticket());f.edit();f.failed(t.id);XCTAssertEqual(f.phase,.sent);XCTAssertEqual(f.ticket,t);XCTAssertNil(f.begin())}
}
