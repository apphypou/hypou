import SwiftUI

/// Render-only native view. The iOS app supplies KMP-authoritative state; QA can render static states
/// directly without pretending a KMP binary or a provider connection exists.
struct CallPanelSnapshot {
    var title:String, detail:String
    var allowAccept=false, allowDecline=false, allowEnd=false, allowVerify=false, allowClose=false
    var video=false, busy=false, fixture=false
    var micLabel:String?=nil,cameraLabel:String?=nil
}
struct CallPanel:View {
    let state:CallPanelSnapshot
    var accept:()->Void={}, decline:()->Void={}, end:()->Void={}, verify:()->Void={}, close:()->Void={}, toggleMic:()->Void={}, toggleCamera:()->Void={}
    var body:some View {
        VStack(spacing:22) {
            if state.fixture{Text("Demonstração local").font(.caption)}
            Spacer()
            Image(systemName:state.video ? "video.circle.fill":"phone.circle.fill").font(.system(size:68)).foregroundStyle(.blue).accessibilityHidden(true)
            Text(state.title).font(.title2.bold()).multilineTextAlignment(.center).accessibilityAddTraits(.isHeader)
            Text(state.detail).font(.body).foregroundStyle(.secondary).multilineTextAlignment(.center)
            Spacer()
            if state.allowAccept{Button("Atender",action:accept).buttonStyle(.borderedProminent)}
            if state.allowDecline{Button("Recusar",role:.destructive,action:decline).buttonStyle(.bordered)}
            if let label=state.micLabel{Button(label,action:toggleMic)}
            if let label=state.cameraLabel{Button(label,action:toggleCamera)}
            if state.allowEnd{Button("Encerrar",role:.destructive,action:end).buttonStyle(.borderedProminent)}
            if state.allowVerify{Button("Verificar estado",action:verify).buttonStyle(.bordered)}
            if state.allowClose{Button("Fechar",action:close)}
        }.padding(24).disabled(state.busy).accessibilityIdentifier("native-call-panel")
    }
}

struct CommsChatComposer:View {
    @Binding var draft:String
    @FocusState private var editing:Bool
    let accepted:Bool, pending:Bool, sending:Bool, send:()->Void
    private var canSend:Bool {accepted && !sending && (pending || !draft.trimmingCharacters(in:.whitespacesAndNewlines).isEmpty)}
    private func submit(){guard canSend else{return};editing=false;send()}
    var body:some View{HStack{
        if pending {
            // The unresolved request is immutable. Do not expose an editable control while retry
            // will send the original body, even if accessibility/keyboard ignores disabled state.
            Text(draft).lineLimit(3).frame(maxWidth:.infinity,alignment:.leading)
        }else{
            TextField("Sua mensagem",text:$draft).textFieldStyle(.roundedBorder).disabled(!accepted)
                .focused($editing).submitLabel(.send).onSubmit(submit)
        }
        Button(pending ? "Tentar novamente":"Enviar",action:submit)
            .disabled(!accepted || sending || (!pending && draft.trimmingCharacters(in:.whitespacesAndNewlines).isEmpty))
    }.padding()}
}
struct VoiceNoteControls:View {
    let active:Bool,busy:Bool,note:String,start:()->Void,finish:()->Void,cancel:()->Void
    var body:some View{VStack{
        if active {HStack{Button("Concluir gravação",action:finish);Button("Cancelar gravação",action:cancel)}}
        else {Button("Gravar áudio",action:start).disabled(busy)}
        if !note.isEmpty {Text(note).font(.caption)}
    }}
}
