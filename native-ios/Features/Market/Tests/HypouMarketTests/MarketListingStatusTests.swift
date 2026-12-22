import XCTest
@testable import HypouMarket
final class MarketListingStatusTests:XCTestCase {
    func testSuggestedRestockDoesNotMutateStoredListing(){var item=ListingDraft();item.isEdit=true;item.stock=0;item.displayedOwnerStatus="inactive";item.displayedAvailable=0;item.displayedReserved=0
        let draft=item.preparedForEditor();XCTAssertEqual(item.stock,0);XCTAssertEqual(draft.stock,1);XCTAssertTrue(draft.isRestockingEmptyListing);XCTAssertFalse(draft.consent)}
    func testReservedUnitsAreMinimum(){var item=ListingDraft();item.stock=8;item.isEdit=true;item.displayedAvailable=2;item.displayedReserved=6
        XCTAssertEqual(item.minimumEditableStock,6);XCTAssertEqual(item.preparedForEditor().stock,8);XCTAssertFalse(item.isRestockingEmptyListing)}
    func testNewEmptyDraftIsNotSilentRestock(){var item=ListingDraft();item.stock=0;XCTAssertEqual(item.preparedForEditor().stock,0);XCTAssertEqual(item.minimumEditableStock,1);XCTAssertFalse(item.isRestockingEmptyListing)}
}
