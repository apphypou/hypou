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
            XCTAssertEqual(items.first{$0.name=="select"}?.value,"id,match_id,matches:match_id(id,user_a_id,user_b_id,status)")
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


extension TransportTests {
    // This red/green regression observes the actual route decoding without relying on a new API's presence.
    func testCanonicalReceiptPreservesStatusAcrossTwoReadOnlyRoutes() async throws {
        let match=UUID();var reads=0
        let svc=try make(user){[user,other,thread] r in
            XCTAssertEqual(r.httpMethod,"GET");XCTAssertEqual(r.url?.path,"/rest/v1/conversations");reads+=1
            return(200,try JSONSerialization.data(withJSONObject:[["id":thread.uuidString,"match_id":match.uuidString,
              "matches":["id":match.uuidString,"user_a_id":user.uuidString,"user_b_id":other.uuidString,"status":reads==1 ? "accepted":"completed"]]]))
        }
        let first=try await svc.readTradeRoute(conversation:thread)
        let last=try await svc.readTradeRoute(conversation:thread)
        func observed(_ value:ChatTradeReadRoute?)->String? {
            guard let value else{return nil}
            return Mirror(reflecting:value).children.first(where:{$0.label=="status"})?.value as? String
        }
        XCTAssertEqual(first?.match,match);XCTAssertEqual(last?.match,match);XCTAssertEqual(reads,2)
        XCTAssertEqual(observed(first),"accepted")
        XCTAssertEqual(observed(last),"completed")
    }
}


extension TransportTests {
    func testReturnStatusIsScopedAndDoesNotInventUnknownStatus() throws {
        let match=UUID(),otherMatch=UUID(),otherConversation=UUID()
        func route(owner:UUID,conversation:UUID,match:UUID,status:String?)throws->ChatTradeReadRoute {
            var pair:[String:Any] = ["id":match.uuidString,"user_a_id":user.uuidString,"user_b_id":other.uuidString]; pair["status"]=status
            let row:[String:Any]=["id":conversation.uuidString,"match_id":match.uuidString,"matches":pair]
            let data=try JSONSerialization.data(withJSONObject:[row]);return try XCTUnwrap(ChatTradeReadRoute.resolve(data,owner:owner,conversation:conversation))
        }
        let original=try route(owner:user,conversation:thread,match:match,status:"accepted")
        for status in ["accepted","completed","rejected","cancelled"] {
            let fresh=try route(owner:user,conversation:thread,match:match,status:status)
            XCTAssertEqual(fresh.statusReturning(to:original),status)
        }
        XCTAssertNil(try route(owner:other,conversation:thread,match:match,status:"completed").statusReturning(to:original))
        XCTAssertNil(try route(owner:user,conversation:otherConversation,match:match,status:"completed").statusReturning(to:original))
        XCTAssertNil(try route(owner:user,conversation:thread,match:otherMatch,status:"completed").statusReturning(to:original))
        XCTAssertNil(try route(owner:user,conversation:thread,match:match,status:"invented").statusReturning(to:original))
        XCTAssertNil(try route(owner:user,conversation:thread,match:match,status:nil).statusReturning(to:original))
    }
    func testSummaryMatchIdIsExplicitNeverInferredFromConversationId() throws {
        let match=UUID()
        for value in [match.uuidString,"malformed",nil] {
            var row:[String:Any]=["id":thread.uuidString,"other_user":["display_name":"Pessoa"],"last_message_at":"2026-12-23T12:00:00Z","unread_count":0,"last_message":NSNull(),"match_status":"accepted"]
            row["match_id"]=value
            let summary=try JSONDecoder().decode(ChatSummary.self,from:JSONSerialization.data(withJSONObject:row))
            XCTAssertEqual(summary.matchID,value==match.uuidString ? match:nil)
        }
    }
    func testReturnStatusDeniedAfterOwnerSwitchDoesNotContactAgain() async throws {
        let lease=TradeRouteOwner(user),match=UUID();var reads=0
        let data=try JSONSerialization.data(withJSONObject:[["id":thread.uuidString,"match_id":match.uuidString,"matches":["id":match.uuidString,"user_a_id":user.uuidString,"user_b_id":other.uuidString,"status":"accepted"]]])
        let stub=try make(user){[other] r in
            XCTAssertEqual(r.httpMethod,"GET");reads+=1
            if reads==2{lease.replace(other);return(403,Data())};return(200,data)
        }
        let svc=try SupabaseChatService(baseURL:stub.base,publishableKey:stub.key,userID:user,session:stub.session){.init(userID:lease.current(),accessToken:"fixture-only")}
        let original=try await svc.readTradeRoute(conversation:thread)
        XCTAssertEqual(original?.status,"accepted")
        do{_=try await svc.readTradeRoute(conversation:thread);XCTFail("denied") }catch{XCTAssertEqual(error as? CommsError,.forbidden)}
        do{_=try await svc.readTradeRoute(conversation:thread);XCTFail("owner changed") }catch{XCTAssertEqual(error as? CommsError,.unauthenticated)}
        XCTAssertEqual(reads,2)
    }
}
