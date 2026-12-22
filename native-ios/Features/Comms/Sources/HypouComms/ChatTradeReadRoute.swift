import Foundation

/// A routing receipt, not authorization to accept, confirm, cancel, rate or perform other writes.
public struct ChatTradeReadRoute: Equatable, Sendable {
    public let owner:UUID, conversation:UUID, match:UUID
    private init(owner:UUID,conversation:UUID,match:UUID) {
        self.owner=owner;self.conversation=conversation;self.match=match
    }
    static func resolve(_ bytes:Data,owner:UUID,conversation:UUID)throws->Self? {
        struct Members:Decodable {let id,user_a_id,user_b_id:UUID}
        struct Row:Decodable {let id:UUID;let match_id:UUID?;let matches:Members?}
        let rows=try JSONDecoder().decode([Row].self,from:bytes)
        guard rows.count==1,let row=rows.first,row.id==conversation,
              let match=row.match_id,let pair=row.matches,pair.id==match,
              pair.user_a_id != pair.user_b_id,
              pair.user_a_id==owner || pair.user_b_id==owner else{return nil}
        return Self(owner:owner,conversation:conversation,match:match)
    }
}

public protocol ChatTradeReadRouting:ChatService {
    func readTradeRoute(conversation:UUID)async throws->ChatTradeReadRoute?
}
extension SupabaseChatService:ChatTradeReadRouting {
    public func readTradeRoute(conversation:UUID)async throws->ChatTradeReadRoute? {
        // Same RLS-protected resource and FK embedding as verifyChatMember, projected by
        // the explicit match_id field used in React. Never derive the match from a route UUID.
        let bytes=try await data("rest/v1/conversations","GET",[
            .init(name:"select",value:"id,match_id,matches:match_id(id,user_a_id,user_b_id)"),
            .init(name:"id",value:"eq."+conversation.uuidString.lowercased()),
            .init(name:"limit",value:"2")])
        try Task.checkCancellation()
        return try ChatTradeReadRoute.resolve(bytes,owner:userID,conversation:conversation)
    }
}
