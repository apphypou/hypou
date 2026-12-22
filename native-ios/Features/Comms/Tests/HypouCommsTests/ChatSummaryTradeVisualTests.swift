import Foundation
import XCTest
@testable import HypouComms

final class ChatSummaryTradeVisualTests:XCTestCase {
    private let base:[String:Any]=[
        "id":"10000000-0000-4000-8000-000000000001",
        "other_user":["display_name":"Teste"],
        "last_message_at":"2026-12-20T00:00:00Z",
        "unread_count":2,
        "match_status":"accepted"]
    private func decode(_ extra:[String:Any])throws->ChatSummary {
        let object=base.merging(extra){_,new in new}
        return try JSONDecoder().decode(ChatSummary.self,from:JSONSerialization.data(withJSONObject:object))
    }
    func testUsesOnlyNamesFromCurrentSummary()throws {
        let row=try decode(["cash_only":false,"my_item":["name":"  Teclado  "],"other_item":["name":"Violão","image_url":"https://example.invalid/never-fetched"]])
        XCTAssertEqual(row.tradeVisual?.myItem,"Teclado")
        XCTAssertEqual(row.tradeVisual?.otherItem,"Violão")
        XCTAssertEqual(row.unread_count,2);XCTAssertEqual(row.match_status,"accepted")
    }
    func testMalformedOrUnknownMetadataDoesNotBreakExistingInbox()throws {
        let cases:[[String:Any]]=[
            [:],["cash_only":"false"],
            ["cash_only":false,"my_item":["name":"\n "],"other_item":["name":"Violão"]],
            ["cash_only":false,"my_item":123,"other_item":["name":"Violão"]],
            ["cash_only":false,"my_item":["name":"Teclado"],"other_item":NSNull()],
            ["cash_only":true,"my_item":["name":"Não inferir valor"],"other_item":["name":"Violão"]]
        ]
        for props in cases {
            let row=try decode(props);XCTAssertNil(row.tradeVisual);XCTAssertEqual(row.name,"Teste");XCTAssertEqual(row.unread_count,2)
        }
    }
    func testDoesNotRelaxRequiredReceiptFields()throws {
        XCTAssertThrowsError(try decode(["id":"bad","cash_only":false,"other_item":["name":"Violão"]]))
    }
    func testFixtureConstructorRemainsAvailableWithoutTradeMetadata() {
        let row=ChatSummary(id:UUID(),other_user:.init(display_name:"Teste"),last_message_at:"now",unread_count:0,last_message:nil,match_status:"accepted")
        XCTAssertNil(row.tradeVisual)
    }
}
