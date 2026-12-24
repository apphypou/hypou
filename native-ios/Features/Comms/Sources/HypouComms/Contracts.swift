import Foundation

public struct ChatCursor: Equatable, Sendable {
    public let timestamp: String
    public let id: UUID
    public init(timestamp: String, id: UUID) { self.timestamp = timestamp; self.id = id }
}
public struct ChatSummary: Identifiable, Decodable, Equatable, Sendable {
    public let id: UUID
    public struct Member: Decodable, Equatable, Sendable { public let display_name: String? }
    public let other_user: Member
    public let last_message_at: String
    public let unread_count: Int
    public let last_message: ChatMessage?
    public let match_status: String
    // Do not promote a row from an older/noncanonical response that omitted the owner's opening state.
    public private(set) var isNewHype = false
    /// Names already present in the authorized conversation_page result. No raw item/avatar URLs.
    public private(set) var tradeVisual: ChatTradeVisual? = nil
    /// Canonical match identity from the same authorized preview; never derive from a conversation UUID.
    public private(set) var matchID:UUID? = nil
    public var name: String { other_user.display_name ?? "Pessoa da troca" }
    public var cursor: ChatCursor { .init(timestamp: last_message_at, id: id) }
    // Keep the package's existing FixtureChatService constructor spelling and default.
    init(id:UUID,other_user:Member,last_message_at:String,unread_count:Int,last_message:ChatMessage?,match_status:String) {
        self.id=id;self.other_user=other_user;self.last_message_at=last_message_at
        self.unread_count=unread_count;self.last_message=last_message;self.match_status=match_status
    }
}
public struct ChatTradeVisual: Equatable, Sendable {
    public let myItem: String
    public let otherItem: String
}
extension ChatSummary {
    private enum ChatKeys: String, CodingKey {
        case id, other_user, last_message_at, unread_count, last_message, match_status, my_item, other_item, cash_only, hype_opened_at, match_id
    }
    private struct ItemName:Decodable { let name:String }
    private static func label(_ value:String) -> String? {
        let trimmed=value.trimmingCharacters(in:.whitespacesAndNewlines)
        return trimmed.isEmpty ? nil : String(trimmed.prefix(120))
    }
    public init(from decoder:any Decoder)throws {
        let keys=try decoder.container(keyedBy:ChatKeys.self)
        id=try keys.decode(UUID.self,forKey:.id)
        other_user=try keys.decode(Member.self,forKey:.other_user)
        last_message_at=try keys.decode(String.self,forKey:.last_message_at)
        unread_count=try keys.decode(Int.self,forKey:.unread_count)
        last_message=try keys.decodeIfPresent(ChatMessage.self,forKey:.last_message)
        match_status=try keys.decode(String.self,forKey:.match_status)
        matchID=try? keys.decode(UUID.self,forKey:.match_id)
        // React's isNewHype uses the server's participant-specific state. Require explicit nulls
        // for both fields; absent/malformed metadata is not evidence of a new match.
        isNewHype = match_status == "accepted" && (try? keys.decodeNil(forKey:.last_message)) == true &&
            (try? keys.decodeNil(forKey:.hype_opened_at)) == true
        // Optional render metadata may be absent or inconsistent on older deployments; it may
        // never break an otherwise valid Inbox row. Cash roles/amounts require canonical details.
        if let cash=try? keys.decode(Bool.self,forKey:.cash_only),!cash,
           let mine=try? keys.decode(ItemName.self,forKey:.my_item),
           let theirs=try? keys.decode(ItemName.self,forKey:.other_item),
           let left=Self.label(mine.name),let right=Self.label(theirs.name) {
            tradeVisual=ChatTradeVisual(myItem:left,otherItem:right)
        }
    }
}
public struct ChatMessage: Identifiable, Decodable, Equatable, Sendable {
    public let id: UUID
    public let conversation_id: UUID
    public let sender_id: UUID
    public let content: String
    public let message_type: String
    public let created_at: String
    public let deleted_at: String?
    public let request_id: UUID?
    public var media_url: String? = nil
    public var read_at: String? = nil
    public var cursor: ChatCursor { .init(timestamp: created_at, id: id) }
    public var displayText: String {
        if deleted_at != nil { return "Mensagem excluída" }
        switch message_type {
        case "audio": return "Mensagem de áudio"
        case "image": return "Foto"
        case "video": return "Vídeo"
        case "text", "system": return content
        default: return "Mensagem não compatível"
        }
    }
}
public enum CommsError: Error, Equatable { case invalidConfiguration, unauthenticated, unavailable, invalidReceipt, invalidDraft, forbidden }
public struct ChatDraft: Equatable, Sendable {
    public let conversation: UUID
    public let requestID: UUID
    public let content: String
    public init(conversation: UUID, text: String, requestID: UUID = UUID()) throws {
        var spaces = CharacterSet.whitespacesAndNewlines
        spaces.insert(charactersIn: "\u{200B}\u{FEFF}")
        let normalized = text.trimmingCharacters(in: spaces)
        guard !normalized.isEmpty, normalized.unicodeScalars.count <= 4000 else { throw CommsError.invalidDraft }
        self.conversation = conversation; self.requestID = requestID; self.content = normalized
    }
}

/// A service instance belongs to one signed-in account. Destroy it and its UI on logout.
public protocol ChatService: Sendable {
    var userID: UUID { get }
    func conversations(before: ChatCursor?) async throws -> [ChatSummary]
    func messages(in id: UUID, before: ChatCursor?) async throws -> [ChatMessage] // newest first
    func acceptedTerms() async throws -> Bool
    func acceptTerms() async throws
    func send(_ draft: ChatDraft) async throws -> ChatMessage
    func markRead(_ id: UUID) async throws
    /// Scope events to this conversation. A value means refresh canonical server state.
    func changes(in id: UUID) -> AsyncStream<Void>
}

/// Optional capability; fixtures/other transports do not silently simulate an online inbox.
public protocol ChatInboxInvalidations: Sendable {
    func inboxChanges() -> AsyncStream<Void>
}

public struct MessageTimeline: Sendable {
    public private(set) var rows: [ChatMessage] = []
    public init() {}
    public mutating func merge(_ values: [ChatMessage], conversation: UUID) {
        var known = Dictionary(uniqueKeysWithValues: rows.map { ($0.id, $0) })
        for value in values where value.conversation_id == conversation { known[value.id] = value }
        rows = known.values.sorted {
            let lhs = Self.instant($0.created_at), rhs = Self.instant($1.created_at)
            return lhs == rhs ? $0.id.uuidString < $1.id.uuidString : lhs < rhs
        }
    }
    // Postgres timestamps are normalized to UTC, preserving six fractional places
    // (ISO8601DateFormatter alone truncates submillisecond timestamps).
    static func instant(_ raw: String) -> String {
        let base = String(raw.prefix(19))
        let fraction = raw.dropFirst(19).drop(while: { $0 == "." }).prefix(while: { $0.isNumber })
        return base + "." + String((String(fraction) + "000000").prefix(6))
    }
}

public enum ChatNotification {
    public static func conversation(type: String?, data: [String: String]) -> UUID? {
        guard ["message", "call", "missed_call"].contains(type ?? ""), let id = data["conversation_id"] else { return nil }
        return UUID(uuidString: id)
    }
}
