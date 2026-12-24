import Foundation
import XCTest
#if canImport(FoundationNetworking)
import FoundationNetworking
#endif
@testable import HypouComms

private final class CombinedOwnerLease:@unchecked Sendable {
    private let lock=NSLock();private var value:UUID
    init(_ id:UUID){value=id}
    func get()->UUID {lock.lock();defer{lock.unlock()};return value}
    func set(_ id:UUID){lock.lock();defer{lock.unlock()};value=id}
}
extension TransportTests {
    func testCombinedHypeOpeningThenReadOnlyTradeReturnUsesOneOwnerScopedWrite() async throws {
        let match=UUID();var mutations=0,routeReads=0,openingReads=0,membershipReads=0
        let svc=try make(user){[user,other,thread] r in
            let url=try XCTUnwrap(r.url);let q=URLComponents(url:url,resolvingAgainstBaseURL:false)?.queryItems ?? []
            if url.path=="/rest/v1/conversations" {
                XCTAssertEqual(r.httpMethod,"GET")
                if q.contains(where:{$0.name=="select" && $0.value?.contains("matches:match_id(id,user_a_id,user_b_id,status)")==true}) {
                    routeReads+=1
                    return(200,try JSONSerialization.data(withJSONObject:[["id":thread.uuidString,"match_id":match.uuidString,"matches":["id":match.uuidString,"user_a_id":user.uuidString,"user_b_id":other.uuidString,"status":routeReads==1 ? "accepted":"completed"]]]))
                }
                membershipReads+=1
                return(200,try JSONSerialization.data(withJSONObject:[["id":thread.uuidString,"matches":["user_a_id":user.uuidString,"user_b_id":other.uuidString]]]))
            }
            XCTAssertEqual(url.path,"/rest/v1/conversation_hype_states")
            if r.httpMethod=="POST" {
                mutations+=1
                let j=try XCTUnwrap(JSONSerialization.jsonObject(with:try XCTUnwrap(r.httpBody)) as? [String:String])
                XCTAssertEqual(j,["user_id":user.uuidString.lowercased(),"conversation_id":thread.uuidString.lowercased()])
                return(201,Data())
            }
            openingReads+=1;XCTAssertEqual(r.httpMethod,"GET")
            return(200,try JSONSerialization.data(withJSONObject:[["user_id":user.uuidString,"conversation_id":thread.uuidString,"opened_at":"2026-12-23T20:00:00Z"]]))
        }
        try await svc.markHypeOpened(conversation:thread,isCurrent:{true})
        let firstValue=try await svc.readTradeRoute(conversation:thread);let first=try XCTUnwrap(firstValue)
        let lastValue=try await svc.readTradeRoute(conversation:thread);let last=try XCTUnwrap(lastValue)
        XCTAssertEqual(first.status,"accepted");XCTAssertEqual(last.statusReturning(to:first),"completed")
        XCTAssertEqual(mutations,1);XCTAssertEqual(routeReads,2);XCTAssertEqual(openingReads,1);XCTAssertEqual(membershipReads,1)
    }
    func testCombinedSummaryPreservesMatchIdentityAndNeverHighlightsTerminalTrade() throws {
        let match=UUID()
        for status in ["accepted","completed","cancelled","rejected"] {
            for opened in [NSNull() as Any,"2026-12-23T20:00:00Z" as Any] {
                let row:[String:Any]=["id":thread.uuidString,"match_id":match.uuidString,"other_user":["display_name":"Pessoa fictícia"],"last_message_at":"2026-12-23T20:00:00Z","last_message":NSNull(),"unread_count":0,"match_status":status,"hype_opened_at":opened,"my_item":["name":"Livro"],"other_item":["name":"Caderno"],"cash_only":false]
                let s=try JSONDecoder().decode(ChatSummary.self,from:JSONSerialization.data(withJSONObject:row))
                XCTAssertEqual(s.matchID,match);XCTAssertEqual(s.tradeVisual?.myItem,"Livro")
                XCTAssertEqual(s.isNewHype,status=="accepted" && opened is NSNull)
            }
        }
    }
    func testCombinedOwnerSwitch403StopsBothOpeningReceiptAndStatusRead() async throws {
        let lease=CombinedOwnerLease(user);var reads=0,writes=0
        let stub=try make(user){[user,other,thread] r in
            if r.url?.path=="/rest/v1/conversations" {
                reads+=1;return(200,try JSONSerialization.data(withJSONObject:[["id":thread.uuidString,"matches":["user_a_id":user.uuidString,"user_b_id":other.uuidString]]]))
            }
            XCTAssertEqual(r.url?.path,"/rest/v1/conversation_hype_states");XCTAssertEqual(r.httpMethod,"POST");writes+=1
            lease.set(other);return(403,Data())
        }
        let svc=try SupabaseChatService(baseURL:stub.base,publishableKey:stub.key,userID:user,session:stub.session){.init(userID:lease.get(),accessToken:"fixture-only")}
        do{try await svc.markHypeOpened(conversation:thread,isCurrent:{true});XCTFail("403") }catch{XCTAssertEqual(error as? CommsError,.forbidden)}
        do{_=try await svc.readTradeRoute(conversation:thread);XCTFail("stale account") }catch{XCTAssertEqual(error as? CommsError,.unauthenticated)}
        XCTAssertEqual(reads,1);XCTAssertEqual(writes,1)
    }
}
