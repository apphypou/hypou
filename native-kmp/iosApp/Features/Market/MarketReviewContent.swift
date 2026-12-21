import SwiftUI

/// Pure native presentation. The shared engine supplies already scoped, localized rows;
/// this view neither infers participant sides nor computes money, permissions, or receipts.
struct MarketReviewPresentation {
    let status:String, mine:[String], theirs:[String], notices:[String]
}
struct MarketReviewContent:View {
    let content:MarketReviewPresentation
    var body:some View {
        Section{Text(content.status).font(.headline).accessibilityIdentifier("market.trade.status")}
        rows("Sua parte",content.mine)
        rows("Parte da outra pessoa",content.theirs)
        if !content.notices.isEmpty {rows("Andamento",content.notices)}
    }
    @ViewBuilder private func rows(_ title:String,_ values:[String])->some View {
        Section {
            ForEach(Array(values.enumerated()),id:\.offset){ row in Text(row.element).fixedSize(horizontal:false,vertical:true) }
        } header: {Text(title)}
    }
}
