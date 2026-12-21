import SwiftUI
#if canImport(HypouShared)
import HypouShared
#endif

/// Native, accessible SwiftUI forms. No WebView and no credentials, fake success or network calls in the smoke constructor.
public struct AccountScreen: View {
    #if canImport(HypouShared)
    private let bridge: AccountBridge?
    private let social: NativeAccountSocial?
    public init(bridge: AccountBridge, social: NativeAccountSocial? = nil, onIdentityChanged: @escaping (String?) -> Void = { _ in }) {
        self.bridge = bridge; self.social = social; self.onIdentityChanged = onIdentityChanged
    }
    #endif
    private let onIdentityChanged: (String?) -> Void
    public init() {
        #if canImport(HypouShared)
        bridge = nil; social = nil
        #endif
        onIdentityChanged = { _ in }
    }
    @State private var busy = false
    @State private var page = "LOGIN", status = "", email = "", password = "", confirmation = "", code = ""
    @State private var name = "", location = "", bio = ""
    @State private var accepted = false
    @State private var interests = Set<String>()
    @State private var owner: String?
    @State private var needsApple = false
    public var body: some View {
        #if canImport(HypouShared)
        if let bridge = bridge {
            Form {
                Section(header: Text(title).font(.headline)) {
                    if ["LOGIN","REGISTER","RECOVER"].contains(page) {
                        TextField("E-mail", text:$email).textContentType(.emailAddress).keyboardType(.emailAddress).textInputAutocapitalization(.never).disableAutocorrection(true)
                    }
                    if ["LOGIN","REGISTER","CHANGE_PASSWORD","RESET_PASSWORD"].contains(page) {
                        SecureField("Senha",text:$password).textContentType(page == "LOGIN" ? .password : .newPassword)
                    }
                    if ["REGISTER","CHANGE_PASSWORD","RESET_PASSWORD"].contains(page) {
                        SecureField("Confirme a senha",text:$confirmation).textContentType(.newPassword)
                    }
                    if page == "REGISTER" { Link("Ler Termos de Uso",destination:URL(string:"https://app.hypou.app/termos")!); Toggle("Aceito os Termos de Uso",isOn:$accepted) }
                    if page.hasSuffix("_CODE") { Text("Enviado para "+email); TextField("Código de seis dígitos",text:$code).keyboardType(.numberPad).textContentType(.oneTimeCode) }
                    if page == "EDIT_PROFILE" { TextField("Nome",text:$name); TextField("Localização",text:$location); TextField("Bio",text:$bio) }
                    if page == "INTERESTS" { ForEach(bridge.categories(),id:\.self) { item in
                        Toggle(item,isOn:Binding(get:{interests.contains(item)},set:{if $0 {interests.insert(item)} else {interests.remove(item)}}))
                    } }
                    if page == "DELETE_CONFIRM" { Toggle("Confirmo a exclusão permanente",isOn:$accepted) }
                    if page == "HOME" { Text(name);Text(email).foregroundStyle(.secondary) }
                    if !status.isEmpty { Text(status).accessibilityIdentifier("account.status") }
                    if busy { ProgressView("Aguarde") }
                }
                if page != "HOME" { Button(page == "DELETE_CONFIRM" ? "Excluir minha conta" : (page == "LOAD_PROFILE" ? "Tentar novamente" : "Continuar")) { Task { await run("SUBMIT",bridge) } } }
                if page == "LOGIN" { if let social { ForEach(social.providers,id:\.self) { provider in Button("Continuar com "+provider.capitalized) { Task { await runSocial(provider,social,bridge) } } } }; command("Criar conta","REGISTER",bridge);command("Esqueci a senha","RECOVER",bridge) }
                else if page == "HOME" {
                    command("Editar perfil","EDIT",bridge);command("Alterar senha","CHANGE_PASSWORD",bridge);command("Sair","LOGOUT",bridge);command("Excluir conta","REQUEST_DELETE",bridge)
                } else {
                    if page.hasSuffix("_CODE") { command("Reenviar código","RESEND",bridge) }
                    if page == "LOAD_PROFILE" { command("Sair","LOGOUT",bridge) } else { command("Voltar","BACK",bridge) }
                }
            }.disabled(busy).task { await run("RESTORE",bridge) }
        } else { preview }
        #else
        preview
        #endif
    }
    private var preview: some View { VStack(spacing:12) { Image(systemName:"person.crop.circle").font(.largeTitle); Text("Conta Hypou").font(.headline);Text("Prévia sem conexão").foregroundStyle(.secondary) }.accessibilityElement(children:.combine) }
    private var title: String { ["LOGIN":"Entre no Hypou","REGISTER":"Crie sua conta","SIGNUP_CODE":"Confirme seu e-mail","RECOVER":"Recupere o acesso","RECOVERY_CODE":"Código de recuperação","RESET_PASSWORD":"Nova senha","LOAD_PROFILE":"Carregar perfil","EDIT_PROFILE":"Seu perfil","INTERESTS":"Seus interesses","HOME":"Minha conta","CHANGE_PASSWORD":"Alterar senha","DELETE_CONFIRM":"Excluir conta"][page] ?? "Conta" }
    #if canImport(HypouShared)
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
            needsApple=result.needsApple
            if result.page != page || result.userId != owner { password = "";confirmation = "";code = "";accepted = false;interests.removeAll();name = result.name;bio = result.bio;location = result.location;email = result.email }
            if owner != result.userId { onIdentityChanged(result.userId) }
            owner = result.userId;page = result.page;status = result.status
    }
    #endif
}
