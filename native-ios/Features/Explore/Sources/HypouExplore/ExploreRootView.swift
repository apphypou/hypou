#if os(iOS)
import SwiftUI

/// Host once per signed-in identity. The no-argument entry is for smoke tests/previews only.
@MainActor public struct ExploreRootView: View {
    private let service: any ExploreServing
    private let fixture: Bool
    @State private var feed = ExploreFeed()
    @State private var query = ExploreQuery()
    @State private var search = ""
    @State private var filtering = false
    @State private var detail: ExploreListing?
    @State private var loading = false
    @State private var failed = false
    @State private var generation = UUID()
    @State private var moreFailed = false
    @State private var restoredFilters = false
    @AppStorage("hypou.ios.explore.filters.v1") private var storedFilters = Data()

    public init() { service = ExploreFixtureService.smoke; fixture = true }
    public init(service: any ExploreServing) { self.service = service; fixture = false }

    public var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack {
                Text("Explorar").font(.largeTitle.bold()).accessibilityAddTraits(.isHeader)
                Spacer()
                Button { filtering = true } label: { Image(systemName: "slider.horizontal.3").frame(minWidth: 44,minHeight: 44) }
                    .accessibilityLabel("Filtros e ordenação")
            }.padding(.horizontal)
            HStack {
                Image(systemName: "magnifyingglass").foregroundColor(.secondary)
                TextField("Buscar anúncios", text: $search).submitLabel(.search)
                    .onSubmit { var next = query; next.term = search; set(next) }
                if !search.isEmpty {
                    Button { search = ""; var next = query; next.term = ""; set(next) } label: { Image(systemName: "xmark.circle.fill") }
                        .accessibilityLabel("Limpar busca")
                }
            }.padding(10).background(.thinMaterial, in: RoundedRectangle(cornerRadius: 12)).padding(.horizontal)
            if fixture { Text("Dados de demonstração").font(.caption).foregroundColor(.secondary).padding(.horizontal) }
            ScrollView {
                LazyVStack(alignment: .leading, spacing: 14) {
                    if failed {
                        VStack(alignment: .leading) {
                            Text(feed.items.isEmpty ? "Não foi possível carregar os anúncios." : "Sem atualização. Mostrando os anúncios já carregados.")
                            Button("Tentar novamente") { Task { await load(replacing: !moreFailed) } }
                        }.padding().accessibilityIdentifier("explore.network-error")
                    }
                    ForEach(feed.items) { item in
                        VStack(alignment: .leading, spacing: 6) {
                            Button {
                                feed.focus(item.id)
                                detail = item
                            } label: {
                                VStack(alignment: .leading,spacing: 6) {
                                    ExplorePhoto(url: item.images.first)
                                    Text(item.name).font(.title3.bold())
                                    Text(brl(item.cents)).font(.headline)
                                    Text([item.category,item.location].filter { !$0.isEmpty }.joined(separator: " · ")).font(.subheadline).foregroundColor(.secondary)
                                }.frame(maxWidth: .infinity, alignment: .leading).contentShape(Rectangle())
                            }.buttonStyle(.plain).accessibilityIdentifier("explore.item." + item.id.uuidString)
                            Button("Não tenho interesse") { feed.dismiss(item.id) }.font(.subheadline).padding(.vertical,5)
                        }.padding().background(Color(uiColor: .secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 16))
                    }
                    if loading { ProgressView("Carregando anúncios…").padding() }
                    if !loading && !failed && feed.loaded && feed.items.isEmpty {
                        Text("Nenhum anúncio por aqui.").font(.headline)
                        Text("Experimente outros filtros ou faça uma nova busca.").foregroundColor(.secondary)
                    }
                    if feed.next != nil && !loading && !failed {
                        Button("Ver mais anúncios") { Task { await load(replacing: false) } }.padding(.vertical)
                    }
                }.padding(.horizontal)
            }.refreshable { await load(replacing: true) }
        }
        .background(Color(uiColor: .systemGroupedBackground))
        .task {
            if !restoredFilters {
                restoredFilters = true
                if !fixture, let previous = try? JSONDecoder().decode(ExploreQuery.self, from: storedFilters) {
                    query = previous; search = previous.term
                }
            }
            if !feed.loaded && !loading { await load(replacing: true) }
        }
        .sheet(isPresented: $filtering) { ExploreFilterForm(query: query) { set($0) } }
        // Sheets leave the original ScrollView mounted at its exact offset, even when a seller is opened.
        .sheet(item: $detail) { item in
            ExploreDetail(id: item.id, service: service) { feed.dismiss(item.id); detail = nil }
        }
    }
    private func set(_ newQuery: ExploreQuery) {
        guard newQuery != query else { return }
        query = newQuery
        if !fixture { var prefs = newQuery; prefs.term = ""; storedFilters = (try? JSONEncoder().encode(prefs)) ?? Data() }
        generation = UUID(); loading = false; failed = false; feed.newQuery()
        Task { await load(replacing: true) }
    }
    private func load(replacing: Bool) async {
        guard !loading, replacing || feed.next != nil else { return }
        let token = generation
        loading = true; failed = false
        defer { if token == generation { loading = false } }
        do {
            let result = try await service.page(query, after: replacing ? nil : feed.next)
            guard token == generation, !Task.isCancelled else { return }
            feed.apply(result, replacing: replacing)
        } catch {
            guard token == generation, !Task.isCancelled else { return }
            failed = true; moreFailed = !replacing
        }
    }
}

