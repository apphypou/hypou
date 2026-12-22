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
    let thread:UUID, service:any ChatAttachmentTransport, presentation:IOSChatPresentation, accepted:Bool, changed:()async->Void
    @Binding var draft:String
    var pending:Bool,sending:Bool,send:()->Void
    @State private var showing=false
    @State private var working=false
    @State private var bytes:Data?
    @State private var attempt:ChatMediaAttempt?
    @State private var note=""
    var body:some View {
        VStack(spacing:4) {
            HStack(spacing:8) {
                if let a=attempt {
                    Text(a.file.kind=="image" ? "Foto selecionada" : (a.file.kind=="audio" ? "Áudio selecionado":"Vídeo selecionado")).font(.caption)
                    if a.stage == .awaitingReceipt {
                        VStack {
                            Button("Verificar envio"){Task{await submit(a)}}
                            if a.file.kind=="audio",!a.discardRequested {Button("Tentar enviar áudio novamente"){Task{await submit(a,retryAudio:true)}}}
                            if a.offersAudioDiscard(),service is any ChatPendingAudioDisposal {
                                Button(a.discardRequested ? "Confirmar descarte":"Descartar áudio",role:.destructive){Task{await discard(a)}}
                            }
                        }
                    }else{Button("Enviar anexo"){Task{await submit(a)}}}
                    if a.stage == .selected {Button("Remover"){attempt=nil;bytes=nil;note=""}}
                }
            }.disabled(!accepted || working)
            if !note.isEmpty {Text(note).font(LegacyChatStyle.f(12)).foregroundStyle(.white.opacity(0.65))}
            CommsChatComposer(draft:$draft,accepted:accepted,pending:pending,sending:sending,send:send,
                              attach:attempt == nil ? {showing=true}:nil,
                              voice:attempt == nil ? AnyView(VoiceCaptureButton { content in
                guard let f=ChatMediaRules().select(thread:thread.uuidString,user:service.userID.uuidString,id:UUID().uuidString,mimeType:"audio/mp4",size:Int64(content.count)) else{note="Áudio inválido.";return}
                bytes=content;attempt=ChatMediaAttempt(file:f);note="Áudio gravado. Toque em enviar para compartilhar."
            }):nil)
        }.background(LegacyChatStyle.bg)
        .fileImporter(isPresented:$showing,allowedContentTypes:[.image,.movie,.audio]) { result in
            guard case .success(let url)=result,let ticket=presentation.ticket(for:thread) else{return}
            Task {
                working=true;defer{working=false}
                do {let pick=try await NativeMediaPicker.read(url); guard presentation.allows(ticket) else{return}
                    guard let f=ChatMediaRules().select(thread:thread.uuidString,user:service.userID.uuidString,id:UUID().uuidString,mimeType:pick.mime,size:Int64(pick.bytes.count)) else{throw CommsError.invalidDraft}
                    bytes=pick.bytes;attempt=ChatMediaAttempt(file:f);note="Nada foi enviado."
                }catch{note="Não foi possível preparar esse arquivo."}
            }
        }
    }
    private func discard(_ a:ChatMediaAttempt) async {
        guard attempt === a,!working,accepted,let ticket=presentation.ticket(for:thread),let id=UUID(uuidString:a.file.id),
              let io=service as? any ChatPendingAudioDisposal,a.beginDiscard() else{return}
        working=true;defer{working=false}
        do{
            let f=try NativeChatFile(thread:thread,id:id,mime:a.file.mime)
            let receipt=try await io.discardPendingAudio(f)
            guard presentation.allows(ticket),attempt === a else{return}
            bytes=nil;attempt=nil
            note=receipt == .sent ? "O áudio já tinha sido enviado.":"Áudio descartado."
            if receipt == .sent {await changed()}
        }catch{if presentation.allows(ticket){note="Descarte não confirmado. Verifique o envio ou confirme o descarte."}}
    }
    func submit(_ a:ChatMediaAttempt,retryAudio:Bool=false) async{
        guard attempt === a,!working,accepted,let ticket=presentation.ticket(for:thread),let bytes,let id=UUID(uuidString:a.file.id) else{return}
        working=true;defer{working=false}
        do {
            let f=try NativeChatFile(thread:thread,id:id,mime:a.file.mime)
            if a.startUpload(){do{try await service.upload(f,bytes:bytes);a.uploadConfirmed()}catch{a.uploadFailed();throw error}}
            // Finishing storage does not authorize publishing a message after navigation or suspension.
            guard presentation.allows(ticket) else {note="Anexo preparado. Toque em enviar para continuar.";return}
            let row:ChatMessage
            if a.stage == .awaitingReceipt,let found=try await service.receipt(f){row=found}
            else if presentation.allows(ticket),attempt === a,
                    (a.stage == .readyToSend ? a.beginWrite() : (retryAudio && a.beginExplicitAudioRetry())){row=try await service.sendUploaded(f)}
            else{note="Envio ainda sem confirmação. Verifique novamente; não será reenviado.";return}
            let m=CommsMessage(id:row.id.uuidString.lowercased(),thread:row.conversation_id.uuidString.lowercased(),sender:row.sender_id.uuidString.lowercased(),stamp:row.created_at,text:row.content,kind:row.message_type,deleted:row.deleted_at != nil,request:row.request_id?.uuidString.lowercased(),mediaRef:row.media_url,readAt:row.read_at)
            let current=presentation.allows(ticket) && attempt === a
            guard a.confirmVisibleReceipt(message:m,currentPresentation:current) else{
                if current{throw CommsError.invalidReceipt};return
            }
            self.bytes=nil;attempt=nil;note="Anexo enviado.";await changed()
        }catch{if presentation.allows(ticket),attempt === a{note="Não foi possível confirmar o anexo. Tente verificar o envio."}}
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

#if os(iOS)
@MainActor private final class VoiceCapture: NSObject, ObservableObject, AVAudioRecorderDelegate {
    @Published var active=false
    @Published var busy=false
    @Published var note=""
    private var recorder:AVAudioRecorder?, file:URL?, ownsSession=false
    private var generation=UUID()
    func start() async {
        guard !active && !busy else{return}
        guard Bundle.main.object(forInfoDictionaryKey:"NSMicrophoneUsageDescription") as? String != nil else{note="Microfone não configurado neste aplicativo.";return}
        let token=UUID();generation=token;busy=true;defer{if generation==token{busy=false}}
        let session=AVAudioSession.sharedInstance()
        let allowed:Bool
        switch session.recordPermission {
        case .granted:allowed=true
        case .undetermined:allowed=await withCheckedContinuation{continuation in session.requestRecordPermission{continuation.resume(returning:$0)}}
        default:allowed=false
        }
        guard generation==token else{return}
        guard allowed else{note="Permita o microfone em Ajustes para gravar.";return}
        do {
            let target=FileManager.default.temporaryDirectory.appendingPathComponent("hypou-voice-"+UUID().uuidString+".m4a")
            file=target
            try session.setCategory(.playAndRecord,mode:.default,options:[.defaultToSpeaker]);try session.setActive(true);ownsSession=true
            let r=try AVAudioRecorder(url:target,settings:[AVFormatIDKey:kAudioFormatMPEG4AAC,AVSampleRateKey:44_100,AVNumberOfChannelsKey:1,AVEncoderBitRateKey:64_000,AVEncoderAudioQualityKey:AVAudioQuality.medium.rawValue])
            r.delegate=self;recorder=r
            guard r.prepareToRecord(),r.record(forDuration:120) else{throw CommsError.unavailable}
            try FileManager.default.setAttributes([.protectionKey:FileProtectionType.complete],ofItemAtPath:target.path)
            active=true;note="Gravando. Toque em concluir ou cancelar."
        }catch{cancel();note="Não foi possível iniciar a gravação."}
    }
    func finish() ->Data? {
        guard active, let file else{return nil}
        recorder?.delegate=nil;recorder?.stop();defer{cancel()}
        guard let n=try? file.resourceValues(forKeys:[.fileSizeKey]).fileSize,n>0,n<=10*1024*1024,
              let data=try? Data(contentsOf:file),data.count>=12, String(decoding:data[4..<8],as:UTF8.self)=="ftyp" else{note="Áudio muito curto ou inválido.";return nil}
        note="";return data
    }
    func cancel() {
        generation=UUID();recorder?.delegate=nil;recorder?.stop();recorder=nil
        if let file{try? FileManager.default.removeItem(at:file)};file=nil
        if ownsSession{try? AVAudioSession.sharedInstance().setActive(false,options:.notifyOthersOnDeactivation);ownsSession=false};active=false;busy=false
    }
    nonisolated func audioRecorderDidFinishRecording(_ recorder:AVAudioRecorder,successfully flag:Bool) {
        Task{@MainActor in guard self.recorder===recorder else{return};self.cancel();self.note="Gravação interrompida ou limite atingido. Nenhum áudio enviado."}
    }
}
@MainActor private struct VoiceCaptureButton:View {
    @Environment(\.scenePhase) var phase
    @StateObject var microphone=VoiceCapture()
    let receive:(Data)->Void
    var body:some View {
        VoiceNoteControls(active:microphone.active,busy:microphone.busy,note:microphone.note,
            start:{Task{await microphone.start()}},finish:{if let data=microphone.finish(){receive(data)}},
            cancel:{microphone.cancel();microphone.note=""})
        .onDisappear{microphone.cancel()}
        .onChange(of:phase){state in if state == .background {microphone.cancel();microphone.note=""}}
        .onReceive(NotificationCenter.default.publisher(for:AVAudioSession.interruptionNotification)){_ in microphone.cancel();microphone.note=""}
    }
}
#endif
