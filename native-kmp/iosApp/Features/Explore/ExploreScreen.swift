import SwiftUI
import AVKit
import UIKit
import Combine
import HypouShared

/// Platform view only. The shared controller owns filtering, navigation, paging, identity and retry decisions.
public struct ExploreScreen: View {
    private let controller: ExploreController
    private let demo: Bool
    @Environment(\.scenePhase) private var scenePhase
    @State private var shareSheet: ExploreSystemShare?
    @State private var bookmarks: ExploreSavedState
    @State private var showingSaved=false
    @State private var returnToSaved=false
    @State private var savedAnchor:String?
    @State private var loginPrompt=false
    @State private var loginMessage=""
    private let onGuestSeller:((ExploreAd)->Void)?
    private let onGuestOffer: ((ExploreAd)->Void)?
    private let onOffer: ((ExploreAd) -> Void)?
    @State private var state: ExploreState
    @State private var term = ""
    @State private var filters = false
    @State private var visibleAnchor: (String, Int32)?
    @State private var detailY: Int32 = 0
    @AppStorage("hypou.ios.explore.categories-price.v1") private var saved = Data()

    /// Smoke-only entry point. A live host uses init(controller:onOffer:) scoped to its signed-in identity.
    public init() {
        let c = ExploreController(port: ExploreFixturePort(pageSize: 2))
        self.init(controller: c, demo: true, onGuestSeller:nil,onGuestOffer:nil, onOffer: nil)
    }
    #if DEBUG
    /// Dedicated UI tests only. Readable demo data, no persisted filters, token, socket or network adapter.
    public init(fixturePageSize: Int32) {
        self.init(controller: ExploreController(port: ExploreFixturePort(pageSize: fixturePageSize)),
                  demo: true, onGuestSeller:nil,onGuestOffer:nil, onOffer:nil)
    }
    #endif
    public init(controller: ExploreController, onGuestSeller:((ExploreAd)->Void)? = nil,onGuestOffer: ((ExploreAd)->Void)? = nil, onOffer: ((ExploreAd) -> Void)? = nil) {
        self.init(controller: controller, demo: false, onGuestSeller:onGuestSeller,onGuestOffer:onGuestOffer, onOffer: onOffer)
    }
    private init(controller: ExploreController, demo: Bool, onGuestSeller:((ExploreAd)->Void)?,onGuestOffer:((ExploreAd)->Void)?, onOffer: ((ExploreAd) -> Void)?) {
        self.controller = controller; self.demo = demo; self.onOffer = onOffer; self.onGuestOffer=onGuestOffer;self.onGuestSeller=onGuestSeller
        _state = State(initialValue: controller.state)
        _bookmarks=State(initialValue:controller.savedItems.state)
    }

