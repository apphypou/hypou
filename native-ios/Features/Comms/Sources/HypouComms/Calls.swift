import Foundation

public enum ChatCallKind: String, Codable, Sendable { case audio, video }
public struct ChatCallTicket: Decodable, Sendable {
    public let token: String
    public let url: URL
    public let call_session_id: UUID
    public let conversation_id: UUID
    public let caller_id: UUID
    public let callee_id: UUID
    public let kind: ChatCallKind
}
public enum CallTransition: String, Sendable { case accepted, declined, ended }
extension SupabaseChatService {
    public func startCall(in conversation: UUID, kind: ChatCallKind) async throws -> ChatCallTicket {
        guard try await acceptedTerms() else { throw CommsError.forbidden }
        let ticket = try await callToken(["action":"start","conversation_id":conversation.uuidString,"kind":kind.rawValue])
        guard ticket.caller_id == userID, ticket.conversation_id == conversation, ticket.kind == kind else { throw CommsError.invalidReceipt }
        return ticket
    }
    public func joinCall(id: UUID) async throws -> ChatCallTicket {
        guard try await acceptedTerms() else { throw CommsError.forbidden }
        let ticket = try await callToken(["action":"join","call_session_id":id.uuidString])
        guard ticket.call_session_id == id, [ticket.caller_id,ticket.callee_id].contains(userID) else { throw CommsError.invalidReceipt }
        return ticket
    }
    private func callToken(_ body: [String:String]) async throws -> ChatCallTicket {
        let ticket = try JSONDecoder().decode(ChatCallTicket.self, from: await data("functions/v1/livekit-token", "POST", body: body))
        guard ticket.url.scheme == "wss", ticket.url.host != nil, !ticket.token.isEmpty else { throw CommsError.invalidReceipt }
        return ticket
    }
    public func transition(_ id: UUID, to state: CallTransition) async throws {
        let allowed = state == .ended ? "in.(ringing,accepted)" : "eq.ringing"
        _ = try await data("rest/v1/call_sessions", "PATCH", [.init(name:"id", value:"eq." + id.uuidString), .init(name:"status", value:allowed)], body:["status":state.rawValue])
    }
}
