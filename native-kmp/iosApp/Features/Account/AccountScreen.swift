import SwiftUI
import Foundation
#if canImport(HypouShared)
import HypouShared
#endif

public enum AccountNextDestination: Equatable { case explore, createItem }

// Pure handoff policy; the host rechecks this owner against its current authenticated member.
struct AccountOnboardingHandoff {
    private(set) var pendingOwner: String?
    mutating func receive(previousPage:String, previousOwner:String?, page:String, owner:String?, status:String, hasDestinations:Bool) -> Bool {
        if previousOwner != owner { pendingOwner=nil;return true }
        guard page=="HOME", let owner, !owner.isEmpty, status.isEmpty else { pendingOwner=nil;return false }
        guard previousPage=="INTERESTS" else { return false }
        pendingOwner=hasDestinations ? owner : nil
        return !hasDestinations
    }
    mutating func take(choice:AccountNextDestination, owner:String?) -> (String, AccountNextDestination)? {
        let pending=pendingOwner;pendingOwner=nil
        guard let pending, pending==owner else{return nil}
        return (pending,choice)
    }
}
// End of pure handoff policy.

/// Native, accessible SwiftUI forms. No WebView and no credentials, fake success or network calls in the smoke constructor.
public struct AccountScreen: View {
    #if canImport(HypouShared)
    private let bridge: AccountBridge?
    private let social: NativeAccountSocial?
    private let settings: SettingsBridge?
    private let incomingURL: Binding<URL?>?
    private let onOnboardingDestination: ((String, AccountNextDestination)->Void)?
    private let onOpenWishes: (() -> Void)?
    public init(bridge: AccountBridge, social: NativeAccountSocial? = nil, settings: SettingsBridge? = nil, incomingURL: Binding<URL?>? = nil, onOnboardingDestination: ((String, AccountNextDestination)->Void)? = nil, onOpenWishes: (() -> Void)? = nil, onIdentityChanged: @escaping (String?) -> Void = { _ in }) {
        self.bridge = bridge; self.social = social; self.settings = settings; self.incomingURL = incomingURL; self.onOnboardingDestination=onOnboardingDestination; self.onOpenWishes=onOpenWishes; self.onIdentityChanged = onIdentityChanged
    }
    #endif
    private let onIdentityChanged: (String?) -> Void
    public init() {
        #if canImport(HypouShared)
        bridge = nil; social = nil; settings = nil; incomingURL = nil; onOnboardingDestination=nil; onOpenWishes=nil
        #endif
        onIdentityChanged = { _ in }
    }
    @State private var standaloneURL: URL?
    @State private var restored = false
    @State private var handoff=AccountOnboardingHandoff()
    @State private var resendUntil:Date?
    @State private var busy = false
    @State private var page = "LOGIN"
    @State private var status = ""
    @State private var email = ""
    @State private var password = ""
    @State private var confirmation = ""
    @State private var code = ""
    @State private var name = ""
    @State private var location = ""
    @State private var bio = ""
    @State private var accepted = false
    @State private var interests = Set<String>()
    @State private var owner: String?
    @State private var needsApple = false
    @State private var settingsOpen = false
    public var body: some View {
        #if canImport(HypouShared)
        if let bridge = bridge {
            Form {
                Section {
                    AccountEntryFields(page:page,email:$email,password:$password,confirmation:$confirmation,code:$code,accepted:$accepted)
                    if page == "EDIT_PROFILE" { AccountProfileFields(name:$name,location:$location,bio:$bio) }
                    if page == "INTERESTS" { AccountInterestsFields(choices:bridge.categories(),selection:$interests) }
                    if page == "DELETE_CONFIRM" { AccountRemovalFields(accepted:$accepted,needsApple:needsApple,appleAvailable:social?.providers.contains("apple")==true) }
                    if page == "HOME" {
                        if handoff.pendingOwner != nil { AccountOnboardingFinish(destination:{ choice in
                            guard let callback=onOnboardingDestination, let (completedOwner,destination)=handoff.take(choice:choice,owner:owner) else{return}
                            callback(completedOwner,destination)
                        },hasDestinations:true) }
                        AccountProfileSummary(name:name,email:email,location:location,bio:bio)
                        if owner != nil,let onOpenWishes { Button("Meus desejos",action:onOpenWishes).accessibilityIdentifier("account.wishes") }
                        if settings != nil {Button("Preferências e bloqueios"){settingsOpen=true}.accessibilityIdentifier("account.settings")}
                    }
                    if !status.isEmpty { AccountStatusBanner(text:status) }
                    if busy { ProgressView("Aguarde") }
                } header: { Text(title).font(.headline) }
                if page != "HOME" { AccountSubmitButton(page:page) { Task { await run("SUBMIT",bridge) } }.disabled(!AccountEntryCopy.entryReady(page,email:email,password:password,confirmation:confirmation,code:code,accepted:accepted) || (page=="INTERESTS" && interests.isEmpty) || (page=="EDIT_PROFILE" && !AccountEntryCopy.profileReady(name,bio)) || (page == "DELETE_CONFIRM" && (!accepted || (needsApple && social?.providers.contains("apple") != true)))) }
                if page == "LOGIN" { if let social { ForEach(social.providers,id:\.self) { provider in Button("Continuar com "+provider.capitalized) { Task { await runSocial(provider,social,bridge) } } } }; command("Criar conta","REGISTER",bridge);command("Esqueci a senha","RECOVER",bridge) }
                else if page == "HOME" {
                    command("Editar perfil","EDIT",bridge);command("Alterar senha","CHANGE_PASSWORD",bridge)
                    AccountSessionControls(logout:{Task {await run("LOGOUT",bridge)}},requestDeletion:{Task {await run("REQUEST_DELETE",bridge)}})
                } else {
                    if page.hasSuffix("_CODE") { AccountResendButton(until:resendUntil) { Task { await run("RESEND",bridge) } } }
                    if page == "LOAD_PROFILE" { command("Sair","LOGOUT",bridge) } else { command("Voltar","BACK",bridge) }
                }
            }.disabled(busy || !restored)
            .task {
                guard !restored else { return }
                await run("RESTORE",bridge)
                guard !Task.isCancelled else { return }
                restored=true
                await drainCallback(bridge)
            }
            .onChange(of: incomingURL?.wrappedValue) { _ in Task { await drainCallback(bridge) } }
            .onChange(of: busy) { isBusy in if !isBusy { Task { await drainCallback(bridge) } } }
            .sheet(isPresented:$settingsOpen) { if let owner, let settings { NativeAccountSettingsPanel(bridge:settings,owner:owner).id(owner) } }
            .onOpenURL { url in
                guard incomingURL == nil, bridge.acceptsCallback(url:url.absoluteString) else { return }
                standaloneURL=url
                Task { await drainCallback(bridge) }
            }
        } else { preview }
        #else
        preview
        #endif
    }
    private var preview: some View { AccountEntryPreview() }
    private var title: String { ["LOGIN":"Entre no Hypou","REGISTER":"Crie sua conta","SIGNUP_CODE":"Confirme seu e-mail","RECOVER":"Recupere o acesso","RECOVERY_CODE":"Código de recuperação","RESET_PASSWORD":"Nova senha","LOAD_PROFILE":"Carregar perfil","EDIT_PROFILE":"Seu perfil","INTERESTS":"Seus interesses","HOME":"Minha conta","CHANGE_PASSWORD":"Alterar senha","DELETE_CONFIRM":"Excluir conta"][page] ?? "Conta" }
    #if canImport(HypouShared)
    /// A non-nil host binding owns delivery; the standalone listener never consumes the same URL.
    /// Wait for restore and other commands before claiming. Clear *before* awaiting the one-shot exchange.
    @MainActor private func drainCallback(_ bridge: AccountBridge) async {
        guard restored, !busy, let url = (incomingURL != nil ? incomingURL?.wrappedValue : standaloneURL) else { return }
        if let slot=incomingURL { slot.wrappedValue=nil } else { standaloneURL=nil }
        guard bridge.acceptsCallback(url:url.absoluteString) else { return }
        busy=true; defer { busy=false }
        do { let result=try await bridge.callback(url:url.absoluteString); apply(result) }
        catch { if !Task.isCancelled {status="Não foi possível confirmar o link. Use o código enviado por e-mail."} }
    }
    private func command(_ label:String,_ action:String,_ bridge:AccountBridge) -> some View { Button(label) { Task { await run(action,bridge) } } }
    @MainActor private func run(_ action:String,_ bridge:AccountBridge) async {
        guard !busy else { return };busy = true;defer { busy = false }
        do {
            let appleCode: String?
            if action == "SUBMIT", page == "DELETE_CONFIRM", accepted, needsApple, let social { appleCode = try await social.authorize("apple").authorizationCode } else { appleCode = nil }
            let result = try await bridge.submit(action:action,email:email,password:password,confirm:confirmation,code:code,accepted:accepted,name:name,location:location,bio:bio,interests:Array(interests),appleCode:appleCode)
            apply(result)
        } catch { if !Task.isCancelled {status = "Não foi possível confirmar a operação."} }
    }
    @MainActor private func runSocial(_ provider:String,_ social:NativeAccountSocial,_ bridge:AccountBridge) async {
        guard !busy else {return};busy=true;defer {busy=false}
        do { let c=try await social.authorize(provider);let result=try await bridge.social(provider:provider,idToken:c.idToken,nonce:c.nonce,providerAccess:c.accessToken);apply(result) }
        catch { if !Task.isCancelled {status="Autorização indisponível."} }
    }
    @MainActor private func apply(_ result:NativeAccountState) {
            let notifyHost=handoff.receive(previousPage:page,previousOwner:owner,page:result.page,owner:result.userId,status:result.status,hasDestinations:onOnboardingDestination != nil)
            if result.page != page || result.userId != owner { resendUntil=nil }
            if result.resendConfirmed { resendUntil=Date().addingTimeInterval(60) }
            needsApple=result.needsApple
            if result.page != page || result.userId != owner { password = "";confirmation = "";code = "";accepted = false;interests.removeAll();name = result.name;bio = result.bio;location = result.location;email = result.email }
            // Refresh confirmed profile values even when HOME reloads in place; never erase an active draft on failure.
            if result.page == "HOME" { name=result.name; location=result.location; bio=result.bio; email=result.email }
            if owner != result.userId { settingsOpen=false }
            owner = result.userId;page = result.page;status = result.status
            if notifyHost {onIdentityChanged(result.userId)}
    }
    #endif
}