    public var body: some View {
        ZStack {
            feed.opacity(state.surface == .feed ? 1 : 0)
                .allowsHitTesting(state.surface == .feed).accessibilityHidden(state.surface != .feed)
            if state.surface != .feed {
                detail.opacity(state.surface == .detail ? 1 : 0)
                    .allowsHitTesting(state.surface == .detail).accessibilityHidden(state.surface != .detail)
            }
            if state.surface == .seller { seller }
        }
        .background(Color(uiColor: .systemBackground))
        .onAppear {
            if !demo, controller.state.feedPhase == .idle,
               let prefs=try? JSONDecoder().decode(ExploreSettings.self,from:saved) {
                controller.restorePreferences(categories:prefs.categories,minimum:prefs.minimum,maximum:prefs.maximum,condition:"",order:"recent")
            }
            controller.attach { next in
                state=next
                if let open=shareSheet, ExploreItemSharing.shared.current(controller:controller,id:open.id)?.text != open.text {
                    shareSheet=nil
                }
                guard !demo, next.feedPhase != .idle else { return }
                let q=next.criteria
                let p=ExploreSettings(categories:q.categories.sorted(),minimum:ExploreRules.shared.formatCents(cents:q.min),
                                     maximum:q.max < 0 ? "" : ExploreRules.shared.formatCents(cents:q.max))
                if (try? JSONDecoder().decode(ExploreSettings.self,from:saved)) != p, let value=try? JSONEncoder().encode(p) { saved=value }
            }
            controller.savedItems.attach { next in
                bookmarks=next
                if !next.enabled { showingSaved=false;returnToSaved=false;savedAnchor=nil }
            }
            controller.start()
            controller.savedItems.refresh()
        }
        .onDisappear { shareSheet=nil; controller.savedItems.detach(); controller.detach() }
        .task(id: watchKey) {
            guard scenePhase == .active, let id=watchedItem else {return}
            while !Task.isCancelled {
                controller.revalidateVisible(id:id)
                do {try await Task.sleep(nanoseconds:30_000_000_000)} catch { return }
            }
        }
        .onChange(of:scenePhase){ phase in if phase == .active {controller.savedItems.refresh()} }
        .onChange(of:state.surface){ surface in
            if surface == .feed && returnToSaved {
                returnToSaved=false
                if bookmarks.enabled && !state.accessDenied {controller.savedItems.openCatalog();showingSaved=true}
            }
        }
        .sheet(isPresented:$showingSaved,onDismiss:{controller.savedItems.closeCatalog()}) { savedList }
        .alert(loginMessage,isPresented:$loginPrompt){ Button("Entendi"){} }
        .sheet(item:$shareSheet) { share in NativeExploreShareSheet(share:share) }
        .sheet(isPresented: $filters) { KMPExploreFilters(controller: controller, criteria: state.criteria) }
    }
    private var watchedItem:String? {
        state.surface == .feed ? (visibleAnchor?.0 ?? state.rows.first?.id) : state.active?.id
    }
    private var watchKey:String { (scenePhase == .active ? "active:" : "paused:") + (watchedItem ?? "") }
    private var feed: some View {
        let anchorTarget=controller.restoreViewport()
        return VStack(alignment: .leading,spacing: 8) {
            HStack { Text("Explorar").font(.largeTitle.bold()); Spacer()
                if !demo && bookmarks.enabled {
                    Button { savedAnchor=nil;controller.savedItems.openCatalog();showingSaved=true } label: {
                        Image(systemName:"bookmark").frame(minWidth:44,minHeight:44)
                    }.accessibilityLabel("Itens salvos").accessibilityIdentifier("explore.saved")
                }
                ExploreFilterButton { filters = true }
            }
            if !bookmarks.message.isEmpty { Text(bookmarks.message).font(.caption).accessibilityIdentifier("explore.bookmark.error") }
            if demo { Text("Dados de demonstração").font(.caption) }
            HStack {
                TextField("Buscar anúncios",text:$term).textFieldStyle(.roundedBorder).submitLabel(.search).onSubmit { controller.search(value: term) }
                Button("Buscar") { controller.search(value: term) }
            }
            ScrollViewReader { proxy in
            ScrollView {
                LazyVStack(alignment:.leading,spacing:14) {
                    if state.feedPhase == .loading { ProgressView("Carregando…") }
                    if state.feedPhase == .failed {
                        Text(state.accessDenied ? "Acesso não confirmado. Entre novamente ou tente atualizar." : state.rows.isEmpty ? "Não foi possível carregar os anúncios." : "Sem atualização. Mostrando os anúncios já carregados.")
                        Button("Tentar novamente") { controller.retry() }
                    }
                    if state.feedPhase == .ready && state.rows.isEmpty { Text("Nenhum anúncio por aqui.") }
                    ForEach(state.rows, id: \.id) { item in
                        VStack(alignment:.leading) {
                            Button {
                                controller.anchor(id: visibleAnchor?.0 ?? item.id,offset: visibleAnchor?.1 ?? 0)
                                controller.openListing(id:item.id)
                            } label: {
                                ExploreListingLabel(name:item.name,price:ExploreRules.shared.formatCents(cents:item.cents),
                                    category:item.category,location:item.location) {
                                    if let raw=item.imageUrls.first, let url=URL(string:raw),url.scheme=="https",url.host != nil {
                                        AsyncImage(url:url) { phase in
                                            if let img=phase.image { img.resizable().scaledToFill() }
                                            else if phase.error != nil { Label("Foto indisponível",systemImage:"photo") }
                                            else { ProgressView() }
                                        }
                                    } else { ExploreNoPhoto() }
                                }
                            }.buttonStyle(.plain).accessibilityIdentifier("explore.item." + item.id)
                            HStack {
                                Button("Não tenho interesse") { controller.dismiss(id:item.id) }.frame(minHeight:44)
                                Spacer()
                                bookmarkButton(item.id)
                                shareButton(item.id)
                            }.padding(.horizontal,14)
                        }.background(Color(uiColor:.secondarySystemBackground))
                         .clipShape(RoundedRectangle(cornerRadius:18,style:.continuous))
                         .id(item.id)
                         .overlay(alignment:.topLeading) {
                             if let target=anchorTarget, target.id==item.id {
                                 Color.clear.frame(width:1,height:1)
                                    .id("explore.anchor." + item.id)
                                    .padding(.top,CGFloat(target.offset)).allowsHitTesting(false).accessibilityHidden(true)
                             }
                         }
                         .background(GeometryReader { proxy in
                             Color.clear.preference(key: FeedPositions.self, value: [item.id: proxy.frame(in: .named("exploreFeed"))])
                         })
                    }
                    if state.cursor != nil && state.feedPhase == .ready { Button("Ver mais anúncios") { controller.more() }.accessibilityIdentifier("explore.next-page") }
                }
            }.accessibilityIdentifier("explore.feed").coordinateSpace(name: "exploreFeed")
             .onPreferenceChange(FeedPositions.self) { frames in
                 guard state.surface == .feed,
                       let first = frames.filter({ $0.value.maxY > 0 }).min(by: { $0.value.minY < $1.value.minY }) else { return }
                 visibleAnchor = (first.key, Int32(clamping: Int(max(0,-first.value.minY))))
             }
             .refreshable { controller.refresh() }
             .onChange(of:state.surface) { value in
                 if value == .feed { restore(proxy) }
             }
             .onAppear { restore(proxy) }
            }
        }.padding()
    }
    private func restore(_ proxy:ScrollViewProxy) {
        guard let target=controller.restoreViewport() else {return}
        // When the original view stayed mounted, do not perturb a correct fractional offset.
        if let current=visibleAnchor,current.0==target.id,abs(current.1-target.offset)<=1 {return}
        proxy.scrollTo(target.id,anchor:.top)
        DispatchQueue.main.async {
            guard controller.state.surface == .feed, controller.restoreViewport()?.id == target.id else {return}
            proxy.scrollTo("explore.anchor." + target.id,anchor:.top)
        }
    }
    @ViewBuilder private func bookmarkButton(_ id:String) -> some View {
        if !demo && !state.accessDenied {
            Button {
                if bookmarks.enabled {controller.toggleSaved(id:id)}
                else {loginMessage="Entre na sua conta para salvar anúncios.";loginPrompt=true}
            } label: {
                Image(systemName:bookmarks.phase == .failed ? "arrow.clockwise" : bookmarks.ids.contains(id) ? "bookmark.fill" : "bookmark")
                    .frame(minWidth:44,minHeight:44)
            }
            .disabled(bookmarks.busyId != nil || bookmarks.phase == .loading)
            .accessibilityLabel(bookmarks.phase == .failed ? "Atualizar itens salvos" : bookmarks.ids.contains(id) ? "Remover dos itens salvos" : "Salvar item")
            .accessibilityIdentifier("explore.bookmark." + id)
        }
    }
    private var savedList: some View {
        NavigationView {
            ScrollViewReader { reader in
                List {
                    if !bookmarks.message.isEmpty { Text(bookmarks.message) }
                    if bookmarks.phase == .failed || bookmarks.catalogPhase == .failed {
                        Button("Atualizar itens salvos") {controller.savedItems.refresh()}
                    } else if bookmarks.catalogPhase == .ready && bookmarks.catalog.isEmpty {
                        Text("Nenhum anúncio ativo nos seus salvos.")
                    } else if bookmarks.catalogPhase == .loading || bookmarks.catalogPhase == .idle {ProgressView("Carregando salvos…")}
                    ForEach(bookmarks.catalog,id:\.id){ ad in
                        HStack {
                            Button {
                                savedAnchor=ad.id
                                controller.openSavedListing(id:ad.id)
                                if controller.state.surface == .detail {returnToSaved=true;showingSaved=false}
                            } label: {
                                VStack(alignment:.leading) {Text(ad.name).font(.headline);Text(ExploreRules.shared.formatCents(cents:ad.cents))}
                            }.buttonStyle(.borderless)
                             .accessibilityIdentifier("explore.saved.item." + ad.id)
                            Spacer()
                            bookmarkButton(ad.id).buttonStyle(.borderless)
                        }.id(ad.id)
                    }
                }.onChange(of:bookmarks.catalogPhase){ phase in if phase == .ready,let id=savedAnchor {reader.scrollTo(id,anchor:.center)} }
            }.navigationTitle("Itens salvos").toolbar {
                ToolbarItem(placement:.cancellationAction){Button("Fechar"){showingSaved=false}}
            }
        }.navigationViewStyle(.stack)
    }
    @ViewBuilder private func shareButton(_ id:String) -> some View {
        if !demo, ExploreItemSharing.shared.current(controller:controller,id:id) != nil {
            Button {
                // Re-read at tap time: do not keep an activity payload from an earlier account or listing.
                guard let item=ExploreItemSharing.shared.current(controller:controller,id:id),
                      let url=URL(string:item.url) else {return}
                shareSheet=ExploreSystemShare(id:item.itemId,title:item.title,text:item.text,url:url)
            } label: {
                Image(systemName:"square.and.arrow.up").frame(minWidth:44,minHeight:44)
            }.accessibilityLabel("Compartilhar item").accessibilityIdentifier("explore.share." + id)
        }
    }
    private var detail: some View {
        VStack(alignment:.leading,spacing:12) {
            Button("Voltar") { controller.back() }.accessibilityIdentifier("explore.back.detail")
            if state.surface == .seller || state.surfacePhase == .ready {
                if let item=state.active {
                    ScrollView {
                        VStack(alignment:.leading, spacing:12) {
                            Text(item.name).font(.largeTitle.bold()).accessibilityIdentifier("explore.detail." + item.id)
                            ForEach(Array(item.imageUrls.enumerated()),id: \.offset) { _, url in image(url) }
                            if let clip=item.video { NativeExploreVideo(clip:clip,visible:state.surface == .detail && scenePhase == .active) }
                            Text(ExploreRules.shared.formatCents(cents:item.cents)); Text(item.category); Text(item.location)
                            Text(item.bodyText).textSelection(.enabled)
                            HStack { bookmarkButton(item.id);shareButton(item.id) }
                            Button("Ver perfil do anunciante") { controller.requestSeller(detailOffset:detailY) { ad in
                                if let onGuestSeller {onGuestSeller(ad)} else {loginMessage="Entre na sua conta para ver o perfil do anunciante.";loginPrompt=true}
                            } }.accessibilityIdentifier("explore.seller.open")
                            if onOffer != nil || onGuestOffer != nil {
                                Button(state.offerPhase == .loading ? "Verificando anúncio…" : "Fazer proposta") {
                                    controller.requestOffer(ready:{ onOffer?($0) },guest:{ ad in
                                        if let onGuestOffer { onGuestOffer(ad) } else { loginMessage="Entre na sua conta para fazer uma proposta.";loginPrompt=true }
                                    })
                                }.disabled(state.offerPhase == .loading).accessibilityIdentifier("explore.offer")
                            }
                            if state.offerPhase == .failed { Text("Não foi possível verificar o anúncio. Tente fazer a proposta novamente.") }
                        }.frame(maxWidth:.infinity,alignment:.leading)
                         .background(GeometryReader { proxy in
                             Color.clear.preference(key: DetailY.self, value: proxy.frame(in:.named("exploreDetail")).minY)
                         })
                    }.coordinateSpace(name:"exploreDetail").onPreferenceChange(DetailY.self) { y in
                        if state.surface == .detail { detailY = Int32(clamping:Int(max(0,-y))) }
                    }
                }
            } else { loadStatus("Anúncio indisponível.") }
            Spacer(minLength:0)
        }.padding().frame(maxWidth:.infinity,alignment:.leading).background(Color(uiColor:.systemBackground))
    }
    private var seller: some View {
        VStack(alignment:.leading, spacing:12) {
            Button("Voltar") { controller.back() }.accessibilityIdentifier("explore.back.seller")
            ScrollView { VStack(alignment:.leading,spacing:12) {
            if let seller = state.seller, state.surfacePhase == .ready {
                Text(seller.name).font(.largeTitle.bold()).accessibilityIdentifier("explore.seller." + seller.id); Text(seller.location); Text(seller.bio)
                if let summary=state.reputation {
                    Text(summary.label())
                    if let n=summary.completed?.intValue { Text(n==1 ? "1 troca" : "\(n) trocas") }
                }
                if state.reputationPhase == .failed { Button("Tentar carregar resumo das avaliações"){controller.retryReputation()} }
                if state.reputationPhase == .loading { Text("Carregando resumo…") }
            } else { loadStatus("Perfil indisponível.") }
            }.frame(maxWidth:.infinity,alignment:.leading) }
            Spacer(minLength:0)
        }.padding().frame(maxWidth:.infinity,alignment:.leading).background(Color(uiColor:.systemBackground))
    }
    @ViewBuilder private func loadStatus(_ missing:String) -> some View {
        if state.surfacePhase == .missing { Text(missing) }
        else if state.surfacePhase == .failed { Text("Não foi possível carregar."); Button("Tentar novamente"){ controller.retry() } }
        else { ProgressView("Carregando…") }
    }
    @ViewBuilder private func image(_ raw:String) -> some View {
        if let url=URL(string:raw),url.scheme=="https",url.host != nil {
            AsyncImage(url:url){ phase in
                if let img=phase.image { img.resizable().scaledToFit() }
                else if phase.error != nil { Label("Foto indisponível",systemImage:"photo") }
                else { ProgressView() }
            }.frame(maxWidth:.infinity).frame(height:164)
        }
    }
}

