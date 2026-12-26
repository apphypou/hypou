import SwiftUI

/// Pure native presentation. The shared engine supplies already scoped, localized rows;
/// this view neither infers participant sides nor computes money, permissions, or receipts.
struct MarketReviewConfirmation {
    let mine:Bool
    let theirs:Bool
}
struct MarketReviewPresentation {
    let status:String, mine:[String], theirs:[String], notices:[String]
    let delivery:MarketReviewConfirmation?
    init(status:String,mine:[String],theirs:[String],notices:[String],delivery:MarketReviewConfirmation?=nil) {
        self.status=status;self.mine=mine;self.theirs=theirs;self.notices=notices;self.delivery=delivery
    }
}
struct MarketReviewContent:View {
    let content:MarketReviewPresentation
    var body:some View {
        Section{Text(content.status).font(.headline).accessibilityIdentifier("market.trade.status")}
        rows("Sua parte",content.mine)
        rows("Parte da outra pessoa",content.theirs)
        if let delivery=content.delivery {
            Section {
                confirmationRow("Você",confirmed:delivery.mine,id:"mine")
                confirmationRow("Outra pessoa",confirmed:delivery.theirs,id:"other")
            } header:{Text("Confirmação de entrega")}
        }
        if !content.notices.isEmpty {rows("Andamento",content.notices)}
    }
    private func confirmationRow(_ party:String,confirmed:Bool,id:String)->some View {
        let state=confirmed ? "Confirmou" : "Pendente"
        return HStack(alignment:.top,spacing:12){
            Image(systemName:confirmed ? "checkmark.circle.fill":"circle")
                .foregroundColor(confirmed ? .green:.secondary).accessibilityHidden(true)
            VStack(alignment:.leading,spacing:4){
                Text(party).font(.subheadline.weight(.semibold))
                Text(state).font(.caption).foregroundColor(.secondary)
            }.frame(maxWidth:.infinity,alignment:.leading)
        }.accessibilityElement(children:.ignore)
            .accessibilityLabel(party).accessibilityValue(state)
            .accessibilityIdentifier("market.trade.delivery."+id)
    }
    @ViewBuilder private func rows(_ title:String,_ values:[String])->some View {
        Section {
            ForEach(Array(values.enumerated()),id:\.offset){ row in Text(row.element).fixedSize(horizontal:false,vertical:true) }
        } header: {Text(title)}
    }
}
