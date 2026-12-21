#if os(iOS)
import SwiftUI
import HypouShared
import HypouMarket

/// SwiftUI behaves like a native feature; shared Kotlin owns operations and state transitions.
/// The no-argument entry point is explicitly LOCAL, with no account or network fallback.
public struct MarketScreen: View {
    private let adapter: KmpMarketAdapter
    private let fixture: Bool
    private let outbox: DurableMarketplace?
    public init() { self.adapter = KmpMarketAdapter(repository: MarketFixture(), stage: { _,_ in }); fixture = true; outbox=nil }
    public init(repository: any MarketRepository, stagePhoto: @escaping (String, Data) throws -> Void) {
        self.adapter = KmpMarketAdapter(repository: repository, stage: stagePhoto); fixture=false; outbox=repository as? DurableMarketplace
    }
    public var body: some View {
        VStack(spacing:0) {
            if fixture { Text("Demonstração local · dados de exemplo").font(.caption).foregroundColor(.secondary) }
            if let outbox { PendingMarketAttempts(outbox:outbox) }
            MarketRootView(service: adapter)
        }
    }
}
private struct PendingMarketAttempts: View {
    let outbox: DurableMarketplace
    @State private var open=false
    var body: some View {
        Button("Envios neste aparelho") { open=true }.sheet(isPresented:$open) { PendingMarketList(outbox:outbox) }
    }
}
private struct PendingMarketList: View {
    let outbox:DurableMarketplace
    @Environment(\.dismiss) var dismiss
    @State private var rows:[MarketPendingAttempt]=[], selected:MarketPendingAttempt?, confirmation=false, busy=false, errorText:String?
    var body: some View {
        NavigationView { List {
            if rows.isEmpty {Text("Nenhum envio salvo neste aparelho.")}
            ForEach(rows,id:\.key) { row in Button {selected=row;confirmation=true} label:{VStack(alignment:.leading){
                Text(row.label);Text(row.completed ? "Concluído · limpar comprovante":"Retomar envio").font(.caption)
            }}.disabled(busy) }
            if let errorText {Text(errorText)}
        }.navigationTitle("Envios neste aparelho").toolbar{Button("Fechar"){dismiss()}.disabled(busy)}
        .onAppear {reload()}
        .alert(selected?.completed==true ? "Limpar este comprovante?":"Retomar este envio?", isPresented:$confirmation) {
            Button("Voltar",role:.cancel) {}
            Button("Confirmar"){Task {await perform()}}
        } message:{ Text(selected?.completed==true ? "Isso libera os arquivos locais sem alterar o anúncio ou proposta." : "Você autoriza o envio dos dados salvos e, para anúncios, das fotos para análise por IA.") }
        }.navigationViewStyle(.stack)
    }
    private func reload(){do{rows=try outbox.pending()}catch{errorText=error.localizedDescription}}
    @MainActor private func perform() async {
        guard !busy,let selected else{return};busy=true;defer{busy=false;reload()}
        do { if selected.completed { _=try await outbox.acknowledge(key:selected.key) }
            else { let result=try await outbox.resume(key:selected.key,userConfirmed:true);errorText=result.detail.isEmpty ? result.state:result.detail }
        } catch {errorText=error.localizedDescription}
    }
}
public struct MarketProposalScreen: View {
    let target:UUID, adapter:KmpMarketAdapter
    public init(target:UUID, repository:any MarketRepository, stagePhoto:@escaping (String,Data)throws->Void) {
        self.target=target; self.adapter=KmpMarketAdapter(repository:repository,stage:stagePhoto)
    }
    public var body: some View { MarketOfferView(target:target,service:adapter) }
}
private final class KmpMarketAdapter: HypouMarket.MarketplaceService, HypouMarket.MarketPhotoPreviewProviding {
    func previews(for item:UUID) async throws -> [UUID:URL] {
        guard let source=repository as? any MarketPreviewSource else {return [:]}
        let signed=try await source.previews(itemId:item.uuidString.lowercased())
        var result:[UUID:URL]=[:]
        for (key,value) in signed { if let id=UUID(uuidString:key),let url=URL(string:value),url.scheme=="https"{result[id]=url} }
        return result
    }
    let repository:any MarketRepository, stage:(String,Data)throws->Void
    init(repository:any MarketRepository,stage:@escaping(String,Data)throws->Void) {self.repository=repository;self.stage=stage}
    func listings() async throws -> [HypouMarket.ListingDraft] {
        try await repository.listings().map { row in
            guard let id=UUID(uuidString:row.id) else {throw HypouMarket.MarketError("Anúncio inválido.")}
            var d=HypouMarket.ListingDraft();d.id=id;d.name=row.name;d.description=row.detailsText;d.category=row.category
            d.location=row.location;d.condition=HypouMarket.ListingCondition(rawValue:row.condition) ?? .used
            d.stock=Int(row.stock);d.priceCents=Int(row.priceCents);d.marginUp=Int(row.marginUp);d.marginDown=Int(row.marginDown);d.isEdit=true;d.editContext=row.editContext
            d.photos=try row.photos.map { p in
                guard let id=UUID(uuidString:p.id) else {throw HypouMarket.MarketError("Foto inválida.")}
                return HypouMarket.ListingPhoto(id:id,remoteURL:"photo:"+p.id)
            };return d
        }
    }
    private func listing(_ d:HypouMarket.ListingDraft, prepare:Bool) throws -> HypouShared.MarketListing {
        // The display form is validated again by the shared domain prior to transport.
        try d.validate(requireConsent: !(d.isEdit && d.editContext != nil))
        let photos=try d.photos.map { p -> HypouShared.MarketPhoto in
            if prepare,let jpeg=p.jpeg {try stage(p.id.uuidString.lowercased(),jpeg)}
            return HypouShared.MarketPhoto(id:p.id.uuidString.lowercased(),existing:p.jpeg==nil,jpegBytes:Int32(p.jpeg?.count ?? 0))
        }
        return HypouShared.MarketListing(id:d.id.uuidString.lowercased(),name:d.name,detailsText:d.description,category:d.category,condition:d.condition.rawValue,
            location:d.location,priceCents:Int32(d.priceCents),stock:Int32(d.stock),photos:photos,consent:d.consent,marginDown:Int32(d.marginDown),marginUp:Int32(d.marginUp),editing:d.isEdit,editContext:d.editContext)
    }
    func review(_ d:HypouMarket.ListingDraft) async throws -> HypouMarket.PriceReview {
        let result=try await repository.price(listing:listing(d,prepare:false));return .init(warning:result.warning)
    }
    func save(_ d:HypouMarket.ListingDraft) async throws -> HypouMarket.ListingResult {
        let result=try await repository.save(listing:listing(d,prepare:true))
        switch result.state {case "approved":return .approved;case "queued":return .queued;case "saved":return .saved;case "rejected":return .rejected(result.reason);default:throw HypouMarket.MarketError("Resultado de análise desconhecido.")}
    }
    func wishes() async throws -> [HypouMarket.TradeWish] {
        try await repository.wishes().map { w in
            guard let id=UUID(uuidString:w.id) else {throw HypouMarket.MarketError("Desejo inválido.")}
            var value=HypouMarket.TradeWish();value.id=id;value.name=w.name;value.details=w.details;value.version=w.version;return value
        }
    }
    func saveWish(_ w:HypouMarket.TradeWish) async throws {
        _=try await repository.saveWish(wish:HypouShared.MarketWish(id:w.id.uuidString.lowercased(),name:w.name,details:w.details,version:w.version))
    }
    func trades() async throws -> [HypouMarket.Trade] {
        try await repository.trades().map { t in
            guard let id=UUID(uuidString:t.id) else {throw HypouMarket.MarketError("Negociação inválida.")}
            return HypouMarket.Trade(id:id,title:t.title,status:t.status,sideA:t.sideA,confirmedA:t.confirmedA,confirmedB:t.confirmedB)
        }
    }
    func offer(_ o:HypouMarket.MarketOffer) async throws -> UUID {
        let items=o.lines.map { HypouShared.MarketOfferLine(id:$0.id.uuidString.lowercased(),quantity:Int32($0.quantity)) }
        let value=try await repository.submit(offer:HypouShared.MarketOffer(requestId:o.requestID.uuidString.lowercased(),target:o.target.uuidString.lowercased(),lines:items,cash:Int32(o.cash)))
        guard let id=UUID(uuidString:value) else {throw HypouMarket.MarketError("Comprovante inválido.")};return id
    }
    func act(_ action:HypouMarket.TradeAction,on t:HypouMarket.Trade) async throws {
        let a:HypouShared.MarketAction
        switch action {case .accept:a = .accept;case .reject:a = .reject;case .cancel:a = .cancel;case .confirm:a = .confirm}
        _=try await repository.act(action:a,trade:HypouShared.MarketTrade(id:t.id.uuidString.lowercased(),title:t.title,status:t.status,sideA:t.sideA,confirmedA:t.confirmedA,confirmedB:t.confirmedB))
    }
}
#endif
