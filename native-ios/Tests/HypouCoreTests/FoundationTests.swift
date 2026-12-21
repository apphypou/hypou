import Foundation
#if canImport(FoundationNetworking)
import FoundationNetworking
#endif
import XCTest
@testable import HypouCore

final class FoundationTests: XCTestCase {
    func testLinkAllowlistAndPrivateDestination() throws {
        func route(_ s: String) throws -> HypouRoute? { HypouRoute.parse(try XCTUnwrap(URL(string:s)), allowedWebHosts:["hypou.example"]) }
        XCTAssertEqual(try route("https://hypou.example/item/abc-123"), .item("abc-123"))
        XCTAssertEqual(try route("hypou://chat/conv_2"), .conversation("conv_2"))
        for attack in ["https://other.example/item/abc", "https://hypou.example:443/item/abc",
                       "https://me@hypou.example/item/abc", "hypou://chat/%2Ffoo", "hypou://chat/..",
                       "hypou://chat/a/b", "hypou://auth/callback", "hypou://chat//id"] {
            XCTAssertNil(try route(attack), attack)
        }
        var nav = HypouNavigation()
        nav.open(.conversation("1")); XCTAssertEqual(nav.route, .profile)
        nav.setUser("A"); XCTAssertEqual(nav.route, .conversation("1"))
        nav.setUser("B"); XCTAssertEqual(nav.route, .explore); XCTAssertNil(nav.pending)
        nav.setUser(nil); nav.open(.item("2")); XCTAssertNil(nav.pending)
        nav.open(.trade("2")); nav.open(.explore); nav.setUser("A"); XCTAssertEqual(nav.route, .explore)
    }
    func testPrivateCacheDropsInFlightAndCapsSize() async throws {
        let store = PrivateCache<Int>(limit: 1)
        let first = await store.setAccount("A"); let scope = try XCTUnwrap(first)
        await store.put(1, for:"a", in:scope); await store.put(2, for:"b", in:scope)
        let evicted = await store.get("a", in:scope); XCTAssertNil(evicted)
        let b = await store.get("b", in:scope); XCTAssertEqual(b,2)
        _ = await store.setAccount(nil)
        let next = await store.setAccount("A"); let current = try XCTUnwrap(next)
        await store.put(9, for:"b", in:scope)
        let stale = await store.get("b", in:current); XCTAssertNil(stale)
    }
    func testTransportAuthorizationAndQuery() async throws {
        let http = RecordingTransport(status: 200), url = try XCTUnwrap(URL(string:"https://api.example"))
        let client = try HypouAPIClient(origin:url, publicKey:"test-public", tokens:StaticToken(), transport:http)
        let data = try await client.data(.get, path:["rest","v1","items"], query:[.init(name:"search", value:"a & b")])
        XCTAssertEqual(data,Data("[]".utf8))
        let captured = await http.last; let request = try XCTUnwrap(captured)
        XCTAssertEqual(request.url?.host,"api.example"); XCTAssertEqual(request.url?.path,"/rest/v1/items")
        XCTAssertEqual(request.value(forHTTPHeaderField:"Authorization"),"Bearer test-session")
        XCTAssertEqual(request.value(forHTTPHeaderField:"apikey"),"test-public")
        XCTAssertEqual(request.url.flatMap { URLComponents(url:$0, resolvingAgainstBaseURL:false)?.queryItems?.first?.value }, "a & b")
        _ = try await client.data(.get, path:["public"], authenticated:false)
        let publicRequest = await http.last
        XCTAssertNil(publicRequest?.value(forHTTPHeaderField:"Authorization"))
    }
    func testInvalidOriginPathsAndUnauthenticatedCallsNeverSend() async throws {
        let http = RecordingTransport(status: 403)
        for s in ["http://bad.example", "https://u@host.example", "https://host.example/path", "https://host.example?q=1"] {
            XCTAssertThrowsError(try HypouAPIClient(origin: XCTUnwrap(URL(string:s)),transport:http))
        }
        let c = try HypouAPIClient(origin: XCTUnwrap(URL(string:"https://api.example")),transport:http)
        for p in ["//other", "..", "%2F", "a#b", "x?y", ""] {
            do { _ = try await c.data(.get,path:[p]); XCTFail("invalid path accepted") }
            catch let e as HypouAPIError { XCTAssertEqual(e,.invalidPath) }
        }
        do { _ = try await c.data(.get,path:["items"]); XCTFail("missing token accepted") }
        catch let e as HypouAPIError { XCTAssertEqual(e,.signInRequired) }
        let before = await http.calls; XCTAssertEqual(before,0)
        do { _ = try await c.data(.post,path:["test"], authenticated:false); XCTFail("403 accepted") }
        catch let e as HypouAPIError { XCTAssertEqual(e,.status(403)) }
        let after = await http.calls; XCTAssertEqual(after,1)
    }
}
private struct StaticToken: AccessTokenProviding { func accessToken() async throws -> String? { "test-session" } }
private actor RecordingTransport: HTTPTransport {
    let status: Int; var last: URLRequest?; var calls = 0
    init(status:Int) { self.status = status }
    func send(_ request: URLRequest) async throws -> (Data, HTTPURLResponse) {
        last = request; calls += 1
        guard let url = request.url, let response = HTTPURLResponse(url:url,statusCode:status,httpVersion:nil,headerFields:nil) else { throw HypouAPIError.invalidResponse }
        return (Data("[]".utf8),response)
    }
}
