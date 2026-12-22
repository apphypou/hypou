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
    @ScaledMetric(relativeTo:.headline) private var titleSize:CGFloat=20
    @ScaledMetric(relativeTo:.body) private var bodySize:CGFloat=14
    @ScaledMetric(relativeTo:.footnote) private var subtitleSize:CGFloat=13
    public init(){}
    private let tint=Color(red:0.059,green:0.902,blue:0.875)
    public var body:some View {
        ZStack {
            Color(red:0.11,green:0.11,blue:0.11).ignoresSafeArea()
            ScrollView{
                VStack(alignment:.leading,spacing:16) {
                    HStack(alignment:.top){
                        Text("Sobre o Hypou").font(.system(size:titleSize,weight:.semibold)).fixedSize(horizontal:false,vertical:true).accessibilityAddTraits(.isHeader)
                        Spacer()
                        Button(action:{dismiss()}){Image(systemName:"xmark").font(.system(size:16)).foregroundStyle(.white.opacity(0.7)).frame(width:44,height:44).background(.white.opacity(0.07),in:Circle())}
                            .buttonStyle(.plain).accessibilityLabel("Fechar")
                    }
                    Text("Encontre itens, descubra interesses em comum e combine trocas com outras pessoas.")
                        .font(.system(size:bodySize)).foregroundStyle(.white.opacity(0.7)).lineSpacing(4)
                    Button{
                        copied=false
                        openURL(topic.mailURL){handled in Task{@MainActor in fallback = !handled}}
                    }label:{
                        Text(HypouSupportContact.address).font(.system(size:bodySize)).underline().foregroundStyle(tint)
                            .frame(minHeight:44,alignment:.leading)
                    }.buttonStyle(.plain).accessibilityHint("Abre o aplicativo de e-mail sem enviar uma mensagem")
                    Divider().overlay(.white.opacity(0.10))
                    Picker("Assunto",selection:$topic){ForEach(HypouSupportContact.allCases){t in Text(t.title).tag(t)}}.pickerStyle(.menu)
                    Text(topic.guidance).font(.system(size:subtitleSize)).foregroundStyle(.white.opacity(0.65)).lineSpacing(4)
                    Button(action:{UIPasteboard.general.string=HypouSupportContact.address;copied=true}){
                        Text("Copiar endereço de e-mail").font(.system(size:bodySize,weight:.semibold)).foregroundStyle(tint)
                            .fixedSize(horizontal:false,vertical:true)
                            .frame(minWidth:44,minHeight:44,alignment:.leading).contentShape(Rectangle())
                    }.buttonStyle(.plain)
                    if fallback{Text("Não foi possível abrir o aplicativo de e-mail. Copie o endereço e use o serviço de sua preferência.").font(.footnote)}
                    if copied{Text("Endereço copiado.").font(.footnote)}
                    Text("Abrir o e-mail não envia a mensagem nem exclui sua conta. Nenhuma conversa ou foto é anexada.")
                        .font(.footnote).foregroundStyle(.white.opacity(0.6))
                }.padding(20)
                    .frame(maxWidth:512)
                    .background(Color(red:0.15,green:0.15,blue:0.15),in:RoundedRectangle(cornerRadius:16))
                    .overlay(RoundedRectangle(cornerRadius:16).strokeBorder(.white.opacity(0.10)))
                    .padding(20)
                    .frame(maxWidth:.infinity)
            }
        }.foregroundStyle(.white).tint(tint).preferredColorScheme(.dark)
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
