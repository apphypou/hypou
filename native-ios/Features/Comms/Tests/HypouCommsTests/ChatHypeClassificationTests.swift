import Foundation
import XCTest
@testable import HypouComms

final class ChatHypeClassificationTests:XCTestCase {
    func testHypeClassificationParityAndFailClosed() throws {
        let thread=UUID(),sender=UUID()
        let msg:[String:Any]=["id":UUID().uuidString,"conversation_id":thread.uuidString,"sender_id":sender.uuidString,"content":"Olá","message_type":"text","created_at":"2026-12-23T12:00:00Z"]
        let cases:[(String,Any?,Any?,Bool)]=[
            ("accepted",NSNull(),NSNull(),true),
            ("accepted",NSNull(),"2026-12-23T12:00:00Z",false),
            ("completed",NSNull(),NSNull(),false),("cancelled",NSNull(),NSNull(),false),("rejected",NSNull(),NSNull(),false),("pending",NSNull(),NSNull(),false),
            ("accepted",msg,NSNull(),false),("accepted",NSNull(),nil,false),("accepted",nil,NSNull(),false),("accepted",NSNull(),123,false),
        ]
        for (status,last,opened,expected) in cases {
            var json:[String:Any]=["id":thread.uuidString,"other_user":["display_name":"Pessoa fictícia"],"last_message_at":"2026-12-23T12:00:00Z","unread_count":0,"match_status":status]
            json["last_message"]=last;json["hype_opened_at"]=opened
            let row=try JSONDecoder().decode(ChatSummary.self,from:JSONSerialization.data(withJSONObject:json))
            XCTAssertEqual(row.isNewHype,expected,"case \(status) \(String(describing:last)) \(String(describing:opened))")
        }
    }
}
