import SwiftUI

/// One persistent native tab identity per feature. The live app and offline pilot share exactly this chrome.
struct HypouTabShell<E:View,M:View,C:View,A:View>:View {
    @Binding var selection:Int
    let explore:E
    let market:M
    let chat:C
    let account:A
    init(selection:Binding<Int>,@ViewBuilder explore:()->E,@ViewBuilder market:()->M,
         @ViewBuilder chat:()->C,@ViewBuilder account:()->A) {
        _selection=selection;self.explore=explore();self.market=market();self.chat=chat();self.account=account()
    }
    var body:some View {
        TabView(selection:$selection) {
            explore.tabItem {Label("Explorar",systemImage:"safari")}.tag(0)
            market.tabItem {Label("Trocas",systemImage:"arrow.left.arrow.right")}.tag(1)
            chat.tabItem {Label("Chat",systemImage:"bubble.left.and.bubble.right")}.tag(2)
            account.tabItem {Label("Perfil",systemImage:"person.crop.circle")}.tag(3)
        }
    }
}
