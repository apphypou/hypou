import Foundation
#if canImport(FoundationNetworking)
import FoundationNetworking
#endif

/// Inject a scoped transport from the session owner; add Supabase apikey/bearer headers there.
/// This module never owns credentials or mutates backend state. The sole POST is a read-only feed RPC.
public struct RESTExploreService: ExploreServing {
    public enum Failure: Error { case invalidURL, invalidResponse, http(Int) }
    public typealias Transport = @Sendable (URLRequest) async throws -> (Data, HTTPURLResponse)
    private let base: URL
    private let viewer: UUID?
    private let send: Transport
    private let size: Int
    public init(projectURL: URL, viewerID: UUID?, pageSize: Int = 30, transport: @escaping Transport) throws {
        guard projectURL.scheme == "https", projectURL.host != nil, projectURL.user == nil,
              projectURL.password == nil, projectURL.query == nil, projectURL.fragment == nil,
              projectURL.path == "/" || projectURL.path.isEmpty else { throw Failure.invalidURL }
        base = projectURL.appendingPathComponent("rest/v1"); viewer = viewerID
        size = min(100, max(1, pageSize)); send = transport
    }
    private struct Photo: Decodable {
        var position: Int?; var image_url: String
        var url: URL? {
            guard let url = URL(string: image_url), url.scheme == "https", url.host != nil else { return nil }
            return url
        }
    }
    private struct Row: Decodable {
        var id: UUID; var user_id: UUID; var name: String; var description: String?
        var category: String; var condition: String?; var location: String?; var market_value: Int
        var item_images: [Photo]
        var item: ExploreListing {
            ExploreListing(id: id, sellerID: user_id, name: name, description: description ?? "", category: category,
                           condition: condition, location: location ?? "", cents: market_value,
                           images: item_images.sorted { ($0.position ?? 0) < ($1.position ?? 0) }.compactMap(\.url))
        }
    }
    private struct Person: Decodable { var user_id: UUID; var display_name: String?; var location: String?; var bio: String? }
    private struct Block: Decodable { var blocked_id: UUID }
    private struct Ranked: Decodable { struct Item: Decodable { var id: UUID }; var items: [Item]; var has_more: Bool }
    private var available: [(String, String)] {
        [("select", "id,user_id,name,description,category,condition,location,market_value,item_images!inner(position,image_url)"),
         ("status", "eq.active"), ("available_quantity", "gt.0")]
    }
    private func read<T: Decodable>(_ path: String, _ query: [(String,String)], body: Data? = nil) async throws -> T {
        guard var components = URLComponents(url: base.appendingPathComponent(path), resolvingAgainstBaseURL: false) else { throw Failure.invalidURL }
        components.queryItems = query.isEmpty ? nil : query.map { URLQueryItem(name: $0.0, value: $0.1) }
        guard let url = components.url else { throw Failure.invalidURL }
        var request = URLRequest(url: url, cachePolicy: .reloadIgnoringLocalCacheData, timeoutInterval: 8)
        request.setValue("application/json",forHTTPHeaderField: "Accept")
        if let body { request.httpMethod = "POST"; request.httpBody = body; request.setValue("application/json", forHTTPHeaderField: "Content-Type") }
        let (data, response) = try await send(request)
        guard (200..<300).contains(response.statusCode) else { throw Failure.http(response.statusCode) }
        return try JSONDecoder().decode(T.self, from: data)
    }
    private func blocks() async throws -> Set<UUID> {
        guard let viewer else { return [] }
        let rows: [Block] = try await read("blocked_users", [("select","blocked_id"),("blocker_id","eq." + viewer.uuidString)])
        return Set(rows.map(\.blocked_id))
    }
    private func quoted(_ text: String) -> String {
        "\"" + text.replacingOccurrences(of: "\\", with: "\\\\").replacingOccurrences(of: "\"", with: "\\\"") + "\""
    }
    private func ids(_ values: [UUID]) -> String { "(" + values.map(\.uuidString).joined(separator: ",") + ")" }

    public func page(_ query: ExploreQuery, after cursor: ExploreCursor?) async throws -> ExplorePage {
        if let viewer, query.term.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty, query.order == .recent, query.condition == nil {
            let seen = cursor?.seen ?? []
            let filters: [String: Any] = ["categories": query.categories.sorted(), "min": query.minimum,
                                          "max": query.maximum.map { $0 as Any } ?? NSNull(), "revisit": false]
            let body = try JSONSerialization.data(withJSONObject: ["p_user_id": viewer.uuidString, "p_limit": size,
                                                              "p_excluded": seen.map(\.uuidString), "p_filters": filters])
            let ranked: Ranked = try await read("rpc/adaptive_feed", [], body: body)
            var visited = Set(seen)
            let fresh = ranked.items.map(\.id).filter { visited.insert($0).inserted }
            guard !fresh.isEmpty else { return ExplorePage(items: [], next: nil) }
            let rows: [Row] = try await read("items", available + [("id", "in." + ids(fresh))])
            let byID = Dictionary(rows.map { ($0.id, $0.item) }, uniquingKeysWith: { first, _ in first })
            return ExplorePage(items: fresh.compactMap { byID[$0] }, next: ranked.has_more ? .init(seen: seen + fresh) : nil)
        }
        var fields = available
        if let viewer {
            let exclusions = try await blocks().union([viewer])
            fields.append(("user_id", "not.in." + ids(Array(exclusions))))
        }
        if !query.categories.isEmpty { fields.append(("category", "in.(" + query.categories.sorted().map(quoted).joined(separator: ",") + ")")) }
        fields.append(("market_value", "gte." + String(query.minimum)))
        if let max = query.maximum { fields.append(("market_value", "lte." + String(max))) }
        if let condition = query.condition { fields.append(("condition", "eq." + condition)) }
        let term = query.term.trimmingCharacters(in: .whitespacesAndNewlines)
        if !term.isEmpty {
            let escaped = term.replacingOccurrences(of: "\\", with: "\\\\").replacingOccurrences(of: "%", with: "\\%").replacingOccurrences(of: "_", with: "\\_")
            let pattern = quoted("%" + escaped + "%")
            fields.append(("or", "(" + ["name","description","location","category"].map { $0 + ".ilike." + pattern }.joined(separator: ",") + ")"))
        }
        let sort = query.order == .recent ? "created_at.desc" : query.order == .low ? "market_value.asc" : "market_value.desc"
        let offset = cursor?.offset ?? 0
        fields += [("order",sort + ",id.desc"),("limit",String(size)),("offset",String(offset))]
        let rows: [Row] = try await read("items",fields)
        return ExplorePage(items: rows.map(\.item), next: rows.count == size ? .init(offset: offset + rows.count) : nil)
    }
    public func listing(id: UUID) async throws -> ExploreListing? {
        let rows: [Row] = try await read("items", available + [("id","eq." + id.uuidString),("limit","1")])
        guard let item = rows.first?.item, try await seller(id: item.sellerID) != nil else { return nil }
        return item
    }
    public func seller(id: UUID) async throws -> ExploreSeller? {
        if try await blocks().contains(id) { return nil }
        let profiles: [Person] = try await read("public_profiles", [("select","user_id,display_name,location,bio"),
                                                                  ("user_id","eq." + id.uuidString),("limit","1")])
        return profiles.first.map { ExploreSeller(id: $0.user_id, name: $0.display_name ?? "Anunciante", location: $0.location ?? "", biography: $0.bio ?? "") }
    }
}