// The SAME native fields/labels/CTA render in the KMP-backed screen and the isolated offline fixture.
enum AccountEntryCopy {
    static func normalizeCode(_ input:String) -> String {
        // OTP AutoFill and pasted email codes can contain spaces, line breaks or a separator.
        // Do not silently truncate a longer code, reinterpret letters, or submit on paste.
        input.filter { !$0.isWhitespace && $0 != "-" }
    }
    static func completeCode(_ value:String) -> Bool {
        value.utf8.count == 6 && value.utf8.allSatisfy { 48...57 ~= $0 }
    }
    // This is UI completeness only. Email/password policy and every remote write stay in KMP.
    static func entryReady(_ page:String, email:String, password:String, confirmation:String, code:String, accepted:Bool) -> Bool {
        switch page {
        case "LOGIN": return !email.trimmingCharacters(in:.whitespacesAndNewlines).isEmpty && !password.isEmpty
        case "RECOVER": return !email.trimmingCharacters(in:.whitespacesAndNewlines).isEmpty
        case "REGISTER": return !email.trimmingCharacters(in:.whitespacesAndNewlines).isEmpty && !password.isEmpty && password == confirmation && accepted
        case "CHANGE_PASSWORD","RESET_PASSWORD": return !password.isEmpty && password == confirmation
        case "SIGNUP_CODE","RECOVERY_CODE": return completeCode(code)
        default: return true
        }
    }
    static func profileReady(_ name:String,_ bio:String) -> Bool {
        let size=name.trimmingCharacters(in:.whitespacesAndNewlines).utf16.count
        return (1...80).contains(size) && bio.utf16.count <= 500
    }
    static func action(_ page:String) -> String {
        switch page {
        case "LOGIN": return "Entrar"
        case "REGISTER": return "Criar conta"
        case "RECOVER": return "Enviar código"
        case "SIGNUP_CODE","RECOVERY_CODE": return "Confirmar código"
        case "RESET_PASSWORD","CHANGE_PASSWORD": return "Salvar nova senha"
        case "LOAD_PROFILE": return "Tentar novamente"
        case "EDIT_PROFILE": return "Salvar perfil"
        case "INTERESTS": return "Salvar interesses"
        case "DELETE_CONFIRM": return "Excluir minha conta"
        default: return "Continuar"
        }
    }
}

