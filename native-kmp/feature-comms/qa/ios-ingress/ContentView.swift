import SwiftUI
import UserNotifications

/// Offline-only member directory. No APNs registration, real service tokens, microphone or call SDK.
private struct FixtureAuthority:IOSChatIngressAuthority {
    let userID=UUID(uuidString:"10000000-0000-4000-8000-000000000001")!
    let thread=UUID(uuidString:"10000000-0000-4000-8000-000000000002")!
    let call=UUID(uuidString:"10000000-0000-4000-8000-000000000003")!
    func verifyChatMember(conversation:UUID) async throws->Bool{conversation==thread}
    func ringingConversation(call:UUID) async throws->UUID?{call==self.call ? thread:nil}
}
@MainActor private final class ProbeModel:NSObject,ObservableObject,UNUserNotificationCenterDelegate {
    @Published var status="Aguardando evento local."
    let gate=IOSChatIngress(authority:FixtureAuthority())
    func listen(){UNUserNotificationCenter.current().delegate=self}
    func input(_ value:IOSChatIngressIntent?) async {
        guard let value else{return}
        switch await gate.resolve(value){
        case .destination(.conversation):status="Conversa local confirmada."
        case .destination(.inspectIncomingCall):status="Chamada local para inspecionar. Não atendida."
        case .destination(.inbox):status="Caixa de entrada local."
        case .ignored:status="Evento ignorado."
        case .unavailable:status="Não foi possível verificar."
        }
    }
    nonisolated func userNotificationCenter(_ center:UNUserNotificationCenter,willPresent notification:UNNotification,withCompletionHandler completionHandler:@escaping (UNNotificationPresentationOptions)->Void){
        let value=IOSChatIngressIntent.foreground(notification);completionHandler([])
        Task{@MainActor [weak self] in await self?.input(value)}
    }
    nonisolated func userNotificationCenter(_ center:UNUserNotificationCenter,didReceive response:UNNotificationResponse,withCompletionHandler completionHandler:@escaping ()->Void){
        let value=IOSChatIngressIntent.tap(response);completionHandler()
        Task{@MainActor [weak self] in await self?.input(value)}
    }
}
struct ContentView:View {
    @StateObject private var model=ProbeModel()
    var body:some View{VStack(spacing:12){
        Text("HYPOU · Notificações de demonstração").font(.headline)
        Text(model.status)
        Button("Autorizar neste simulador"){
            UNUserNotificationCenter.current().requestAuthorization(options:[.alert]){_,_ in}
        }
        Text("Somente dados locais; nenhum áudio ou vídeo.")
    }.padding().onAppear{model.listen()}.onOpenURL{url in
        Task{await model.input(.link(url,associatedHosts:["hypou-preview.invalid"],allowHypouChatScheme:true))}
    }}
}