private func brl(_ cents: Int) -> String {
    let number = NumberFormatter()
    number.locale = Locale(identifier: "pt_BR"); number.numberStyle = .currency; number.currencyCode = "BRL"
    return number.string(from: NSDecimalNumber(value: cents).dividing(by: 100)) ?? "R$ –"
}

private struct ExplorePhoto: View {
    let url: URL?
    var body: some View {
        Group {
            if let url {
                AsyncImage(url: url) { phase in
                    if let image = phase.image { image.resizable().scaledToFit() }
                    else if phase.error != nil { placeholder }
                    else { ProgressView("Carregando imagem") }
                }
            } else { placeholder }
        }.frame(maxWidth: .infinity).frame(height: 168)
         .background(Color.secondary.opacity(0.08), in: RoundedRectangle(cornerRadius: 10))
    }
    private var placeholder: some View { Image(systemName: "photo").font(.largeTitle).foregroundColor(.secondary).accessibilityLabel("Foto indisponível") }
}

private struct ExploreDetail: View {
    let id: UUID
    let service: any ExploreServing
    let continueBrowsing: () -> Void
    @Environment(\.dismiss) var dismiss
    @State private var item: ExploreListing?
    @State private var status = LoadStatus.loading
    @State private var retry = 0
    var body: some View {
        NavigationView {
            Group {
                switch status {
                case .loading: ProgressView("Carregando anúncio…")
                case .missing:
                    VStack { Text("Este anúncio não está mais disponível."); Button("Continuar explorando",action: continueBrowsing) }
                case .failed:
                    VStack { Text("Não foi possível verificar o anúncio."); Button("Tentar novamente") { retry += 1 } }
                case .ready:
                    if let item {
                        ScrollView {
                            VStack(alignment: .leading, spacing: 12) {
                                if item.images.count > 1 {
                                    TabView { ForEach(Array(item.images.enumerated()), id: \.offset) { _, url in ExplorePhoto(url: url) } }
                                        .tabViewStyle(.page).frame(height: 175)
                                } else { ExplorePhoto(url: item.images.first) }
                                Text(item.name).font(.largeTitle.bold())
                                Text(brl(item.cents)).font(.title2)
                                Text(item.category)
                                if let c = item.condition, let label = ExploreQuery.conditions[c] { Text(label) }
                                if !item.location.isEmpty { Label(item.location, systemImage: "mappin") }
                                if !item.description.isEmpty { Text(item.description) }
                                NavigationLink(destination: ExploreSellerView(id: item.sellerID, service: service)) {
                                    Label("Ver perfil do anunciante", systemImage: "person.crop.circle")
                                }.padding(.vertical,8)
                            }.padding().frame(maxWidth: .infinity,alignment: .leading)
                        }
                    }
                }
            }
            .navigationTitle("Anúncio").navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Fechar") { dismiss() } } }
            .task(id: retry) {
                if case .ready = status { return }
                status = .loading
                do {
                    let fresh = try await service.listing(id: id)
                    guard !Task.isCancelled else { return }
                    item = fresh; status = fresh == nil ? .missing : .ready
                } catch { if !Task.isCancelled { status = .failed } }
            }
        }.navigationViewStyle(.stack)
    }
}
private enum LoadStatus { case loading, missing, failed, ready }

