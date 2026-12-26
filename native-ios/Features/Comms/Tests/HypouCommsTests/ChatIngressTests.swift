import XCTest
import Foundation
#if canImport(FoundationNetworking)
import FoundationNetworking
#endif
@testable import HypouComms

private actor TestRouteAuthority:IOSChatIngressAuthority {
    nonisolated let userID=UUID()
    var allowed=true, fail=false, delayed=false, thread:UUID?, lookups=0,calls=0
    var pending:CheckedContinuation<Bool,Never>?
    func answer(_ ok:Bool){pending?.resume(returning:ok);pending=nil}
    func config(_ ok:Bool=true,fail:Bool=false,delayed:Bool=false,thread:UUID?=nil){allowed=ok;self.fail=fail;self.delayed=delayed;self.thread=thread}
    func verifyChatMember(conversation:UUID) async throws->Bool{
        lookups+=1;if fail{throw CommsError.unavailable};if delayed{return await withCheckedContinuation{pending=$0}}
        return allowed
    }
    func ringingConversation(call:UUID)async throws->UUID?{calls+=1;return thread}
    func waitUntilSuspended() async {for _ in 0..<5000 {if pending != nil{return};await Task.yield()}}
}
private final class RouteURLFixture:URLProtocol {
    private static let lock=NSLock()
    private static var responses=[Data](),reads=[URLRequest]()
    static func prepare(_ values:[String]){lock.lock();defer{lock.unlock()};responses=values.map{Data($0.utf8)};reads=[]}
    static func requests()->[URLRequest]{lock.lock();defer{lock.unlock()};return reads}
    override class func canInit(with request:URLRequest)->Bool{true}
    override class func canonicalRequest(for request:URLRequest)->URLRequest{request}
    override func startLoading(){
        Self.lock.lock();Self.reads.append(request);let data=Self.responses.isEmpty ? Data():Self.responses.removeFirst();Self.lock.unlock()
        client?.urlProtocol(self,didReceive:HTTPURLResponse(url:request.url!,statusCode:200,httpVersion:"HTTP/1.1",headerFields:nil)!,cacheStoragePolicy:.notAllowed)
        client?.urlProtocol(self,didLoad:data);client?.urlProtocolDidFinishLoading(self)
    }
    override func stopLoading(){}
}
final class ChatIngressTests:XCTestCase {
    let thread=UUID(),call=UUID(),delivery=UUID()
    func testURLRoutesStrictAndSeparateFromOAuthOrArbitraryURLs(){
        let hosts:Set<String>=["app.hypou.app"];func parse(_ s:String)->IOSChatIngressIntent?{IOSChatIngressIntent.link(URL(string:s)!,associatedHosts:hosts)}
        XCTAssertEqual(parse("https://app.hypou.app/chat/"+thread.uuidString),.conversation(thread))
        XCTAssertNotNil(parse("https://app.hypou.app/chat"))
        for s in ["https://other.invalid/chat/","https://user@app.hypou.app/chat","https://app.hypou.app:444/chat","https://app.hypou.app/chat?x=1","https://app.hypou.app/chat#x","https://app.hypou.app/chat/%2F","https://app.hypou.app/oauth","https://app.hypou.app/chat/"+thread.uuidString+"/other","hypou://chat/"+thread.uuidString]{XCTAssertNil(parse(s),s)}
        XCTAssertEqual(IOSChatIngressIntent.link(URL(string:"hypou://chat/"+thread.uuidString)!,associatedHosts:hosts,allowHypouChatScheme:true),.conversation(thread))
        XCTAssertNil(IOSChatIngressIntent.foreground(["type":"message","conversation_id":thread.uuidString]))
        XCTAssertNil(IOSChatIngressIntent.tap(["type":"unknown","url":"https://app.hypou.app/chat"]))
        XCTAssertNil(IOSChatIngressIntent.tap(["type":"message","conversation_id":"https://other.invalid"]))
        XCTAssertNil(IOSChatIngressIntent.foreground(["type":"call","call_session_id":call.uuidString,"conversation_id":["wrong"]]))
    }
    @MainActor func testTapChecksMembershipAndDeduplicatesOnlyAfterConfirmation() async throws{
        let a=TestRouteAuthority(),g=IOSChatIngress(authority:a)
        let input=try XCTUnwrap(IOSChatIngressIntent.tap(["type":"missed_call","conversation_id":thread.uuidString,"call_session_id":call.uuidString,"delivery_id":delivery.uuidString,"url":"https://example.invalid"]))
        await a.config(false,fail:true);let unavailable=await g.resolve(input);XCTAssertEqual(unavailable,.unavailable)
        await a.config(false);let denied=await g.resolve(input);XCTAssertEqual(denied,.ignored)
        await a.config();let first=await g.resolve(input),dup=await g.resolve(input)
        XCTAssertEqual(first,.destination(.conversation(thread)));XCTAssertEqual(dup,.ignored)
        let count=await a.lookups,rings=await a.calls;XCTAssertEqual(count,3);XCTAssertEqual(rings,0)
    }
    @MainActor func testAppleRequestIdentifierDeduplicatesWhenBackendDeliveryUUIDMissing() async throws{
        let a=TestRouteAuthority(),g=IOSChatIngress(authority:a)
        let input=try XCTUnwrap(IOSChatIngressIntent.tap(["type":"message","conversation_id":thread.uuidString]))
        let system=input.withRequestIdentifier(UUID().uuidString)
        let first=await g.resolve(system),dup=await g.resolve(system)
        XCTAssertEqual(first,.destination(.conversation(thread)));XCTAssertEqual(dup,.ignored)
        let count=await a.lookups;XCTAssertEqual(count,1)
    }
    @MainActor func testForegroundOnlyPresentsCanonicalRingingCallAndTapDoesNotAccept() async throws{
        let a=TestRouteAuthority(),g=IOSChatIngress(authority:a);let fields:[AnyHashable:Any]=["type":"call","call_session_id":call.uuidString,"conversation_id":thread.uuidString,"delivery_id":delivery.uuidString]
        let hint=try XCTUnwrap(IOSChatIngressIntent.foreground(fields));let tapped=try XCTUnwrap(IOSChatIngressIntent.tap(fields))
        await a.config(thread:nil);let expired=await g.resolve(hint);XCTAssertEqual(expired,.ignored)
        await a.config(thread:UUID());let wrong=await g.resolve(hint);XCTAssertEqual(wrong,.ignored)
        await a.config(false,thread:thread);let denied=await g.resolve(hint);XCTAssertEqual(denied,.ignored)
        await a.config(thread:thread);let valid=await g.resolve(hint),again=await g.resolve(hint),tap=await g.resolve(tapped)
        XCTAssertEqual(valid,.destination(.inspectIncomingCall(call)));XCTAssertEqual(again,.ignored)
        XCTAssertEqual(tap,.destination(.conversation(thread))) // same delivery, different intentional event
    }
    @MainActor func testLogoutAndNavigationCancelLateAuthorization() async throws {
        for logout in [true,false] {
            let a=TestRouteAuthority(),g=IOSChatIngress(authority:a);await a.config(true,delayed:true)
            let job=Task {await g.resolve(.conversation(thread))};await a.waitUntilSuspended()
            let dup=await g.resolve(.conversation(thread));XCTAssertEqual(dup,.ignored)
            if logout{g.close()}else{g.cancelPending()};await a.answer(true)
            let result=await job.value;XCTAssertEqual(result,.ignored)
            await a.config();let fresh=await g.resolve(.conversation(thread));XCTAssertEqual(fresh,logout ? .ignored:.destination(.conversation(thread)))
        }
    }
    @MainActor func testForegroundHintCannotInterruptExplicitTap() async throws{
        let a=TestRouteAuthority(),g=IOSChatIngress(authority:a);await a.config(true,delayed:true,thread:thread)
        let tap=Task {await g.resolve(.conversation(thread))};await a.waitUntilSuspended()
        let hint=try XCTUnwrap(IOSChatIngressIntent.foreground(["type":"call","call_session_id":call.uuidString]))
        let result=await g.resolve(hint);XCTAssertEqual(result,.ignored);await a.answer(true)
        let tapped=await tap.value;XCTAssertEqual(tapped,.destination(.conversation(thread)))
    }
    func testRemoteTapMockParserRequiresKnownAPNsShapeExplicitTapAndDelivery() throws {
        let fields:[AnyHashable:Any]=["type":"message","conversation_id":thread.uuidString,
                                    "delivery_id":delivery.uuidString,"aps":["alert":["body":"fixture"]],
                                    "url":"https://ignored.invalid/path","user_id":UUID().uuidString]
        let hint=try XCTUnwrap(IOSChatRemoteTapHint(fields:fields,isRemote:true,isDefaultAction:true))
        XCTAssertEqual(hint.thread,thread);XCTAssertEqual(hint.delivery,delivery)
        for key in ["type","conversation_id","delivery_id"] {
            var invalid=fields;invalid.removeValue(forKey:key)
            XCTAssertNil(IOSChatRemoteTapHint(fields:invalid,isRemote:true,isDefaultAction:true))
            invalid=fields;invalid[key]=["not a string"]
            XCTAssertNil(IOSChatRemoteTapHint(fields:invalid,isRemote:true,isDefaultAction:true))
        }
        XCTAssertNil(IOSChatRemoteTapHint(fields:fields,isRemote:false,isDefaultAction:true))
        XCTAssertNil(IOSChatRemoteTapHint(fields:fields,isRemote:true,isDefaultAction:false))
    }
    @MainActor func testRemoteTapMockRejectsAbsentForeignAndMisboundProofWithoutReads() async throws {
        let a=TestRouteAuthority(),g=IOSChatIngress(authority:a)
        let hint=try XCTUnwrap(IOSChatRemoteTapHint(fields:["type":"message","conversation_id":thread.uuidString,"delivery_id":delivery.uuidString,"user_id":a.userID.uuidString],isRemote:true,isDefaultAction:true))
        let valid=IOSChatRemoteTapProof(recipient:a.userID,delivery:delivery,thread:thread)
        let blocked:[IOSChatRemoteTapProof?]=[
            nil, .init(recipient:UUID(),delivery:delivery,thread:thread),
            .init(recipient:a.userID,delivery:UUID(),thread:thread),
            .init(recipient:a.userID,delivery:delivery,thread:UUID())]
        for p in blocked {
            let result=await g.resolveRemoteTap(hint,proof:p,stagingEnabled:true,stillCurrent:{true})
            XCTAssertEqual(result,.ignored)
        }
        let off=await g.resolveRemoteTap(hint,proof:valid,stagingEnabled:false,stillCurrent:{true})
        let cold=await g.resolveRemoteTap(hint,proof:valid,stagingEnabled:true,stillCurrent:{false})
        XCTAssertEqual(off,.ignored);XCTAssertEqual(cold,.ignored)
        let count=await a.lookups;XCTAssertEqual(count,0)
    }
    @MainActor func testRemoteTapMockVerifiesMembershipAndNeverAcceptsCall() async throws {
        let a=TestRouteAuthority(),g=IOSChatIngress(authority:a)
        let hint=try XCTUnwrap(IOSChatRemoteTapHint(fields:["type":"call","conversation_id":thread.uuidString,"delivery_id":delivery.uuidString,"call_session_id":call.uuidString],isRemote:true,isDefaultAction:true))
        let proof=IOSChatRemoteTapProof(recipient:a.userID,delivery:delivery,thread:thread)
        await a.config(false)
        let denied=await g.resolveRemoteTap(hint,proof:proof,stagingEnabled:true,stillCurrent:{true})
        XCTAssertEqual(denied,.ignored)
        await a.config()
        let accepted=await g.resolveRemoteTap(hint,proof:proof,stagingEnabled:true,stillCurrent:{true})
        let replay=await g.resolveRemoteTap(hint,proof:proof,stagingEnabled:true,stillCurrent:{true})
        XCTAssertEqual(accepted,.destination(.conversation(thread)));XCTAssertEqual(replay,.ignored)
        let callReads=await a.calls;XCTAssertEqual(callReads,0)
    }
    @MainActor func testRemoteTapMockDiscardedAfterOwnerRouteChangedDuringRead() async throws {
        for close in [true,false] {
            let a=TestRouteAuthority(),g=IOSChatIngress(authority:a)
            let hint=try XCTUnwrap(IOSChatRemoteTapHint(fields:["type":"missed_call","conversation_id":thread.uuidString,"delivery_id":delivery.uuidString],isRemote:true,isDefaultAction:true))
            let proof=IOSChatRemoteTapProof(recipient:a.userID,delivery:delivery,thread:thread)
            var active=true
            await a.config(true,delayed:true)
            let task=Task{await g.resolveRemoteTap(hint,proof:proof,stagingEnabled:true,stillCurrent:{active})}
            await a.waitUntilSuspended();active=false
            if close {g.close()}
            await a.answer(true)
            let actual=await task.value;XCTAssertEqual(actual,.ignored)
        }
    }
    func testRealRESTAdapterRechecksMemberPairAndRingingCalleeUsingOnlyReads() async throws{
        let user=UUID(),peer=UUID();let config=URLSessionConfiguration.ephemeral;config.protocolClasses=[RouteURLFixture.self]
        let session=URLSession(configuration:config);defer{session.invalidateAndCancel()}
        let service=try SupabaseChatService(baseURL:URL(string:"https://offline.invalid")!,publishableKey:"fixture",userID:user,session:session){ChatCredentials(userID:user,accessToken:"local-fixture")}
        func members(_ a:UUID,_ b:UUID)->String{"[{\"id\":\"\(thread)\",\"matches\":{\"user_a_id\":\"\(a)\",\"user_b_id\":\"\(b)\"}}]"}
        func ring(_ callee:UUID,_ status:String)->String{"[{\"id\":\"\(call)\",\"conversation_id\":\"\(thread)\",\"callee_id\":\"\(callee)\",\"status\":\"\(status)\"}]"}
        RouteURLFixture.prepare([members(user,peer),members(peer,UUID()),"[]",ring(user,"ringing"),ring(peer,"ringing"),ring(user,"missed")])
        let good=try await service.verifyChatMember(conversation:thread),wrong=try await service.verifyChatMember(conversation:thread),none=try await service.verifyChatMember(conversation:thread)
        XCTAssertTrue(good);XCTAssertFalse(wrong);XCTAssertFalse(none)
        let ok=try await service.ringingConversation(call:call),other=try await service.ringingConversation(call:call),ended=try await service.ringingConversation(call:call)
        XCTAssertEqual(ok,thread);XCTAssertNil(other);XCTAssertNil(ended)
        let reqs=RouteURLFixture.requests();XCTAssertEqual(reqs.count,6);XCTAssertTrue(reqs.allSatisfy{$0.httpMethod=="GET"})
        for r in reqs.suffix(3){let q=URLComponents(url:r.url!,resolvingAgainstBaseURL:false)?.queryItems ?? []
            XCTAssertTrue(q.contains(.init(name:"callee_id",value:"eq."+user.uuidString.lowercased())))
        }
    }
}
