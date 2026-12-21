#if os(iOS)
import SwiftUI
import UniformTypeIdentifiers
import ImageIO
import AVKit
import HypouShared
import HypouComms

private struct PickedMedia:Sendable {let bytes:Data;let mime:String}
private enum NativeMediaPicker {
    static func read(_ url:URL) async throws ->PickedMedia {
        let scoped=url.startAccessingSecurityScopedResource()
        defer{if scoped{url.stopAccessingSecurityScopedResource()}}
        let values=try url.resourceValues(forKeys:[.fileSizeKey,.contentTypeKey,.isRegularFileKey])
        guard values.isRegularFile==true,let size=values.fileSize,let type=values.contentType,size>0 else{throw CommsError.invalidDraft}
        let cap=(type.conforms(to:.movie) ? 50:(type.conforms(to:.image) ? 15:10))*1024*1024
        guard size<=cap else{throw CommsError.invalidDraft}
        // Limit actual bytes too: a provider may return an inaccurate size.
        let reader=try FileHandle(forReadingFrom:url);defer{try? reader.close()}
        var raw=Data()
        while let chunk=try reader.read(upToCount:min(65536,cap+1-raw.count)),!chunk.isEmpty{
            raw.append(chunk);guard raw.count<=cap else{throw CommsError.invalidDraft}
        }
        guard !raw.isEmpty else{throw CommsError.invalidDraft}
        if type.conforms(to:.image) {
            guard let src=CGImageSourceCreateWithData(raw as CFData,nil),
                let image=CGImageSourceCreateThumbnailAtIndex(src,0,[kCGImageSourceCreateThumbnailFromImageAlways:true,kCGImageSourceCreateThumbnailWithTransform:true,kCGImageSourceThumbnailMaxPixelSize:1600] as CFDictionary)
            else{throw CommsError.invalidDraft}
            let out=NSMutableData()
            guard let writer=CGImageDestinationCreateWithData(out,UTType.jpeg.identifier as CFString,1,nil) else{throw CommsError.invalidDraft}
            CGImageDestinationAddImage(writer,image,[kCGImageDestinationLossyCompressionQuality:0.82] as CFDictionary)
            guard CGImageDestinationFinalize(writer),out.length<=10*1024*1024 else{throw CommsError.invalidDraft}
            return .init(bytes:out as Data,mime:"image/jpeg")
        }
        let asset=AVURLAsset(url:url)
        let video=type.conforms(to:.movie);let tracks=try await asset.load(.tracks)
        guard tracks.contains(where:{$0.mediaType==(video ? .video:.audio)}),let mime=type.preferredMIMEType else{throw CommsError.invalidDraft}
        return .init(bytes:raw,mime:mime)
    }
}
@MainActor struct ChatMediaControls:View {
    let thread:UUID, service:any ChatAttachmentTransport, accepted:Bool, changed:()async->Void
    @State private var showing=false, working=false
    @State private var bytes:Data?,attempt:ChatMediaAttempt?
    @State private var note=""
    var body:some View {
        VStack {
            HStack {
                if attempt==nil {
                    Button("Anexar mídia") {showing=true}
                }else if let a=attempt {
                    Text(a.file.kind=="image" ? "Foto selecionada" : (a.file.kind=="audio" ? "Áudio selecionado":"Vídeo selecionado")).font(.caption)
                    Button(a.stage == .awaitingReceipt ? "Verificar envio":"Enviar anexo") {Task{await submit(a)}}
                    if a.stage == .selected {Button("Remover"){attempt=nil;bytes=nil;note=""}}
                }
            }.disabled(!accepted || working)
            if !note.isEmpty {Text(note).font(.caption)}
        }
        .fileImporter(isPresented:$showing,allowedContentTypes:[.image,.movie,.audio]) { result in
            guard case .success(let url)=result else{return}
            Task {
                working=true;defer{working=false}
                do {let pick=try await NativeMediaPicker.read(url)
                    guard let f=ChatMediaRules().select(thread:thread.uuidString,user:service.userID.uuidString,id:UUID().uuidString,mimeType:pick.mime,size:Int64(pick.bytes.count)) else{throw CommsError.invalidDraft}
                    bytes=pick.bytes;attempt=ChatMediaAttempt(file:f);note="Nada foi enviado."
                }catch{note="Não foi possível preparar esse arquivo."}
            }
        }
    }
    func submit(_ a:ChatMediaAttempt) async{
        guard !working,accepted,let bytes,let id=UUID(uuidString:a.file.id) else{return}
        working=true;defer{working=false}
        do {
            let f=try NativeChatFile(thread:thread,id:id,mime:a.file.mime)
            if a.startUpload(){do{try await service.upload(f,bytes:bytes);a.uploadConfirmed()}catch{a.uploadFailed();throw error}}
            let row:ChatMessage
            if a.stage == .awaitingReceipt,let found=try await service.receipt(f){row=found}
            else if a.beginWrite(){row=try await service.sendUploaded(f)}
            else{note="Envio ainda sem confirmação. Verifique novamente; não será reenviado.";return}
            let m=CommsMessage(id:row.id.uuidString.lowercased(),thread:row.conversation_id.uuidString.lowercased(),sender:row.sender_id.uuidString.lowercased(),stamp:row.created_at,text:row.content,kind:row.message_type,deleted:row.deleted_at != nil,request:row.request_id?.uuidString.lowercased(),mediaRef:row.media_url,readAt:row.read_at)
            guard a.confirm(message:m) else{throw CommsError.invalidReceipt}
            self.bytes=nil;attempt=nil;note="Anexo enviado.";await changed()
        }catch{note="Não foi possível confirmar o anexo. Tente verificar o envio."}
    }
}

@MainActor struct ChatPlayback: View {
    let url:URL,kind:String
    @State private var player:AVPlayer?
    var body:some View {
        Group {
            if kind=="image"{AsyncImage(url:url){phase in switch phase{case .success(let image):image.resizable().scaledToFit();case .failure:Text("Não foi possível abrir a foto.");default:ProgressView()}}}
            else{VideoPlayer(player:player)}
        }.onAppear{if kind != "image"{player=AVPlayer(url:url)}}.onDisappear{player?.pause();player=nil}
    }
}
#endif