private struct ExploreSellerView: View {
    let id: UUID
    let service: any ExploreServing
    @State private var seller: ExploreSeller?
    @State private var status = LoadStatus.loading
    @State private var retry = 0
    var body: some View {
        Group {
            switch status {
            case .loading: ProgressView("Carregando perfil…")
            case .missing: Text("Perfil indisponível.")
            case .failed: VStack { Text("Não foi possível carregar o perfil."); Button("Tentar novamente") { retry += 1 } }
            case .ready:
                if let seller {
                    ScrollView {
                        VStack(alignment: .leading, spacing: 12) {
                            Image(systemName: "person.crop.circle").font(.largeTitle).accessibilityHidden(true)
                            Text(seller.name).font(.largeTitle.bold())
                            if !seller.location.isEmpty { Label(seller.location, systemImage: "mappin") }
                            if !seller.biography.isEmpty { Text(seller.biography) }
                        }.padding().frame(maxWidth: .infinity, alignment: .leading)
                    }
                }
            }
        }
        .navigationTitle("Anunciante").navigationBarTitleDisplayMode(.inline)
        .task(id: retry) {
            status = .loading
            do {
                let result = try await service.seller(id: id)
                guard !Task.isCancelled else { return }
                seller = result; status = result == nil ? .missing : .ready
            } catch { if !Task.isCancelled { status = .failed } }
        }
    }
}

private struct ExploreFilterForm: View {
    @Environment(\.dismiss) var dismiss
    @State private var draft: ExploreQuery
    @State private var minimum: String
    @State private var maximum: String
    @State private var invalid = false
    let accept: (ExploreQuery) -> Void
    init(query: ExploreQuery, accept: @escaping (ExploreQuery) -> Void) {
        _draft = State(initialValue: query); self.accept = accept
        _minimum = State(initialValue: query.minimum == 0 ? "" : brl(query.minimum))
        _maximum = State(initialValue: query.maximum.map(brl) ?? "")
    }
    var body: some View {
        NavigationView {
            Form {
                Section("Categorias") {
                    ForEach(ExploreQuery.categoryOptions, id: \.self) { category in
                        Toggle(category,isOn: Binding(get: { draft.categories.contains(category) },set: {
                            if $0 { draft.categories.insert(category) } else { draft.categories.remove(category) }
                        }))
                    }
                }
                Section("Faixa de valor") {
                    TextField("Mínimo (R$)",text: $minimum).keyboardType(.decimalPad)
                    TextField("Máximo (sem limite)",text: $maximum).keyboardType(.decimalPad)
                    if invalid { Text("Confira os valores: o máximo não pode ser menor que o mínimo.").foregroundColor(.red) }
                }
                Picker("Condição",selection: $draft.condition) {
                    Text("Todas").tag(String?.none)
                    ForEach(["new","like_new","used","worn"], id: \.self) { option in Text(ExploreQuery.conditions[option] ?? option).tag(Optional(option)) }
                }
                Picker("Ordenar",selection: $draft.order) {
                    ForEach(ExploreOrder.allCases,id: \.self) { x in Text(x.rawValue).tag(x) }
                }
            }
            .navigationTitle("Filtros").navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancelar") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Aplicar") {
                        let minValue = minimum.isEmpty ? 0 : ExploreQuery.parseCents(minimum)
                        let maxValue = maximum.isEmpty ? nil : ExploreQuery.parseCents(maximum)
                        guard let minValue, maximum.isEmpty || maxValue != nil, maxValue.map({ $0 >= minValue }) ?? true else { invalid = true; return }
                        draft.minimum = minValue; draft.maximum = maxValue; accept(draft); dismiss()
                    }
                }
            }
        }.navigationViewStyle(.stack)
    }
}
#endif
