import Foundation
#if canImport(FoundationNetworking)
import FoundationNetworking
#endif

public struct NativeChatFile: Sendable {
    let thread:UUID, id:UUID
    let kind:String, mime:String, ext:String
    static let formats=["image/jpeg":"jpg","image/png":"png","image/webp":"webp","video/mp4":"mp4","video/webm":"webm","video/quicktime":"mov","video/x-m4v":"m4v","audio/aac":"aac","audio/mp4":"m4a","audio/mpeg":"mp3","audio/ogg":"ogg","audio/webm":"webm","audio/x-m4a":"m4a","audio/m4a":"m4a"]
    public init(thread:UUID,id:UUID,mime:String)throws {
        guard let ext=Self.formats[mime],let kind=mime.split(separator:"/").first else{throw CommsError.invalidDraft}
        self.thread=thread;self.id=id;self.mime=mime;self.ext=ext;self.kind=String(kind)
    }
    func path(_ user:UUID)->String{thread.uuidString.lowercased()+"/"+user.uuidString.lowercased()+"/"+id.uuidString.lowercased()+"."+ext}
    static func safeObject(_ m:ChatMessage)throws->String {
        guard m.deleted_at==nil,let reference=m.media_url,reference.hasPrefix("chat-media-private:") else{throw CommsError.forbidden}
        let p=String(reference.dropFirst("chat-media-private:".count)),parts=p.components(separatedBy:"/")
        guard parts.count==3, UUID(uuidString:parts[0])==m.conversation_id, UUID(uuidString:parts[1])==m.sender_id else{throw CommsError.invalidReceipt}
        let name=parts[2].components(separatedBy:".")
        guard name.count==2, UUID(uuidString:name[0]) != nil, Set(formats.values).union(["jpeg","mpeg"]).contains(name[1]) else{throw CommsError.invalidReceipt}
        return p
    }
}
public protocol ChatAttachmentTransport: ChatService {
    func upload(_ file:NativeChatFile, bytes:Data) async throws
    func sendUploaded(_ file:NativeChatFile) async throws -> ChatMessage
    func receipt(_ file:NativeChatFile) async throws -> ChatMessage?
    func playbackURL(_ message:ChatMessage) async throws -> URL
    func deleteMine(_ message:ChatMessage) async throws
}
extension SupabaseChatService:ChatAttachmentTransport {
    public func upload(_ file:NativeChatFile,bytes:Data) async throws {
        guard !bytes.isEmpty,bytes.count <= (file.kind=="video" ? 50:10)*1024*1024,try await acceptedTerms() else{throw CommsError.invalidDraft}
        let p="storage/v1/object/chat-media-private/"+file.path(userID), url=base.appendingPathComponent(p)
        var request=URLRequest(url:url,cachePolicy:.reloadIgnoringLocalCacheData,timeoutInterval:45)
        request.httpMethod="POST";request.setValue("Bearer "+(try await token()),forHTTPHeaderField:"Authorization")
        request.setValue(key,forHTTPHeaderField:"apikey");request.setValue(file.mime,forHTTPHeaderField:"Content-Type")
        request.setValue("false",forHTTPHeaderField:"x-upsert")
        do {
            let (_,res)=try await session.upload(for:request,from:bytes)
            guard let status=(res as? HTTPURLResponse)?.statusCode,(200..<300).contains(status) else{throw CommsError.unavailable}
        } catch {
            try Task.checkCancellation()
            // No blind overwrite: same randomly named object, authenticated read and exact size/type.
            var probe=URLRequest(url:base.appendingPathComponent("storage/v1/object/authenticated/chat-media-private/"+file.path(userID)),cachePolicy:.reloadIgnoringLocalCacheData,timeoutInterval:6)
            probe.httpMethod="HEAD";probe.setValue("Bearer "+(try await token()),forHTTPHeaderField:"Authorization");probe.setValue(key,forHTTPHeaderField:"apikey")
            let (_,r)=try await session.data(for:probe)
            guard let h=r as? HTTPURLResponse,h.statusCode==200,h.mimeType==file.mime,h.expectedContentLength==Int64(bytes.count) else{throw CommsError.unavailable}
        }
        _ = try await token() // No receipt for a completed upload after logout.
    }
    public func sendUploaded(_ f:NativeChatFile) async throws -> ChatMessage {
        let ref="chat-media-private:"+f.path(userID)
        var b:[String:Any]=["p_content":f.kind=="image" ? "📷 Imagem" : (f.kind=="audio" ? "🎤 Áudio":"🎬 Vídeo"),"p_conversation_id":f.thread.uuidString,"p_message_type":f.kind,"p_media_url":ref]
        if f.kind=="audio"{b["p_request_id"]=f.id.uuidString}
        let row=try JSONDecoder().decode(ChatMessage.self,from:await data("rest/v1/rpc/send_message","POST",body:b))
        guard row.conversation_id==f.thread,row.sender_id==userID,row.message_type==f.kind,row.media_url==ref,f.kind != "audio" || row.request_id==f.id else{throw CommsError.invalidReceipt};return row
    }
    public func receipt(_ f:NativeChatFile) async throws -> ChatMessage? {
        let ref="chat-media-private:"+f.path(userID)
        let q=[URLQueryItem(name:"conversation_id",value:"eq."+f.thread.uuidString),.init(name:"sender_id",value:"eq."+userID.uuidString),.init(name:"media_url",value:"eq."+ref),.init(name:"limit",value:"2")]
        let rows=try JSONDecoder().decode([ChatMessage].self,from:await data("rest/v1/messages","GET",q))
        guard rows.count<=1 else{throw CommsError.invalidReceipt}
        return rows.first
    }
    public func playbackURL(_ message:ChatMessage) async throws ->URL {
        struct Response:Decodable{let signedURL:String}
        let p=try NativeChatFile.safeObject(message)
        let signed=try JSONDecoder().decode(Response.self,from:await data("storage/v1/object/sign/chat-media-private/"+p,"POST",body:["expiresIn":600])).signedURL
        guard let c=URLComponents(string:signed), c.scheme==nil,c.host==nil,c.user==nil,c.fragment==nil,
            c.path=="/object/sign/chat-media-private/"+p, c.queryItems?.contains(where:{$0.name=="token" && !($0.value ?? "").isEmpty})==true,
            let url=URL(string:base.absoluteString.trimmingCharacters(in:CharacterSet(charactersIn:"/"))+"/storage/v1"+signed) else{throw CommsError.invalidReceipt}
        return url
    }
    public func deleteMine(_ message:ChatMessage) async throws {
        guard message.sender_id==userID,message.deleted_at==nil,message.message_type != "system" else{throw CommsError.forbidden}
        _=try await data("rest/v1/rpc/soft_delete_message","POST",body:["p_message_id":message.id.uuidString])
    }
}

public enum ChatAudioDisposition:String,Decodable,Sendable {case discarded,sent}
public protocol ChatPendingAudioDisposal:ChatAttachmentTransport {
    func discardPendingAudio(_ file:NativeChatFile) async throws -> ChatAudioDisposition
}
extension SupabaseChatService:ChatPendingAudioDisposal {
    public func discardPendingAudio(_ f:NativeChatFile) async throws -> ChatAudioDisposition {
        guard f.kind=="audio",["m4a","ogg","webm"].contains(f.ext) else{throw CommsError.invalidDraft}
        let payload=try await data("rest/v1/rpc/discard_pending_chat_audio","POST",body:[
            "p_conversation_id":f.thread.uuidString,"p_request_id":f.id.uuidString,"p_extension":f.ext
        ])
        guard let receipt=try? JSONDecoder().decode(ChatAudioDisposition.self,from:payload) else{throw CommsError.invalidReceipt}
        return receipt
    }
}
