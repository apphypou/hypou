import SwiftUI
/// Local, non-network fixture: mail is always rejected, and report writes/reads only count taps.
struct ContentView:View {
    @State private var help=false
    @State private var report=false
    @State private var writes=0
    @State private var reads=0
    var body:some View{
        VStack {
            Button("Abrir ajuda de demonstração"){help=true}
            Button("Abrir denúncia simulada"){report=true}
            Text("Escritas simuladas: "+String(writes));Text("Verificações locais: "+String(reads))
        }
        .sheet(isPresented:$help){HypouSupportPanel().environment(\.openURL,OpenURLAction{_ in .discarded})}
        .sheet(isPresented:$report){
            HypouChatReportForm(reasons:["Golpe","Outro"],canCheck:true,
                send:{_,_ in writes+=1;throw ChatReportIssue.uncertain},
                check:{_,_ in reads+=1;return .matching})
        }
    }
}
