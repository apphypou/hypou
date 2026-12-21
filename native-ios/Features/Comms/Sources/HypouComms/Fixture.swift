import Foundation

/// Isolated demonstration data: never contacts a network or persists personal messages.
public actor FixtureChatService: ChatService {
    public nonisolated let userID = UUID()
    let thread = UUID(), peer = UUID()
    var history: [ChatMessage] = []
    var agreed = false
    public init() {}
    public func conversations(before: ChatCursor?) -> [ChatSummary] {
        guard before == nil else { return [] }
        return [.init(id: thread, other_user: .init(display_name: "Conversa de demonstração"), last_message_at: history.first?.created_at ?? "2026-01-01T12:00:00Z", unread_count: 0, last_message: history.first, match_status: "accepted")]
    }
    public func messages(in id: UUID, before: ChatCursor?) throws -> [ChatMessage] {
        guard id == thread else { throw CommsError.forbidden }
        return before == nil ? history : []
    }
    public func acceptedTerms() -> Bool { agreed }
    public func acceptTerms() { agreed = true }
    public func send(_ draft: ChatDraft) throws -> ChatMessage {
        guard draft.conversation == thread, agreed else { throw CommsError.forbidden }
        if let old = history.first(where: { $0.request_id == draft.requestID }) {
            guard old.content == draft.content else { throw CommsError.invalidReceipt }; return old
        }
        let row = ChatMessage(id: UUID(), conversation_id: thread, sender_id: userID, content: draft.content, message_type: "text", created_at: ISO8601DateFormatter().string(from: Date()), deleted_at: nil, request_id: draft.requestID)
        history.insert(row, at: 0); return row
    }
    public func markRead(_ id: UUID) {}
    public nonisolated func changes(in id: UUID) -> AsyncStream<Void> { AsyncStream { $0.finish() } }
}