private struct KMPExploreFilters: View {
    @Environment(\.dismiss) var dismiss
    let controller:ExploreController
    let criteria:ExploreCriteria
    @State var category:Set<String>
    @State var minimum:String
    @State var maximum:String
    @State var condition:String
    @State var order:String
    @State var invalid = false
    init(controller: ExploreController,criteria: ExploreCriteria) {
        self.controller=controller; self.criteria=criteria
        _category=State(initialValue:criteria.categories)
        _minimum=State(initialValue:criteria.min == 0 ? "" : ExploreRules.shared.formatCents(cents:criteria.min))
        _maximum=State(initialValue:criteria.max < 0 ? "" : ExploreRules.shared.formatCents(cents:criteria.max))
        _condition=State(initialValue:criteria.condition); _order=State(initialValue:criteria.order)
    }
    var body:some View {
        NavigationView {
            Form {
                Section("Categorias") {
                    ForEach(ExploreRules.shared.categories,id:\.self){ value in
                        Toggle(value,isOn:Binding(get:{category.contains(value)},set:{ if $0 {category.insert(value)} else {category.remove(value)} }))
                    }
                }
                Section("Faixa de valor") { TextField("Mínimo",text:$minimum).keyboardType(.decimalPad); TextField("Máximo",text:$maximum).keyboardType(.decimalPad) }
                Picker("Condição",selection:$condition) {
                    Text("Todas").tag(""); Text("Novo").tag("new");Text("Seminovo").tag("like_new");Text("Usado").tag("used");Text("Bem usado").tag("worn")
                }
                Picker("Ordem",selection:$order){Text("Recentes").tag("recent");Text("Menor valor").tag("price_asc");Text("Maior valor").tag("price_desc")}
                if invalid { Text("Confira a faixa de valores.").foregroundColor(.red) }
            }.navigationTitle("Filtros").navigationBarTitleDisplayMode(.inline).toolbar {
                ToolbarItem(placement:.cancellationAction){Button("Cancelar"){dismiss()}}
                ToolbarItem(placement:.confirmationAction){Button("Aplicar"){
                    if controller.filters(term:criteria.term,categories:Array(category),minimum:minimum,maximum:maximum,condition:condition,order:order){dismiss()} else {invalid=true}
                }}
            }
        }.navigationViewStyle(.stack)
    }
}

