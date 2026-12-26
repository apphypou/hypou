import Foundation
#if canImport(FoundationNetworking)
import FoundationNetworking
#endif

public struct ChatCredentials: Sendable {
    public let userID: UUID
    public let accessToken: String
    public init(userID: UUID, accessToken: String) { self.userID = userID; self.accessToken = accessToken }
}
public struct SupabaseChatService: ChatService, ChatInboxInvalidations {
    public let userID: UUID
    let base: URL, key: String, session: URLSession
    let credentials: @Sendable () async throws -> ChatCredentials
    public init(baseURL: URL, publishableKey: String, userID: UUID, session: URLSession = .shared,
                credentials: @escaping @Sendable () async throws -> ChatCredentials) throws {
        guard baseURL.scheme == "https", baseURL.host != nil, baseURL.user == nil, baseURL.password == nil,
              baseURL.query == nil, baseURL.fragment == nil, ["", "/"].contains(baseURL.path),
              !publishableKey.isEmpty else { throw CommsError.invalidConfiguration }
        self.userID = userID; self.base = baseURL; self.key = publishableKey
        self.session = session; self.credentials = credentials
    }
    func token() async throws -> String {
        try Task.checkCancellation()
        let current = try await credentials()
        guard userID == current.userID, !current.accessToken.isEmpty else { throw CommsError.unauthenticated }
        return current.accessToken
    }
    func data(_ path: String, _ method: String = "GET", _ query: [URLQueryItem] = [], body: [String: Any]? = nil, prefer:String? = nil) async throws -> Data {
        var c = URLComponents(url: base.appendingPathComponent(path), resolvingAgainstBaseURL: false)!
        c.queryItems = query.isEmpty ? nil : query
        guard let url = c.url else { throw CommsError.invalidConfiguration }
        var request = URLRequest(url: url, cachePolicy: .reloadIgnoringLocalCacheData, timeoutInterval: 8)
        request.httpMethod = method
        request.setValue("Bearer " + (try await token()), forHTTPHeaderField: "Authorization")
        request.setValue(key, forHTTPHeaderField: "apikey")
        if let prefer {request.setValue(prefer,forHTTPHeaderField:"Prefer")}
        if let body { request.setValue("application/json", forHTTPHeaderField: "Content-Type"); request.httpBody = try JSONSerialization.data(withJSONObject: body) }
        let (bytes, response) = try await session.data(for: request)
        guard let http = response as? HTTPURLResponse else { throw CommsError.unavailable }
        switch http.statusCode {
        case 200..<300:
            // A member lease can expire while URLSession is delivering its response. Never
            // expose an old inbox, media URL, or call ticket even if this HTTP request succeeded.
            _ = try await token()
            return bytes
        case 401: throw CommsError.unauthenticated
        case 403: throw CommsError.forbidden
        default: throw CommsError.unavailable
        }
    }
    public func conversations(before: ChatCursor?) async throws -> [ChatSummary] {
        try await conversations(before:before, archived:false)
    }
    public func conversations(before:ChatCursor?,archived:Bool) async throws -> [ChatSummary] {
        var body: [String: Any] = ["p_limit": 30, "p_mode": archived ? "archived" : "main"]
        if let before { body["p_before"] = before.timestamp; body["p_before_id"] = before.id.uuidString }
        return try JSONDecoder().decode([ChatSummary].self, from: await data("rest/v1/rpc/conversation_page", "POST", body: body))
    }
    public func messages(in id: UUID, before: ChatCursor?) async throws -> [ChatMessage] {
        var query: [URLQueryItem] = [.init(name:"conversation_id", value:"eq." + id.uuidString), .init(name:"select", value:"id,conversation_id,sender_id,content,message_type,created_at,deleted_at,request_id,media_url,read_at"), .init(name:"order", value:"created_at.desc,id.desc"), .init(name:"limit", value:"50")]
        if let before {
            // Accept only server-style timestamps before building PostgREST's filter expression.
            guard before.timestamp.range(of: #"^[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2}(\.[0-9]{1,6})?(Z|[+-][0-9]{2}:[0-9]{2})$"#, options:.regularExpression) != nil else { throw CommsError.invalidReceipt }
            let time = "\"" + before.timestamp + "\""
            query.append(.init(name:"or", value:"(created_at.lt.\(time),and(created_at.eq.\(time),id.lt.\(before.id.uuidString)))"))
        }
        return try JSONDecoder().decode([ChatMessage].self, from: await data("rest/v1/messages", "GET", query))
    }
    public func acceptedTerms() async throws -> Bool {
        struct Receipt: Decodable { let user_id: UUID; let chat_terms_accepted_at: String? }
        let result = try JSONDecoder().decode([Receipt].self, from: await data("rest/v1/profiles", "GET", [.init(name:"user_id", value:"eq." + userID.uuidString), .init(name:"select", value:"user_id,chat_terms_accepted_at")]))
        guard result.count == 1, result[0].user_id == userID else { throw CommsError.invalidReceipt }
        guard let timestamp = result[0].chat_terms_accepted_at else { return false }
        let parser = ISO8601DateFormatter()
        if parser.date(from: timestamp) != nil { return true }
        parser.formatOptions = [.withInternetDateTime,.withFractionalSeconds]
        guard parser.date(from: timestamp) != nil else { throw CommsError.invalidReceipt }
        return true
    }
    public func acceptTerms() async throws {
        _ = try await data("rest/v1/profiles", "PATCH", [.init(name:"user_id", value:"eq." + userID.uuidString)], body:["chat_terms_accepted_at":ISO8601DateFormatter().string(from: Date())])
        guard try await acceptedTerms() else { throw CommsError.invalidReceipt }
    }
    public func send(_ draft: ChatDraft) async throws -> ChatMessage {
        guard try await acceptedTerms() else { throw CommsError.forbidden }
        let body: [String: Any] = ["p_conversation_id": draft.conversation.uuidString, "p_content": draft.content, "p_message_type":"text", "p_request_id":draft.requestID.uuidString]
        let row = try JSONDecoder().decode(ChatMessage.self, from: await data("rest/v1/rpc/send_message", "POST", body: body))
        guard row.conversation_id == draft.conversation, row.request_id == draft.requestID, row.sender_id == userID, row.message_type == "text",
            row.deleted_at != nil || row.content == draft.content else { throw CommsError.invalidReceipt }; return row
    }
    public func markRead(_ id: UUID) async throws {
        _ = try await data("rest/v1/messages", "PATCH", [.init(name:"conversation_id", value:"eq." + id.uuidString), .init(name:"sender_id", value:"neq." + userID.uuidString), .init(name:"read_at", value:"is.null")], body:["read_at":ISO8601DateFormatter().string(from: Date())])
    }
    public func changes(in id: UUID) -> AsyncStream<Void> { RealtimeInvalidations.stream(service: self, scope: .conversation(id)) }
    public func inboxChanges() -> AsyncStream<Void> { RealtimeInvalidations.stream(service:self,scope:.inbox(userID)) }
}

public protocol ChatVisibleMessageLookup: ChatService {
    func visibleMessages(in thread:UUID,ids:[UUID]) async throws ->[ChatMessage]
}
extension SupabaseChatService: ChatVisibleMessageLookup {
    public func visibleMessages(in thread:UUID,ids:[UUID]) async throws ->[ChatMessage] {
        let expected=Set(ids)
        guard !ids.isEmpty,ids.count<=50,ids.count==expected.count else{throw CommsError.invalidDraft}
        let q:[URLQueryItem]=[.init(name:"conversation_id",value:"eq."+thread.uuidString),
            .init(name:"id",value:"in.("+ids.map{$0.uuidString.lowercased()}.joined(separator:",")+")"),
            .init(name:"select",value:"id,conversation_id,sender_id,content,message_type,created_at,deleted_at,request_id,media_url,read_at"),
            .init(name:"limit",value:String(ids.count))]
        let rows=try JSONDecoder().decode([ChatMessage].self,from:await data("rest/v1/messages","GET",q))
        guard rows.count<=ids.count,Set(rows.map{$0.id}).count==rows.count,
              rows.allSatisfy({$0.conversation_id==thread && expected.contains($0.id)}) else{throw CommsError.invalidReceipt}
        return rows
    }
}
