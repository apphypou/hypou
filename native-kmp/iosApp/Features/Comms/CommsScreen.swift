#if os(iOS)
import SwiftUI
import HypouComms
import HypouShared

/// SwiftUI renders; KMP owns inbox/thread cursors, retry IDs, receipts and stale-response rejection.
@MainActor public struct CommsScreen: View {
    @StateObject private var state: KmpCommsState
    @StateObject private var calls:IOSCallScreenModel
    private var incoming:UUID?
    @Environment(\.scenePhase) private var phase
    @State private var play: ChatPlayItem?
    @State private var deletion: ChatMessage?
    @State private var reportTarget:ChatReportTarget?
    @State private var showingHelp=false
    @State private var confirmingBlock=false
    private let onPeerBlocked:(UUID)->Void
    private let fixture: Bool
    private let deepLink: UUID?
    public init() { _calls=StateObject(wrappedValue:IOSCallScreenModel(nil));incoming=nil; _state = StateObject(wrappedValue: KmpCommsState(FixtureChatService())); fixture=true; deepLink=nil; onPeerBlocked={_ in} }
    public init(service: any ChatService, conversation: UUID? = nil, onPeerBlocked:@escaping(UUID)->Void = {_ in},calls:CommsCallConfiguration?=nil,incomingCall:UUID?=nil) {
        let allowed=calls?.account==service.userID ? calls:nil
        _calls=StateObject(wrappedValue:IOSCallScreenModel(allowed));incoming=incomingCall
        self.onPeerBlocked=onPeerBlocked
        _state = StateObject(wrappedValue:KmpCommsState(service)); fixture=false; deepLink=conversation
    }
    public var body: some View {
        VStack {
            if fixture { Text("Demonstração local").font(.caption) }
            if state.view.thread == nil {
                List {
                    if state.service is any ChatAdministrationTransport {
                        Button(state.engine.archived ? "Voltar para conversas" : "Ver arquivadas") {state.toggleArchive();Task{await state.load(older:false)}}
                    }
                    ForEach(state.view.threads, id: \.id) { r in
                        Button { state.open(r.id) } label: {
                            HStack { Text(r.name); Spacer(); if r.unread > 0 { Text("\(r.unread) não lidas").font(.caption) } }
                        }.contextMenu{if state.service is any ChatAdministrationTransport {
                            Button(state.engine.archived ? "Desarquivar" : "Arquivar"){Task{await state.toggleRow(r.id)}}
                        }}
                    }
                    if state.view.mayLoadThreads { Button("Mais conversas") { Task { await state.load(older:true) } } }
                    Button("Ajuda e contato"){showingHelp=true}
                }
            } else {
                if calls.available, state.view.terms?.boolValue==true, let thread=state.view.thread.flatMap(UUID.init(uuidString:)) {
                    HStack {
                        Button {Task{await calls.begin(thread:thread,video:false)}} label:{Label("Ligar",systemImage:"phone")}
                        Button {Task{await calls.begin(thread:thread,video:true)}} label:{Label("Vídeo",systemImage:"video")}
                    }.disabled(calls.showing)
                }
                HStack { Button("Voltar") { state.back() }; Spacer(); Text("Conversa").font(.headline); Spacer()
                    if state.service is any ChatAdministrationTransport {Menu("Opções"){
                        Button("Denunciar usuário"){if let id=state.view.thread.flatMap(UUID.init(uuidString:)){reportTarget=ChatReportTarget(id:id)}}
                        Button("Bloquear usuário",role:.destructive){confirmingBlock=true}
                    }}
                }.padding(.horizontal)
                List {
                    if state.view.mayLoadMessages { Button("Mensagens anteriores") { Task { await state.load(older:true) } } }
                    ForEach(state.view.messages,id:\.id) { m in
                        VStack(alignment:.leading) { Text(m.sender.caseInsensitiveCompare(state.service.userID.uuidString) == .orderedSame ? "Você" : "Mensagem").font(.caption);Text(m.caption()).textSelection(.enabled)
                            if m.readAt != nil && m.sender.caseInsensitiveCompare(state.service.userID.uuidString) == .orderedSame {Text("Lida").font(.caption2)}
                            if let file=m.mediaRef, let row=state.loaded[m.id],let io=state.service as? any ChatAttachmentTransport, ChatMediaRules().ownedObject(ref:file,thread:m.thread,sender:m.sender) != nil && !m.deleted {
                                Button("Abrir mídia"){
                                    guard let ticket=state.presentation.ticket(for:row.conversation_id) else{return}
                                    Task{do{let u=try await io.playbackURL(row);if state.presentation.allows(ticket),!state.redacted.contains(m.id),state.loaded[m.id] != nil {play=ChatPlayItem(messageID:m.id,url:u,kind:m.kind)}}
                                        catch{if state.presentation.allows(ticket){state.notice="Não foi possível abrir a mídia."}}}
                                }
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
                    ChatMediaControls(thread:thread,service:svc,presentation:state.presentation,accepted:state.view.terms?.boolValue==true,changed:{await state.load(older:false)}).id(thread.uuidString+state.protectedViewID.uuidString)
                }
                CommsChatComposer(draft:$state.draft,accepted:state.view.terms?.boolValue==true,pending:state.view.pending != nil,
                                  sending:state.sending,send:{Task{await state.send()}})
            }
            if !state.notice.isEmpty {
                Button(state.notice+" Atualizar.") { Task { await state.load(older:false) } }.font(.footnote)
            }
        }
        .sheet(isPresented:$calls.showing,onDismiss:{calls.detach()}) {
            VStack {
                if let video=calls.videoView{video.frame(minHeight:140,maxHeight:260)}
                CallPanel(state:calls.panel,accept:{Task{await calls.accept()}},decline:{Task{await calls.decline()}},
                          end:{Task{await calls.end()}},verify:{Task{await calls.refresh()}},close:{calls.detach()},
                          toggleMic:{Task{await calls.toggle(false)}},toggleCamera:{Task{await calls.toggle(true)}})
            }.interactiveDismissDisabled(!calls.panel.allowClose)
        }
        .task(id:incoming){if let incoming{await calls.incoming(id:incoming)}}
        .onAppear{state.presentation.setVisible(phase == .active)}
        .onDisappear{state.cancelExternal();state.presentation.setVisible(false);play=nil;deletion=nil;calls.detach()}
        .onChange(of:phase){newPhase in
            if newPhase == .background {
                state.cancelExternal();state.presentation.setVisible(false);play=nil;deletion=nil;calls.background()
            } else if newPhase == .active {state.presentation.setVisible(true)}
            if newPhase == .active && calls.showing {Task{await calls.refresh()}}
        }
        .task(id: deepLink) { if let deepLink { await state.external(deepLink) } }
        .task(id: (state.view.thread ?? "#") + (phase == .active ? "active" : "off")) {
            guard phase == .active else { return }
            state.resume(); await state.load(older:false)
            guard !Task.isCancelled else{return}
            let route=state.view.thread
            let changes:AsyncStream<Void>
            if let id=route.flatMap(UUID.init(uuidString:)){changes=state.service.changes(in:id)}
            else if route==nil,let io=state.service as? any ChatInboxInvalidations {changes=io.inboxChanges()}
            else{return}
            for await _ in changes {
                guard !Task.isCancelled,state.view.thread==route else{return}
                await state.load(older:false)
            }
        }
        .sheet(isPresented:$showingHelp){HypouSupportPanel()}
        .sheet(item:$reportTarget) { target in
            ChatReportForm(canCheck:state.service is any ChatReportReconciliation,
                           send:{reason,detail in try await state.report(target.id,reason,detail:detail)},
                           check:{reason,detail in try await state.checkReport(target.id,reason,detail:detail)})
        }
        .alert("Bloquear este usuário?",isPresented:$confirmingBlock) {
            Button("Cancelar",role:.cancel){};Button("Bloquear",role:.destructive){Task{await state.block(onPeerBlocked)}}
        } message:{Text("Você não verá mais os itens desta pessoa e ela não poderá interagir com os seus.")}
        .onChange(of:state.view.thread){_ in play=nil;deletion=nil;reportTarget=nil;confirmingBlock=false}
        .onChange(of:state.redacted){ids in
            if let item=play,ids.contains(item.messageID){play=nil}
            if let row=deletion,ids.contains(row.id.uuidString.lowercased()){deletion=nil}
        }
        .onChange(of:state.protectedViewID){_ in play=nil;deletion=nil;reportTarget=nil;confirmingBlock=false;calls.detach()}
        .sheet(item:$play) { item in ChatPlayback(url:item.url,kind:item.kind) }
        .confirmationDialog("Excluir sua mensagem?",isPresented:Binding(get:{deletion != nil},set:{if !$0{deletion=nil}}),presenting:deletion){row in
            Button("Excluir mensagem",role:.destructive){Task{do{try await (state.service as? any ChatAttachmentTransport)?.deleteMine(row);await state.load(older:false)}catch{state.notice="Não foi possível confirmar a exclusão."}}}
            Button("Cancelar",role:.cancel){}
        }
        .accessibilityIdentifier("comms-screen")
    }
}
private struct ChatReportTarget:Identifiable{let id:UUID}
private struct ChatPlayItem:Identifiable {let id=UUID();let messageID:String;let url:URL;let kind:String}
@MainActor private final class KmpCommsState: ObservableObject {
    let presentation=IOSChatPresentation()
    private let ingress:IOSChatIngress?
    func cancelExternal(){ingress?.cancelPending()}
    func external(_ id:UUID) async {
        guard let ingress else{notice="Não foi possível abrir essa conversa.";return}
        switch await ingress.resolve(.conversation(id)) {
        case .destination(.conversation(let verified)):open(verified.uuidString)
        case .unavailable:notice="Não foi possível confirmar o acesso à conversa."
        default:break
        }
    }
    let engine: CommsSession
    let service: any ChatService
    @Published var view: ChatSnapshot
    @Published private(set) var redacted=Set<String>()
    @Published private(set) var protectedViewID=UUID()
    @Published var draft=""
    @Published var notice=""
    @Published private var sendingThreads=Set<String>()
    var sending:Bool { view.thread.map {sendingThreads.contains($0)} ?? false }
    @Published var accepting=false
    private var pendingText=[String:String]()
    private(set) var loaded=[String:ChatMessage]()
    init(_ service:any ChatService) {
        self.service=service
        ingress=(service as? any IOSChatIngressAuthority).map{IOSChatIngress(authority:$0)}
        let e=CommsSession(account:service.userID.uuidString.lowercased());engine=e;view=e.snapshot()
    }
    func sync() {
        view=engine.snapshot()
        let next=Set(view.messages.filter{$0.deleted}.map{$0.id})
        if redacted != next{redacted=next}
    }
    func open(_ id:String) { cancelExternal();if let old=view.thread {pendingText[old]=draft};if engine.open(id:id) {presentation.open(UUID(uuidString:id));loaded=[:];sync();draft=view.pending?.content ?? pendingText[view.thread ?? ""] ?? "";notice=""} }
    func back() {cancelExternal();presentation.open(nil);if let old=view.thread {pendingText[old]=draft};engine.back();loaded=[:];sync();draft="";notice=""}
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
                let rows = try await service.messages(in:id,before:cursor(req.cursor))
                let pendingBeforeMerge=engine.snapshot().pending?.request
                guard !Task.isCancelled,engine.messageResult(r:req,page:rows.map(model)) else{return}
                let visible=Set(engine.snapshot().messages.filter{!$0.deleted}.map{$0.id})
                loaded=loaded.filter{visible.contains($0.key)}
                for row in rows {let key=row.id.uuidString.lowercased();if visible.contains(key){loaded[key]=row}}
                sync()
                if let reqID=pendingBeforeMerge,IOSChatPresentation.resolvesComposer(request:reqID,pendingBeforeMerge:pendingBeforeMerge,pendingAfterMerge:view.pending?.request){draft="";pendingText[thread]=nil}
                if !older {try? await service.markRead(id)}
            } else {
                let archive=engine.archived
                let pages=older ? 1:max(1,(view.threads.count+29)/30)
                var next=cursor(req.cursor), all=[CommsThread](), tail=0
                for _ in 0..<pages {
                    guard !Task.isCancelled, view.thread==nil,engine.archived==archive else{return}
                    let rows:[ChatSummary]
                    if let admin=service as? any ChatAdministrationTransport {rows=try await admin.conversations(before:next,archived:archive)}
                    else{rows=try await service.conversations(before:next)}
                    guard rows.count<=30 else{throw CommsError.invalidReceipt}
                    tail=rows.count;all += rows.map{.init(id:$0.id.uuidString.lowercased(),name:$0.name,lastStamp:$0.last_message_at,unread:Int32(clamping:$0.unread_count))}
                    guard tail==30,let last=rows.last?.cursor else{break}
                    guard last != next else{throw CommsError.invalidReceipt};next=last
                }
                guard !Task.isCancelled else{return}
                let applied=older ? engine.inboxResult(r:req,page:all):engine.inboxWindow(r:req,page:all,lastPageSize:Int32(tail))
                guard applied else{return}
            }
            sync();notice=""
        } catch {
            guard !Task.isCancelled else {engine.fail(r:req);return}
            if let e=error as? CommsError,(e == .unauthenticated || e == .forbidden){
                guard engine.denyRead(r:req) else{return}
                presentation.open(thread.flatMap(UUID.init(uuidString:)));loaded.removeAll();pendingText.removeAll();draft=""
                protectedViewID=UUID();sync();notice="Acesso à conversa indisponível."
            }else{
                engine.fail(r:req);sync();if view.thread==thread {notice="Não foi possível atualizar."}
            }
        }
    }
    func toggleArchive(){if engine.showArchive(value:!engine.archived){sync()}}
    func toggleRow(_ row:String) async{
        guard let id=UUID(uuidString:row),let io=service as? any ChatAdministrationTransport else{return}
        do{try await io.archive(id,archived:!engine.archived);await load(older:false)}
        catch{notice="Não foi possível confirmar a alteração no arquivo."}
    }
    func report(_ id:UUID,_ reason:String,detail:String) async throws{
        guard let ticket=presentation.ticket(for:id),let io=service as? any ChatAdministrationTransport,
              ChatSafetyRules().validReason(reason:reason) else{throw CommsError.forbidden}
        try await io.report(id,reason:reason,description:detail)
        guard presentation.allows(ticket) else{throw CancellationError()}
        notice="Denúncia enviada para análise."
    }
    func checkReport(_ id:UUID,_ reason:String,detail:String) async throws->ChatReportReceipt{
        guard let ticket=presentation.ticket(for:id),let io=service as? any ChatReportReconciliation else{throw CommsError.forbidden}
        let receipt=try await io.checkReport(id,reason:reason,description:detail)
        guard presentation.allows(ticket) else{throw CancellationError()}
        if receipt == .matching {notice="Denúncia enviada para análise."}
        return receipt
    }
    func block(_ notify:(UUID)->Void) async{
        guard let id=view.thread.flatMap(UUID.init(uuidString:)),let io=service as? any ChatAdministrationTransport else{return}
        do{let peer=try await io.block(id);notify(peer);if view.thread==id.uuidString.lowercased(){back()};await load(older:false);notice="Usuário bloqueado."}
        catch{notice="Não foi possível confirmar o bloqueio."}
    }
    func accept() async {
        guard !accepting else{return};accepting=true;defer{accepting=false}
        do {try await service.acceptTerms();await load(older:false)}catch{notice="Não foi possível confirmar o aceite."}
    }
    func send() async {
        guard !sending else{return}
        guard let p=engine.retry() ?? engine.prepareSend(text:draft,requestID:UUID().uuidString),let id=UUID(uuidString:p.thread),let req=UUID(uuidString:p.request) else{notice="Digite de 1 a 4.000 caracteres.";return}
        sendingThreads.insert(p.thread);sync();defer{sendingThreads.remove(p.thread)}
        do {
            let sent=try await service.send(ChatDraft(conversation:id,text:p.content,requestID:req))
            let before=view.thread==p.thread ? engine.snapshot().pending?.request:nil
            let accepted=engine.confirm(p:p,m:model(sent))
            sync()
            if accepted && view.thread != p.thread {pendingText[p.thread]=nil}
            if accepted && view.thread==p.thread && IOSChatPresentation.resolvesComposer(request:p.request,pendingBeforeMerge:before,pendingAfterMerge:view.pending?.request){draft="";pendingText[p.thread]=nil;notice=""}
            else if view.thread==p.thread && view.pending?.request==p.request {notice="Envio não confirmado."}
        }catch{if view.thread==p.thread && view.pending?.request==p.request {notice="Envio não confirmado."}}
    }
}
@MainActor private struct ChatReportForm:View {
    @Environment(\.dismiss) var dismiss
    @State private var reason="Golpe"
    @State private var detail=""
    @State private var progress=ChatReportProgress()
    let canCheck:Bool
    let send:(String,String)async throws->Void
    let check:(String,String)async throws->ChatReportReceipt
    init(canCheck:Bool,send:@escaping(String,String)async throws->Void,check:@escaping(String,String)async throws->ChatReportReceipt){
        self.canCheck=canCheck;self.send=send;self.check=check
    }
    private var busy:Bool{progress.stage == .writing || progress.stage == .checking}
    private func update(_ verify:Bool) async {
        if verify{guard canCheck,progress.beginCheck() else{return}}else{guard progress.beginWrite() else{return}}
        do{
            if verify{let receipt=try await check(reason,detail);progress.resolve(receipt)}
            else{try await send(reason,detail);progress.resolve(.matching)}
            if progress.stage == .accepted{dismiss()}
        }catch ChatReportIssue.differentPending{progress.resolve(.different)}
        catch CommsError.forbidden{progress.deny()}
        catch CommsError.unauthenticated{progress.deny()}
        catch{progress.unknown()}
    }
    var body:some View {
        Form {
            Section("Denunciar usuário"){
                Picker("Motivo",selection:$reason){ForEach(ChatSafetyRules().reasons,id:\.self){r in Text(r).tag(r)}}.disabled(progress.stage != .editing)
                TextField("Detalhes (opcional)",text:$detail).disabled(progress.stage != .editing)
                if !progress.feedback.isEmpty{Text(progress.feedback)}
                if progress.stage == .editing {
                    Button("Enviar denúncia"){Task{await update(false)}}
                } else if canCheck && (progress.stage == .uncertain || progress.stage == .missing) {
                    Button("Verificar envio"){Task{await update(true)}}
                }
                Button("Fechar",role:.cancel){dismiss()}.disabled(busy)
            }
        }.interactiveDismissDisabled(busy)
    }
}

#endif
