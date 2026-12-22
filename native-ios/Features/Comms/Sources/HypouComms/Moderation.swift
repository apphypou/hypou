import Foundation

public protocol ChatAdministrationTransport:ChatService {
    func conversations(before:ChatCursor?,archived:Bool) async throws->[ChatSummary]
    func archive(_ thread:UUID,archived:Bool) async throws
    func report(_ thread:UUID,reason:String,description:String) async throws
    @discardableResult func block(_ thread:UUID) async throws -> UUID
}
/// A receipt lookup is read-only, even for a POST whose response never reached the client.
public protocol ChatReportReconciliation:ChatAdministrationTransport {
    func checkReport(_ thread:UUID,reason:String,description:String) async throws ->ChatReportReceipt
}
extension SupabaseChatService:ChatReportReconciliation {
    public func archive(_ thread:UUID,archived:Bool) async throws {
        let q=[URLQueryItem(name:"user_id",value:"eq."+userID.uuidString),.init(name:"conversation_id",value:"eq."+thread.uuidString)]
        do {
            if archived{_=try await data("rest/v1/conversation_archives","POST",[.init(name:"on_conflict",value:"user_id,conversation_id")],body:["user_id":userID.uuidString,"conversation_id":thread.uuidString],prefer:"resolution=ignore-duplicates")}
            else{_=try await data("rest/v1/conversation_archives","DELETE",q)}
        }catch{
            try Task.checkCancellation()
            struct Receipt:Decodable{let conversation_id:UUID}
            let rows=try JSONDecoder().decode([Receipt].self,from:await data("rest/v1/conversation_archives","GET",q+[.init(name:"select",value:"conversation_id")]))
            guard archived ? (rows.count==1 && rows[0].conversation_id==thread) : rows.isEmpty else{throw CommsError.invalidReceipt}
        }
    }
    private func peer(_ thread:UUID) async throws->UUID {
        struct Sides:Decodable{let user_a_id:UUID;let user_b_id:UUID}
        struct Conversation:Decodable{let id:UUID;let matches:Sides}
        let q=[URLQueryItem(name:"id",value:"eq."+thread.uuidString),.init(name:"select",value:"id,matches!inner(user_a_id,user_b_id)")]
        let rows=try JSONDecoder().decode([Conversation].self,from:await data("rest/v1/conversations","GET",q))
        guard rows.count==1,rows[0].id==thread else{throw CommsError.forbidden}
        let m=rows[0].matches;guard m.user_a_id != m.user_b_id else{throw CommsError.forbidden}
        if m.user_a_id==userID{return m.user_b_id};if m.user_b_id==userID{return m.user_a_id};throw CommsError.forbidden
    }
    public func report(_ thread:UUID,reason:String,description:String) async throws {
        guard ["Golpe","Conteúdo impróprio","Assédio","Perfil falso","Outro"].contains(reason) else{throw CommsError.invalidDraft}
        let id=try await peer(thread)
        var b:[String:Any]=["reporter_id":userID.uuidString,"reported_user_id":id.uuidString,"reason":reason]
        if !description.isEmpty{b["description"]=description}
        do{_=try await data("rest/v1/reports","POST",body:b)}
        catch CommsError.unauthenticated{throw CommsError.unauthenticated}
        catch CommsError.forbidden{throw CommsError.forbidden}
        catch{
            try Task.checkCancellation()
            switch try await reportReceipt(peer:id,reason:reason,description:description){
            case .matching:return
            case .different:throw ChatReportIssue.differentPending
            case .none:throw ChatReportIssue.uncertain
            }
        }
    }
    public func checkReport(_ thread:UUID,reason:String,description:String) async throws ->ChatReportReceipt{
        let target=try await peer(thread)
        return try await reportReceipt(peer:target,reason:reason,description:description)
    }
    private func reportReceipt(peer target:UUID,reason:String,description:String) async throws ->ChatReportReceipt{
        struct Report:Decodable{let reason:String;let description:String?}
        let q=[URLQueryItem(name:"reporter_id",value:"eq."+userID.uuidString),.init(name:"reported_user_id",value:"eq."+target.uuidString),.init(name:"status",value:"eq.pending"),.init(name:"select",value:"reason,description"),.init(name:"limit",value:"2")]
        let rows=try JSONDecoder().decode([Report].self,from:await data("rest/v1/reports","GET",q))
        if rows.isEmpty{return .none}
        guard rows.count==1 else{throw ChatReportIssue.uncertain}
        return rows[0].reason==reason && (rows[0].description ?? "")==description ? .matching:.different
    }
    @discardableResult public func block(_ thread:UUID) async throws -> UUID {
        let id=try await peer(thread)
        do{_=try await data("rest/v1/blocked_users","POST",[.init(name:"on_conflict",value:"blocker_id,blocked_id")],body:["blocker_id":userID.uuidString,"blocked_id":id.uuidString],prefer:"resolution=ignore-duplicates")}
        catch{
            try Task.checkCancellation()
            struct Receipt:Decodable{let blocked_id:UUID}
            let q=[URLQueryItem(name:"blocker_id",value:"eq."+userID.uuidString),.init(name:"blocked_id",value:"eq."+id.uuidString),.init(name:"select",value:"blocked_id")]
            let rows=try JSONDecoder().decode([Receipt].self,from:await data("rest/v1/blocked_users","GET",q))
            guard rows.count==1 && rows[0].blocked_id==id else{throw CommsError.invalidReceipt}
        }
        return id
    }
}
