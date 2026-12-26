#if canImport(SwiftUI)
import SwiftUI

@MainActor final class ChatScreenState: ObservableObject {
    let service: any ChatService
    @Published var inbox: [ChatSummary] = []
    @Published var canPage = false
    @Published var inboxBusy = false
    @Published var inboxError = false
    @Published var pending: [UUID: ChatDraft] = [:]
    @Published var drafts: [UUID:String] = [:]
    @Published var inFlight: Set<UUID> = []
    private var request = UUID()
    init(_ service: any ChatService) { self.service = service }
    func refresh(_ older: Bool = false) async {
        if older && (inboxBusy || !canPage) { return }
        let ticket = UUID(); request = ticket; inboxBusy = true; inboxError = false
        let cursor = older ? inbox.last?.cursor : nil
        defer { if request == ticket { inboxBusy = false } }
        do {
            let page = try await service.conversations(before: cursor)
            guard request == ticket, !Task.isCancelled else { return }
            var seen = Set<UUID>()
            inbox = ((older ? inbox : []) + page).filter { seen.insert($0.id).inserted }; canPage = page.count == 30
        } catch { if request == ticket && !Task.isCancelled { inboxError = true } }
    }
}

/// The feature owns its iOS 15 NavigationView. Recreate with .id(accountID) on account change.
@MainActor public struct CommsRootView: View {
    @StateObject private var state: ChatScreenState
    @State private var selected: UUID?
    private let deepLink: UUID?
    @Environment(\.scenePhase) private var phase
    public init() { _state = StateObject(wrappedValue: ChatScreenState(FixtureChatService())); deepLink = nil }
    public init(service: any ChatService, conversationID: UUID? = nil) {
        _state = StateObject(wrappedValue: ChatScreenState(service)); deepLink = conversationID
        _selected = State(initialValue: conversationID)
    }
    public var body: some View {
        NavigationView {
            List {
                if state.inboxBusy && state.inbox.isEmpty { ProgressView("Buscando conversas…") }
                if state.inboxError { Button("Não foi possível carregar. Tentar novamente") { Task { await state.refresh() } } }
                if !state.inboxBusy && !state.inboxError && state.inbox.isEmpty { Text("Suas conversas sobre trocas aparecem aqui.") }
                ForEach(state.inbox) { row in
                    Button { selected = row.id } label: {
                        VStack(alignment: .leading, spacing: 5) {
                            HStack { Text(row.name).font(.headline); Spacer()
                                if row.unread_count > 0 { Text("\(row.unread_count)").accessibilityLabel("\(row.unread_count) não lidas").font(.caption.bold()) }
                            }
                            Text(row.last_message?.displayText ?? "Comece uma conversa").font(.subheadline).foregroundColor(.secondary).lineLimit(2)
                        }.padding(.vertical, 3)
                    }.buttonStyle(.plain)
                }
                if state.canPage { Button("Mais conversas") { Task { await state.refresh(true) } }.disabled(state.inboxBusy) }
                Section { Link("Falar com o suporte", destination: URL(string:"mailto:hypouapp@gmail.com")!) }
            }
            .background(
                NavigationLink(isActive: Binding(get: { selected != nil }, set: { if !$0 { selected = nil } })) {
                    if let selected {
                        ConversationView(state: state, id: selected, name: state.inbox.first(where: { $0.id == selected })?.name ?? "Conversa").id(selected)
                    }
                } label: { EmptyView() }.hidden()
            )
            .navigationTitle("Conversas")
            .task { await state.refresh() }
            .refreshable { await state.refresh() }
            .onChange(of: selected) { id in if id == nil { Task { await state.refresh() } } }
            .onChange(of: deepLink) { id in if let id { selected = id } }
            .onChange(of: phase) { phase in if phase == .active { Task { await state.refresh() } } }
        }
        #if os(iOS)
        .navigationViewStyle(.stack)
        #endif
    }
}