private struct AccountEntryFields: View {
    let page:String
    @Binding var email:String
    @Binding var password:String
    @Binding var confirmation:String
    @Binding var code:String
    @Binding var accepted:Bool
    var body: some View {
        Group {
            if ["LOGIN","REGISTER","RECOVER"].contains(page) {
                TextField("E-mail",text:$email).textContentType(.emailAddress).keyboardType(.emailAddress)
                    .textInputAutocapitalization(.never).disableAutocorrection(true).accessibilityIdentifier("account.email")
            }
            if ["LOGIN","REGISTER","CHANGE_PASSWORD","RESET_PASSWORD"].contains(page) {
                SecureField(page == "LOGIN" ? "Senha" : "Nova senha",text:$password)
                    .textContentType(page == "LOGIN" ? .password : .newPassword).accessibilityIdentifier("account.password")
            }
            if ["REGISTER","CHANGE_PASSWORD","RESET_PASSWORD"].contains(page) {
                SecureField("Confirme a senha",text:$confirmation).textContentType(.newPassword).accessibilityIdentifier("account.confirm")
                if !confirmation.isEmpty && confirmation != password { Text("As senhas não coincidem.").font(.footnote).foregroundStyle(.secondary) }
                Text("Use pelo menos 12 caracteres, com letras e números.").font(.footnote).foregroundStyle(.secondary)
            }
            if page == "REGISTER" {
                Link("Ler Termos de Uso",destination:URL(string:"https://app.hypou.app/termos")!)
                Toggle("Aceito os Termos de Uso",isOn:$accepted).accessibilityIdentifier("account.terms")
            }
            if page.hasSuffix("_CODE") {
                Text(email.isEmpty ? "Confira o código no seu e-mail." : "Código enviado para "+email)
                TextField("Código de seis dígitos",text:Binding(get:{code},set:{code=AccountEntryCopy.normalizeCode($0)}))
                    .keyboardType(.numberPad).textContentType(.oneTimeCode).accessibilityIdentifier("account.code")
                if !code.isEmpty && !AccountEntryCopy.completeCode(code) {Text("Digite os seis números do código.").font(.footnote).foregroundStyle(.secondary)}
            }
        }
    }
}

