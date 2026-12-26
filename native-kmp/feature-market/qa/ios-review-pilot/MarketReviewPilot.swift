import SwiftUI

// Standalone QA target: include ONLY this file and iosApp/Features/Market/MarketReviewContent.swift.
// No HypouShared binary, real account, storage, network or photo library.
@main struct MarketReviewPilot:App {
    var body:some Scene {WindowGroup {MarketReviewPilotView()} }
}
struct MarketReviewPilotView:View {
    @State private var state=0
    let examples=[
        MarketReviewPresentation(status:"Proposta",mine:["2 × Jogo azul · R$ 40,00 por unidade no anúncio","Dinheiro combinado: R$ 20,00","Subtotal identificado: R$ 100,00"],theirs:["1 × Controle · R$ 100,00 por unidade no anúncio","Subtotal identificado: R$ 100,00"],notices:[]),
        MarketReviewPresentation(status:"Negociação aceita",mine:["1 × Controle"],theirs:["Dinheiro combinado: R$ 100,00"],notices:[],delivery:.init(mine:false,theirs:false)),
        MarketReviewPresentation(status:"Negociação aceita",mine:["1 × Controle"],theirs:["Dinheiro combinado: R$ 100,00"],notices:[],delivery:.init(mine:true,theirs:false)),
        MarketReviewPresentation(status:"Negociação aceita",mine:["1 × Controle"],theirs:["Dinheiro combinado: R$ 100,00"],notices:[],delivery:.init(mine:false,theirs:true)),
        MarketReviewPresentation(status:"Negociação aceita",mine:["1 × Controle"],theirs:["Dinheiro combinado: R$ 100,00"],notices:[],delivery:.init(mine:true,theirs:true)),
        MarketReviewPresentation(status:"Concluída",mine:["1 × Controle"],theirs:["Dinheiro combinado: R$ 100,00"],notices:["Sua confirmação: registrada · Outra pessoa: confirmou"])
    ]
    var body:some View {NavigationView {List {
        Text("Conta de teste · sem conexão").font(.footnote)
        MarketReviewContent(content:examples[state])
        Button("Próximo estado de teste"){state=(state+1)%examples.count}
    }.navigationTitle("Detalhes da negociação")}}
}