@MainActor private struct ConversationView: View {
    @ObservedObject var state: ChatScreenState
    let id: UUID, name: String
    @Environment(\.scenePhase) var phase
    @State var timeline = MessageTimeline()
    @State var cursor: ChatCursor?
    @State var more = false
    @State var paging = false
    @State var didLoad = false
    @State var failed = false
    @State var agreed: Bool?
    @State var checked = false
    @State var savingTerms = false
    @State var status: String?
    private var text: Binding<String> { Binding(get: { state.drafts[id] ?? "" }, set: { state.drafts[id] = $0 }) }
    var body: some View {
        VStack {
            List {
                if more { Button("Mensagens anteriores") { Task { await load(older: true) } }.disabled(paging) }
                if failed { Button("Não foi possível carregar. Tentar novamente") { Task { await bootstrap() } } }
                if !didLoad && !failed { ProgressView("Carregando conversa…") }
                if didLoad && timeline.rows.isEmpty { Text("Nenhuma mensagem ainda.").foregroundColor(.secondary) }
                ForEach(timeline.rows) { message in
                    VStack(alignment:.leading) {
                        Text(message.sender_id == state.service.userID ? "Você" : name).font(.caption).foregroundColor(.secondary)
                        Text(message.displayText).textSelection(.enabled)
                    }
                }
                if agreed == false {
                    Section("Termos de uso do chat") {
                        Text(ChatSafety.terms)
                        Toggle("Li e aceito os termos de uso", isOn:$checked)
                        Button("Aceitar e continuar") { Task { await accept() } }.disabled(!checked || savingTerms)
                    }
                }
            }.listStyle(.plain)
            if let status { Text(status).font(.footnote).accessibilityLabel(status) }
            if state.pending[id] != nil {
                Button("Tentar enviar novamente") { Task { await send() } }
                    .disabled(state.inFlight.contains(id) || agreed != true)
            }
            HStack {
                TextField("Sua mensagem", text: text).textFieldStyle(.roundedBorder)
                    .disabled(agreed != true || state.pending[id] != nil)
                Button("Enviar") { Task { await send() } }.disabled(agreed != true || state.pending[id] != nil || (try? ChatDraft(conversation:id,text:text.wrappedValue)) == nil)
            }.padding()
        }
        .navigationTitle(name)
        .task(id: phase == .active) {
            guard phase == .active else { return }
            await bootstrap()
            guard !Task.isCancelled else { return }
            for await _ in state.service.changes(in: id) {
                if Task.isCancelled { break }; await load(older: false)
            }
        }
    }
    func bootstrap() async {
        agreed = nil
        do { let ok = try await state.service.acceptedTerms(); guard !Task.isCancelled else { return }; agreed = ok }
        catch { if !Task.isCancelled { failed = true; status = "Não foi possível verificar os termos." }; return }
        await load(older: false)
    }
    func load(older: Bool) async {
        if older { guard !paging, more else { return }; paging = true }
        defer { if older { paging = false } }
        do {
            let page = try await state.service.messages(in: id, before: older ? cursor : nil)
            guard !Task.isCancelled else { return }
            timeline.merge(page, conversation: id)
            if !didLoad || older { more = page.count == 50; cursor = page.last?.cursor }
            didLoad = true; failed = false
            if let draft = state.pending[id], page.contains(where: { $0.sender_id == state.service.userID && $0.request_id == draft.requestID && $0.conversation_id == id }) {
                state.pending[id] = nil; state.drafts[id] = nil; status = nil
            }
            if !older { try? await state.service.markRead(id) }
        } catch { if !Task.isCancelled { failed = true } }
    }
    func accept() async {
        guard checked, !savingTerms else { return }; savingTerms = true; defer { savingTerms = false }
        do { try await state.service.acceptTerms(); agreed = true; status = nil }
        catch { status = "Não foi possível confirmar seu aceite. Tente novamente." }
    }
    func send() async {
        guard agreed == true, !state.inFlight.contains(id),
              let draft = state.pending[id] ?? (try? ChatDraft(conversation:id, text:text.wrappedValue)) else { return }
        state.pending[id] = draft; state.inFlight.insert(id); status = "Enviando…"
        defer { state.inFlight.remove(id) }
        do {
            let row = try await state.service.send(draft)
            timeline.merge([row], conversation:id); state.pending[id] = nil; state.drafts[id] = nil; status = nil
        } catch {
            status = "Envio não confirmado. Tente novamente sem duplicar a mensagem."
        }
    }
}
private enum ChatSafety {
    static let terms = """
    Nunca compartilhe dados bancários ou senhas. Combine encontros em locais públicos, verifique o perfil e as avaliações e não envie pagamentos antecipados.

    1. Responsabilidade do usuário: Você é integralmente responsável por todas as negociações realizadas através do chat. A Hypou atua apenas como plataforma de conexão entre usuários.

    2. Conteúdo proibido: É proibido o envio de conteúdo ilegal, ofensivo, discriminatório ou que viole direitos de terceiros. Contas que violarem esta regra poderão ser suspensas.

    3. Negociações externas: A Hypou não se responsabiliza por acordos, pagamentos ou trocas realizadas fora da plataforma. Recomendamos que todas as transações sejam documentadas.

    4. Segurança: Nunca compartilhe informações sensíveis como senhas, dados bancários ou documentos pessoais pelo chat.

    5. Denúncias: Caso identifique comportamento suspeito, entre em contato com o suporte da Hypou para que as medidas cabíveis sejam tomadas.
    """
}
#endif
