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
        VStack(spacing:0) {
            HStack{Text("Ajuda e contato").font(.headline).accessibilityAddTraits(.isHeader);Spacer();Button("Fechar"){dismiss()}}.padding()
            Form {
                Section("Como podemos ajudar?"){
                    Picker("Assunto",selection:$topic){ForEach(HypouSupportContact.allCases){t in Text(t.title).tag(t)}}.pickerStyle(.menu)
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
            }
        }
    }
}
@MainActor public struct HypouChatReportForm:View {
    @Environment(\.dismiss) var dismiss
    @State private var reason="Golpe"
    @State private var detail=""
    @State private var progress=ChatReportProgress()
    private let reasons:[String]
    private let canCheck:Bool
    let send:(String,String)async throws->Void
    let check:(String,String)async throws->ChatReportReceipt
    public init(reasons:[String],canCheck:Bool,send:@escaping(String,String)async throws->Void,check:@escaping(String,String)async throws->ChatReportReceipt){
        self.reasons=reasons;_reason=State(initialValue:reasons.first ?? "");self.canCheck=canCheck;self.send=send;self.check=check
    }
    private var busy:Bool{progress.stage == .writing || progress.stage == .checking}
    private func update(_ verify:Bool) async {
        if verify{guard canCheck,progress.beginCheck() else{return}}else{guard progress.beginWrite() else{return}}
        do{
            if verify{let receipt=try await check(reason,detail);progress.resolve(receipt)}
            else{try await send(reason,detail);progress.resolve(.matching)}
            if progress.stage == .accepted{dismiss()}
        }catch ChatReportIssue.differentPending{progress.resolve(.different)}
        catch CommsError.forbidden{progress.deny()}
        catch CommsError.unauthenticated{progress.deny()}
        catch{progress.unknown()}
    }
    public var body:some View {
        Form {
            Section("Denunciar usuário"){
                Picker("Motivo",selection:$reason){ForEach(reasons,id:\.self){r in Text(r).tag(r)}}.disabled(progress.stage != .editing)
                TextField("Detalhes (opcional)",text:$detail).disabled(progress.stage != .editing)
                if !progress.feedback.isEmpty{Text(progress.feedback)}
                if progress.stage == .editing {
                    Button("Enviar denúncia"){Task{await update(false)}}.disabled(reason.isEmpty)
                } else if canCheck && (progress.stage == .uncertain || progress.stage == .missing) {
                    Button("Verificar envio"){Task{await update(true)}}
                }
                Button("Fechar",role:.cancel){dismiss()}.disabled(busy)
            }
        }.interactiveDismissDisabled(busy)
    }
}

#endif
