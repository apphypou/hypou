#if os(iOS)
import SwiftUI
import HypouShared
import HypouMarket

/// SwiftUI behaves like a native feature; shared Kotlin owns operations and state transitions.
/// The no-argument entry point is explicitly LOCAL, with no account or network fallback.
public struct MarketScreen: View {
    private let adapter: KmpMarketAdapter
    @State private var selectedTrade: SelectedContract?
    @State private var managingWishes=false
    private var wishesRoute:(()->Void)?{adapter.repository is any MarketWishManagement ? {managingWishes=true}:nil}
    private let onListingRemoved:((UUID)->Void)?
    private let fixture: Bool
    private let outbox: DurableMarketplace?
    public init() { self.adapter = KmpMarketAdapter(repository: MarketFixture(), stage: { _,_ in }); fixture = true; outbox=nil;onListingRemoved=nil }
    public init(repository: any MarketRepository, stagePhoto: @escaping (String, Data) throws -> Void,onListingRemoved:((UUID)->Void)?=nil) {
        self.adapter = KmpMarketAdapter(repository: repository, stage: stagePhoto); fixture=false; outbox=repository as? DurableMarketplace;self.onListingRemoved=onListingRemoved
    }
    public var body: some View {
        VStack(spacing:0) {
            if fixture { Text("Demonstração local · dados de exemplo").font(.caption).foregroundColor(.secondary) }
            if let outbox { PendingMarketAttempts(outbox:outbox) }
            if let source=adapter.repository as? any MarketTradeDetailsSource {
                MarketRootView(service:adapter,showTradeDetail:{selectedTrade=SelectedContract(id:$0)},showWishes:wishesRoute,onListingRemoved:onListingRemoved)
                  .sheet(item:$selectedTrade){ pick in MarketContractSheet(id:pick.id,source:source) }
            } else { MarketRootView(service:adapter,showWishes:wishesRoute,onListingRemoved:onListingRemoved) }
        }.sheet(isPresented:$managingWishes){NavigationView{MarketWishesScreen(repository:adapter.repository).toolbar{Button("Fechar"){managingWishes=false}}}.navigationViewStyle(.stack)}
    }
}
private struct SelectedContract: Identifiable {let id:UUID}
private struct MarketContractSheet:View {
    let id:UUID, source:any MarketTradeDetailsSource
    @Environment(\.dismiss) private var dismiss
    @State private var detail:MarketTradeDetail?
    @State private var message="Carregando negociação…"
    @State private var refresh=0
    var body:some View { NavigationView {List {
        if !message.isEmpty{Text(message)}
        if let d=detail {
            MarketReviewContent(content:presentation(d))
            if d.status=="completed", let ratings=source as? any MarketRatingSource { MarketRatingSection(id:id,source:ratings).id(id) }
        }
        Button("Recarregar detalhes"){refresh+=1}
    }.navigationTitle("Detalhes da negociação").toolbar{ToolbarItem(placement:.cancellationAction){Button("Voltar"){dismiss()}}} }
    .navigationViewStyle(.stack).task(id:refresh){await load()} }
    private func presentation(_ d:MarketTradeDetail)->MarketReviewPresentation {
        func side(_ lines:[MarketContractLine],_ cash:Int32,_ mine:Bool)->[String]{
            var rows=lines.map{d.describe(line:$0)}
            if cash>0 {rows.append("Dinheiro combinado: "+d.money(cents:Int64(cash)))}
            if rows.isEmpty {rows.append("Nenhum item ou valor identificado.")}
            rows.append(d.subtotalText(isMine:mine));return rows
        }
        var notices=[d.confirmations,d.closure].compactMap{$0}
        if d.unassignedCash>0 {notices.append("Valor sem pagador identificado: "+d.money(cents:Int64(d.unassignedCash)))}
        return MarketReviewPresentation(status:d.statusText,mine:side(d.mine,d.myCash,true),theirs:side(d.theirs,d.theirCash,false),notices:notices)
    }
    @MainActor private func load()async {detail=nil;message="Carregando negociação…"
        do {let d=try await source.tradeDetail(id:id.uuidString.lowercased());try Task.checkCancellation();detail=d;message=d==nil ? "Negociação não encontrada." : ""}
        catch{if !Task.isCancelled{message="Não foi possível carregar a negociação."}}
    }
}
/// Reads an existing receipt first; never posts on appearance, selection, dismissal or retry.
private struct MarketRatingSection:View {
    let id:UUID,source:any MarketRatingSource
    @Environment(\.accessibilityReduceTransparency) private var reduceTransparency
    @State private var context:MarketRatingContext?
    @State private var saved:MarketRating?
    @State private var score=0
    @State private var comment=""
    @State private var message=""
    @State private var editing=false
    @State private var busy=false
    @State private var revision=0
    var body:some View {Section("Avaliação da negociação") {
        if let saved {
            Label("Sua avaliação: "+String(saved.score)+" de 5 estrelas",systemImage:"star.fill").accessibilityIdentifier("market.rating.receipt")
            if let comment=saved.comment {Text(comment)}
        }else if context != nil {
            if editing {
                Picker("Nota", selection:$score) {Text("Escolher").tag(0);ForEach(1...5,id:\.self){value in Text(String(value)+(value==1 ? " estrela" : " estrelas")).tag(value)}}
                    .accessibilityIdentifier("market.rating.score")
                TextField("Comentário opcional",text:$comment).accessibilityIdentifier("market.rating.comment")
                Text(String(comment.utf16.count)+"/300").font(.caption)
                if comment.utf16.count>300 {Text("Reduza o comentário para até 300 caracteres.")}
                primary.disabled(busy || score==0 || comment.utf16.count>300)
                Button("Voltar sem avaliar"){editing=false;score=0;comment=""}.disabled(busy)
            }else{Button("Avaliar negociação"){editing=true}.accessibilityIdentifier("market.rating.open")}
        }
        if busy {ProgressView("Conferindo avaliação")}
        if !message.isEmpty {Text(message);Button("Verificar avaliação"){revision+=1}.disabled(busy)}
    }.task(id:revision){await reload()} }
    private var submitButton:some View {Button {Task{await send()}} label:{Label("Enviar avaliação",systemImage:"star").frame(minHeight:44)}.accessibilityIdentifier("market.rating.send")}
    @ViewBuilder private var primary:some View {
        #if compiler(>=6.2)
        if #available(iOS 26.0,*), !reduceTransparency {submitButton.buttonStyle(.glassProminent)}
        else {submitButton.buttonStyle(.borderedProminent)}
        #else
        submitButton.buttonStyle(.borderedProminent)
        #endif
    }
    @MainActor private func reload()async {guard !busy else{return};busy=true;defer{busy=false}
        do{let value=try await source.ratingContext(id:id.uuidString.lowercased());try Task.checkCancellation()
            context=value;saved=value.previous;message=""}
        catch{if !Task.isCancelled{message="Não foi possível conferir sua avaliação."}}
    }
    @MainActor private func send()async {guard !busy,let review=context,saved==nil,score>0 else{return};busy=true;defer{busy=false}
        do{let value=try await source.sendRating(review:review,score:Int32(score),comment:comment);try Task.checkCancellation()
            saved=value;editing=false;message=""}
        catch{if !Task.isCancelled{message="Avaliação não confirmada. Verifique antes de tentar novamente."}}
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
    @State private var rows:[MarketPendingAttempt]=[]
    @State private var selected:MarketPendingAttempt?
    @State private var confirmation=false
    @State private var busy=false
    @State private var errorText:String?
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
private struct MarketProposalViewKey: Hashable {let target:UUID, seller:UUID?, source:ObjectIdentifier}
public struct MarketProposalScreen: View {
    private let target:UUID, expectedSeller:UUID?, repository:any MarketRepository, stagePhoto:(String,Data)throws->Void
    public init(target:UUID,expectedSeller:UUID?=nil,repository:any MarketRepository,stagePhoto:@escaping(String,Data)throws->Void){
        self.target=target;self.expectedSeller=expectedSeller;self.repository=repository;self.stagePhoto=stagePhoto
    }
    public var body:some View {
        MarketProposalSession(target:target,expectedSeller:expectedSeller,repository:repository,stagePhoto:stagePhoto)
            .id(MarketProposalViewKey(target:target,seller:expectedSeller,source:ObjectIdentifier(repository as AnyObject)))
    }
}
private struct MarketProposalSession: View {
    let target:UUID, source:(any MarketProposals)?, adapter:KmpMarketAdapter, expectedSeller:UUID?
    @Environment(\.dismiss) private var dismiss
    @State private var review:MarketProposalContext?
    @State private var quantities:[String:Int]=[:]
    @State private var cash=""
    @State private var attempt=UUID()
    @State private var busy=false
    @State private var flow=MarketProposalReviewFlow()
    private var sent:Bool {flow.phase == .sent}
    @State private var message:String?
    @State private var creating=false
    @State private var checkedSeller:String?
    init(target:UUID, expectedSeller:UUID?=nil, repository:any MarketRepository, stagePhoto:@escaping (String,Data)throws->Void) {
        self.target=target;self.expectedSeller=expectedSeller;self.source=repository as? any MarketProposals;self.adapter=KmpMarketAdapter(repository:repository,stage:stagePhoto)
    }
    private func money(_ cents:Int64)->String { String(format:"R$ %lld,%02lld",cents/100,cents%100) }
    private var lines:[HypouShared.MarketOfferLine] {quantities.sorted{$0.key<$1.key}.map{HypouShared.MarketOfferLine(id:$0.key,quantity:Int32($0.value))}}
    private var cents:Int32 {if cash.trimmingCharacters(in:.whitespacesAndNewlines).isEmpty{return 0};return MarketRules.shared.cents(text:cash)?.int32Value ?? -1}
    var body: some View {Form {
        if flow.phase != .draft { MarketProposalReviewContent(flow:flow,send:{Task{await confirm()}},edit:{flow.edit()}) }
        else if let review {
            Section("Anúncio selecionado") { Text(review.target.name).bold().accessibilityIdentifier("market.proposal.target");Text(money(Int64(review.target.priceCents)))
                Text("Faixa: "+money(review.target.minCents)+" a "+money(review.target.maxCents)) }
            Section("Seus itens disponíveis") {
                if !review.inventoryAvailable {Text("Estoque indisponível; você ainda pode oferecer só dinheiro.")}
                ForEach(review.inventory,id:\.id){ item in
                    Stepper(item.name+" · "+money(Int64(item.unitCents))+" × "+String(quantities[item.id] ?? 0),
                        value:Binding(get:{quantities[item.id] ?? 0},set:{value in
                            if value==0 {quantities.removeValue(forKey:item.id)}else{quantities[item.id]=value};attempt=UUID()
                        }),in:0...max(0,Int(item.available)))
                        .disabled(quantities[item.id]==nil && quantities.count>=3)
                }
                Button("Cadastrar um item para oferecer"){creating=true}
                if !quantities.isEmpty {Button("Limpar seleção"){quantities.removeAll();attempt=UUID()}}
            }.disabled(busy || sent)
            Section("Oferta") { TextField("Dinheiro em reais",text:$cash).accessibilityIdentifier("market.proposal.cash").keyboardType(.decimalPad)
                .onChange(of:cash){_ in attempt=UUID()}.disabled(busy || sent)
                Text("O Hypou não processa pagamentos. Este valor registra o combinado.").font(.caption)
                let value=review.assess(lines:lines,cashCents:cents)
                Text("Total: "+money(value.totalCents)+" · "+value.notice)
                Button("Revisar proposta"){openReview(review)}.accessibilityIdentifier("market.proposal.review").disabled(busy || sent || !value.enabled)
            }
        }
        if busy {ProgressView("Conferindo proposta")};if let message{Text(message)}
        if flow.phase == .draft {Button("Recarregar anúncio"){Task{await load()}}.disabled(busy)}
        Button(sent ? "Concluir":"Voltar"){dismiss()}.disabled(busy)
    }.navigationTitle("Fazer proposta").task(id:target){await load()}
      .sheet(isPresented:$creating,onDismiss:{Task{await load()}}){MarketNewListingView(service:adapter)} }
    private func openReview(_ context:MarketProposalContext){
        let summary=context.assess(lines:lines,cashCents:cents)
        guard !busy,flow.phase == .draft,summary.enabled else{return}
        var recap=lines.compactMap{line -> String? in
            guard let row=context.inventory.first(where:{$0.id==line.id})else{return nil}
            return String(line.quantity)+" × "+row.name+" · "+money(Int64(row.unitCents))+" por unidade"
        }
        if cents>0{recap.append("Dinheiro combinado: "+money(Int64(cents)))}
        flow.open(MarketProposalTicket(id:attempt,target:target,seller:context.target.seller,buyer:context.buyer,quantities:quantities,cash:cents,itemTitle:context.target.name,lines:recap,total:money(summary.totalCents)))
    }
    @MainActor private func load()async {guard !busy,flow.phase == .draft else{return};busy=true;review=nil;defer{busy=false}
        guard let source else{message="Entre na sua conta para fazer uma proposta.";return}
        do{let context=try await source.reviewedTarget(target:target.uuidString.lowercased(),expectedSeller:expectedSeller?.uuidString.lowercased() ?? checkedSeller);try Task.checkCancellation();checkedSeller=context.target.seller;review=context;message=nil}
        catch{if !Task.isCancelled{message=error.localizedDescription}}
    }
    @MainActor private func confirm() async {
        guard !busy,let review,let source,let ticket=flow.begin() else{return};busy=true;defer{busy=false}
        guard ticket.target==target,ticket.seller==review.target.seller,ticket.buyer==review.buyer else{flow.failed(ticket.id);message="Sua conta ou anúncio mudou. Volte ao Explorar.";return}
        let frozen=ticket.quantities.sorted{$0.key<$1.key}.map{HypouShared.MarketOfferLine(id:$0.key,quantity:Int32($0.value))}
        do{let value=HypouShared.MarketOffer(requestId:ticket.id.uuidString.lowercased(),target:ticket.target.uuidString.lowercased(),lines:frozen,cash:ticket.cash,reviewedTerms:nil)
            let receipt=try await source.confirmProposal(context:review,offer:value);try Task.checkCancellation()
            if receipt.isEmpty{flow.failed(ticket.id);message="Comprovante indisponível."}
            else{flow.finish(ticket.id,receipt:receipt);message=nil}
        }catch{flow.failed(ticket.id);if !Task.isCancelled{message=error.localizedDescription}}
    }
}
private final class KmpMarketAdapter: HypouMarket.MarketplaceService, HypouMarket.MarketPhotoPreviewProviding, HypouMarket.MarketOwnedListingService {
    var supportsOwnedListingRemoval:Bool {repository is any MarketOwnedListingActions}
    func removeOwnedListing(_ id:UUID,userConfirmed:Bool) async throws {
        guard let actions=repository as? any MarketOwnedListingActions else{throw HypouMarket.MarketError("Remoção indisponível.")}
        try await actions.removeOwnedListing(id:id.uuidString.lowercased(),userConfirmed:userConfirmed)
    }
    func isOwnedListingRemoved(_ id:UUID) async throws->Bool{
        guard let actions=repository as? any MarketOwnedListingActions else{throw HypouMarket.MarketError("Verificação indisponível.")}
        let value=try await actions.isOwnedListingRemoved(id:id.uuidString.lowercased())
        return value.removed
    }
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
            d.displayedOwnerStatus=row.ownerStatus;d.displayedAvailable=row.ownerAvailable?.intValue;d.displayedReserved=row.ownerReserved?.intValue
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
        let value=try await repository.submit(offer:HypouShared.MarketOffer(requestId:o.requestID.uuidString.lowercased(),target:o.target.uuidString.lowercased(),lines:items,cash:Int32(o.cash),reviewedTerms:nil))
        guard let id=UUID(uuidString:value) else {throw HypouMarket.MarketError("Comprovante inválido.")};return id
    }
    func act(_ action:HypouMarket.TradeAction,on t:HypouMarket.Trade) async throws {
        let a:HypouShared.MarketAction
        switch action {case .accept:a = .accept;case .reject:a = .reject;case .cancel:a = .cancel;case .confirm:a = .confirm}
        _=try await repository.act(action:a,trade:HypouShared.MarketTrade(id:t.id.uuidString.lowercased(),title:t.title,status:t.status,sideA:t.sideA,confirmedA:t.confirmedA,confirmedB:t.confirmedB))
    }
}
#endif
