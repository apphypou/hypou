import SwiftUI

/// Clean-room presentation fixture. No KMP shim, installation, microphone/camera, SDK, secrets or HTTP.
/// The composer, voice buttons and call sheet below are the real production views from CallPanel.swift.
struct ContentView:View {
    @State private var draft=""
    @State private var last=""
    @State private var note=""
    @State private var stage=0
    @State private var call=0
    @State private var permitted=false
    @State private var failNext=false
    @State private var pending=false
    @State private var receipts=0
    var body:some View {
        VStack {
            Text("HYPOU · Chat de demonstração").font(.headline)
            if call==0 {
                if !last.isEmpty {Text(last)}
                CommsChatComposer(draft:$draft,accepted:true,pending:pending,sending:false) {
                    if failNext && !pending {failNext=false;pending=true;return}
                    last=draft;draft="";pending=false;receipts += 1
                }
                if pending {Text("Envio sem confirmação.")}
                if receipts>0 {Text("Recibos locais: "+String(receipts))}
                Button("Simular falha no próximo envio"){ failNext=true }.disabled(pending)
                if stage==2 {Text("Áudio preparado, não enviado.");Button("Descartar áudio"){stage=0;note=""}}
                else {
                    VoiceNoteControls(active:stage==1,busy:false,note:note,start:{
                        if permitted {stage=1;note="Gravando (simulação local)."}else{note="Microfone não autorizado."}
                    },finish:{stage=2;note=""},cancel:{stage=0;note="Nada foi enviado."})
                }
                Button(permitted ? "Negar permissão simulada":"Permitir microfone simulado") {permitted.toggle()}
                Button("Simular chamada recebida"){call=1}
            }else{
                CallPanel(state:CallPanelSnapshot(title:call==1 ? "Chamada recebida":(call==2 ? "Em chamada":"Chamada encerrada"),
                    detail:"Somente interface. Nenhuma chamada real.",allowAccept:call==1,allowDecline:call==1,
                    allowEnd:call==2,allowClose:call==3,fixture:true),accept:{call=2},decline:{call=3},end:{call=3},close:{call=0})
            }
        }.padding()
    }
}