private struct AccountStatusBanner: View {
    let text:String
    var body: some View { Label(text,systemImage:"info.circle").accessibilityIdentifier("account.status") }
}

private struct AccountResendButton: View {
    let until:Date?
    let perform:()->Void
    @State private var now=Date()
    var body: some View {
        let remaining=until.map { max(0,Int(ceil($0.timeIntervalSince(now)))) } ?? 0
        Button(remaining>0 ? "Reenviar em \(remaining)s" : "Reenviar código",action:perform)
            .disabled(remaining>0).accessibilityIdentifier("account.resend")
            .task(id:until) {
                now=Date()
                guard let until else {return}
                while !Task.isCancelled && Date()<until {
                    do {try await Task.sleep(nanoseconds:1_000_000_000)} catch{return}
                    now=Date()
                }
            }
    }
}

private struct AccountInterestsFields: View {
    let choices:[String]
    @Binding var selection:Set<String>
    var body: some View {
        let known=selection.intersection(choices)
        Text("Escolha pelo menos uma categoria para personalizar o Explorar.").font(.footnote)
        Button(known.count==choices.count ? "Limpar todas" : "Selecionar todas"){
            selection=known.count==choices.count ? [] : Set(choices)
        }.accessibilityIdentifier("account.interests.all")
        Text(known.count==1 ? "1 categoria selecionada" : "\(known.count) categorias selecionadas")
            .accessibilityIdentifier("account.interests.count")
        ForEach(choices,id:\.self) { item in
            Toggle(item,isOn:Binding(get:{selection.contains(item)},set:{v in if v{selection.insert(item)}else{selection.remove(item)}}))
        }
    }
}

private struct AccountOnboardingFinish: View {
    let destination:(AccountNextDestination)->Void
    let hasDestinations:Bool
    var body: some View {
        Label("Tudo pronto! Seu perfil foi configurado.",systemImage:"checkmark.circle")
        if hasDestinations {
            Button("Explorar trocas"){destination(.explore)}.accessibilityIdentifier("account.finish.explore")
            Button("Cadastrar meu primeiro item"){destination(.createItem)}.accessibilityIdentifier("account.finish.create")
        }
    }
}

