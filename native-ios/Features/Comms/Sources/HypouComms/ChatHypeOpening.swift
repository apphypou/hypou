import Foundation

/// Opening a hype is private to its signed-in participant, not a match status mutation.
public protocol ChatHypeOpeningTransport:ChatService {
    func markHypeOpened(conversation:UUID,isCurrent:@escaping @Sendable () async -> Bool)async throws
}
extension SupabaseChatService:ChatHypeOpeningTransport {
    public func markHypeOpened(conversation:UUID,isCurrent:@escaping @Sendable () async -> Bool)async throws {
        try Task.checkCancellation()
        guard await isCurrent() else{throw CancellationError()}
        guard try await verifyChatMember(conversation:conversation) else{throw CommsError.forbidden}
        try Task.checkCancellation()
        guard await isCurrent() else{throw CancellationError()}
        let path="rest/v1/conversation_hype_states"
        let q=[URLQueryItem(name:"user_id",value:"eq."+userID.uuidString.lowercased()),
               .init(name:"conversation_id",value:"eq."+conversation.uuidString.lowercased()),
               .init(name:"select",value:"user_id,conversation_id,opened_at"),.init(name:"limit",value:"2")]
        do {
            _=try await data(path,"POST",[.init(name:"on_conflict",value:"conversation_id,user_id")],
                             body:["conversation_id":conversation.uuidString.lowercased(),"user_id":userID.uuidString.lowercased()],
                             prefer:"resolution=ignore-duplicates")
        } catch CommsError.unauthenticated {throw CommsError.unauthenticated}
          catch CommsError.forbidden {throw CommsError.forbidden}
          catch {try Task.checkCancellation()} // Ambiguous response: one scoped GET, never an automatic second write.
        try Task.checkCancellation()
        guard await isCurrent() else{throw CancellationError()}
        struct Receipt:Decodable {let user_id,conversation_id:UUID;let opened_at:String}
        let rows=try JSONDecoder().decode([Receipt].self,from:await data(path,"GET",q))
        guard rows.count==1,let row=rows.first,row.user_id==userID,row.conversation_id==conversation,
              row.opened_at.range(of:#"^[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2}(\.[0-9]{1,6})?(Z|[+-][0-9]{2}:[0-9]{2})$"#,options:.regularExpression) != nil else{throw CommsError.invalidReceipt}
        try Task.checkCancellation()
        guard await isCurrent() else{throw CancellationError()}
    }
}
