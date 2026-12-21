#if os(iOS)
import SwiftUI
import UIKit

/// OS mail composer/handoff only. It never calls the backend, creates a ticket, or sends mail.
@MainActor public struct HypouSupportPanel:View {
    @Environment(\.dismiss) private var dismiss
    @Environment(\.openURL) private var openURL
    @State private var topic=HypouSupportContact.general
    @State private var fallback=false
    @State private var copied=false
    public init(){}
    public var body:some View {
        NavigationView {
            Form {
                Section("Como podemos ajudar?"){
                    Picker("Assunto",selection:$topic){ForEach(HypouSupportContact.allCases){t in Text(t.title).tag(t)}}
                    Text(topic.guidance)
                }
                Section("Contato do Hypou"){
                    Text(HypouSupportContact.address).textSelection(.enabled)
                    Button("Abrir aplicativo de e-mail"){
                        copied=false
                        openURL(topic.mailURL){handled in Task{@MainActor in fallback = !handled}}
                    }
                    Button("Copiar endereço de e-mail"){UIPasteboard.general.string=HypouSupportContact.address;copied=true}
                    if fallback{Text("Não foi possível abrir o aplicativo de e-mail. Copie o endereço e use o serviço de sua preferência.")}
                    if copied{Text("Endereço copiado.")}
                }
                Section{Text("Abrir o e-mail não envia a mensagem nem exclui sua conta. Nenhuma conversa ou foto é anexada.").font(.footnote)}
            }.navigationTitle("Ajuda e contato")
            .toolbar{ToolbarItem(placement:.cancellationAction){Button("Fechar"){dismiss()}}}
        }.navigationViewStyle(.stack)
    }
}
#endif