private struct AccountProfileSummary: View {
    let name:String, email:String, location:String, bio:String
    var body: some View {
        VStack(alignment:.leading,spacing:6) {
            Text(name.isEmpty ? "Meu perfil" : name).font(.headline).accessibilityIdentifier("account.profile.name")
            if !email.isEmpty { Text(email).foregroundStyle(.secondary) }
            if !location.isEmpty { Label(location,systemImage:"mappin.and.ellipse") }
            if !bio.isEmpty { Text(bio).accessibilityLabel("Bio: "+bio) }
        }
    }
}

private struct AccountProfileFields: View {
    @Binding var name:String
    @Binding var location:String
    @Binding var bio:String
    var body: some View {
        Group {
            TextField("Nome",text:$name).textContentType(.name).accessibilityIdentifier("account.profile.editName")
            TextField("Localização",text:$location).accessibilityIdentifier("account.profile.location")
            Text("Bio").font(.subheadline)
            TextEditor(text:$bio).frame(minHeight:84).accessibilityLabel("Bio").accessibilityIdentifier("account.profile.bio")
            Text("\(bio.utf16.count)/500").font(.caption).foregroundStyle(.secondary)
            if name.trimmingCharacters(in:.whitespacesAndNewlines).utf16.count > 80 { Text("Use até 80 caracteres no nome.").font(.footnote) }
        }
    }
}

private struct AccountReminderRow: View {
    @Binding var enabled:Bool
    var body: some View {
        Toggle("Lembrar ao voltar ao Explorar",isOn:$enabled).accessibilityIdentifier("account.settings.reminder")
        Text("Preferência deste aparelho. Não ativa notificações do sistema.").font(.footnote).foregroundStyle(.secondary)
    }
}
private struct AccountSessionControls: View {
    let logout:()->Void, requestDeletion:()->Void
    @State private var confirmingLogout=false
    var body: some View {
        Button("Sair da conta") {confirmingLogout=true}.accessibilityIdentifier("account.logout")
            .alert("Sair da conta?",isPresented:$confirmingLogout) {
                Button("Continuar na conta",role:.cancel) {}
                Button("Sair",role:.destructive,action:logout)
            } message:{Text("Para usar a conta novamente, será preciso entrar de novo.")}
        Button("Solicitar exclusão da conta",role:.destructive,action:requestDeletion).accessibilityIdentifier("account.delete.request")
    }
}

private struct AccountRemovalFields: View {
    @Binding var accepted:Bool
    let needsApple:Bool, appleAvailable:Bool
    var body: some View {
        Group {
            Text("A exclusão da conta é permanente. Seus itens, trocas e dados serão apagados. Esta ação não pode ser desfeita.").font(.body)
            Toggle("Confirmo a exclusão permanente",isOn:$accepted).accessibilityIdentifier("account.delete.consent")
            if needsApple && !appleAvailable {
                Label("Esta conta precisa de uma nova confirmação da Apple para ser excluída. O login Apple não está habilitado nesta versão.",systemImage:"info.circle").font(.footnote)
            }
        }
    }
}

private struct AccountSubmitButton: View {
    let page: String
    let perform: () -> Void
    @Environment(\.accessibilityReduceTransparency) private var reduceTransparency
    var body: some View {
        Group {
            if page == "DELETE_CONFIRM" {
                Button(AccountEntryCopy.action(page),role:.destructive,action:perform).buttonStyle(.bordered)
            } else {
                #if compiler(>=6.2) && !HYPOU_ISIM
                if #available(iOS 26, *), !reduceTransparency {
                    Button(AccountEntryCopy.action(page),action:perform).buttonStyle(.glassProminent)
                } else {
                    Button(AccountEntryCopy.action(page),action:perform).buttonStyle(.borderedProminent)
                }
                #else
                Button(AccountEntryCopy.action(page),action:perform).buttonStyle(.borderedProminent)
                #endif
            }
        }.accessibilityIdentifier("account.submit")
    }
}

