import XCTest
import Foundation
#if canImport(FoundationNetworking)
import FoundationNetworking
#endif
@testable import HypouComms

private final class TradeRouteOwner: @unchecked Sendable {
    private let lock=NSLock()
    private var id:UUID
    init(_ id:UUID){self.id=id}
    func current()->UUID{lock.lock();defer{lock.unlock()};return id}
    func replace(_ value:UUID){lock.lock();defer{lock.unlock()};id=value}
}

extension TransportTests {
    func testTradeReadRouteUsesCanonicalMatchWithOnlyOneGET() async throws {
        let match=UUID(),owned=user,conv=thread,peer=other
        XCTAssertNotEqual(match,conv)
        let data=try JSONSerialization.data(withJSONObject:[[
            "id":conv.uuidString,"match_id":match.uuidString,
            "matches":["id":match.uuidString,"user_a_id":owned.uuidString,"user_b_id":peer.uuidString]]])
        let once=expectation(description:"One authorized conversation GET only")
        once.assertForOverFulfill=true
        let svc=try make(user){request in
            once.fulfill()
            XCTAssertEqual(request.httpMethod,"GET");XCTAssertNil(request.httpBody)
            XCTAssertEqual(request.url?.path,"/rest/v1/conversations")
            XCTAssertEqual(request.value(forHTTPHeaderField:"Authorization"),"Bearer fixture-token")
            let items=URLComponents(url:try XCTUnwrap(request.url),resolvingAgainstBaseURL:false)?.queryItems ?? []
            XCTAssertEqual(items.first{$0.name=="id"}?.value,"eq."+conv.uuidString.lowercased())
            XCTAssertEqual(items.first{$0.name=="select"}?.value,"id,match_id,matches:match_id(id,user_a_id,user_b_id)")
            XCTAssertEqual(items.first{$0.name=="limit"}?.value,"2")
            return(200,data)
        }
        let result=try await svc.readTradeRoute(conversation:conv)
        await fulfillment(of:[once],timeout:1)
        XCTAssertEqual(result?.owner,owned);XCTAssertEqual(result?.conversation,conv);XCTAssertEqual(result?.match,match)
    }
    func testTradeRouteRejectsWrongConversationLinkParticipantAndDuplicateRows() throws {
        let match=UUID(),unrelated=UUID()
        func link(conv:UUID,pointer:UUID?,join:UUID,a:UUID,b:UUID)->[String:Any]{
            ["id":conv.uuidString,"match_id":(pointer.map{$0.uuidString as Any} ?? NSNull()),
             "matches":["id":join.uuidString,"user_a_id":a.uuidString,"user_b_id":b.uuidString]]
        }
        let clean=link(conv:thread,pointer:match,join:match,a:other,b:user)
        let cases:[[[String:Any]]]=[
            [],[clean,clean],
            [link(conv:unrelated,pointer:match,join:match,a:user,b:other)],
            [link(conv:thread,pointer:nil,join:match,a:user,b:other)],
            [link(conv:thread,pointer:match,join:unrelated,a:user,b:other)],
            [link(conv:thread,pointer:match,join:match,a:unrelated,b:other)],
            [link(conv:thread,pointer:match,join:match,a:user,b:user)],
            [["id":thread.uuidString,"match_id":match.uuidString,"matches":NSNull()]]
        ]
        for rows in cases {
            let bytes=try JSONSerialization.data(withJSONObject:rows)
            XCTAssertNil(try ChatTradeReadRoute.resolve(bytes,owner:user,conversation:thread))
        }
        let bytes=try JSONSerialization.data(withJSONObject:[clean])
        XCTAssertEqual(try ChatTradeReadRoute.resolve(bytes,owner:user,conversation:thread)?.match,match)
        XCTAssertThrowsError(try ChatTradeReadRoute.resolve(Data("{".utf8),owner:user,conversation:thread))
    }
    func testOwnerChangeDuringTradeRouteGETDoesNotReturnReceipt() async throws {
        let lease=TradeRouteOwner(user),match=UUID(),expected=user,replacement=other
        let bytes=try JSONSerialization.data(withJSONObject:[[
            "id":thread.uuidString,"match_id":match.uuidString,
            "matches":["id":match.uuidString,"user_a_id":expected.uuidString,"user_b_id":replacement.uuidString]]])
        let stub=try make(user){r in XCTAssertEqual(r.httpMethod,"GET");lease.replace(replacement);return(200,bytes)}
        let svc=try SupabaseChatService(baseURL:stub.base,publishableKey:stub.key,userID:expected,session:stub.session) {
            ChatCredentials(userID:lease.current(),accessToken:"fixture-only")
        }
        do{_=try await svc.readTradeRoute(conversation:thread);XCTFail("Stale owner received route")}
        catch{XCTAssertEqual(error as? CommsError,.unauthenticated)}
    }
}
