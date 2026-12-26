#if os(iOS)
import SwiftUI
import HypouComms
import HypouShared

/// Holds a read-only route and a live presentation check, not a write command.
@MainActor public struct CommsTradeReadPresentation:Identifiable {
    public nonisolated let id:UUID
    public let receipt:ChatTradeReadRoute
    public let isCurrent: @MainActor ()->Bool
    init(id:UUID,receipt:ChatTradeReadRoute,isCurrent:@escaping @MainActor ()->Bool){
        self.id=id;self.receipt=receipt;self.isCurrent=isCurrent
    }
}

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
    private let onExplore:(()->Void)?
    private let onMissedCalls:(()->Void)?
    private let tradeHostCurrent:(()->Bool)?
    private let buildTradeReview:((CommsTradeReadPresentation)->AnyView)?
    @State private var tradeReview:CommsTradeReadPresentation?
    @State private var tradeDismissRoute:ChatTradeReadRoute?
    @State private var tradeReadRevision=UUID()
    @State private var tradeReadTask:Task<Void,Never>?
    @State private var tradeReadNotice:String?
    public init() { _calls=StateObject(wrappedValue:IOSCallScreenModel(nil));incoming=nil; _state = StateObject(wrappedValue: KmpCommsState(FixtureChatService())); fixture=true; deepLink=nil; onPeerBlocked={_ in};onExplore=nil;onMissedCalls=nil;tradeHostCurrent=nil;buildTradeReview=nil }
    public init(service: any ChatService, conversation: UUID? = nil, onPeerBlocked:@escaping(UUID)->Void = {_ in},calls:CommsCallConfiguration?=nil,incomingCall:UUID?=nil,onExplore:(()->Void)?=nil,onMissedCalls:(()->Void)?=nil,tradeHostCurrent:(()->Bool)?=nil,buildTradeReview:((CommsTradeReadPresentation)->AnyView)?=nil) {
        let allowed=calls?.account==service.userID ? calls:nil
        _calls=StateObject(wrappedValue:IOSCallScreenModel(allowed));incoming=incomingCall
        self.onPeerBlocked=onPeerBlocked;self.onExplore=onExplore;self.onMissedCalls=onMissedCalls;self.tradeHostCurrent=tradeHostCurrent;self.buildTradeReview=buildTradeReview
        _state = StateObject(wrappedValue:KmpCommsState(service)); fixture=false; deepLink=conversation
    }
    public var body: some View {
        VStack(spacing:0) {
            if fixture { Text("Demonstração local").font(LegacyChatStyle.f(11)).foregroundStyle(.white.opacity(0.65)).accessibilityIdentifier("comms.fixture.badge") }
            if state.view.thread == nil {inbox}else{thread}
            if !state.notice.isEmpty && !showInboxLoadBanner {
                Button(state.notice+" Atualizar.",action:retryCurrentView)
                    .font(LegacyChatStyle.f(12,.semibold)).foregroundStyle(.white.opacity(0.85))
                    .padding(.horizontal,16).frame(minHeight:44)
            }
        }.foregroundStyle(.white).background {LegacyChatStyle.canvas.ignoresSafeArea()}.preferredColorScheme(.dark)
        #if HYPOU_BRAND_VISUAL
        .hypouHidesChrome(state.view.thread != nil)
        #endif
        .sheet(isPresented:$calls.showing,onDismiss:{calls.detach()}) {
            CallPanel(state:calls.panel,accept:{Task{await calls.accept()}},decline:{Task{await calls.decline()}},
                      end:{Task{await calls.end()}},verify:{Task{await calls.refresh()}},close:{calls.detach()},
                      toggleMic:{Task{await calls.toggle(false)}},toggleCamera:{Task{await calls.toggle(true)}},remote:calls.videoView)
                .interactiveDismissDisabled(!calls.panel.allowClose)
        }
        .task(id:incoming){if let incoming{await calls.incoming(id:incoming)}}
        .onAppear{state.presentation.setVisible(phase == .active)}
        .onDisappear{invalidateTradeRead();state.cancelExternal();state.presentation.setVisible(false);play=nil;deletion=nil;calls.detach()}
        .onChange(of:phase){newPhase in
            if newPhase != .active {invalidateTradeRead()}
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
            HypouChatReportForm(reasons:ChatSafetyRules().reasons,canCheck:state.service is any ChatReportReconciliation,
                           send:{reason,detail in try await state.report(target.id,reason,detail:detail)},
                           check:{reason,detail in try await state.checkReport(target.id,reason,detail:detail)})
        }
        .alert("Bloquear este usuário?",isPresented:$confirmingBlock) {
            Button("Cancelar",role:.cancel){};Button("Bloquear",role:.destructive){Task{await state.block(onPeerBlocked)}}
        } message:{Text("Você não verá mais os itens desta pessoa e ela não poderá interagir com os seus.")}
        .onChange(of:state.view.thread){_ in invalidateTradeRead();play=nil;deletion=nil;reportTarget=nil;confirmingBlock=false}
        .onChange(of:state.view.messages.filter{!$0.deleted}.map{$0.id}){available in
            if let item=play,!available.contains(item.messageID){play=nil}
            if let row=deletion,!available.contains(row.id.uuidString.lowercased()){deletion=nil}
        }
        .onChange(of:state.protectedViewID){_ in invalidateTradeRead();play=nil;deletion=nil;reportTarget=nil;confirmingBlock=false;calls.detach()}
        .sheet(item:$tradeReview,onDismiss:finishTradeRead) { route in
            if route.isCurrent(),let buildTradeReview {buildTradeReview(route)}
        }
        .sheet(item:$play) { item in ChatPlayback(url:item.url,kind:item.kind) }
        .confirmationDialog("Excluir sua mensagem?",isPresented:Binding(get:{deletion != nil},set:{if !$0{deletion=nil}}),presenting:deletion){row in
            Button("Excluir mensagem",role:.destructive){Task{do{try await (state.service as? any ChatAttachmentTransport)?.deleteMine(row);await state.load(older:false)}catch{state.notice="Não foi possível confirmar a exclusão."}}}
            Button("Cancelar",role:.cancel){}
        }
        .accessibilityIdentifier("comms-screen")
    }
    private var showInboxLoadBanner:Bool {
        state.view.thread == nil && state.notice == "Não foi possível atualizar."
    }
    private func retryCurrentView(){Task{await state.load(older:false)}}
    private var inbox:some View {
        VStack(spacing:0){
            inboxHeader.padding(.horizontal,20).padding(.vertical,16)
            ScrollView {
                LazyVStack(alignment:.leading,spacing:8) {
                    if showInboxLoadBanner {inboxLoadBanner}
                    if !state.didLoadInbox && state.notice.isEmpty && state.view.threads.isEmpty {inboxLoading}
                    else if state.view.threads.isEmpty && state.notice.isEmpty {emptyInbox}
                    else if !state.view.threads.isEmpty {
                        let fresh = state.view.threads.filter{state.newHypeIDs.contains($0.id) && !state.engine.archived}
                        let ordinary = state.view.threads.filter{!state.newHypeIDs.contains($0.id) || state.engine.archived}
                        if !fresh.isEmpty {
                            newHypeShelf(fresh)
                                .padding(.bottom,12)
                        }
                        // Even when all rows are new Hypes, the real inbox retains
                        // the ordinary conversations section and its empty-state hint.
                        inboxSectionHeader(state.engine.archived ? "ARQUIVADAS":"CONVERSAS",count:ordinary.count)
                        if ordinary.isEmpty {
                            Text(state.engine.archived ? "Nenhuma conversa arquivada." :
                                "Mande a primeira mensagem para algum dos seus novos hypes.")
                                .font(LegacyChatStyle.f(12)).foregroundStyle(.white.opacity(0.65))
                                .fixedSize(horizontal:false,vertical:true)
                                .padding(.horizontal,4).frame(maxWidth:.infinity,alignment:.leading)
                        } else {
                            ForEach(ordinary,id:\.id){row in inboxCard(row,isNewHype:false)}
                        }
                    }
                    if state.view.mayLoadThreads{LegacyChatPillButton(title:"Mais conversas"){Task{await state.load(older:true)}}}
                    Button(action:{showingHelp=true}){
                        Text("Ajuda e contato").font(LegacyChatStyle.f(12,.semibold)).foregroundStyle(.white.opacity(0.65))
                            .frame(minWidth:44,minHeight:44).contentShape(Rectangle())
                    }.buttonStyle(.plain)
                }.padding(.horizontal,20).padding(.bottom,16)
            }
        }
    }
    private func newHypeShelf(_ rows:[CommsThread])->some View {
        VStack(alignment:.leading,spacing:12) {
            Text("Novos hypes").font(LegacyChatStyle.f(14,.bold))
                .accessibilityAddTraits(.isHeader).padding(.horizontal,4)
            ScrollView(.horizontal,showsIndicators:false) {
                HStack(alignment:.top,spacing:12) {
                    ForEach(rows,id:\.id){row in
                        Button {state.open(row.id)} label:{
                            VStack(spacing:6) {
                                Text(state.inboxTrades[row.id]?.otherItem ?? "Item")
                                    .font(LegacyChatStyle.f(12,.bold)).foregroundStyle(.white.opacity(0.65))
                                    .multilineTextAlignment(.center).lineLimit(2).padding(4)
                                    .frame(width:80,height:80)
                                    .background(LegacyChatStyle.card,in:RoundedRectangle(cornerRadius:16))
                                    .overlay(RoundedRectangle(cornerRadius:16).strokeBorder(LegacyChatStyle.pink.opacity(0.5)))
                                Text(row.name).font(LegacyChatStyle.f(12,.semibold))
                                    .foregroundStyle(.white.opacity(0.8)).lineLimit(1).frame(width:80)
                            }.contentShape(Rectangle())
                        }.buttonStyle(.plain).accessibilityLabel(row.name)
                            .contextMenu{
                                if state.service is any ChatAdministrationTransport {
                                    Button("Arquivar"){Task{await state.toggleRow(row.id)}}
                                }
                            }
                    }
                }.padding(.horizontal,4).padding(.bottom,8)
            }
        }
    }
    private func inboxSectionHeader(_ title:String,count:Int)->some View {
        HStack {
            Text(title).font(LegacyChatStyle.f(12,.bold)).tracking(1.92).accessibilityAddTraits(.isHeader)
            Spacer()
            Text("\(count)").font(LegacyChatStyle.f(12,.semibold)).monospacedDigit()
        }.foregroundStyle(.white.opacity(0.65)).padding(.horizontal,4).padding(.bottom,4)
    }
    private func inboxCard(_ r:CommsThread,isNewHype:Bool)->some View {
        // The production chat uses a trade summary if there is no last message
        // and only shows a relative timestamp when there is a message preview.
        // These names come solely from the authorized inbox result; do not
        // fabricate cash details, images, or attempt a separate public read.
        let trade=state.inboxTrades[r.id].map{$0.myItem+" ↔ "+$0.otherItem}
        let preview=state.inboxPreviews[r.id]
        return LegacyChatCard(name:r.name,subtitle:isNewHype ? "Comece a conversa" :
                            preview ?? trade.map{"Troca: "+$0} ?? "Conversa ativa",
                       timestamp:preview == nil ? "" : LegacyChatStyle.stamp(r.lastStamp,relative:true),
                       caption:trade,unread:Int(r.unread),
                       archived:state.engine.archived,open:{state.open(r.id)},
                       restore:state.engine.archived ? {Task{await state.toggleRow(r.id)}}:nil)
            .contextMenu{
                if state.service is any ChatAdministrationTransport {
                    Button(state.engine.archived ? "Desarquivar":"Arquivar"){Task{await state.toggleRow(r.id)}}
                }
            }
    }
    @ViewBuilder private var inboxHeader:some View {
        if #available(iOS 16.0,*) {
            ViewThatFits(in:.horizontal) {
                HStack(alignment:.top,spacing:12){
                    inboxHeading.fixedSize(horizontal:true,vertical:false)
                    Spacer(minLength:0)
                    inboxActions.fixedSize(horizontal:true,vertical:false)
                }
                stackedInboxHeader
            }
        }else {
            stackedInboxHeader
        }
    }
    private var stackedInboxHeader:some View {
        VStack(alignment:.leading,spacing:12){ inboxHeading; inboxActions }
            .frame(maxWidth:.infinity,alignment:.leading)
    }
    private var inboxHeading:some View {
        VStack(alignment:.leading,spacing:4) {
            Text("Chat").font(LegacyChatStyle.f(28,.bold)).tracking(-0.7).accessibilityAddTraits(.isHeader)
            let unread=state.view.threads.filter{$0.unread>0}.count
            Text(state.engine.archived ? "Conversas guardadas" : unread == 0 ? "Suas negociações" :
                unread == 1 ? "1 conversa não lida" : "\(unread) conversas não lidas")
                .font(LegacyChatStyle.f(14)).foregroundStyle(.white.opacity(0.65)).fixedSize(horizontal:false,vertical:true)
        }
    }
    private var inboxActions:some View {
        HStack(spacing:8){
            if let onMissedCalls{LegacyChatIcon(symbol:"phone.arrow.down.left",title:"Chamadas perdidas",action:onMissedCalls)}
            if state.service is any ChatAdministrationTransport {
                Button{
                    state.toggleArchive();Task{await state.load(older:false)}
                } label:{
                    Label(state.engine.archived ? "Mensagens":"Arquivadas",systemImage:state.engine.archived ? "message":"archivebox")
                        .font(LegacyChatStyle.f(12,.bold)).foregroundStyle(.white.opacity(0.75)).padding(.horizontal,12)
                        .padding(.vertical,4).frame(minHeight:44).background(LegacyChatStyle.card.opacity(0.5),in:Capsule())
                        .overlay(Capsule().strokeBorder(.white.opacity(0.1)))
                }.buttonStyle(.plain)
            }
        }

    }
    private var inboxLoadBanner:some View {
        VStack(alignment:.leading,spacing:10) {
            Label(state.view.threads.isEmpty ? "Não foi possível carregar suas conversas.":"Não foi possível atualizar suas conversas.",
                  systemImage:"exclamationmark.circle")
                .font(LegacyChatStyle.f(14,.semibold)).fixedSize(horizontal:false,vertical:true)
            LegacyChatPillButton(title:"Tentar novamente",action:retryCurrentView)
        }.frame(maxWidth:.infinity,alignment:.leading).padding(16)
            .background(LegacyChatStyle.card.opacity(0.45),in:RoundedRectangle(cornerRadius:12))
            .overlay(RoundedRectangle(cornerRadius:12).strokeBorder(LegacyChatStyle.danger.opacity(0.3)))
            .accessibilityElement(children:.contain).accessibilityIdentifier("comms.inbox.error")
    }
    private var inboxLoading:some View {
        VStack(spacing:8) {
            ForEach(0..<3){_ in
                HStack(spacing:16){
                    Circle().fill(.white.opacity(0.08)).frame(width:56,height:56)
                    VStack(alignment:.leading,spacing:8){
                        HStack{loadingBar(112,16);Spacer();loadingBar(40,12)}
                        loadingBar(132,12);loadingBar(88,8)
                    }
                }.padding(16).frame(maxWidth:.infinity)
                    .background(LegacyChatStyle.card.opacity(0.3),in:RoundedRectangle(cornerRadius:16))
                    .overlay(RoundedRectangle(cornerRadius:16).strokeBorder(.white.opacity(0.05)))
            }
        }.padding(.vertical,8).accessibilityElement(children:.ignore).accessibilityLabel("Carregando conversas")
    }
    private func loadingBar(_ w:CGFloat,_ h:CGFloat)->some View{Capsule().fill(.white.opacity(0.08)).frame(width:w,height:h)}
    private var emptyInbox:some View {
        VStack(spacing:0) {
            Image(systemName:"message").font(.system(size:28,weight:.medium)).foregroundStyle(LegacyChatStyle.primary.opacity(0.6))
                .frame(width:64,height:64).background(LegacyChatStyle.primary.opacity(0.08),in:RoundedRectangle(cornerRadius:16))
                .overlay(RoundedRectangle(cornerRadius:16).strokeBorder(LegacyChatStyle.primary.opacity(0.1))).padding(.bottom,20)
            Text(state.engine.archived ? "Nenhuma conversa arquivada":"Comece uma conversa por uma troca")
                .font(LegacyChatStyle.f(20,.bold)).accessibilityAddTraits(.isHeader)
            Text(state.engine.archived ? "As conversas que você arquivar aparecerão aqui.":"Quando uma proposta for aceita, o chat abre aqui para combinar detalhes com segurança.")
                .font(LegacyChatStyle.f(14)).foregroundStyle(.white.opacity(0.6)).lineSpacing(4)
                .frame(maxWidth:280).padding(.top,8).padding(.bottom,24)
            if state.engine.archived{
                LegacyChatPillButton(title:"Voltar para mensagens",primary:true){state.toggleArchive();Task{await state.load(older:false)}}
            }else if let onExplore {
                LegacyChatPillButton(title:"Explorar itens",primary:true,action:onExplore)
            }
        }.multilineTextAlignment(.center).frame(maxWidth:.infinity).padding(.horizontal,24).padding(.vertical,64)
    }
    /// Only display details from the signed member's current inbox AFTER a current
    /// authorized conversation read. Deep links not present in the loaded inbox omit it.
    private var scopedTrade:LegacyTradeDisplay? {
        guard let thread=state.view.thread,thread==state.visualThreadAdmission,
              state.view.terms?.boolValue==true,
              state.view.threads.contains(where:{$0.id==thread}),
              !state.hiddenTradeStatus.contains(thread),
              let details=state.inboxTrades[thread] else{return nil}
        return details
    }
    private var thread:some View {
        VStack(spacing:0){
            threadHeader
            if let display=scopedTrade{LegacyTradeStrip(display:display)}
            if buildTradeReview != nil,tradeHostCurrent?()==true,phase == .active,
               state.service is any ChatTradeReadRouting,
               let id=state.view.thread.flatMap(UUID.init(uuidString:)),tradeThreadCurrent(id) {
                LegacyChatPillButton(title:"Ver negociação",glass:true){openTradeReview(id)}
                    .disabled(tradeReadTask != nil || tradeReview != nil)
                    .accessibilityIdentifier("comms.trade.read")
                    .padding(.vertical,4)
                if let tradeReadNotice {Text(tradeReadNotice).font(LegacyChatStyle.f(12)).foregroundStyle(.white.opacity(0.65))}
            }
            GeometryReader{geometry in
                ScrollView{
                    LazyVStack(spacing:12){
                        if state.view.mayLoadMessages{LegacyChatPillButton(title:"Mensagens anteriores"){Task{await state.load(older:true)}}}
                        if state.view.messages.isEmpty && state.notice.isEmpty {
                            if state.view.terms == nil{ProgressView().tint(LegacyChatStyle.primary).padding(.vertical,80).accessibilityLabel("Carregando mensagens")}
                            else if state.view.terms?.boolValue == true {
                                VStack(spacing:12){Text("🤝").font(.system(size:36)).accessibilityHidden(true);Text("Vocês deram match! Comece a negociar.").font(LegacyChatStyle.f(14)).foregroundStyle(.white.opacity(0.6))}.padding(.vertical,64)
                            }
                        }
                        if state.view.terms?.boolValue == true {
                            ForEach(state.view.messages,id:\.id){m in message(m,contentWidth:max(0,geometry.size.width-32))}
                        }
                        if state.view.terms?.boolValue == false{
                            ChatSafetyConsentPanel(accepting:state.accepting,notice:state.notice){
                                Task{await state.accept()}
                            }.id((state.view.thread ?? "")+state.protectedViewID.uuidString)
                        }
                    }.padding(16)
                }.accessibilityIdentifier("comms.thread.messages").safeAreaInset(edge:.bottom,spacing:0) {
                    // The system already reserves its inset and keyboard. Apply only the
                    // unmet part of the legacy composer's 16pt minimum, never a device offset.
                    if state.view.terms?.boolValue == true {
                    threadComposer
                        .padding(.bottom,max(0,16-geometry.safeAreaInsets.bottom))
                        .background {LegacyChatStyle.bg.ignoresSafeArea(.container,edges:.bottom)}
                    }
                }
            }
        }
    }
    @ViewBuilder private var threadHeader:some View {
        #if compiler(>=6.2) && !HYPOU_ISIM && os(iOS)
        HypouNativeGlassCluster(spacing:4){threadHeaderContent}
        #else
        threadHeaderContent
        #endif
    }
    private var threadHeaderContent:some View {
    HStack(spacing:12){
        LegacyChatIcon(symbol:"arrow.left",title:"Voltar",glyph:20,fill:.clear,border:0,glass:.regular,action:state.back)
        let peer=state.view.threads.first{$0.id==state.view.thread}?.name
        if let peer {
            Text(peer.prefix(1).uppercased()).font(LegacyChatStyle.f(14,.bold)).foregroundStyle(.white.opacity(0.3))
                .frame(width:40,height:40).background(LegacyChatStyle.card,in:Circle())
                .overlay(Circle().strokeBorder(.white.opacity(0.1))).accessibilityHidden(true)
        }
        VStack(alignment:.leading,spacing:3){
            Text(peer ?? "Conversa").font(LegacyChatStyle.f(14,.bold)).lineLimit(1).accessibilityAddTraits(.isHeader)
            let fallback=state.view.terms == nil ?
                (state.notice.isEmpty ? "Carregando conversa…" : "Não foi possível carregar os dados") : "Conversa ativa"
            Text(scopedTrade.map{ $0.myItem+" ↔ "+$0.otherItem } ?? fallback)
                .font(LegacyChatStyle.f(12)).foregroundStyle(.white.opacity(0.65)).lineLimit(1)
        }.frame(maxWidth:.infinity,alignment:.leading)
        HStack(spacing:4){
            if calls.available,state.view.terms?.boolValue==true,let thread=state.view.thread.flatMap(UUID.init(uuidString:)){
                LegacyChatIcon(symbol:"phone",title:"Ligar",fill:.clear,border:0){Task{await calls.begin(thread:thread,video:false)}}.disabled(calls.showing)
                if calls.videoAvailable {LegacyChatIcon(symbol:"video",title:"Vídeo",fill:.clear,border:0){Task{await calls.begin(thread:thread,video:true)}}.disabled(calls.showing)}
            }
            if state.service is any ChatAdministrationTransport{
                Menu{
                    Button{if let id=state.view.thread.flatMap(UUID.init(uuidString:)){reportTarget=ChatReportTarget(id:id)}}label:{Label("Denunciar usuário",systemImage:"flag")}
                    Button("Bloquear usuário",role:.destructive){confirmingBlock=true}
                }label:{threadOptionsLabel}
                    .foregroundStyle(.white.opacity(0.65)).accessibilityLabel("Opções da conversa")
            }
        }
    }.padding(.horizontal,16).padding(.bottom,12).background(LegacyChatStyle.bg)
     .overlay(alignment:.bottom){Rectangle().fill(.white.opacity(0.05)).frame(height:1)}
    }
    private var threadOptionsLabel:some View {
        Image(systemName:"ellipsis").rotationEffect(.degrees(90)).font(.system(size:16))
            .frame(width:44,height:44).threadOptionsSurface().contentShape(Rectangle())
    }
    @ViewBuilder private var threadComposer:some View {
        if let svc=state.service as? any ChatAttachmentTransport,let id=state.view.thread.flatMap(UUID.init(uuidString:)){
            ChatMediaControls(thread:id,service:svc,presentation:state.presentation,accepted:state.view.terms?.boolValue==true,
                              changed:{await state.load(older:false)},draft:$state.draft,pending:state.view.pending != nil,
                              sending:state.sending,send:{Task{await state.send()}}).id(id.uuidString+state.protectedViewID.uuidString)
        } else {
            CommsChatComposer(draft:$state.draft,accepted:state.view.terms?.boolValue==true,pending:state.view.pending != nil,sending:state.sending,send:{Task{await state.send()}})
        }
    }
    private func tradeThreadCurrent(_ id:UUID)->Bool {
        let key=id.uuidString.lowercased()
        return state.view.thread==key && state.visualThreadAdmission==key && state.view.terms?.boolValue==true
    }
    private func invalidateTradeRead() {
        tradeReadRevision=UUID();tradeReadTask?.cancel();tradeReadTask=nil;tradeReview=nil;tradeDismissRoute=nil;tradeReadNotice=nil
    }
    private func openTradeReview(_ id:UUID) {
        guard tradeReadTask==nil,tradeReview==nil,phase == .active,buildTradeReview != nil,
              tradeHostCurrent?()==true,tradeThreadCurrent(id),
              let io=state.service as? any ChatTradeReadRouting,
              let ticket=state.presentation.ticket(for:id) else{return}
        let version=UUID(),owner=state.service.userID
        tradeReadRevision=version;tradeReadNotice=nil
        @MainActor func current()->Bool {
            tradeReadRevision==version && tradeHostCurrent?()==true &&
            state.service.userID==owner && state.presentation.allows(ticket) && tradeThreadCurrent(id)
        }
        tradeReadTask=Task{ @MainActor in
            defer{if tradeReadRevision==version{tradeReadTask=nil}}
            guard current(),!Task.isCancelled else{return}
            do{
                let route=try await io.readTradeRoute(conversation:id)
                guard current(),!Task.isCancelled else{return}
                guard let route,route.owner==owner,route.conversation==id else {
                    tradeReadNotice="Negociação indisponível para esta conversa.";return
                }
                tradeDismissRoute=route
                tradeReview=CommsTradeReadPresentation(id:version,receipt:route,isCurrent:current)
            }catch{
                if current(),!Task.isCancelled {tradeReadNotice="Não foi possível abrir a negociação."}
            }
        }
    }
    private func finishTradeRead() {
        let previous=tradeDismissRoute
        invalidateTradeRead()
        guard let previous,phase == .active,tradeHostCurrent?()==true,tradeThreadCurrent(previous.conversation),
              state.service.userID==previous.owner,
              let ticket=state.presentation.ticket(for:previous.conversation) else{return}
        let version=tradeReadRevision
        @MainActor func current()->Bool {
            tradeReadRevision==version && tradeHostCurrent?()==true &&
                state.service.userID==previous.owner && state.presentation.allows(ticket) && tradeThreadCurrent(previous.conversation)
        }
        // The sheet is read-only; dismissal is never itself a trade receipt. Re-read canonical status.
        tradeReadTask=Task{ @MainActor in
            defer{if tradeReadRevision==version{tradeReadTask=nil}}
            guard current(),!Task.isCancelled else{return}
            let refreshed=await state.refreshTradeStatus(expected:previous,isCurrent:current)
            guard current(),!Task.isCancelled else{return}
            if !refreshed {tradeReadNotice="Não foi possível conferir a situação da negociação."}
        }
    }
    private func message(_ m:CommsMessage,contentWidth:CGFloat)->some View {
        let own=m.sender.caseInsensitiveCompare(state.service.userID.uuidString) == .orderedSame
        let edge:Alignment=own ? .trailing:.leading
        return Group {
            if m.kind=="system" && !m.deleted {
                Text(m.caption()).font(LegacyChatStyle.f(12)).foregroundStyle(.white.opacity(0.7)).multilineTextAlignment(.center)
                    .padding(.horizontal,16).padding(.vertical,8).background(.white.opacity(0.05),in:Capsule()).frame(maxWidth:contentWidth*0.85)
            }else{
                LegacyChatBubble(own:own,stamp:LegacyChatStyle.stamp(m.stamp),read:m.readAt != nil) {
                    (m.deleted ? Text("Mensagem apagada").italic():Text(m.caption()))
                        .opacity(m.deleted ? 0.6:1).textSelection(.enabled).accessibilityIdentifier("comms.message.body")
                    if let file=m.mediaRef,let row=state.loaded[m.id],let io=state.service as? any ChatAttachmentTransport,
                       ChatMediaRules().ownedObject(ref:file,thread:m.thread,sender:m.sender) != nil,!m.deleted{
                        Button{
                            guard let ticket=state.presentation.ticket(for:row.conversation_id) else{return}
                            Task{do{let u=try await io.playbackURL(row);if state.presentation.allows(ticket),!state.redacted.contains(m.id),state.loaded[m.id] != nil {play=ChatPlayItem(messageID:m.id,url:u,kind:m.kind)}}
                                catch{if state.presentation.allows(ticket){state.notice="Não foi possível abrir a mídia."}}}
                        }label:{
                            Label("Abrir mídia",systemImage:m.kind=="video" ? "play.fill" : (m.kind=="audio" ? "waveform":"photo"))
                                .font(LegacyChatStyle.f(13,.semibold)).frame(minHeight:44)
                                .padding(.horizontal,12)
                                .background((own ? Color.black:Color.white).opacity(0.08),in:Capsule())
                        }.buttonStyle(.plain)
                    }
                }.frame(maxWidth:contentWidth*0.82,alignment:edge)
                 .frame(width:contentWidth,alignment:edge)
                 .contextMenu{
                    if ChatMediaRules().canDelete(message:m,account:state.service.userID.uuidString),let row=state.loaded[m.id],state.service is any ChatAttachmentTransport{
                        Button("Apagar esta mensagem?",role:.destructive){deletion=row}
                    }
                 }
            }
        }
    }

}
/// Mirrors the production two-step safety presentation. Only the explicit second-step
/// confirmation invokes the existing receipt-based service; checkbox state never writes.
@MainActor private struct ChatSafetyConsentPanel:View {
    let accepting:Bool
    let notice:String
    let accept:()->Void
    @State private var showTerms=false
    @State private var checked=false
    private let tips:[(String,String)]=[
        ("nosign","Nunca compartilhe dados bancários ou senhas"),
        ("mappin.and.ellipse","Combine encontros em locais públicos e movimentados"),
        ("exclamationmark.triangle","Desconfie de ofertas boas demais"),
        ("person.crop.circle.badge.checkmark","Verifique o perfil e as avaliações do usuário"),
        ("shield","Não envie pagamentos antecipados")
    ]
    var body:some View {
        VStack(alignment:.leading,spacing:20) {
            if showTerms {
                heading("Termos de uso do chat",subtitle:"Leia com atenção antes de prosseguir",titleID:"comms.consent.title")
                Text(ChatTermsCopy.shared.text).font(LegacyChatStyle.f(12))
                    .foregroundStyle(.white.opacity(0.7)).lineSpacing(4)
                    .padding(16).frame(maxWidth:.infinity,alignment:.leading)
                    .background(LegacyChatStyle.card.opacity(0.5),in:RoundedRectangle(cornerRadius:12))
                    .overlay(RoundedRectangle(cornerRadius:12).strokeBorder(.white.opacity(0.05)))
                Button {checked.toggle()} label:{
                    HStack(spacing:12){
                        Image(systemName:checked ? "checkmark.square.fill":"square")
                            .font(.system(size:22)).foregroundStyle(LegacyChatStyle.pink)
                        Text("Li e aceito os termos de uso").font(LegacyChatStyle.f(14))
                            .foregroundStyle(.white.opacity(0.8))
                        Spacer(minLength:0)
                    }.frame(minHeight:44).contentShape(Rectangle())
                }.buttonStyle(.plain).disabled(accepting)
                    .accessibilityIdentifier("comms.consent.checkbox")
                    .accessibilityValue(checked ? "Marcado":"Desmarcado")
                if !notice.isEmpty{
                    Text(notice).font(LegacyChatStyle.f(14)).foregroundStyle(LegacyChatStyle.danger)
                }
                actionButton(accepting ? "Salvando...":"Aceitar e Continuar",enabled:checked && !accepting,action:accept)
                    .accessibilityIdentifier("comms.consent.accept")
            }else{
                Image(systemName:"shield").font(.system(size:28)).foregroundStyle(LegacyChatStyle.pink)
                    .frame(width:56,height:56).background(LegacyChatStyle.pink.opacity(0.1),in:Circle())
                    .frame(maxWidth:.infinity).accessibilityHidden(true)
                heading("Negocie com segurança",subtitle:"Antes de começar, confira algumas dicas importantes")
                ForEach(tips.indices,id:\.self){i in
                    HStack(alignment:.top,spacing:12){
                        Image(systemName:tips[i].0).font(.system(size:16))
                            .foregroundStyle(LegacyChatStyle.pink).frame(width:32,height:32)
                            .background(LegacyChatStyle.card,in:RoundedRectangle(cornerRadius:8))
                            .accessibilityHidden(true)
                        Text(tips[i].1).font(LegacyChatStyle.f(14))
                            .foregroundStyle(.white.opacity(0.8)).padding(.top,4)
                    }
                }
                actionButton("Continuar",enabled:true){showTerms=true}
                    .accessibilityIdentifier("comms.consent.continue")
            }
        }.padding(24).frame(maxWidth:384,alignment:.leading)
            .background(LegacyChatStyle.bg,in:RoundedRectangle(cornerRadius:16))
            .overlay(RoundedRectangle(cornerRadius:16).strokeBorder(.white.opacity(0.1)))
            .frame(maxWidth:.infinity)
    }
    private func heading(_ title:String,subtitle:String,titleID:String="comms.consent.safety.title")->some View {
        VStack(spacing:8){
            Text(title).font(LegacyChatStyle.f(18,.bold)).accessibilityAddTraits(.isHeader).accessibilityIdentifier(titleID)
            Text(subtitle).font(LegacyChatStyle.f(14)).foregroundStyle(.white.opacity(0.65))
        }.multilineTextAlignment(.center).frame(maxWidth:.infinity)
    }
    private func actionButton(_ title:String,enabled:Bool,action:@escaping()->Void)->some View {
        Button(action:action){
            Text(title).font(LegacyChatStyle.f(14,.bold)).foregroundStyle(LegacyChatStyle.onPrimary)
                .frame(maxWidth:.infinity,minHeight:48)
                .background(LegacyChatStyle.pink,in:RoundedRectangle(cornerRadius:12))
                .contentShape(Rectangle())
        }.buttonStyle(.plain).disabled(!enabled).opacity(enabled ? 1:0.4)
    }
}
private extension View {
    @MainActor @ViewBuilder func threadOptionsSurface()->some View {
        #if compiler(>=6.2) && !HYPOU_ISIM && os(iOS)
        self.hypouNativeGlass(in:Circle(),interactive:true){Color.clear}
        #else
        self
        #endif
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
    @Published private(set) var didLoadInbox=false
    @Published private(set) var inboxPreviews=[String:String]()
    @Published private(set) var inboxTrades=[String:LegacyTradeDisplay]()
    @Published private(set) var newHypeIDs=Set<String>()
    private var confirmedHypeIDs=Set<String>()
    private var openingHypeIDs=Set<String>()
    private var attemptedHypeIDs=Set<String>()
    private var inboxTradeMatches=[String:UUID]()
    @Published private(set) var hiddenTradeStatus=Set<String>()
    @Published private(set) var visualThreadAdmission:String?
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
    func open(_ id:String) { cancelExternal();if let old=view.thread {pendingText[old]=draft};if engine.open(id:id) {attemptedHypeIDs.remove(id.lowercased());visualThreadAdmission=nil;presentation.open(UUID(uuidString:id));loaded=[:];sync();draft=view.pending?.content ?? pendingText[view.thread ?? ""] ?? "";notice=""} }
    func back() {visualThreadAdmission=nil;cancelExternal();presentation.open(nil);if let old=view.thread {pendingText[old]=draft};engine.back();loaded=[:];sync();draft="";notice=""}
    func resume(){visualThreadAdmission=nil;engine.foreground();loaded=[:];sync()}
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
                let ticket=presentation.ticket(for:id)
                var checked=[UUID](),history=[ChatMessage]()
                let visibilityIO=service as? any ChatVisibleMessageLookup
                if !older,let io=visibilityIO {
                    let head=Set(rows.map{$0.id})
                    checked=engine.snapshot().messages.compactMap { row in
                        guard !row.deleted,let old=UUID(uuidString:row.id),!head.contains(old) else{return nil}
                        return old
                    }
                    for start in stride(from:0,to:checked.count,by:50) {
                        guard !Task.isCancelled,let ticket,presentation.allows(ticket) else{return}
                        history += try await io.visibleMessages(in:id,ids:Array(checked[start..<min(start+50,checked.count)]))
                    }
                }
                let pendingBeforeMerge=engine.snapshot().pending?.request
                guard !Task.isCancelled else{return}
                let applied = !older && visibilityIO != nil ? engine.messageRefresh(r:req,head:rows.map(model),requested:checked.map{$0.uuidString.lowercased()},history:history.map(model)) : engine.messageResult(r:req,page:rows.map(model))
                guard applied else{return}
                if !older {visualThreadAdmission=thread}
                let visible=Set(engine.snapshot().messages.filter{!$0.deleted}.map{$0.id})
                loaded=loaded.filter{visible.contains($0.key)}
                for row in rows+history {let key=row.id.uuidString.lowercased();if visible.contains(key){loaded[key]=row}}
                sync()
                if let reqID=pendingBeforeMerge,IOSChatPresentation.resolvesComposer(request:reqID,pendingBeforeMerge:pendingBeforeMerge,pendingAfterMerge:view.pending?.request){draft="";pendingText[thread]=nil}
                if !older {
                    try? await service.markRead(id)
                    await clearNewHype(id,ticket:ticket)
                }
            } else {
                let archive=engine.archived
                let pages=older ? 1:max(1,(view.threads.count+29)/30)
                var next=cursor(req.cursor), all=[CommsThread](), summaries=[ChatSummary](), tail=0
                for _ in 0..<pages {
                    guard !Task.isCancelled, view.thread==nil,engine.archived==archive else{return}
                    let rows:[ChatSummary]
                    if let admin=service as? any ChatAdministrationTransport {rows=try await admin.conversations(before:next,archived:archive)}
                    else{rows=try await service.conversations(before:next)}
                    guard rows.count<=30 else{throw CommsError.invalidReceipt}
                    summaries += rows
                    tail=rows.count;all += rows.map{.init(id:$0.id.uuidString.lowercased(),name:$0.name,lastStamp:$0.last_message_at,unread:Int32(clamping:$0.unread_count))}
                    guard tail==30,let last=rows.last?.cursor else{break}
                    guard last != next else{throw CommsError.invalidReceipt};next=last
                }
                guard !Task.isCancelled else{return}
                let applied=older ? engine.inboxResult(r:req,page:all):engine.inboxWindow(r:req,page:all,lastPageSize:Int32(tail))
                guard applied else{return}
                var previews=older ? inboxPreviews:[:], trades=older ? inboxTrades:[:]
                var fresh=older ? newHypeIDs:Set<String>()
                var links=older ? inboxTradeMatches:[:]
                for row in summaries {
                    let key=row.id.uuidString.lowercased()
                    if !archive,row.isNewHype,!confirmedHypeIDs.contains(key) {fresh.insert(key)}else{fresh.remove(key)}
                    links[key]=row.matchID
                    if let visual=row.tradeVisual {
                        trades[key]=LegacyTradeDisplay(conversation:row.id,myItem:visual.myItem,otherItem:visual.otherItem,status:row.match_status)
                    }else{trades.removeValue(forKey:key)}
                    guard let last=row.last_message,last.conversation_id==row.id else{previews.removeValue(forKey:key);continue}
                    let prefix=last.sender_id==service.userID && last.deleted_at==nil ? "Você: ":""
                    previews[row.id.uuidString.lowercased()]=prefix+last.displayText
                }
                let visible=Set(engine.snapshot().threads.map{$0.id.lowercased()})
                inboxPreviews=previews.filter{visible.contains($0.key)}
                inboxTrades=trades.filter{visible.contains($0.key)}
                inboxTradeMatches=links.filter{visible.contains($0.key)}
                hiddenTradeStatus.subtract(summaries.map{$0.id.uuidString.lowercased()});hiddenTradeStatus.formIntersection(visible)
                newHypeIDs=fresh.intersection(visible);didLoadInbox=true
            }
            sync();notice=""
        } catch {
            guard !Task.isCancelled else {engine.fail(r:req);return}
            if let e=error as? CommsError,(e == .unauthenticated || e == .forbidden){
                guard engine.denyRead(r:req) else{return}
                presentation.open(thread.flatMap(UUID.init(uuidString:)));loaded.removeAll();inboxPreviews.removeAll();inboxTrades.removeAll();inboxTradeMatches.removeAll();hiddenTradeStatus.removeAll();visualThreadAdmission=nil;pendingText.removeAll();newHypeIDs.removeAll();confirmedHypeIDs.removeAll();attemptedHypeIDs.removeAll();draft=""
                protectedViewID=UUID();sync();notice="Acesso à conversa indisponível."
            }else{
                engine.fail(r:req);sync();if view.thread==thread {notice="Não foi possível atualizar."}
            }
        }
    }
    private func clearNewHype(_ id:UUID,ticket:IOSChatPresentation.Ticket?) async {
        let key=id.uuidString.lowercased()
        guard let ticket,presentation.allows(ticket),!Task.isCancelled,
              newHypeIDs.contains(key),!engine.archived,!openingHypeIDs.contains(key),!attemptedHypeIDs.contains(key),
              let io=service as? any ChatHypeOpeningTransport else{return}
        attemptedHypeIDs.insert(key);openingHypeIDs.insert(key);defer{openingHypeIDs.remove(key)}
        do {
            try await io.markHypeOpened(conversation:id,isCurrent:{[presentation] in await presentation.allows(ticket)})
            guard presentation.allows(ticket),!Task.isCancelled else{return}
            confirmedHypeIDs.insert(key);newHypeIDs.remove(key)
        } catch { // The canonical highlight remains until a receipt; no speculative local mutation.
            return
        }
    }
    /// Bind status to the same canonical match as the cached item names, never old preview status.
    func refreshTradeStatus(expected:ChatTradeReadRoute,isCurrent:@escaping @MainActor ()->Bool) async ->Bool {
        guard isCurrent(),!Task.isCancelled,service.userID==expected.owner,
              let io=service as? any ChatTradeReadRouting else{return false}
        let key=expected.conversation.uuidString.lowercased()
        let cached=inboxTrades[key], cachedMatch=inboxTradeMatches[key]
        // On a failed or stale receipt keep the old preview hidden instead of claiming a current status.
        hiddenTradeStatus.insert(key)
        do {
            let fresh=try await io.readTradeRoute(conversation:expected.conversation)
            guard isCurrent(),!Task.isCancelled,let fresh,let status=fresh.statusReturning(to:expected) else{return false}
            // A terminal match cannot remain a new Hype irrespective of the participant opening receipt.
            if status != "accepted" {newHypeIDs.remove(key)}
            if let cached,cachedMatch==fresh.match,inboxTradeMatches[key]==fresh.match {
                inboxTrades[key]=LegacyTradeDisplay(conversation:cached.conversation,myItem:cached.myItem,otherItem:cached.otherItem,status:status)
                hiddenTradeStatus.remove(key)
            } else if cached != nil {return false} // No proof that these names and the fresh status refer to the same match.
            return true
        }catch{return false}
    }
    func toggleArchive(){if engine.showArchive(value:!engine.archived){inboxPreviews.removeAll();inboxTrades.removeAll();inboxTradeMatches.removeAll();hiddenTradeStatus.removeAll();newHypeIDs.removeAll();didLoadInbox=false;sync()}}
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

#endif