private struct FeedPositions: PreferenceKey {
    static let defaultValue: [String:CGRect] = [:]
    static func reduce(value: inout [String:CGRect],nextValue:()->[String:CGRect]) {
        value.merge(nextValue(),uniquingKeysWith:{ _,new in new })
    }
}
private struct DetailY: PreferenceKey {
    static let defaultValue = CGFloat.zero
    static func reduce(value: inout CGFloat,nextValue:()->CGFloat) { value = nextValue() }
}

private struct ExploreSettings:Codable,Equatable {let categories:[String];let minimum:String;let maximum:String}

private struct NativeExploreVideo: View {
    let clip:ExploreVideo
    let visible:Bool
    @State private var player:AVPlayer?
    @State private var failed=false
    var body:some View {
        VStack {
            if let player {
                VideoPlayer(player:player).frame(height:190)
                    .onReceive(NotificationCenter.default.publisher(for:.AVPlayerItemDidPlayToEndTime,object:player.currentItem)) { _ in
                        if visible { player.seek(to:.zero); player.play() }
                    }
                    .onReceive(NotificationCenter.default.publisher(for:.AVPlayerItemFailedToPlayToEndTime,object:player.currentItem)) { _ in
                        stop(); failed=true
                    }
                Button("Fechar vídeo"){ stop() }
            } else {
                if let poster=clip.poster,let url=URL(string:poster),url.scheme=="https" {
                    AsyncImage(url:url) { img in img.resizable().scaledToFit() } placeholder:{ Color.clear }
                        .frame(maxHeight:130).accessibilityHidden(true)
                }
                Button(failed ? "Tentar reproduzir o vídeo" : "Reproduzir vídeo") {
                    guard visible,let url=URL(string:clip.source),url.scheme=="https",url.user==nil else {return}
                    failed=false
                    let p=AVPlayer(url:url); p.isMuted=true; player=p; p.play()
                }.accessibilityIdentifier("explore.video.play")
            }
        }.onChange(of:visible) { if !$0 {stop()} }.onDisappear{ stop() }
    }
    private func stop(){ player?.pause();player?.replaceCurrentItem(with:nil);player=nil }
}

private struct ExploreSystemShare: Identifiable {
    let id:String
    let title:String
    let text:String
    let url:URL
}
/// Only when tapped, never chooses a recipient or sends automatically; cancel dismisses normally.
private struct NativeExploreShareSheet: UIViewControllerRepresentable {
    let share:ExploreSystemShare
    func makeUIViewController(context:Context) -> UIActivityViewController {
        UIActivityViewController(activityItems:[ExploreShareMessage(share.title,share.text),share.url],applicationActivities:nil)
    }
    func updateUIViewController(_ uiViewController:UIActivityViewController,context:Context) {}
}
private final class ExploreShareMessage:NSObject,UIActivityItemSource {
    let subject:String
    let message:String
    init(_ subject:String,_ message:String){self.subject=subject;self.message=message}
    func activityViewControllerPlaceholderItem(_ activityViewController:UIActivityViewController)->Any {message}
    func activityViewController(_ activityViewController:UIActivityViewController,itemForActivityType activityType:UIActivity.ActivityType?)->Any? {message}
    func activityViewController(_ activityViewController:UIActivityViewController,subjectForActivityType activityType:UIActivity.ActivityType?)->String {subject}
}
