import XCTest
import Foundation
#if canImport(FoundationNetworking)
import FoundationNetworking
#endif
@testable import HypouExplore

final class ExploreTests: XCTestCase {
    func testBRLCentsAndRanges() {
        for (label, cents) in [("R$ 1.234,56",123456),("1.000",100000),("0.50",50),("2",200),("10,1",1010)] {
            XCTAssertEqual(ExploreQuery.parseCents(label),cents,label)
        }
        for value in ["", "-1", "1,234", "NaN", "12.345.67", "9999999999999999999"] {
            XCTAssertNil(ExploreQuery.parseCents(value),value)
        }
    }
    func testFilteredFeedWithAccentAndInclusiveBoundaries() async throws {
        var q = ExploreQuery(); q.categories = ["Instrumentos"]; q.minimum = 125000; q.maximum = 125000
        q.term = "GUITÁRRA"; q.condition = "used"
        let rows = try await ExploreFixtureService.smoke.page(q, after: nil)
        XCTAssertEqual(rows.items.map(\.name),["Guitarra azul"]); XCTAssertNil(rows.next)
    }
    func testDismissPageAndFocusedReturnKeepOrder() async throws {
        let api = ExploreFixtureService.smoke; var s = ExploreFeed()
        let first = try await api.page(.init(),after: nil); s.apply(first,replacing: true)
        let item = try XCTUnwrap(s.items.last); s.focus(item.id)
        let detail = try await api.listing(id: item.id)
        let seller = try await api.seller(id: item.sellerID)
        XCTAssertNotNil(seller); XCTAssertEqual(detail,item)
        let last = try await api.page(.init(),after: try XCTUnwrap(s.next))
        s.apply(last,replacing: false)
        XCTAssertEqual(s.location,item.id); XCTAssertEqual(s.items.map(\.id),first.items.map(\.id) + last.items.map(\.id))
        s.dismiss(item.id); s.apply(first,replacing: true)
        XCTAssertNil(s.location); XCTAssertFalse(s.items.contains(item))
        s.newQuery(); XCTAssertTrue(s.dismissed.contains(item.id))
    }
    func testDuplicateRowsAndStalledCursorStopPaging() async throws {
        let p = try await ExploreFixtureService.smoke.page(.init(),after: nil)
        var state = ExploreFeed(); state.apply(p,replacing: true); state.apply(p,replacing: false)
        XCTAssertEqual(state.items.count,p.items.count); XCTAssertNil(state.next)
    }
    func testMissingItemIsNotTransportFailure() async throws {
        let url = URL(string:"https://example.invalid")!
        let missing = try RESTExploreService(projectURL: url, viewerID: nil) { req in
            XCTAssertTrue(req.url!.query!.contains("status=eq.active")); XCTAssertEqual(req.httpMethod, "GET")
            return (Data("[]".utf8), HTTPURLResponse(url:req.url!,statusCode:200,httpVersion:nil,headerFields:nil)!)
        }
        let id = UUID()
        let value = try await missing.listing(id: id); XCTAssertNil(value)
        let down = try RESTExploreService(projectURL: url,viewerID:nil) { _ in throw URLError(.notConnectedToInternet) }
        do { _ = try await down.listing(id: id); XCTFail("offline must not be 'missing'") }
        catch let err as URLError { XCTAssertEqual(err.code,.notConnectedToInternet) }
    }
    func testAdaptiveCursorUsesServerIDsAndReadOnlyRPC() async throws {
        let viewer = UUID(), id = UUID(), old = UUID()
        let api = try RESTExploreService(projectURL: URL(string: "https://example.invalid")!, viewerID: viewer) { req in
            var data = Data("[]".utf8)
            if req.url!.path.hasSuffix("/rpc/adaptive_feed") {
                XCTAssertEqual(req.httpMethod,"POST")
                let body = try XCTUnwrap(JSONSerialization.jsonObject(with: req.httpBody!) as? [String:Any])
                XCTAssertEqual(body["p_excluded"] as? [String],[old.uuidString])
                XCTAssertEqual(body["p_user_id"] as? String,viewer.uuidString)
                data = try JSONSerialization.data(withJSONObject:["has_more":true, "items":[["id":id.uuidString],["id":old.uuidString]]])
            } else {
                XCTAssertEqual(req.httpMethod,"GET")
                XCTAssertTrue(req.url!.query!.contains(id.uuidString))
            }
            return (data, HTTPURLResponse(url:req.url!,statusCode:200,httpVersion:nil,headerFields:nil)!)
        }
        let result = try await api.page(.init(),after:.init(seen:[old]))
        XCTAssertEqual(result.next?.seen,[old,id]); XCTAssertTrue(result.items.isEmpty)
    }
    func testFailedBlockLookupDoesNotExposeUnfilteredSearch() async throws {
        let api = try RESTExploreService(projectURL: URL(string: "https://example.invalid")!, viewerID: UUID()) { req in
            XCTAssertTrue(req.url!.path.hasSuffix("/blocked_users"))
            return (Data(), HTTPURLResponse(url:req.url!,statusCode:403,httpVersion:nil,headerFields:nil)!)
        }
        var query = ExploreQuery(); query.term = "teste"
        do { _ = try await api.page(query,after:nil); XCTFail("must fail closed") }
        catch RESTExploreService.Failure.http(let code) { XCTAssertEqual(code,403) }
    }
    func testGuestQueryLiteralAndStableOrder() async throws {
        let api = try RESTExploreService(projectURL: URL(string: "https://example.invalid")!,viewerID:nil) { req in
            let components = try XCTUnwrap(URLComponents(url:req.url!,resolvingAgainstBaseURL:false))
            let q = components.queryItems ?? []
            XCTAssertEqual(q.first { $0.name == "order" }?.value,"created_at.desc,id.desc")
            XCTAssertEqual(q.filter { $0.name == "market_value" }.map(\.value),["gte.0","lte.0"])
            let terms = try XCTUnwrap(q.first { $0.name == "or" }?.value)
            XCTAssertTrue(terms.contains("name.ilike.\"")); XCTAssertTrue(terms.contains("\\\\%")); XCTAssertTrue(terms.contains("\\\\_"))
            return (Data("[]".utf8),HTTPURLResponse(url:req.url!,statusCode:200,httpVersion:nil,headerFields:nil)!)
        }
        var query = ExploreQuery(); query.term = "a,b)(%_"; query.maximum = 0
        _ = try await api.page(query,after: nil)
    }
}
