#if os(iOS)
import SwiftUI
import HypouComms
import HypouShared

/// SwiftUI renders; KMP owns inbox/thread cursors, retry IDs, receipts and stale-response rejection.
@MainActor public struct CommsScreen: View {
    @StateObject private var state: KmpCommsState
    @Environment(\.scenePhase) private var phase
    @State private var play: ChatPlayItem?
    @State private var deletion: ChatMessage?
    private let fixture: Bool
    private let deepLink: UUID?
    public init() { _state = StateObject(wrappedValue: KmpCommsState(FixtureChatService())); fixture=true; deepLink=nil }
    public init(service: any ChatService, conversation: UUID? = nil) {
        _state = StateObject(wrappedValue:KmpCommsState(service)); fixture=false; deepLink=conversation
    }
    public var body: some View {
        VStack {
            if fixture { Text("Demonstração local").font(.caption) }
            if state.view.thread == nil {
                List {
                    ForEach(state.view.threads, id: \.id) { r in
                        Button { state.open(r.id) } label: {
                            HStack { Text(r.name); Spacer(); if r.unread > 0 { Text("\(r.unread) não lidas").font(.caption) } }
                        }
                    }
                    if state.view.mayLoadThreads { Button("Mais conversas") { Task { await state.load(older:true) } } }
                    Link("Falar com o suporte", destination:URL(string:"mailto:hypouapp@gmail.com")!)
                }
            } else {
                HStack { Button("Voltar") { state.back() }; Spacer(); Text("Conversa").font(.headline); Spacer() }.padding(.horizontal)
                List {
                    if state.view.mayLoadMessages { Button("Mensagens anteriores") { Task { await state.load(older:true) } } }
                    ForEach(state.view.messages,id:\.id) { m in
                        VStack(alignment:.leading) { Text(m.sender.caseInsensitiveCompare(state.service.userID.uuidString) == .orderedSame ? "Você" : "Mensagem").font(.caption);Text(m.caption()).textSelection(.enabled)
                            if m.readAt != nil && m.sender.caseInsensitiveCompare(state.service.userID.uuidString) == .orderedSame {Text("Lida").font(.caption2)}
                            if let file=m.mediaRef, let row=state.loaded[m.id],let io=state.service as? any ChatAttachmentTransport, ChatMediaRules().ownedObject(ref:file,thread:m.thread,sender:m.sender) != nil && !m.deleted {
                                Button("Abrir mídia"){Task{do{let u=try await io.playbackURL(row);if state.view.thread==m.thread{play=ChatPlayItem(url:u,kind:m.kind)}}catch{state.notice="Não foi possível abrir a mídia."}}}
                            }
                            if ChatMediaRules().canDelete(message:m,account:state.service.userID.uuidString),let row=state.loaded[m.id],state.service is any ChatAttachmentTransport {
                                Button("Excluir",role:.destructive){deletion=row}.font(.caption)
                            }
                        }
                    }
                    if state.view.terms?.boolValue == false {
                        Section("Termos de uso do chat") {
                            Text(ChatTermsCopy.shared.text)
                            Button("Li e aceito os termos do chat") { Task { await state.accept() } }.disabled(state.accepting)
                        }
                    }
                }
                if let svc=state.service as? any ChatAttachmentTransport,let thread=state.view.thread.flatMap(UUID.init(uuidString:)) {
                    ChatMediaControls(thread:thread,service:svc,accepted:state.view.terms?.boolValue==true,changed:{await state.load(older:false)}).id(thread)
                }
                HStack {
                    TextField("Sua mensagem",text:$state.draft).textFieldStyle(.roundedBorder)
                        .disabled(state.view.terms?.boolValue != true || state.view.pending != nil)
                    Button(state.view.pending == nil ? "Enviar" : "Tentar novamente") { Task { await state.send() } }
                        .disabled(state.view.terms?.boolValue != true || state.sending || (state.view.pending == nil && state.draft.isEmpty))
                }.padding()
            }
            if !state.notice.isEmpty {
                Button(state.notice+" Atualizar.") { Task { await state.load(older:false) } }.font(.footnote)
            }
        }
        .task(id: deepLink) { if let deepLink { state.open(deepLink.uuidString) } }
        .task(id: (state.view.thread ?? "#") + (phase == .active ? "active" : "off")) {
            guard phase == .active else { return }
            state.resume(); await state.load(older:false)
            if !Task.isCancelled, let id=state.view.thread.flatMap(UUID.init(uuidString:)) {
                for await _ in state.service.changes(in:id) {
                    guard !Task.isCancelled else { return }; await state.load(older:false)
                }
            }
        }
        .sheet(item:$play) { item in ChatPlayback(url:item.url,kind:item.kind) }
        .confirmationDialog("Excluir sua mensagem?",isPresented:Binding(get:{deletion != nil},set:{if !$0{deletion=nil}}),presenting:deletion){row in
            Button("Excluir mensagem",role:.destructive){Task{do{try await (state.service as? any ChatAttachmentTransport)?.deleteMine(row);await state.load(older:false)}catch{state.notice="Não foi possível confirmar a exclusão."}}}
            Button("Cancelar",role:.cancel){}
        }
        .accessibilityIdentifier("comms-screen")
    }
}
private struct ChatPlayItem:Identifiable {let id=UUID();let url:URL;let kind:String}
@MainActor private final class KmpCommsState: ObservableObject {
    let engine: CommsSession
    let service: any ChatService
    @Published var view: ChatSnapshot
    @Published var draft="", notice=""
    @Published var sending=false, accepting=false
    private var pendingText=[String:String]()
    private(set) var loaded=[String:ChatMessage]()
    init(_ service:any ChatService) {
        self.service=service
        let e=CommsSession(account:service.userID.uuidString.lowercased());engine=e;view=e.snapshot()
    }
    func sync() { view=engine.snapshot() }
    func open(_ id:String) { if let old=view.thread {pendingText[old]=draft};if engine.open(id:id) {loaded=[:];sync();draft=view.pending?.content ?? pendingText[view.thread ?? ""] ?? "";notice=""} }
    func back() {if let old=view.thread {pendingText[old]=draft};engine.back();loaded=[:];sync();draft="";notice=""}
    func resume(){engine.foreground();loaded=[:];sync()}
    func cursor(_ c:ChatPageKey?) -> ChatCursor? {
        guard let c,let id=UUID(uuidString:c.id) else{return nil};return .init(timestamp:c.stamp,id:id)
    }
    func model(_ m:ChatMessage)->CommsMessage {
        .init(id:m.id.uuidString.lowercased(),thread:m.conversation_id.uuidString.lowercased(),sender:m.sender_id.uuidString.lowercased(),
            stamp:m.created_at,text:m.content,kind:m.message_type,deleted:m.deleted_at != nil,request:m.request_id?.uuidString.lowercased(),mediaRef:m.media_url,readAt:m.read_at)
    }
    func load(older:Bool) async {
        let thread=view.thread
        guard let req = thread == nil ? engine.inboxPage(older:older) : engine.messagePage(older:older) else {return}
        do {
            if let thread,let id=UUID(uuidString:thread) {
                if !older {let ok=try await service.acceptedTerms();guard !Task.isCancelled, view.thread==thread else{return};engine.setTerms(accepted:KotlinBoolean(value:ok))}
                let wasPending=view.pending
                let rows = try await service.messages(in:id,before:cursor(req.cursor))
                guard !Task.isCancelled,engine.messageResult(r:req,page:rows.map(model)) else{return}
                for row in rows { loaded[row.id.uuidString.lowercased()]=row }
                sync()
                if wasPending != nil && view.pending == nil {draft="";pendingText[thread]=nil}
                if !older {try? await service.markRead(id)}
            } else {
                let rows=try await service.conversations(before:cursor(req.cursor))
                guard !Task.isCancelled, engine.inboxResult(r:req,page:rows.map{.init(id:$0.id.uuidString.lowercased(),name:$0.name,lastStamp:$0.last_message_at,unread:Int32(clamping:$0.unread_count))}) else{return}
            }
            sync();notice=""
        } catch {
            engine.fail(r:req);sync();if !Task.isCancelled && view.thread==thread {notice="Não foi possível atualizar."}
        }
    }
    func accept() async {
        guard !accepting else{return};accepting=true;defer{accepting=false}
        do {try await service.acceptTerms();await load(older:false)}catch{notice="Não foi possível confirmar o aceite."}
    }
    func send() async {
        guard !sending else{return}
        guard let p=engine.retry() ?? engine.prepareSend(text:draft,requestID:UUID().uuidString),let id=UUID(uuidString:p.thread),let req=UUID(uuidString:p.request) else{notice="Digite de 1 a 4.000 caracteres.";return}
        sending=true;sync();defer{sending=false}
        do {
            let sent=try await service.send(ChatDraft(conversation:id,text:p.content,requestID:req))
            let accepted=engine.confirm(p:p,m:model(sent))
            sync()
            if accepted || (view.thread==p.thread && view.pending == nil) {pendingText[p.thread]=nil;if view.thread==p.thread{draft="";notice=""}}
            else if view.thread==p.thread {notice="Envio não confirmado."}
        }catch{if view.thread==p.thread {notice="Envio não confirmado."}}
    }
}
#endif
