import SwiftUI
import Foundation

// Disposable executable. Same exact production editor and review leaf; no HypouShared mock.
@main struct MarketEditorProposalPilot:App {
    var body:some Scene {WindowGroup {MarketEditorProposalPilotView()}}
}
struct MarketEditorProposalPilotView:View {
    @State private var service=FixtureMarket()
    @State private var destination=0
    @State private var flow=MarketProposalReviewFlow()
    @State private var writes=0
    @State private var seedNote="Preparando fixture"
    var body:some View {NavigationView {Group { if destination==1 {MarketRootView(service:service).toolbar{Button("Voltar ao piloto"){destination=0}}}else{List {
        Text("Somente fixture · sem rede").accessibilityIdentifier("qa.market.fixture")
        Button("Abrir anúncios"){destination=1}.accessibilityIdentifier("qa.market.editor.open")
        Button("Revisar proposta de teste"){flow=MarketProposalReviewFlow();flow.open(MarketProposalTicket(id:UUID(),target:UUID(),seller:"seller",buyer:"buyer",quantities:["jogo":2],cash:2000,itemTitle:"Controle de teste",lines:["2 × Jogo azul","Dinheiro combinado: R$ 20,00"],total:"R$ 100,00"));destination=2}.accessibilityIdentifier("qa.market.offer.open")
        Text(seedNote)
        if destination==2 {
            MarketProposalReviewContent(flow:flow,send:{if let t=flow.begin(){writes+=1;flow.finish(t.id,receipt:"fixture-receipt")}},edit:{flow.edit();destination=0})
            Text("Envios confirmados: "+String(writes)).accessibilityIdentifier("qa.market.writes")
        }
    }.navigationTitle("Mercado local")}}.task{await seed()}}}
    @MainActor private func seed()async {
        guard (await service.listings()).isEmpty else{return}
        var d=ListingDraft();d.id=UUID(uuidString:"aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee")!;d.name="Jogo de teste";d.description="Ficha sintética";d.category="Videogames";d.location="Itamarandiba";d.priceCents=4000;d.consent=true
        d.photos=[ListingPhoto(id:UUID(),remoteURL:"fixture:photo")]
        do{_=try await service.save(d);seedNote="1 anúncio de teste"}catch{seedNote="Falha ao preparar fixture"}
    }
}
