import XCTest
@testable import HypouMarket

final class MarketPartnerNameTests:XCTestCase {
    func testPreRemovalReadAndLatePostRemovalReadCannotOverwriteNewGeneration() {
        let before=UUID(),after=UUID(),newer=UUID()
        XCTAssertFalse(MarketProposalReadGate.accepts(captured:before,current:after,leaseActive:true,cancelled:false))
        XCTAssertFalse(MarketProposalReadGate.accepts(captured:after,current:newer,leaseActive:true,cancelled:false))
        XCTAssertTrue(MarketProposalReadGate.accepts(captured:newer,current:newer,leaseActive:true,cancelled:false))
    }
    func testMatchingGenerationStillRejectsRetiredOwnerOrCancellation() {
        let generation=UUID()
        XCTAssertFalse(MarketProposalReadGate.accepts(captured:generation,current:generation,leaseActive:false,cancelled:false))
        XCTAssertFalse(MarketProposalReadGate.accepts(captured:generation,current:generation,leaseActive:true,cancelled:true))
    }
    func testReadOnlyNameDoesNotChangeTradeActionsOrStatus() {
        let id=UUID()
        let unknown=Trade(id:id,title:"Livro ↔ Jogo",status:"accepted",sideA:true)
        let known=Trade(id:id,title:"Livro ↔ Jogo",status:"accepted",sideA:true,otherDisplayName:"Pessoa de teste")
        XCTAssertNil(unknown.otherDisplayName)
        XCTAssertEqual(known.otherDisplayName,"Pessoa de teste")
        XCTAssertEqual(known.id,unknown.id)
        XCTAssertEqual(known.title,unknown.title)
        XCTAssertEqual(known.actions,unknown.actions)
        XCTAssertEqual(known.statusLabel,unknown.statusLabel)
    }
}
