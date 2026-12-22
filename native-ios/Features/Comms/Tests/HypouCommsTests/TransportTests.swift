import XCTest
import Foundation
#if canImport(FoundationNetworking)
import FoundationNetworking
#endif
@testable import HypouComms

private final class ChatMockProtocol: URLProtocol, @unchecked Sendable {
    static let mutex=NSLock()
    static var handler: ((URLRequest) throws -> (Int,Data))?
    override class func canInit(with request: URLRequest)->Bool { true }
    override class func canonicalRequest(for request:URLRequest)->URLRequest { request }
    override func startLoading() {
        Self.mutex.lock();let run=Self.handler;Self.mutex.unlock()
        do {
            guard let run else {throw URLError(.unsupportedURL)}
            let (status,data)=try run(request)
            client?.urlProtocol(self,didReceive:HTTPURLResponse(url:request.url!,statusCode:status,httpVersion:nil,headerFields:nil)!,cacheStoragePolicy:.notAllowed)
            client?.urlProtocol(self,didLoad:data);client?.urlProtocolDidFinishLoading(self)
        } catch {client?.urlProtocol(self,didFailWithError:error)}
    }
    override func stopLoading(){}
}
private final class TestChatLease: @unchecked Sendable {
    private let lock=NSLock()
    private var value:ChatCredentials
    init(_ value: ChatCredentials){self.value=value}
    func read()->ChatCredentials { lock.lock();defer{lock.unlock()};return value }
    func change(_ value: ChatCredentials){lock.lock();defer{lock.unlock()};self.value=value}
}
final class TransportTests:XCTestCase {
    let user=UUID(), other=UUID(), thread=UUID()
    func make(_ auth:UUID,handler:@escaping (URLRequest)throws->(Int,Data)) throws -> SupabaseChatService {
        ChatMockProtocol.mutex.lock();ChatMockProtocol.handler=handler;ChatMockProtocol.mutex.unlock()
        let cfg=URLSessionConfiguration.ephemeral;cfg.protocolClasses=[ChatMockProtocol.self]
        return try .init(baseURL:URL(string:"https://chat.example.invalid")!,publishableKey:"test-key",userID:user,session:URLSession(configuration:cfg),credentials:{.init(userID:auth,accessToken:"fixture-token")})
    }
    func testAnotherAccountNeverTouchesTransport() async throws {
        let svc=try make(other){_ in XCTFail("must not contact backend");return (200,Data())}
        do {_=try await svc.conversations(before:nil);XCTFail("scope")}catch{XCTAssertEqual(error as? CommsError,.unauthenticated)}
    }
    func testPlaybackOnlyReturnsToTheStillActiveAccountEvenIfTokenRotates() async throws {
        let p="\(thread.uuidString)/\(user.uuidString)/\(UUID().uuidString).jpg"
        var m=ChatMessage(id:UUID(),conversation_id:thread,sender_id:user,content:"Foto",message_type:"image",created_at:"now",deleted_at:nil,request_id:nil)
        m.media_url="chat-media-private:"+p
        for next in [other,user] {
            let lease=TestChatLease(.init(userID:user,accessToken:"fixture-one"))
            let stub=try make(user){r in
                XCTAssertEqual(r.value(forHTTPHeaderField:"Authorization"),"Bearer fixture-one")
                lease.change(.init(userID:next,accessToken:"fixture-two"))
                return(200,try JSONSerialization.data(withJSONObject:["signedURL":"/object/sign/chat-media-private/"+p+"?token=fixture"]))
            }
            let service=try SupabaseChatService(baseURL:stub.base,publishableKey:stub.key,userID:user,session:stub.session){lease.read()}
            if next==user {let url=try await service.playbackURL(m);XCTAssertEqual(url.host,"chat.example.invalid")}
            else {do{_=try await service.playbackURL(m);XCTFail("Private playback completed after the account switched")}catch{XCTAssertEqual(error as? CommsError,.unauthenticated)}}
        }
    }
    func testPageHasCompositeCursorAndAuthenticatedRequest() async throws {
        let id=UUID(),tm="2026-04-02T11:13:00.000111+00:00"
        let svc=try make(user){ [thread] r in
            XCTAssertEqual(r.url?.path,"/rest/v1/messages");XCTAssertEqual(r.value(forHTTPHeaderField:"Authorization"),"Bearer fixture-token")
            let q=URLComponents(url:r.url!,resolvingAgainstBaseURL:false)!.queryItems!
            XCTAssertEqual(q.first{$0.name=="order"}?.value,"created_at.desc,id.desc")
            XCTAssertEqual(q.first{$0.name=="conversation_id"}?.value,"eq."+thread.uuidString)
            XCTAssertTrue(q.first{$0.name=="or"}?.value?.contains("id.lt."+id.uuidString)==true)
            XCTAssertTrue(q.first{$0.name=="or"}?.value?.contains(tm)==true);return(200,Data("[]".utf8))
        }
        let rows=try await svc.messages(in:thread,before:.init(timestamp:tm,id:id));XCTAssertTrue(rows.isEmpty)
    }
    func testUnacceptedTermsPreventSendRPC() async throws {
        let svc=try make(user){r in XCTAssertEqual(r.url?.path,"/rest/v1/profiles");return(200,Data(#"[{"chat_terms_accepted_at":null}]"#.utf8))}
        do{_=try await svc.send(ChatDraft(conversation:thread,text:"Oi"));XCTFail("terms")}catch{XCTAssertEqual(error as? CommsError,.forbidden)}
    }
    func testReceiptForWrongUserIsNotAccepted() async throws {
        let d=try ChatDraft(conversation:thread,text:"Oi");let svc=try make(user){[other,thread] r in
            if r.url?.path=="/rest/v1/profiles" {return(200,Data(#"[{"chat_terms_accepted_at":"now"}]"#.utf8))}
            XCTAssertEqual(r.url?.path,"/rest/v1/rpc/send_message");XCTAssertEqual(r.httpMethod,"POST")
            let row:[String:Any]=["id":UUID().uuidString,"conversation_id":thread.uuidString,"sender_id":other.uuidString,"created_at":"2026-01-01T12:00:00Z","request_id":d.requestID.uuidString,"content":"Oi","message_type":"text"]
            return(200,try JSONSerialization.data(withJSONObject:row))
        }
        do{_=try await svc.send(d);XCTFail("receipt")}catch{XCTAssertEqual(error as? CommsError,.invalidReceipt)}
    }
    func testDeviceTokenRPCsAreExplicitAndAuthenticated() async throws {
        let svc=try make(user){r in
            XCTAssertEqual(r.httpMethod,"POST");XCTAssertEqual(r.value(forHTTPHeaderField:"Authorization"),"Bearer fixture-token")
            XCTAssertTrue(["/rest/v1/rpc/register_device_token","/rest/v1/rpc/unregister_device_token"].contains(r.url!.path))
            let body=try XCTUnwrap(r.httpBody)
            let json=try XCTUnwrap(JSONSerialization.jsonObject(with:body) as? [String:String])
            XCTAssertEqual(json["p_token"],"0001ff");XCTAssertEqual(json["p_platform"],r.url!.path.hasSuffix("/register_device_token") ? "ios" : nil)
            return(204,Data())
        }
        try await svc.registerAPNs(token:Data([0,1,255]));try await svc.unregisterAPNs(token:Data([0,1,255]))
        do{try await svc.registerAPNs(token:Data());XCTFail("empty")}catch{XCTAssertEqual(error as? CommsError,.invalidConfiguration)}
    }
    func testPrivateMediaOnlySignsOwnedRouteAndRejectsExternalRedirect() async throws {
        let mediaID=UUID()
        let obj=thread.uuidString.lowercased()+"/"+user.uuidString.lowercased()+"/"+mediaID.uuidString.lowercased()+".jpg"
        var m=ChatMessage(id:UUID(),conversation_id:thread,sender_id:user,content:"Foto",message_type:"image",created_at:"now",deleted_at:nil,request_id:nil)
        m.media_url="chat-media-private:"+obj
        for bad in [false,true] {
            let svc=try make(user){r in XCTAssertEqual(r.url?.path,"/storage/v1/object/sign/chat-media-private/"+obj)
                let route=(bad ? "https://unexpected.invalid":"")+"/object/sign/chat-media-private/"+obj+"?token=fixture"
                return(200,try JSONSerialization.data(withJSONObject:["signedURL":route]))}
            if bad {do{_=try await svc.playbackURL(m);XCTFail("unsafe redirect")}catch{XCTAssertEqual(error as? CommsError,.invalidReceipt)}}
            else {let u=try await svc.playbackURL(m);XCTAssertEqual(u.host,"chat.example.invalid");XCTAssertEqual(u.path,"/storage/v1/object/sign/chat-media-private/"+obj)}
        }
        m.media_url="chat-media-private:../outside.jpg";let svc=try make(user){_ in XCTFail("foreign object");return(500,Data())}
        do{_=try await svc.playbackURL(m);XCTFail("must reject")}catch{}
    }
    func testPhotoRPCHasNoRequestIDButAudioKeepsStableKey() async throws {
        for kind in ["audio","image"] {
            let id=UUID(), f=try NativeChatFile(thread:thread,id:id,mime:kind=="audio" ? "audio/mp4":"image/jpeg")
            let svc=try make(user){[user,thread] r in
                let body=try XCTUnwrap(r.httpBody);let payload=try XCTUnwrap(JSONSerialization.jsonObject(with:body) as? [String:String])
                XCTAssertEqual(payload["p_request_id"],kind=="audio" ? id.uuidString:nil);XCTAssertEqual(payload["p_message_type"],kind)
                var row:[String:Any]=["id":UUID().uuidString,"sender_id":user.uuidString,"conversation_id":thread.uuidString,
                    "content":"anexo","message_type":kind,"created_at":"now","media_url":try XCTUnwrap(payload["p_media_url"])]
                if kind=="audio"{row["request_id"]=id.uuidString};return(200,try JSONSerialization.data(withJSONObject:row))
            };let ack=try await svc.sendUploaded(f);XCTAssertEqual(ack.message_type,kind)
        }
    }
    func testDeletionRefusesAnotherSenderAndSystemMessageBeforeIO() async throws {
        let svc=try make(user){_ in XCTFail("unowned");return(403,Data())}
        for (sender,kind) in [(other,"text"),(user,"system")]{
            let m=ChatMessage(id:UUID(),conversation_id:thread,sender_id:sender,content:"m",message_type:kind,created_at:"now",deleted_at:nil,request_id:nil)
            do {try await svc.deleteMine(m);XCTFail("forbidden")}catch{XCTAssertEqual(error as? CommsError,.forbidden)}
        }
    }
    func testArchivedInboxUsesDistinctRPCMode() async throws {
        let svc=try make(user){r in
            XCTAssertEqual(r.url?.path,"/rest/v1/rpc/conversation_page");let body=try XCTUnwrap(r.httpBody)
            let json=try XCTUnwrap(JSONSerialization.jsonObject(with:body) as? [String:Any]);XCTAssertEqual(json["p_mode"] as? String,"archived");return(200,Data("[]".utf8))
        };_=try await svc.conversations(before:nil,archived:true)
    }
    func testBlockResolvesPeerAndUsesScopedConflictKeys() async throws {
        let svc=try make(user){[user,other,thread] r in
            if r.url?.path=="/rest/v1/conversations"{return(200,try JSONSerialization.data(withJSONObject:[["id":thread.uuidString,"matches":["user_a_id":other.uuidString,"user_b_id":user.uuidString]]]))}
            XCTAssertEqual(r.url?.path,"/rest/v1/blocked_users");XCTAssertEqual(r.value(forHTTPHeaderField:"Prefer"),"resolution=ignore-duplicates")
            let b=try XCTUnwrap(r.httpBody);let j=try XCTUnwrap(JSONSerialization.jsonObject(with:b) as? [String:String]);XCTAssertEqual(j["blocker_id"],user.uuidString);XCTAssertEqual(j["blocked_id"],other.uuidString);return(204,Data())
        };try await svc.block(thread)
    }
    func testForeignConversationNeverEmitsReport() async throws {
        let svc=try make(user){[thread,other] r in
            XCTAssertEqual(r.url?.path,"/rest/v1/conversations")
            return(200,try JSONSerialization.data(withJSONObject:[["id":thread.uuidString,"matches":["user_a_id":other.uuidString,"user_b_id":UUID().uuidString]]]))
        };do{try await svc.report(thread,reason:"Golpe",description:"x");XCTFail("foreign")}catch{XCTAssertEqual(error as? CommsError,.forbidden)}
    }
    func testLostReportAckMustMatchExactReport() async throws {
        for found in ["my details","other details"]{
            let svc=try make(user){[thread,user,other] r in
                if r.url?.path=="/rest/v1/conversations"{return(200,try JSONSerialization.data(withJSONObject:[["id":thread.uuidString,"matches":["user_a_id":user.uuidString,"user_b_id":other.uuidString]]]))}
                if r.httpMethod=="POST"{return(503,Data())}
                XCTAssertEqual(r.url?.path,"/rest/v1/reports");return(200,try JSONSerialization.data(withJSONObject:[["reason":"Golpe","description":found]]))
            }
            if found=="my details"{try await svc.report(thread,reason:"Golpe",description:"my details")}else{
                do{try await svc.report(thread,reason:"Golpe",description:"my details");XCTFail("wrong receipt")}catch{XCTAssertEqual(error as? ChatReportIssue,.differentPending)}
            }
        }
    }
    func testAmbiguousReportThenExplicitReceiptCheckPostsOnlyOnce() async throws{
        var writes=0,reads=0
        let svc=try make(user){[thread,user,other] r in
            if r.url?.path=="/rest/v1/conversations"{return(200,try JSONSerialization.data(withJSONObject:[["id":thread.uuidString,"matches":["user_a_id":user.uuidString,"user_b_id":other.uuidString]]]))}
            XCTAssertEqual(r.url?.path,"/rest/v1/reports")
            if r.httpMethod=="POST"{writes+=1;return(503,Data())}
            XCTAssertEqual(r.httpMethod,"GET");reads+=1
            let q=URLComponents(url:r.url!,resolvingAgainstBaseURL:false)?.queryItems ?? []
            XCTAssertTrue(q.contains(.init(name:"reporter_id",value:"eq."+user.uuidString)))
            XCTAssertTrue(q.contains(.init(name:"reported_user_id",value:"eq."+other.uuidString)))
            XCTAssertTrue(q.contains(.init(name:"status",value:"eq.pending")))
            return(200,Data((reads==1 ? "[]" : #"[{"reason":"Golpe","description":"teste"}]"#).utf8))
        }
        do{try await svc.report(thread,reason:"Golpe",description:"teste");XCTFail("uncertain")}catch{XCTAssertEqual(error as? ChatReportIssue,.uncertain)}
        let receipt=try await svc.checkReport(thread,reason:"Golpe",description:"teste")
        XCTAssertEqual(receipt,.matching);XCTAssertEqual(writes,1);XCTAssertEqual(reads,2)
    }
    func testReportDeniedDoesNotConsultPendingNorSendAgain() async throws {
        var reports=0
        let svc=try make(user){[thread,user,other] r in
            if r.url?.path=="/rest/v1/conversations"{return(200,try JSONSerialization.data(withJSONObject:[["id":thread.uuidString,"matches":["user_a_id":user.uuidString,"user_b_id":other.uuidString]]]))}
            reports+=1;XCTAssertEqual(r.httpMethod,"POST");return(403,Data())
        }
        do{try await svc.report(thread,reason:"Golpe",description:"");XCTFail("denied")}catch{XCTAssertEqual(error as? CommsError,.forbidden)}
        XCTAssertEqual(reports,1)
    }
}

extension TransportTests {
    func testVisibleHistoryChecksAreScopedAndForbiddenIsNotAnEmptyPage() async throws {
        let wanted=UUID()
        for status in [200,403,503] {
            let svc=try make(user){[thread] req in
                XCTAssertEqual(req.httpMethod,"GET")
                let query=URLComponents(url:req.url!,resolvingAgainstBaseURL:false)!.queryItems!
                XCTAssertEqual(query.first{$0.name=="conversation_id"}?.value,"eq."+thread.uuidString)
                XCTAssertEqual(query.first{$0.name=="id"}?.value,"in.("+wanted.uuidString.lowercased()+")")
                return(status,Data("[]".utf8))
            }
            do {
                let rows=try await svc.visibleMessages(in:thread,ids:[wanted])
                XCTAssertEqual(status,200);XCTAssertTrue(rows.isEmpty)
            }catch{XCTAssertNotEqual(status,200);XCTAssertEqual(error as? CommsError,status==403 ? .forbidden:.unavailable)}
        }
    }
}
