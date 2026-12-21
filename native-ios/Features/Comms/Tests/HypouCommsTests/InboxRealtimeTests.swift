import XCTest
@testable import HypouComms

final class InboxRealtimeTests:XCTestCase {
    let account=UUID(uuidString:"00000000-0000-4000-8000-000000000001")!
    func frame(_ topic:String,_ event:String,_ ref:String="1",_ st:String="ok")->Data{
        try! JSONSerialization.data(withJSONObject:["topic":topic,"event":event,"ref":ref,"payload":["status":st]])
    }
    func testInboxHasExactlyFourLegacyMemberFiltersAndConversationHasOne(){
        let i=ChatRealtimeScope.inbox(account),id=account.uuidString.lowercased()
        XCTAssertEqual(i.subscriptions.map{$0["table"]!+":"+$0["filter"]!},["matches:user_a_id=eq."+id,"matches:user_b_id=eq."+id,"messages:recipient_id=eq."+id,"messages:sender_id=eq."+id])
        XCTAssertTrue(i.subscriptions.allSatisfy{$0["schema"]=="public" && $0["event"]=="*"})
        XCTAssertNotEqual(i.topic,ChatRealtimeScope.conversation(account).topic)
        XCTAssertEqual(ChatRealtimeScope.conversation(account).subscriptions.map{$0["filter"]},["conversation_id=eq."+id])
    }
    func testRefreshOnlyAfterValidJoinAndNeverRenderRowsFromSocket(){
        let scope=ChatRealtimeScope.inbox(account),other=ChatRealtimeScope.inbox(UUID())
        var p=ChatRealtimeFrames(scope)
        XCTAssertEqual(p.consume(Data("nope".utf8)),.ignore);XCTAssertEqual(p.consume(frame(scope.topic,"postgres_changes")),.ignore)
        XCTAssertEqual(p.consume(frame(other.topic,"phx_reply")),.ignore);XCTAssertEqual(p.consume(frame(scope.topic,"phx_reply","98")),.ignore)
        XCTAssertEqual(p.consume(frame(scope.topic,"phx_reply")),.invalidated)
        XCTAssertEqual(p.consume(frame(other.topic,"postgres_changes")),.ignore)
        XCTAssertEqual(p.consume(frame(scope.topic,"postgres_changes")),.invalidated)
        XCTAssertEqual(p.consume(frame(scope.topic,"phx_error")),.reconnect)
        XCTAssertEqual(p.consume(frame(scope.topic,"postgres_changes")),.ignore)
        var afterReconnect=ChatRealtimeFrames(scope)
        XCTAssertEqual(afterReconnect.consume(frame(scope.topic,"phx_reply","1","error")),.reconnect)
        XCTAssertEqual(afterReconnect.consume(frame(scope.topic,"phx_reply")),.invalidated)
    }
}
