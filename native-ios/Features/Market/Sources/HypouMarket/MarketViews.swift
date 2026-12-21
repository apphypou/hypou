#if os(iOS)
import SwiftUI
import PhotosUI
import ImageIO
import UIKit

public struct MarketRootView: View {
    let service: any MarketplaceService
    let demo: Bool
    let showTradeDetail: ((UUID)->Void)?
    let onListingRemoved:((UUID)->Void)?
    let showWishes:(()->Void)?
    @State private var listings: [ListingDraft] = []
    @State private var trades: [Trade] = []
    @State private var wishes: [TradeWish] = []
    @State private var removalTarget:ListingDraft?
    @State private var unconfirmed:ListingDraft?
    @State private var removalFeedback=""
    private var removalService:(any MarketOwnedListingService)?{
        guard let api=service as? any MarketOwnedListingService,api.supportsOwnedListingRemoval else{return nil};return api
    }
    @State private var edit: ListingDraft?
    @State private var wish: TradeWish?
    @State private var alert: String?
    @State private var pending: TradeIntent?
    @State private var loading = false
    public init() { service = FixtureMarket(); demo = true;showTradeDetail=nil;showWishes=nil;onListingRemoved=nil }
    public init(service: any MarketplaceService,showTradeDetail:((UUID)->Void)?=nil,showWishes:(()->Void)?=nil,onListingRemoved:((UUID)->Void)?=nil) { self.service=service; demo=false;self.showTradeDetail=showTradeDetail;self.showWishes=showWishes;self.onListingRemoved=onListingRemoved }
    public var body: some View {
        List {
            if demo { Text("Demonstração local · sem conexão com sua conta").font(.footnote).foregroundColor(.secondary) }
            if loading { ProgressView("Atualizando mercado") }
            Section("Meus anúncios") {
                Button { edit=ListingDraft() } label: { Label("Criar anúncio",systemImage:"plus.circle") }.accessibilityIdentifier("market.listing.create")
                ForEach(listings){d in listingRow(d)}
                if let unconfirmed {Button("Verificar remoção de "+unconfirmed.name){Task{await remove(unconfirmed,verifyOnly:true)}}.disabled(loading).accessibilityIdentifier("market.listing.verify")}
                if !removalFeedback.isEmpty{Text(removalFeedback).accessibilityIdentifier("market.listing.removal.status")}
            }
            Section("Quero na troca") {
                if let showWishes {Button("Meus desejos",action:showWishes).accessibilityIdentifier("market.wishes.open")} else {
                Button { wish=TradeWish() } label: { Label("Adicionar desejo",systemImage:"heart") }
                ForEach(wishes) { w in Button(w.name) { wish=w } }
                }
            }
            Section("Propostas e trocas") {
                if trades.isEmpty && !loading { Text("Nenhuma negociação").foregroundColor(.secondary) }
                ForEach(trades) { trade in
                    VStack(alignment:.leading,spacing:8) {
                        Text(trade.title).bold(); Text(trade.statusLabel).font(.subheadline)
                        if let showTradeDetail { Button("Ver detalhes da negociação"){showTradeDetail(trade.id)}.accessibilityIdentifier("market.trade.detail."+trade.id.uuidString.lowercased()).buttonStyle(.borderless) }
                        ForEach(trade.actions) { a in Button(a.label) { pending=TradeIntent(trade:trade,action:a) }.buttonStyle(.borderless) }
                    }.padding(.vertical,4)
                }
            }
            if let alert { Text(alert).foregroundColor(.secondary) }
            Button("Atualizar") { Task { await reload() } }.disabled(loading)
        }
        .sheet(item:$removalTarget){item in NavigationView{List{
            Section {Text(item.name).bold()
                Text("O anúncio sai da vitrine. Propostas e trocas em andamento ligadas a ele podem ser encerradas e a outra pessoa, avisada. O histórico é preservado.")
                    .accessibilityIdentifier("market.listing.remove.warning")
            } header:{Text("Remover anúncio?")}
            Button("Voltar sem remover"){removalTarget=nil}.accessibilityIdentifier("market.listing.remove.cancel")
            Button("Confirmar remoção",role:.destructive){Task{await remove(item,verifyOnly:false)}}.accessibilityIdentifier("market.listing.remove.confirm")
        }.navigationTitle("Remover anúncio")}.marketStackNavigation()}
        .navigationTitle("Mercado")
        .task { await reload() }
        .refreshable { await reload() }
        .sheet(item:$edit,onDismiss:{ Task { await reload() } }) { ListingEditor(initial:$0, service:service) }
        .sheet(item:$wish,onDismiss:{ Task { await reload() } }) { WishEditor(initial:$0,service:service) }
        .alert(item:$pending) { intent in
            Alert(title:Text(intent.action.label+"?"),message:Text(intent.trade.title),
                  primaryButton:.default(Text("Confirmar")) { Task { await perform(intent) } }, secondaryButton:.cancel(Text("Voltar")))
        }
    }
    @ViewBuilder private func listingRow(_ d:ListingDraft)->some View {
        VStack(alignment:.leading,spacing:6){
            Button{edit=d} label:{VStack(alignment:.leading){Text(d.name);Text(currency(d.priceCents)+" por unidade").font(.caption)}}
                .buttonStyle(.borderless).accessibilityIdentifier("market.listing.edit."+d.id.uuidString.lowercased())
            if let status=d.displayedOwnerStatus{
                Text(["active":"Ativo","inactive":"Inativo","rejected":"Não aprovado","pending_moderation":"Em análise"][status] ?? "Status indisponível")
                    .accessibilityIdentifier("market.listing.status."+d.id.uuidString.lowercased())
            }
            if let free=d.displayedAvailable,let held=d.displayedReserved{Text("Disponíveis: "+String(free)+" · Reservadas: "+String(held)).font(.caption)}
            if removalService != nil {Button("Remover anúncio",role:.destructive){removalTarget=d}
                .buttonStyle(.borderless).disabled(loading || unconfirmed != nil).accessibilityIdentifier("market.listing.remove."+d.id.uuidString.lowercased())}
        }
    }
    @MainActor private func remove(_ item:ListingDraft,verifyOnly:Bool)async{
        guard !loading,let api=removalService else{return};loading=true;defer{loading=false};removalTarget=nil
        do{if verifyOnly {
                let isRemoved=try await api.isOwnedListingRemoved(item.id);try Task.checkCancellation()
                guard isRemoved else{unconfirmed=nil;removalFeedback="O anúncio continua na vitrine. Para removê-lo, confirme novamente.";return}
            }else{try await api.removeOwnedListing(item.id,userConfirmed:true);try Task.checkCancellation()}
            listings.removeAll{$0.id==item.id};unconfirmed=nil;removalFeedback="Anúncio removido.";onListingRemoved?(item.id)
            do{let updated=try await service.trades();try Task.checkCancellation();trades=updated}
            catch{if !Task.isCancelled{trades=[];removalFeedback="Anúncio removido. Atualize para ver o estado das negociações."}}
        }catch{if !Task.isCancelled{unconfirmed=item;removalFeedback="Não foi possível confirmar a remoção. Verifique antes de tentar novamente."}}
    }
    @MainActor private func reload() async {
        guard !loading else { return }; loading=true; defer { loading=false }
        do { let l=try await service.listings(); let t=try await service.trades(); let w:[TradeWish];if showWishes==nil{w=try await service.wishes()}else{w=[]}
            listings=l; trades=t; wishes=w; alert=nil
        } catch { alert="Não foi possível atualizar. "+error.localizedDescription }
    }
    @MainActor private func perform(_ intent: TradeIntent) async {
        guard !loading else { return }; loading=true
        do { try await service.act(intent.action,on:intent.trade); loading=false; await reload() }
        catch { loading=false; await reload(); alert="Confira o estado da negociação antes de repetir. "+error.localizedDescription }
    }
}
private extension View {
    @ViewBuilder func marketStackNavigation()->some View {
        #if HYPOU_ISIM
        self // isim has one presentation column and no navigationViewStyle API.
        #else
        self.navigationViewStyle(.stack)
        #endif
    }
}
private struct TradeIntent: Identifiable { let id=UUID(); let trade:Trade; let action:TradeAction }
private func currency(_ cents: Int) -> String { (Double(cents)/100).formatted(.currency(code:"BRL").locale(Locale(identifier:"pt_BR"))) }
private func parseCents(_ input: String) -> Int? {
    let s=input.trimmingCharacters(in:.whitespacesAndNewlines).replacingOccurrences(of:",",with:".")
    let parts=s.split(separator:".",omittingEmptySubsequences:false)
    guard parts.count == 1 || parts.count == 2, !parts[0].isEmpty, parts.allSatisfy({ p in p.allSatisfy({ $0.isASCII && $0.isNumber }) }),
          parts.count==1 || (1...2).contains(parts[1].count), let whole=Int(parts[0]), whole<=21474836 else { return nil }
    var cents=0
    if parts.count==2, let fractional=Int(parts[1]) { cents=fractional*(parts[1].count==1 ? 10:1) }
    let value=whole*100+cents
    return value<=2147483647 ? value:nil
}
/// Native entry used by proposal → create listing → return-to-same-target navigation.
public struct MarketNewListingView: View {
    let service:any MarketplaceService
    public init(service:any MarketplaceService){self.service=service}
    public var body:some View {ListingEditor(initial:ListingDraft(),service:service)}
}
private struct ListingEditor: View {
    @Environment(\.dismiss) private var dismiss
    @State private var importID:UUID?
    @State private var abortImport:(()->Void)?
    @State private var photoURLs:[UUID:URL]=[:]
    @State private var d: ListingDraft
    @State private var price: String
    @State private var message: String?
    @State private var warning: String?
    @State private var busy=false
    @State private var picker=false
    @State private var reading=false
    @State private var completed=false
    @State private var locked=false
    let service: any MarketplaceService
    init(initial: ListingDraft, service: any MarketplaceService) {
        self.service=service; _d=State(initialValue:initial.preparedForEditor())
        _price=State(initialValue:initial.priceCents>0 ? String(format:"%d,%02d", initial.priceCents/100,initial.priceCents%100):"")
    }
    var body: some View {
        NavigationView {
            Form {
                Group { listingFields; marginFields; photoFields
                    Toggle("Autorizo o envio dos dados e fotos do anúncio para análise por IA",isOn:$d.consent).accessibilityIdentifier("market.listing.consent")
                }.disabled(busy || locked || completed)
                actions
            }.navigationTitle(d.isEdit ? "Editar anúncio":"Criar anúncio")
            .toolbar { Button(completed ? "Concluir":"Fechar") { dismiss() }.accessibilityIdentifier("market.listing.close").disabled(busy || reading) }
            .interactiveDismissDisabled(busy || reading)
            .sheet(isPresented:$picker) { pickerSheet }
            .onDisappear{cancelImport()}
            .task {await loadPreviews()}
            .onChange(of:d) { _ in warning=nil }
            .onChange(of:price) { _ in warning=nil }
        }.marketStackNavigation()
    }
    private var listingFields:some View {
        Section("Anúncio") {
            TextField("Nome",text:$d.name).accessibilityIdentifier("market.listing.name"); TextField("Descrição",text:$d.description)
            Picker("Categoria",selection:$d.category) { Text("Selecione").tag(""); ForEach(ListingDraft.categories,id:\.self) { Text($0).tag($0) } }
            Picker("Condição",selection:$d.condition) { ForEach(ListingCondition.allCases,id:\.self) { Text($0.label).tag($0) } }
            TextField("Localização",text:$d.location)
            TextField("Valor por unidade em reais",text:$price).accessibilityIdentifier("market.listing.price").keyboardType(.decimalPad)
            Stepper("Estoque: "+String(d.stock), value:$d.stock,in:d.minimumEditableStock...9999)
            if d.isRestockingEmptyListing{Text("O anúncio está sem estoque. Salvar a reposição exige nova análise; voltar não altera a vitrine.").font(.caption)}
        }
    }
    private var marginFields:some View {
        Section("Faixa de troca") {
            Stepper("Abaixo: "+String(d.marginDown)+"%", value:$d.marginDown,in:0...50)
            Stepper("Acima: "+String(d.marginUp)+"%", value:$d.marginUp,in:0...50)
        }
    }
    private var photoFields:some View {
        Section("Fotos · "+String(d.photos.count)+"/10") {
            ForEach(d.photos) { p in
                HStack {
                    if let bytes=p.jpeg, let img=UIImage(data:bytes) { Image(uiImage:img).resizable().scaledToFit().frame(width:54,height:54).accessibilityLabel("Foto selecionada") }
                    else if let url=photoURLs[p.id] {
                        AsyncImage(url:url) { image in image.resizable().scaledToFit() } placeholder: {Image(systemName:"photo")}
                           .frame(width:54,height:54).accessibilityLabel("Foto publicada")
                    } else { Label("Foto já publicada",systemImage:"photo") }
                    Spacer()
                    if p.jpeg != nil || d.editContext != nil {
                        Button("Remover") { d.photos.removeAll { $0.id==p.id } }.buttonStyle(.borderless)
                    }
                }
            }
            Button("Escolher fotos") { picker=true }.accessibilityIdentifier("market.listing.photo.pick").disabled(d.photos.count>=10 || reading)
            if reading { ProgressView("Preparando fotos") }
            Text("Até 10 fotos. A primeira é a capa.").font(.caption)
        }
    }
    @ViewBuilder private var actions:some View {
                if reading {Button("Cancelar preparação de fotos"){cancelImport()}.accessibilityIdentifier("market.listing.photo.cancel")} 
                if let message { Text(message).accessibilityLabel(message) }
                if let warning, !locked {
        Text(warning)
        Button("Confirmo o preço informado") { Task { await submit(check:false) } }
        Button("Revisar preço") { self.warning=nil }
                } else if !completed {
        Button(locked ? "Tentar novamente" : "Enviar para análise") { Task { await submit(check:!locked) } }
            .accessibilityIdentifier("market.listing.submit").disabled(busy || reading)
                }
                if busy { ProgressView("Enviando") }
    }
    private var pickerSheet:some View {
                MarketPhotoPicker(slots:MarketPhotoBatch.remaining(existing:d.photos.count),start:{ id,stop in
        abortImport?();importID=id;abortImport=stop;reading=true;message=nil
                },finish:{id,result in
        guard importID==id else{return}
        importID=nil;abortImport=nil;reading=false
        switch result{
        case .success(let batch):
            let accepted=batch.images.prefix(MarketPhotoBatch.remaining(existing:d.photos.count))
            d.photos.append(contentsOf:accepted.map{ListingPhoto(jpeg:$0)});if !accepted.isEmpty{warning=nil}
            if batch.failures>0{message=String(accepted.count)+" adicionada(s); "+String(batch.failures)+" não preparada(s)."}
        case .failure(let error):if !(error is CancellationError){message=error.localizedDescription}
        }
                })
    }
    @MainActor private func loadPreviews() async {
                guard d.isEdit,let provider=service as? any MarketPhotoPreviewProviding else {return}
                do { photoURLs=try await provider.previews(for:d.id) } catch { if !Task.isCancelled { message="Não foi possível carregar as prévias das fotos." } }
    }
    private func cancelImport(){let stop=abortImport;importID=nil;abortImport=nil;reading=false;stop?()}
    @MainActor private func submit(check: Bool) async {
        guard !busy, !completed else { return }; busy=true; defer { busy=false }
        do {
            guard let cents=parseCents(price) else { throw MarketError("Informe um valor válido, por exemplo 125,90.") }
            var candidate=d;candidate.priceCents=cents;try candidate.validate(requireConsent: !(candidate.isEdit && candidate.editContext != nil))
            if check {
                let r: PriceReview
                do { r=try await service.review(candidate) } catch { r = .init(warning:"Preço não verificado. Confirma que ele reflete o mercado?") }
                if let text=r.warning { warning=text; return }
            }
            locked=true; warning=nil
            switch try await service.save(candidate) { case .approved: message="Anúncio aprovado."; case .saved: message="Alterações salvas."; case .queued: message="Anúncio enviado para análise."; case .rejected(let reason): message="Anúncio não aprovado: "+reason }
            completed=true
        } catch { message=error.localizedDescription }
    }
}
private struct WishEditor: View {
    @Environment(\.dismiss) var dismiss
    @State var w: TradeWish
    @State private var busy=false
    @State private var error:String?
    let service: any MarketplaceService
    init(initial:TradeWish, service:any MarketplaceService) { _w=State(initialValue:initial); self.service=service }
    var body: some View {
        NavigationView { Form {
            TextField("Produto desejado",text:$w.name); TextField("Detalhes opcionais",text:$w.details)
            if let error { Text(error) }
            Button("Salvar desejo") { Task { @MainActor in
                guard !busy else { return }; busy=true; defer { busy=false }
                do { try await service.saveWish(w); dismiss() } catch { self.error=error.localizedDescription }
            } }
        }.disabled(busy).navigationTitle("Desejo de troca").toolbar { Button("Fechar") { dismiss() } } }.marketStackNavigation()
    }
}
public struct MarketOfferView: View {
    public let target: UUID; let service: any MarketplaceService
    @State private var inventory:[ListingDraft]=[]
    @State private var quantities:[UUID:Int]=[:]
    @State private var cash=""
    @State private var message:String?
    @State private var request=UUID()
    @State private var busy=false
    @State private var sent=false
    public init(target:UUID, service:any MarketplaceService) { self.target=target; self.service=service }
    public var body: some View {
        Form {
            Section("Oferecer até três itens") {
                ForEach(inventory.filter { $0.id != target }) { item in
                    Stepper(item.name+" × "+String(quantities[item.id] ?? 0),value:Binding(get:{quantities[item.id] ?? 0},set:{ q in
                        if q==0 { quantities.removeValue(forKey:item.id) } else { quantities[item.id]=q }; request=UUID()
                    }),in:0...max(0,min(item.stock,9999)))
                }
                TextField("Dinheiro adicional (R$)",text:$cash).keyboardType(.decimalPad).onChange(of:cash) { _ in request=UUID() }
            }.disabled(busy || sent)
            if let message { Text(message) }
            Button(sent ? "Proposta enviada":"Enviar proposta") { Task { await submit() } }.disabled(busy || sent)
        }.navigationTitle("Fazer proposta").task { do { inventory=try await service.listings() } catch { message=error.localizedDescription } }
    }
    @MainActor private func submit() async {
        guard !busy, !sent else { return }; busy=true; defer { busy=false }
        do {
            guard let cents=(cash.isEmpty ? 0:parseCents(cash)) else { throw MarketError("Dinheiro inválido.") }
            let lines=quantities.sorted { $0.key.uuidString < $1.key.uuidString }.map { OfferLine($0.key,$0.value) }
            let offer=try MarketOffer(requestID:request,target:target,lines:lines,cash:cents)
            _=try await service.offer(offer); sent=true; message="Acompanhe em Propostas e trocas."
        } catch { message=error.localizedDescription }
    }
}
#endif
