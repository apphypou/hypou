import Foundation

extension SupabaseChatService:IOSChatIngressAuthority {
    public func verifyChatMember(conversation:UUID) async throws ->Bool{
        struct Members:Decodable{let user_a_id,user_b_id:UUID}
        struct Row:Decodable{let id:UUID;let matches:Members?}
        let bytes=try await data("rest/v1/conversations","GET",[.init(name:"select",value:"id,matches:match_id(user_a_id,user_b_id)"),.init(name:"id",value:"eq."+conversation.uuidString.lowercased()),.init(name:"limit",value:"1")])
        let rows=try JSONDecoder().decode([Row].self,from:bytes)
        guard rows.count==1,rows[0].id==conversation,let pair=rows[0].matches,pair.user_a_id != pair.user_b_id else{return false}
        return pair.user_a_id==userID || pair.user_b_id==userID
    }
    public func ringingConversation(call:UUID) async throws ->UUID?{
        struct Row:Decodable{let id,conversation_id,callee_id:UUID;let status:String}
        let data=try await data("rest/v1/call_sessions","GET",[.init(name:"select",value:"id,conversation_id,callee_id,status"),
            .init(name:"id",value:"eq."+call.uuidString.lowercased()),.init(name:"callee_id",value:"eq."+userID.uuidString.lowercased()),.init(name:"limit",value:"1")])
        let rows=try JSONDecoder().decode([Row].self,from:data)
        guard rows.count==1,rows[0].id==call,rows[0].callee_id==userID,rows[0].status=="ringing" else{return nil}
        return rows[0].conversation_id
    }
}