/// No framework, backend or synthetic identity. Runs the same iOS form; no action claims authentication.
public struct AccountEntryPreview: View {
    @State private var stage:String
    @State private var email=""
    @State private var password=""
    @State private var confirmation=""
    @State private var code=""
    @State private var notice=""
    @State private var accepted=false
    @State private var sampleName="Pessoa de teste"
    @State private var sampleLocation="Cidade de teste"
    @State private var sampleBio="Bio de demonstração"
    @State private var demoReminder=false
    @State private var demoInterests=Set<String>()
    @State private var demoResend:Date?
    public init(initialStage:String="LOGIN") {
        _stage=State(initialValue:["LOGIN","REGISTER","RECOVER","SIGNUP_CODE","RECOVERY_CODE","RESET_PASSWORD","PROFILE","EDIT_PROFILE","SETTINGS","DELETE_CONFIRM","DELETE_APPLE","INTERESTS","WELCOME","RESEND_ACK","RESEND_OFFLINE","PROFILE_RETRY"].contains(initialStage) ? initialStage:"LOGIN")
    }
    public var body: some View {
        Form {
            Section {
                Text("Prévia local • sem conexão").font(.footnote).foregroundStyle(.secondary)
                if ["LOGIN","REGISTER","RECOVER","SIGNUP_CODE","RECOVERY_CODE","RESET_PASSWORD"].contains(stage) { Picker("Tela",selection:$stage) {
                    Text("Entrar").tag("LOGIN"); Text("Cadastro").tag("REGISTER"); Text("Recuperar acesso").tag("RECOVER")
                    Text("Confirmar cadastro").tag("SIGNUP_CODE"); Text("Código de recuperação").tag("RECOVERY_CODE"); Text("Nova senha").tag("RESET_PASSWORD")
                } }
                if stage=="INTERESTS" {
                    AccountInterestsFields(choices:["Celulares","Moda","Esportes"],selection:$demoInterests)
                    AccountSubmitButton(page:"INTERESTS"){notice="Prévia: nenhuma preferência foi salva."}.disabled(demoInterests.isEmpty)
                } else if stage=="WELCOME" {
                    AccountOnboardingFinish(destination:{v in
                        switch v {case .explore:notice="Destino de teste: Explorar.";case .createItem:notice="Destino de teste: novo item."}
                    },hasDestinations:true)
                } else if stage=="RESEND_ACK" || stage=="RESEND_OFFLINE" {
                    Text("Simulação do resultado de reenvio. Nenhum e-mail é enviado.")
                    AccountResendButton(until:demoResend) {
                        if stage=="RESEND_ACK" {demoResend=Date().addingTimeInterval(60);notice="Reenvio simulado: confirmação recebida."}
                        else {notice="Serviço indisponível. Tente novamente."}
                    }
                } else if stage=="PROFILE_RETRY" {
                    AccountStatusBanner(text:"Não foi possível carregar o perfil.")
                    AccountSubmitButton(page:"LOAD_PROFILE"){notice="Tentativa de teste: nenhuma conta foi aberta."}
                } else if stage=="PROFILE" {
                    AccountProfileSummary(name:sampleName,email:"fixture@example.invalid",location:sampleLocation,bio:sampleBio)
                    Button("Meus desejos"){notice="Destino de teste: Meus desejos."}.accessibilityIdentifier("account.wishes")
                    Button("Editar perfil"){stage="EDIT_PROFILE"}.accessibilityIdentifier("account.profile.edit")
                    Button("Preferências e bloqueios"){stage="SETTINGS"}.accessibilityIdentifier("account.settings")
                    AccountSessionControls(logout:{notice="Prévia local: saída não executada."},requestDeletion:{stage="DELETE_CONFIRM"})
                } else if stage=="EDIT_PROFILE" {
                    AccountProfileFields(name:$sampleName,location:$sampleLocation,bio:$sampleBio)
                    AccountSubmitButton(page:stage){notice="Prévia local: o perfil não foi salvo."}.disabled(!AccountEntryCopy.profileReady(sampleName,sampleBio))
                } else if stage=="SETTINGS" {
                    AccountReminderRow(enabled:$demoReminder)
                    Text("Sem leitura de preferências reais.")
                } else if stage=="DELETE_CONFIRM" || stage=="DELETE_APPLE" {
                    AccountRemovalFields(accepted:$accepted,needsApple:stage=="DELETE_APPLE",appleAvailable:false)
                    AccountSubmitButton(page:"DELETE_CONFIRM"){notice="Prévia local: exclusão não solicitada."}.disabled(!accepted || stage=="DELETE_APPLE")
                } else {
                    AccountEntryFields(page:stage,email:$email,password:$password,confirmation:$confirmation,code:$code,accepted:$accepted)
                    AccountSubmitButton(page:stage){ notice="Prévia local: nenhum dado foi enviado." }
                        .disabled(!AccountEntryCopy.entryReady(stage,email:email,password:password,confirmation:confirmation,code:code,accepted:accepted))
                }
                if !notice.isEmpty {AccountStatusBanner(text:notice)}
            } header: { Text("Conta Hypou") }
        }.onChange(of:stage) { _ in password="";confirmation="";code="";accepted=false;notice="" }
    }
}

