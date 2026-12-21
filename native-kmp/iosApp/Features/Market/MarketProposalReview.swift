import Foundation
#if canImport(SwiftUI)
import SwiftUI
#endif

/// UI-only snapshot. Kotlin assesses value/stock/eligibility and revalidates again before transport.
struct MarketProposalTicket: Equatable {
    let id:UUID, target:UUID, seller:String, buyer:String
    let quantities:[String:Int], cash:Int32, itemTitle:String, lines:[String], total:String
}
struct MarketProposalReviewFlow {
    enum Phase { case draft, review, sending, uncertain, sent }
    private(set) var phase:Phase = .draft
    private(set) var ticket:MarketProposalTicket?
    private(set) var receipt:String?
    mutating func open(_ value:MarketProposalTicket) {
        guard phase == .draft else{return};ticket=value;phase = .review
    }
    mutating func edit(){
        guard phase == .review else{return};ticket=nil;phase = .draft
    }
    mutating func begin()->MarketProposalTicket?{
        guard (phase == .review || phase == .uncertain),let ticket else{return nil}
        phase = .sending;return ticket
    }
    mutating func failed(_ id:UUID){
        guard phase == .sending,ticket?.id==id else{return};phase = .uncertain
    }
    mutating func finish(_ id:UUID,receipt:String){
        guard phase == .sending,ticket?.id==id,!receipt.isEmpty else{return};self.receipt=receipt;phase = .sent
    }
}
#if canImport(SwiftUI)
struct MarketProposalReviewContent:View {
    let flow:MarketProposalReviewFlow
    let send:()->Void,edit:()->Void
    @ViewBuilder var body:some View {if let ticket=flow.ticket {
        Section {
            Text(ticket.itemTitle).bold()
            ForEach(Array(ticket.lines.enumerated()),id:\.offset){ row in Text(row.element) }
            Text("Total: "+ticket.total).accessibilityIdentifier("market.review.total")
            switch flow.phase {
            case .review:
                Text("Confira antes de enviar. O Hypou não processa pagamentos.")
                Button("Confirmar envio",action:send).accessibilityIdentifier("market.proposal.send")
                Button("Voltar e editar",action:edit).accessibilityIdentifier("market.review.edit")
            case .sending: ProgressView("Enviando proposta")
            case .uncertain:
                Text("Envio não confirmado. Confira suas propostas ou retome o mesmo envio, sem criar outra tentativa.")
                Button("Retomar o mesmo envio",action:send).accessibilityIdentifier("market.review.retry")
            case .sent: Label("Proposta enviada",systemImage:"checkmark.circle").accessibilityIdentifier("market.review.sent")
            case .draft: EmptyView()
            }
        } header:{Text("Revisão da proposta")}
    }}
}
#endif
