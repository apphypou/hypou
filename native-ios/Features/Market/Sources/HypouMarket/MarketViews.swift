#if os(iOS)
import SwiftUI
import AVKit
import Combine
import PhotosUI
import ImageIO
import UIKit

public struct MarketRootView: View {
    let service: any MarketplaceService
    let demo: Bool
    let showTradeDetail: ((UUID)->Void)?
    let onListingRemoved:((UUID)->Void)?
    let showWishes:(()->Void)?
    let visual:MarketVisualTheme?
    let onVisualTrade:((Trade)->Void)?
    let onExplore:(()->Void)?
    let reloadVersion:Int
    let allowFixtureNavigation:Bool
    let leaseIsCurrent:@MainActor ()->Bool
    @State private var proposalFilter=MarketProposalFilter.received
    @State private var proposalLoad:MarketProposalListState = .loading
    @State private var proposalLoadID=UUID()
    @State private var showOldTools=false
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
    public init() { service = FixtureMarket(); demo = true;showTradeDetail=nil;showWishes=nil;onListingRemoved=nil;visual=nil;onVisualTrade=nil;onExplore=nil;reloadVersion=0;allowFixtureNavigation=false;leaseIsCurrent={true} }
    public init(service: any MarketplaceService,showTradeDetail:((UUID)->Void)?=nil,showWishes:(()->Void)?=nil,onListingRemoved:((UUID)->Void)?=nil,
                visual:MarketVisualTheme?=nil,onVisualTrade:((Trade)->Void)?=nil,onExplore:(()->Void)?=nil,reloadVersion:Int=0,allowFixtureNavigation:Bool=false,leaseIsCurrent:@escaping @MainActor ()->Bool={true}) {
        self.service=service;demo=false;self.showTradeDetail=showTradeDetail;self.showWishes=showWishes;self.onListingRemoved=onListingRemoved
        self.visual=visual;self.onVisualTrade=onVisualTrade;self.onExplore=onExplore;self.reloadVersion=reloadVersion;self.allowFixtureNavigation=allowFixtureNavigation;self.leaseIsCurrent=leaseIsCurrent
    }
    public var body: some View {
        if let visual, let onExplore, onVisualTrade != nil || allowFixtureNavigation {
            VStack(spacing:0) {
                MarketProposalListView(state:proposalLoad,palette:visual.proposals,selection:$proposalFilter,onOpen:{id in
                    if let trade=trades.first(where:{$0.id==id}) {
                        if let onVisualTrade {onVisualTrade(trade)}
                        else if allowFixtureNavigation {showOldTools=true} // Fixture has no signed details provider; use its local actions.
                    }
                },onExplore:onExplore,onRetry:{Task{await reloadProposals()}})
                Button("Meus anúncios e opções"){showOldTools=true}.foregroundColor(visual.proposals.primary)
                    .frame(minHeight:44).accessibilityIdentifier("market.proposals.tools")
            }.task(id:reloadVersion){await reloadProposals()}
                .sheet(isPresented:$showOldTools,onDismiss:{Task{await reloadProposals()}}) {
                    NavigationView { legacy.toolbar{Button("Voltar"){showOldTools=false}} }.marketStackNavigation()
                }
        } else {legacy}
    }
    private var legacy:some View {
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
                        if let partner=trade.otherDisplayName {Text(partner).font(.subheadline)}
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
        .sheet(item:$edit,onDismiss:{ Task { await reload() } }) { ListingEditor(initial:$0, service:service,visual:visual?.composers) }
        .sheet(item:$wish,onDismiss:{ Task { await reload() } }) { WishEditor(initial:$0,service:service) }
        .alert(item:$pending) { intent in
            Alert(title:Text(intent.action.label+"?"),message:Text(intent.trade.title),
                  primaryButton:.default(Text("Confirmar")) { Task { await perform(intent) } }, secondaryButton:.cancel(Text("Voltar")))
        }
    }
    @MainActor private func beginProposalRead()->UUID {
        let request=UUID();proposalLoadID=request;trades=[];proposalLoad = .loading;return request
    }
    @MainActor private func clearProposalRead(_ request:UUID) {
        if request==proposalLoadID {trades=[];proposalLoad = .failed}
    }
    @MainActor private func mayPresent(_ request:UUID)->Bool {
        // A retired owner cannot clear another generation, and a stale async read cannot publish its names.
        guard request==proposalLoadID else{return false}
        guard MarketProposalReadGate.accepts(captured:request,current:proposalLoadID,leaseActive:leaseIsCurrent(),cancelled:Task.isCancelled) else {
            clearProposalRead(request);return false
        }
        return true
    }
    @MainActor private func reloadProposals()async {
        let request=beginProposalRead()
        guard mayPresent(request) else{return}
        do {
            let records=try await service.trades();try Task.checkCancellation()
            guard mayPresent(request) else{return}
            trades=records
            let rows=records.map{t->MarketProposalVisualRow in
                let filter:MarketProposalFilter;let tone:MarketProposalBadgeTone;let badge:String
                switch t.status {
                case "completed":filter = .completed;tone = .completed;badge = "Concluída"
                case "cancelled","rejected":filter = .cancelled;tone = .cancelled;badge = t.statusLabel
                case "accepted":filter = t.sideA ? .sent:.received;tone = .negotiating;badge = "Em negociação"
                case "proposal":filter = t.sideA ? .sent:.received;tone = t.sideA ? .sent:.pending;badge = t.sideA ? "Enviada":"Pendente"
                default:filter = .all;tone = .pending;badge = "Status indisponível"
                }
                return MarketProposalVisualRow(id:t.id,filter:filter,person:t.otherDisplayName,item:t.title,value:nil,offer:nil,
                    sentByMe:t.sideA,badge:badge,tone:tone,needsConfirmation:t.status=="accepted" && !t.confirmed && (t.sideA ? t.confirmedB:t.confirmedA))
            }
            // service.trades() traverses the complete owner-scoped keyset; no per-row GETs.
            var counts:[MarketProposalFilter:Int]=[.all:rows.count,.received:0,.sent:0,.cancelled:0,.completed:0]
            for row in rows where row.filter != .all{counts[row.filter,default:0]+=1}
            proposalLoad = .loaded(rows:rows,counts:counts,hasMore:false)
        }catch{clearProposalRead(request)}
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
        guard !loading,let api=removalService,leaseIsCurrent(),!Task.isCancelled else{return};loading=true;defer{loading=false};removalTarget=nil
        let actionRead=beginProposalRead()
        do{if verifyOnly {
                let isRemoved=try await api.isOwnedListingRemoved(item.id);try Task.checkCancellation()
                guard leaseIsCurrent() else{clearProposalRead(actionRead);return}
                guard isRemoved else{clearProposalRead(actionRead);unconfirmed=nil;removalFeedback="O anúncio continua na vitrine. Para removê-lo, confirme novamente.";return}
            }else{try await api.removeOwnedListing(item.id,userConfirmed:true);try Task.checkCancellation()}
            guard leaseIsCurrent() else{clearProposalRead(actionRead);return}
            listings.removeAll{$0.id==item.id};unconfirmed=nil;removalFeedback="Anúncio removido.";onListingRemoved?(item.id)
            // A confirmed removal creates a fresh read generation. Any GET begun before the receipt may show obsolete proposals.
            let postRemovalRead=beginProposalRead()
            guard mayPresent(postRemovalRead) else{return}
            do{let updated=try await service.trades();try Task.checkCancellation()
                guard mayPresent(postRemovalRead) else{return};trades=updated
            }catch{clearProposalRead(postRemovalRead)
                if !Task.isCancelled && leaseIsCurrent() && postRemovalRead==proposalLoadID{removalFeedback="Anúncio removido. Atualize para ver o estado das negociações."}}
        }catch{clearProposalRead(actionRead);if !Task.isCancelled && leaseIsCurrent(){unconfirmed=item;removalFeedback="Não foi possível confirmar a remoção. Verifique antes de tentar novamente."}}
    }
    @MainActor private func reload() async {
        guard !loading else { return }; loading=true; defer { loading=false }
        let request=beginProposalRead()
        guard mayPresent(request) else{return}
        do { let l=try await service.listings();try Task.checkCancellation();guard leaseIsCurrent() else{clearProposalRead(request);return}
            let t=try await service.trades();try Task.checkCancellation();guard leaseIsCurrent() else{clearProposalRead(request);return}
            let w:[TradeWish];if showWishes==nil{w=try await service.wishes()}else{w=[]}
            try Task.checkCancellation();guard leaseIsCurrent() else{clearProposalRead(request);return}
            listings=l; wishes=w; alert=nil
            if mayPresent(request) {trades=t}
        } catch {
            clearProposalRead(request)
            if !Task.isCancelled && leaseIsCurrent(){alert="Não foi possível atualizar. "+error.localizedDescription}
        }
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
    let visual:MarketComposerVisualStyle?
    public init(service:any MarketplaceService,visual:MarketComposerVisualStyle?=nil){self.service=service;self.visual=visual}
    public var body:some View {ListingEditor(initial:ListingDraft(),service:service,visual:visual)}
}
/// Fetch on the explicit viewer action only. Each reopen/retry obtains a fresh signature.
private struct MarketOwnedVideoSheet:View {
    let item:UUID
    let source:any MarketVideoPreviewProviding
    @Environment(\.dismiss) private var dismiss
    @State private var player:AVPlayer?
    @State private var status="Carregando vídeo…"
    @State private var retry=false
    @State private var generation=UUID()
    var body:some View {
        VStack(spacing:16) {
            HStack { Text("Vídeo do anúncio").font(.headline);Spacer();Button("Fechar"){dismiss()}.frame(minHeight:44) }
            if let player,let current=player.currentItem {
                VideoPlayer(player:player)
                    .onReceive(current.publisher(for:\.status).receive(on:RunLoop.main)) { state in
                        if state == .failed {playbackFailed()}
                    }
                    .onReceive(NotificationCenter.default.publisher(for:.AVPlayerItemFailedToPlayToEndTime,object:current).receive(on:RunLoop.main)){_ in playbackFailed()}
                    .accessibilityIdentifier("market.editor.ownedVideo.player")
            } else {
                Text(status)
                if retry {Button("Tentar novamente"){generation=UUID()}.frame(minHeight:44)}
            }
        }.padding()
        .task(id:generation){
            let request=generation
            status="Carregando vídeo…";retry=false
            do {
                let url=try await source.videoPreview(for:item)
                guard !Task.isCancelled,generation==request else{return}
                if let url {player=AVPlayer(url:url)} else {status="Este anúncio não tem vídeo."}
            } catch {
                guard !Task.isCancelled,generation==request else{return}
                status="Não foi possível carregar o vídeo.";retry=true
            }
        }.onDisappear{player?.pause();player?.replaceCurrentItem(with:nil);player=nil}
    }
    private func playbackFailed(){player?.pause();player=nil;status="Não foi possível reproduzir o vídeo.";retry=true}
}
private struct LocalListingPhotoPreview:Identifiable { let id:UUID }
private struct ListingEditor: View {
    @Environment(\.dismiss) private var dismiss
    @State private var importID:UUID?
    @State private var abortImport:(()->Void)?
    @State private var photoURLs:[UUID:URL]=[:]
    @State private var d: ListingDraft
    @State private var price: String
    @State private var message: String?
    @State private var warning: String?
    /// An acknowledgement is for this exact prepared input, never a mutable draft or price.
    @State private var pricedDraft: ListingDraft?
    @State private var busy=false
    @State private var picker=false
    @State private var reading=false
    @State private var completed=false
    @State private var locked=false
    let service: any MarketplaceService
    let visual:MarketComposerVisualStyle?
    private let baseline:ListingDraft
    private let initialPrice:String
    @State private var confirmDiscard=false
    @State private var localPreview:LocalListingPhotoPreview?
    private var hasUnsavedBrandEdits:Bool{!completed && (d != baseline || price != initialPrice)}
    init(initial: ListingDraft, service: any MarketplaceService,visual:MarketComposerVisualStyle?=nil) {
        let initialDraft=initial.preparedForEditor()
        let formatted=initial.priceCents>0 ? String(format:"%d,%02d", initial.priceCents/100,initial.priceCents%100):""
        self.service=service;self.visual=visual;baseline=initialDraft;initialPrice=formatted
        _d=State(initialValue:initialDraft);_price=State(initialValue:formatted)
    }
    var body: some View {
        Group { if let visual {brandedEditor(visual)} else {nativeForm} }
            .sheet(isPresented:$showOwnedVideo) {
                if d.isEdit,let media=service as? any MarketVideoPreviewProviding,media.supportsOwnedVideoPreview {
                    MarketOwnedVideoSheet(item:d.id,source:media)
                }
            }
    }
    @State private var showOwnedVideo=false
    @ViewBuilder private var ownedVideoButton:some View {
        if d.isEdit,let media=service as? any MarketVideoPreviewProviding,media.supportsOwnedVideoPreview {
            Button {showOwnedVideo=true} label:{Label("Ver vídeo do anúncio",systemImage:"play.rectangle")}
                .frame(minHeight:44).disabled(busy || locked || reading)
                .accessibilityIdentifier("market.editor.ownedVideo")
        }
    }
    private var consentRow: some View {
        let title: LocalizedStringKey = "Autorizo o envio dos dados e fotos do anúncio para análise por IA"
        return HStack(spacing:12) {
            Text(title).fixedSize(horizontal:false,vertical:true).accessibilityHidden(true)
            Spacer(minLength:0)
            Toggle(title,isOn:$d.consent)
                .toggleStyle(.switch).labelsHidden().fixedSize()
                .accessibilityLabel(Text(title))
                .accessibilityIdentifier("market.listing.consent")
        }
        .accessibilityElement(children:.contain)
    }
    private func brandedEditor(_ style:MarketComposerVisualStyle)->some View {
        let photos=d.photos.map{ p in
            let decoded=p.jpeg.flatMap{UIImage(data:$0)}
            // Use only current editor photos and the existing owner-scoped signed preview read.
            let signed=p.jpeg==nil ? photoURLs[p.id] : nil
            return MarketListingVisualPhoto(id:p.id,image:decoded.map{Image(uiImage:$0)},canAdjust:false,
                                            canPreview:decoded != nil || signed != nil,previewURL:signed)
        }
        let extras=VStack(alignment:.leading,spacing:12) {
            ownedVideoButton
            Group {
                if d.isRestockingEmptyListing {
                    Text("O anúncio está sem estoque. Salvar a reposição exige nova análise; voltar não altera a vitrine.").font(.caption)
                }
                if let cents=parseCents(price),cents>0 { brandedRange(cents,style:style) }
                consentRow
            }.disabled(busy || locked || completed || reading)
            if let message{Text(message).foregroundColor(style.foreground)}
            if reading {Button("Cancelar preparação de fotos"){cancelImport()}.accessibilityIdentifier("market.listing.photo.cancel")}
            if let warning,!locked{
                Text(warning).foregroundColor(style.foreground)
                Button("Confirmo o preço informado"){Task{await submit(check:false)}}.disabled(busy || reading)
                Button("Revisar preço"){self.warning=nil}
            }
        }.font(style.font(14,.regular)).foregroundColor(style.foreground).tint(style.primary)
        return MarketLegacyListingEditor(style:style,photos:photos,categories:ListingDraft.categories.map{.init($0,$0)},
            conditions:ListingCondition.allCases.map{.init($0.rawValue,$0.label)},name:$d.name,category:$d.category,
            condition:Binding(get:{d.condition.rawValue},set:{v in if let c=ListingCondition(rawValue:v){d.condition=c}}),
            details:$d.description,location:$d.location,stock:$d.stock,price:$price,busy:busy || reading,
            canSubmit:warning==nil && !completed,
            buttonTitle:completed ? "Concluído" : locked ? "Tentar novamente" : d.isEdit ? "Salvar Alterações" : "Cadastrar Item",
            onBack:{if hasUnsavedBrandEdits {confirmDiscard=true}else{dismiss()}},onAddPhotos:{if !locked && !reading && d.photos.count<10{picker=true}},onAdjust:{_ in},
            onRemove:{id in if !locked && !reading && !completed{d.photos.removeAll{$0.id==id}}},
            onSubmit:{Task{await submit(check:!locked)}},
            fieldsLocked:locked || completed,minimumStock:d.minimumEditableStock,extraFields:AnyView(extras),onPreview:{id in
                guard !busy,!reading,d.photos.contains(where:{$0.id==id}),
                      localPhoto(id) != nil || photoURLs[id] != nil else{return}
                localPreview=LocalListingPhotoPreview(id:id)
            },isEditing:d.isEdit)
            .interactiveDismissDisabled(busy || reading || hasUnsavedBrandEdits).sheet(isPresented:$picker){pickerSheet}
            .alert("Sair do anúncio?",isPresented:$confirmDiscard){
                Button("Continuar editando",role:.cancel){}
                Button("Sair sem editar",role:.destructive){dismiss()}
            } message:{Text(locked ? "Um envio não confirmado pode permanecer em Envios neste aparelho." : "Se sair agora, as alterações deste formulário não serão salvas.")}
            .sheet(item:$localPreview){selected in localPreviewSheet(id:selected.id,style:style)}
            .task {await loadPreviews()}
            .onDisappear{localPreview=nil;photoURLs=[:];cancelImport()}
            .onChange(of:d){_ in warning=nil;photoURLs=MarketOfferDraftProjection.matchingPreviews(photoURLs,photos:d.photos)}.onChange(of:price){_ in warning=nil}
    }
    private func localPhoto(_ id:UUID)->UIImage? {
        // Resolve within the current draft, never from a stored URL or another session.
        guard let bytes=d.photos.first(where:{$0.id==id})?.jpeg else{return nil}
        return UIImage(data:bytes)
    }
    private func localPreviewSheet(id:UUID,style:MarketComposerVisualStyle)->some View {
        VStack(spacing:12){
            HStack {
                Text(d.photos.first?.id==id ? "Foto da capa" : "Foto do item")
                    .font(style.font(20,.semibold)).foregroundColor(style.foreground).accessibilityAddTraits(.isHeader)
                Spacer()
                Button("Voltar"){localPreview=nil}.font(style.font(14,.semibold)).foregroundColor(style.primary).frame(minHeight:44)
            }.padding(.horizontal,20)
            if let image=localPhoto(id) {
                Image(uiImage:image).resizable().scaledToFit().frame(maxWidth:.infinity,maxHeight:.infinity)
                    .accessibilityLabel("Prévia local da foto").accessibilityIdentifier("market.editor.photo.localPreview")
            }else if d.photos.contains(where:{$0.id==id && $0.jpeg==nil}),let signed=photoURLs[id]{
                AsyncImage(url:signed){phase in
                    switch phase {
                    case .success(let image):image.resizable().scaledToFit().accessibilityLabel("Prévia da foto publicada")
                    case .failure:Text("Não foi possível carregar a foto.").foregroundColor(style.muted)
                    default:ProgressView("Carregando foto…")
                    }
                }.frame(maxWidth:.infinity,maxHeight:.infinity).accessibilityIdentifier("market.editor.photo.remotePreview")
            }else{
                Text("Esta foto não está mais disponível no rascunho.")
                    .foregroundColor(style.muted).frame(maxWidth:.infinity,maxHeight:.infinity).padding(.horizontal,20)
            }
        }.padding(.vertical,12).background(style.background)
    }
    private var nativeForm:some View {
        NavigationView {
            Form {
                Group { listingFields; marginFields; photoFields; ownedVideoButton
                    consentRow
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
    /// Mirrors React TradeRangeCard: integer cents/floor, 0...50% margins.
    /// Separate native sliders give each thumb an independent accessible control.
    private func brandedRange(_ cents:Int,style:MarketComposerVisualStyle)->some View {
        let low=Int(Int64(cents)*Int64(100-d.marginDown)/100)
        let high=Int(Int64(cents)*Int64(100+d.marginUp)/100)
        return VStack(alignment:.leading,spacing:12) {
            Label("Faixa de Troca",systemImage:"arrow.left.arrow.right")
                .font(style.font(16,.bold)).foregroundColor(style.foreground)
            Text("Aceito trocar por itens que valem entre:")
                .font(style.font(14,.regular)).foregroundColor(style.muted)
            HStack(spacing:8) {
                rangeAmount(currency(low),caption:"mínimo",style:style)
                Image(systemName:"arrow.left.arrow.right").foregroundColor(style.primary).accessibilityHidden(true)
                rangeAmount(currency(high),caption:"máximo",style:style)
            }
            marginSlider("Abaixo do valor",value:$d.marginDown,style:style)
            marginSlider("Acima do valor",value:$d.marginUp,style:style)
            Divider()
            Label("Você receberá propostas de troca apenas de itens dentro desta faixa de valor.",systemImage:"info.circle")
                .font(style.font(12,.regular)).foregroundColor(style.muted)
        }.padding(16)
            .background(RoundedRectangle(cornerRadius:16).fill(style.card))
            .overlay(RoundedRectangle(cornerRadius:16).strokeBorder(style.foreground.opacity(0.10),lineWidth:1))
    }
    private func rangeAmount(_ value:String,caption:String,style:MarketComposerVisualStyle)->some View {
        VStack(spacing:4) {
            Text(value).font(style.font(16,.bold)).foregroundColor(style.foreground)
            Text(caption).font(style.font(12,.regular)).foregroundColor(style.muted)
        }.frame(maxWidth:.infinity).multilineTextAlignment(.center)
          .accessibilityElement(children:.combine)
    }
    private func marginSlider(_ title:String,value:Binding<Int>,style:MarketComposerVisualStyle)->some View {
        let binding=Binding<Double>(get:{Double(value.wrappedValue)},set:{value.wrappedValue=Int($0.rounded())})
        return VStack(alignment:.leading,spacing:2) {
            Text(title+" · "+String(value.wrappedValue)+"%")
                .font(style.font(12,.regular)).foregroundColor(style.muted).accessibilityHidden(true)
            Slider(value:binding,in:0...50,step:1)
                .tint(style.primary).frame(minHeight:44)
                .accessibilityLabel(title).accessibilityValue(String(value.wrappedValue)+"%")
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
                photoURLs=[:]
                guard d.isEdit,let provider=service as? any MarketPhotoPreviewProviding else {return}
                let item=d.id
                do {
                    let signed=try await provider.previews(for:item)
                    try Task.checkCancellation()
                    guard d.id==item else{return}
                    photoURLs=MarketOfferDraftProjection.matchingPreviews(signed,photos:d.photos)
                } catch {
                    if !Task.isCancelled,d.id==item { message="Não foi possível carregar as prévias das fotos." }
                }
    }
    private func cancelImport(){let stop=abortImport;importID=nil;abortImport=nil;reading=false;stop?()}
    @MainActor private func submit(check: Bool) async {
        guard !busy, !completed, !Task.isCancelled else { return }; busy=true; defer { busy=false }
        do {
            guard let cents=parseCents(price) else { throw MarketError("Informe um valor válido, por exemplo 125,90.") }
            var candidate=d;candidate.priceCents=cents;try candidate.validate(requireConsent: !(candidate.isEdit && candidate.editContext != nil))
            if locked {
                guard !check,pricedDraft==candidate else { throw MarketError("Retome somente o mesmo anúncio em Envios neste aparelho.") }
            } else if !check {
                guard warning != nil,pricedDraft==candidate else {
                    warning=nil;pricedDraft=nil
                    throw MarketError("O anúncio mudou. Revise o preço antes de continuar.")
                }
            } else {
                let r: PriceReview
                do { r=try await service.review(candidate) }
                catch is CancellationError { return }
                catch { r = .init(warning:"Preço não verificado. Confirma que ele reflete o mercado?") }
                try Task.checkCancellation()
                var current=d;current.priceCents=parseCents(price) ?? -1
                guard current==candidate else {
                    warning=nil;pricedDraft=nil
                    throw MarketError("O anúncio mudou. Revise o preço antes de continuar.")
                }
                if let text=r.warning { pricedDraft=candidate;warning=text;return }
            }
            try Task.checkCancellation()
            locked=true;pricedDraft=candidate;warning=nil
            let result=try await service.save(candidate)
            try Task.checkCancellation()
            switch result { case .approved: message="Anúncio aprovado."; case .saved: message="Alterações salvas."; case .queued: message="Anúncio enviado para análise."; case .rejected(let reason): message="Anúncio não aprovado: "+reason }
            completed=true
        } catch is CancellationError { return } catch { message=error.localizedDescription }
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