#if canImport(HypouShared)
import PhotosUI
import ImageIO
import UniformTypeIdentifiers
private struct NativeAccountSettingsPanel: View {
    let bridge:SettingsBridge
    let owner:String
    @Environment(\.dismiss) private var dismiss
    @State private var draft:InterestDraft?
    @State private var reminder:Bool?
    @State private var reminderBusy=false
    @State private var busy=false
    @State private var picker=false
    @State private var message=""
    var body: some View {
        NavigationView {
            Form {
                Section("Lembrete de proposta") {
                    if let reminder {
                        AccountReminderRow(enabled:Binding(get:{reminder},set:{v in Task{await updateReminder(v)}}))
                    } else if reminderBusy { ProgressView("Carregando lembrete") }
                    else {Button("Tentar carregar o lembrete novamente"){Task{await updateReminder(nil)}}}
                }.disabled(reminderBusy)
                if busy { ProgressView("Aguarde") }
                if !message.isEmpty {Text(message)}
                if let current=draft,current.phase != "LOAD" {
                    Section("Interesses") {
                        ForEach(bridge.choices(),id:\.self){item in
                            Toggle(item,isOn:Binding(get:{draft?.selected.contains(item)==true},set:{v in
                                if let active=draft,active.selected.contains(item) != v {draft=active.toggle(category:item)}
                            })).disabled(current.phase=="VERIFY")
                        }
                        if !current.notice.isEmpty {Text(current.notice)}
                        if current.phase=="DIRTY" || current.phase=="VERIFY" {
                            Button(current.phase=="VERIFY" ? "Verificar salvamento" : "Salvar interesses"){Task{await persist()}}
                        }
                    }
                } else if !busy {
                    if let text=draft?.notice,!text.isEmpty {Text(text)}
                    Button("Atualizar interesses"){Task{await refresh()}}
                }
                Section("Foto de perfil") {Button("Selecionar nova foto"){picker=true}}
                NavigationLink(destination:AccountBlockedPeoplePanel(bridge:bridge,owner:owner).id(owner)) { Text("Pessoas bloqueadas") }
            }
            .disabled(busy).navigationTitle("Configurações").toolbar {ToolbarItem(placement:.confirmationAction){Button("Fechar"){dismiss()}}}
            .task(id:owner){reminder=nil; await updateReminder(nil); await refresh()}
            .sheet(isPresented:$picker){ AccountAvatarPicker { bytes in
                picker=false
                guard let bytes else {message="Nenhuma foto válida selecionada.";return}
                let k=KotlinByteArray(size:Int32(bytes.count));for(i,b) in bytes.enumerated(){k.set(index:Int32(i),value:Int8(bitPattern:b))}
                Task {await savePhoto(k)}
            } }
        }.navigationViewStyle(.stack)
    }
    @MainActor private func updateReminder(_ value:Bool?) async {
        guard !reminderBusy else{return};reminderBusy=true;defer{reminderBusy=false}
        do {
            let result:DeviceReminderResult
            if let value { result=try await bridge.updateDeviceReminder(owner:owner,enabled:value) }
            else { result=try await bridge.deviceReminder(owner:owner) }
            if !Task.isCancelled {reminder=result.ready ? result.enabled : nil}
        } catch {if !Task.isCancelled {reminder=nil}}
    }
    @MainActor private func savePhoto(_ jpeg:KotlinByteArray) async {
        guard !busy else{return};busy=true;defer{busy=false}
        do {let r=try await bridge.updateAvatarOnly(owner:owner,objectId:UUID().uuidString.lowercased(),jpeg:jpeg)
            if !Task.isCancelled {message=r.ready ? "Foto atualizada." : r.status}
        } catch {if !Task.isCancelled {message="Não foi possível confirmar a foto."}}
    }
    @MainActor private func refresh() async {
        guard !busy else{return};busy=true;defer{busy=false}
        do{let r=try await bridge.openInterestDraft(owner:owner);if !Task.isCancelled {draft=r}}
        catch{if !Task.isCancelled{message="Não foi possível carregar os interesses."}}
    }
    @MainActor private func persist() async {
        guard !busy,let prior=draft else{return};busy=true;defer{busy=false}
        do{let r=try await bridge.commitInterestDraft(owner:owner,draft:prior);if !Task.isCancelled{draft=r}}
        catch{if !Task.isCancelled{message="Não foi possível confirmar o salvamento."}}
    }
}
private struct AccountBlockedPeoplePanel:View {
    let bridge:SettingsBridge
    let owner:String
    @State private var data:SettingsResult?
    @State private var working=false
    @State private var attempted=false
    @State private var target:String?
    @State private var requestID=UUID()
    var body:some View {
        Form {
            if working || !attempted { ProgressView("Carregando pessoas bloqueadas") }
            if let data,data.ready {
                if data.blocked.isEmpty {Text("Nenhuma pessoa bloqueada.")}
                ForEach(data.blocked,id:\.id){person in Button("Desbloquear "+person.name){target=person.id}}
            } else if attempted && !working {
                Text("Não foi possível carregar as pessoas bloqueadas.")
                Button("Tentar novamente"){Task{await update(nil)}}
            }
        }.disabled(working).navigationTitle("Pessoas bloqueadas")
        .task(id:owner){await update(nil)}
        .onDisappear{requestID=UUID();data=nil;target=nil;working=false;attempted=false}
        .alert("Desbloquear esta pessoa?",isPresented:Binding(get:{target != nil},set:{if !$0{target=nil}}),presenting:target){id in
            Button("Desbloquear"){Task{await update(id)}};Button("Cancelar",role:.cancel){}
        }
    }
    @MainActor private func update(_ target:String?) async {
        guard !working else{return};let ticket=UUID();requestID=ticket;working=true
        defer{if requestID==ticket {working=false;attempted=true}}
        do {
            let r:SettingsResult
            if let target {r=try await bridge.confirmUnblock(owner:owner,userId:target)}
            else {r=try await bridge.blockedPeople(owner:owner)}
            if requestID==ticket && !Task.isCancelled {data=r}
        } catch {if requestID==ticket {data=nil}}
    }
}
private struct AccountAvatarPicker:UIViewControllerRepresentable {
    let completion:(Data?)->Void
    func makeCoordinator()->Coordinator{Coordinator(completion)}
    func makeUIViewController(context:Context)->PHPickerViewController{
        var config=PHPickerConfiguration();config.filter = .images;config.selectionLimit=1
        let picker=PHPickerViewController(configuration:config);picker.delegate=context.coordinator;return picker
    }
    func updateUIViewController(_ uiViewController:PHPickerViewController,context:Context){}
    final class Coordinator:NSObject,PHPickerViewControllerDelegate {
        let done:(Data?)->Void
        init(_ done:@escaping(Data?)->Void){self.done=done}
        func picker(_ picker:PHPickerViewController,didFinishPicking results:[PHPickerResult]){
            guard let provider=results.first?.itemProvider,let type=provider.registeredTypeIdentifiers.first(where:{UTType($0)?.conforms(to:.image)==true}) else{done(nil);return}
            provider.loadFileRepresentation(forTypeIdentifier:type) { url,_ in
                var bytes:Data?
                if let url,let size=try? url.resourceValues(forKeys:[.fileSizeKey]).fileSize,size<=15*1024*1024,
                   let src=CGImageSourceCreateWithURL(url as CFURL,nil),let uti=CGImageSourceGetType(src),
                   let contentType=UTType(uti as String), [UTType.jpeg,.png,.webP,.heic,.heif].contains(contentType),
                   size <= ([UTType.heic,.heif].contains(contentType) ? 15:10)*1024*1024 {
                    let opts:[CFString:Any]=[kCGImageSourceCreateThumbnailFromImageAlways:true,kCGImageSourceCreateThumbnailWithTransform:true,kCGImageSourceThumbnailMaxPixelSize:1280]
                    if let image=CGImageSourceCreateThumbnailAtIndex(src,0,opts as CFDictionary){
                        // Render a fresh thumbnail; do not retain EXIF, original filename or location.
                        bytes=UIImage(cgImage:image).jpegData(compressionQuality:0.82)
                    }
                }
                DispatchQueue.main.async {self.done(bytes)}
            }
        }
    }
}
#endif
