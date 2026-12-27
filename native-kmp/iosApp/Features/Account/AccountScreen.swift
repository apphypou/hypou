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

// Official, public pages. A link never embeds identity, a callback or a deletion receipt.
enum AccountPublicPage: String, CaseIterable {
    case terms = "termos"
    case privacy = "privacidade"
    case deletionInformation = "excluir-conta"
    var url: URL { URL(string: "https://app.hypou.app/" + rawValue)! }
}
// End of public page policy.

@MainActor private enum AccountLook {
    static let ink=Color(red:0.008,green:0.027,blue:0.067)
    static let backdrop=HypouBrand.background
    static let card=HypouBrand.card
    static let cyan=HypouBrand.primary
    static let pink=Color(red:1,green:0.176,blue:0.584)
    static let authCard=Color(red:0.043,green:0.067,blue:0.114).opacity(0.78)
    static let muted=Color.white.opacity(0.62)
    static let gradient=LinearGradient(stops:[
        .init(color:Color(red:1,green:0.078,blue:0.576),location:0),
        .init(color:Color(red:0.486,green:0.227,blue:0.929),location:0.52),
        .init(color:Color(red:0.067,green:0.843,blue:0.898),location:1)
    ],startPoint:.leading,endPoint:.trailing)
    static let categories=["Celulares","Carros & Motos","Moda","Itens de Casa","Imóveis","Videogames","Eletrônicos","Esportes","Livros","Instrumentos","Ferramentas","Outros"]
    static let emoji=["📱","🚗","👕","🛋️","🏠","🎮","💻","⚽","📚","🎸","🔧","📦"]
    static func authImage(_ page:String)->Bool{page=="LOGIN" || page=="REGISTER"}
}

private struct AccountLookCanvas<Content:View>:View {
    let page:String
    let profileHome:Bool
    let content:Content
    init(page:String,profileHome:Bool=false,@ViewBuilder content:()->Content){
        self.page=page;self.profileHome=profileHome;self.content=content()
    }
    var body:some View {
        GeometryReader { geo in
            let auth=AccountLook.authImage(page)
            let centered=auth || page=="RECOVER" || page.hasSuffix("_CODE")
            ZStack {
                if auth {AccountLook.ink.ignoresSafeArea()} else if page=="RECOVER" || page.hasSuffix("_CODE") {AccountLook.backdrop.ignoresSafeArea()} else {HypouBrandBackdrop()}
                if auth {
                    Image("AuthMarketplaceBackground").resizable().scaledToFill()
                        .frame(width:geo.size.width,height:geo.size.height+geo.safeAreaInsets.top+geo.safeAreaInsets.bottom)
                        .clipped().ignoresSafeArea().accessibilityHidden(true)
                    Color.black.opacity(0.55).ignoresSafeArea()
                }
                ScrollView(showsIndicators:false) {
                    VStack(alignment:.leading,spacing:profileHome ? 8 : auth ? 14 : 16){content}
                        .padding(.horizontal,auth ? 24 : 20)
                        .padding(.top,profileHome ? 0 : 20)
                        .padding(.bottom,20)
                        .frame(maxWidth:profileHome ? 480 : page.hasSuffix("_CODE") || page=="RECOVER" ? 384 : 430)
                        .frame(maxWidth:.infinity,minHeight:centered ? geo.size.height : 0,alignment:centered ? .center : .top)
                }
            }.foregroundStyle(.white).font(HypouBrand.font(size:16,weight:.regular)).tint(AccountLook.cyan).environment(\.colorScheme,.dark)
        }
    }
}

private struct AccountAuthHeading:View {
    let compact:Bool
    var body:some View {
        VStack(spacing:compact ? 12 : 16) {
            Image("HypouLoginLogo").resizable().scaledToFit()
                .frame(width:compact ? 192 : 224)
                .accessibilityLabel("Hypou - Troque, economize, realize")
            VStack(spacing:8){
                VStack(spacing:2){
                    Text("Troque o que não usa.").foregroundStyle(.white)
                    Text("Encontre o que precisa.").foregroundStyle(AccountLook.cyan)
                }.font(HypouBrand.font(size:compact ? 20 : 24,weight:.bold)).accessibilityAddTraits(.isHeader)
                Text(compact ? "Crie sua conta e transforme objetos parados em novas oportunidades." : "Transforme objetos parados em novas oportunidades.")
                    .font(HypouBrand.font(size:14,weight:.regular))
                    .foregroundStyle(AccountLook.muted).frame(maxWidth:310)
            }
        }.frame(maxWidth:.infinity).multilineTextAlignment(.center).padding(.bottom,compact ? 6 : 10)
    }
}

private struct AccountRecoveryHeading:View {
    var body:some View{
        VStack(spacing:12){
            Image("HypouLoginLogo").resizable().scaledToFit().frame(height:80).padding(.bottom,12).accessibilityLabel("Hypou")
            (Text("Recuperar ")+Text("Senha").foregroundColor(AccountLook.cyan))
                .font(HypouBrand.font(size:30,weight:.bold)).accessibilityAddTraits(.isHeader)
            Text("Digite seu e-mail para receber as instruções de recuperação.")
                .font(HypouBrand.font(size:14,weight:.regular)).foregroundStyle(AccountLook.muted)
        }.frame(maxWidth:.infinity).multilineTextAlignment(.center)
    }
}

private struct AccountLookField<Content:View>:View {
    let symbol:String
    let auth:Bool
    let content:Content
    init(_ symbol:String,auth:Bool,@ViewBuilder content:()->Content){self.symbol=symbol;self.auth=auth;self.content=content()}
    var body:some View{
        HStack(spacing:12){
            Image(systemName:symbol).font(.system(size:18)).foregroundStyle(auth ? AccountLook.pink : AccountLook.muted)
                .frame(width:20).accessibilityHidden(true)
            content.font(HypouBrand.font(size:16,weight:.regular))
        }.padding(.horizontal,16).frame(minHeight:56)
        .background((auth ? AccountLook.authCard : AccountLook.card),in:RoundedRectangle(cornerRadius:auth ? 16 : 12))
        .overlay(RoundedRectangle(cornerRadius:auth ? 16 : 12).strokeBorder(.white.opacity(auth ? 0.15 : 0.10),lineWidth:1))
    }
}

private struct AccountOnboardingRail: View {
    let active: Int
    @Environment(\.sizeCategory) private var sizeCategory
    @ScaledMetric(relativeTo: .caption) private var labelSize: CGFloat = 12
    private let labels = ["Perfil", "Interesses", "Pronto!"]

    var body: some View {
        let current = min(max(active, 0), labels.count - 1)
        let progress = "Etapa \(current + 1) de \(labels.count): \(labels[current])"
        return Group {
            if sizeCategory.isAccessibilityCategory || sizeCategory == .extraExtraExtraLarge {
                Text(progress).font(.caption).foregroundStyle(AccountLook.cyan)
                    .multilineTextAlignment(.center)
                    .fixedSize(horizontal: false, vertical: true)
            } else {
                HStack(spacing: 24) {
                    ForEach(Array(labels.enumerated()), id: \.offset) { idx, label in
                        VStack(spacing: 6) {
                            Capsule().fill(idx == current ? AccountLook.cyan : idx < current ? AccountLook.cyan.opacity(0.60) : .white.opacity(0.20))
                                .frame(width: idx == current ? 40 : idx < current ? 16 : 8, height: 6)
                                .accessibilityHidden(true)
                            Text(label).font(HypouBrand.font(size: labelSize, weight: .medium))
                                .foregroundStyle(idx == current ? AccountLook.cyan : .white.opacity(idx < current ? 0.72 : 0.60))
                                .fixedSize(horizontal: true, vertical: true)
                        }.layoutPriority(1)
                    }
                }
            }
        }.frame(maxWidth: .infinity).padding(.bottom, 6)
            .accessibilityElement(children: .ignore)
            .accessibilityLabel(progress)
            .accessibilityIdentifier("account.onboarding.progress")
    }
}

private struct AccountLookRowStyle:ButtonStyle {
    func makeBody(configuration:Configuration)->some View {
        configuration.label.font(HypouBrand.font(size:15,weight:.medium))
            .foregroundStyle(.white).frame(maxWidth:.infinity,minHeight:56,alignment:.leading)
            .padding(.horizontal,16)
            .background(Color.white.opacity(configuration.isPressed ? 0.10 : 0.04),in:RoundedRectangle(cornerRadius:16))
    }
}

private struct AccountLookCTA:ButtonStyle {
    enum Kind{case auth,primary,secondary}
    let kind:Kind
    @Environment(\.isEnabled) private var enabled
    func makeBody(configuration:Configuration)->some View {
        configuration.label.font(HypouBrand.font(size:kind == .primary ? 17 : 16,weight:.bold))
            .foregroundStyle(kind == .primary ? Color(white:0.08) : .white)
            .frame(maxWidth:.infinity,minHeight:kind == .secondary ? 48 : 56)
            .background{
                if kind == .auth { Capsule().fill(AccountLook.gradient) }
                else { Capsule().fill(kind == .primary ? AccountLook.cyan : AccountLook.card) }
            }
            .overlay(Capsule().strokeBorder(.white.opacity(kind == .auth ? 0.25 : 0.10),lineWidth:1))
            .opacity(!enabled ? 0.5 : configuration.isPressed ? 0.82 : 1)
    }
}

/// Native, accessible SwiftUI forms. No WebView and no credentials, fake success or network calls in the smoke constructor.
private enum AccountSettingsAction: String { case password="CHANGE_PASSWORD", logout="LOGOUT", deleteRequest="REQUEST_DELETE" }
private struct AccountSettingsTicket: Identifiable, Equatable {let owner:String;let id:UUID}

public struct AccountScreen: View {
    #if canImport(HypouShared)
    private let bridge: AccountBridge?
    private let social: NativeAccountSocial?
    private let settings: SettingsBridge?
    private let incomingURL: Binding<URL?>?
    private let initialGuestRegistration:Bool
    private let onGuestRegistrationConsumed:(()->Void)?
    private let onOnboardingDestination: ((String, AccountNextDestination)->Void)?
    private let onOpenWishes: (() -> Void)?
    private let onCreateListing: ((String) -> Void)?
    private let portfolioRefreshID:UUID?
    private let portfolio: AccountProfilePortfolio?
    public init(bridge: AccountBridge, social: NativeAccountSocial? = nil, settings: SettingsBridge? = nil, incomingURL: Binding<URL?>? = nil, initialGuestRegistration:Bool=false,onGuestRegistrationConsumed:(()->Void)?=nil,onOnboardingDestination: ((String, AccountNextDestination)->Void)? = nil, onOpenWishes: (() -> Void)? = nil, onCreateListing: ((String) -> Void)? = nil, portfolioRefreshID:UUID?=nil, portfolio:AccountProfilePortfolio?=nil, onIdentityChanged: @escaping (String?) -> Void = { _ in }) {
        self.bridge = bridge; self.social = social; self.settings = settings; self.incomingURL = incomingURL; self.initialGuestRegistration=initialGuestRegistration;self.onGuestRegistrationConsumed=onGuestRegistrationConsumed; self.onOnboardingDestination=onOnboardingDestination; self.onOpenWishes=onOpenWishes;self.onCreateListing=onCreateListing;self.portfolioRefreshID=portfolioRefreshID;self.portfolio=portfolio; self.onIdentityChanged = onIdentityChanged
    }
    #endif
    private let onIdentityChanged: (String?) -> Void
    public init() {
        #if canImport(HypouShared)
        bridge = nil; social = nil; settings = nil; incomingURL = nil;initialGuestRegistration=false;onGuestRegistrationConsumed=nil; onOnboardingDestination=nil; onOpenWishes=nil; onCreateListing=nil; portfolioRefreshID=nil; portfolio=nil
        #endif
        onIdentityChanged = { _ in }
    }
    @State private var standaloneURL: URL?
    @State private var restored = false
    @State private var handoff=AccountOnboardingHandoff()
    @State private var resendUntil:Date?
    @State private var authorizationEpoch=UUID()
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
    @State private var onboardingProfileEditor = false
    @State private var needsApple = false
    @State private var settingsTicket:AccountSettingsTicket?
    @State private var securityEpoch=UUID()
    public var body: some View {
        #if canImport(HypouShared)
        if let bridge = bridge {
            AccountLookCanvas(page:page,profileHome:page=="HOME" && handoff.pendingOwner==nil) {
                if AccountLook.authImage(page) { AccountAuthHeading(compact:page=="REGISTER") }
                else if page=="RECOVER" { AccountRecoveryHeading() }
                else if page.hasSuffix("_CODE") { AccountCodeHeading(page:page,email:email) }
                else if page=="HOME" && handoff.pendingOwner==nil {
                    HStack(spacing:12) {
                        Text("Perfil").font(HypouBrand.font(size:28,weight:.bold))
                            .tracking(-0.7).accessibilityAddTraits(.isHeader)
                        Spacer(minLength:0)
                        if let owner,settings != nil {AccountSettingsNavigationButton {
                            guard self.owner==owner,page=="HOME",handoff.pendingOwner==nil,restored,!busy else{return}
                            settingsTicket=AccountSettingsTicket(owner:owner,id:UUID())
                        }}
                    }.frame(minHeight:56)
                } else if page != "INTERESTS" && page != "EDIT_PROFILE" && page != "HOME" {
                    Text(title).font(HypouBrand.font(size:26,weight:.bold)).accessibilityAddTraits(.isHeader)
                }
                VStack(alignment:.leading,spacing:14) {
                    AccountEntryFields(page:page,email:$email,password:$password,confirmation:$confirmation,code:$code,accepted:$accepted)
                    if page == "EDIT_PROFILE" { AccountProfileFields(name:$name,location:$location,bio:$bio,onboarding:onboardingProfileEditor) }
                    if page == "INTERESTS" { AccountInterestsFields(choices:bridge.categories(),selection:$interests) }
                    if page == "DELETE_CONFIRM" { AccountRemovalFields(accepted:$accepted,needsApple:needsApple,appleAvailable:social?.providers.contains("apple")==true) }
                    if page == "HOME" {
                        if handoff.pendingOwner != nil { AccountOnboardingFinish(destination:{ choice in
                            guard let callback=onOnboardingDestination, let (completedOwner,destination)=handoff.take(choice:choice,owner:owner) else{return}
                            callback(completedOwner,destination)
                        },hasDestinations:true) }
                        else {
                            AccountMemberProfileContent(name:name,email:email,location:location,bio:bio,
                                owner:owner,source:portfolio,refreshID:portfolioRefreshID,
                                onEdit:{Task{await run("EDIT",bridge)}},
                                onCreate:profileCreateAction(expected:owner,source:portfolio),
                                onWishes:owner != nil ? onOpenWishes : nil)
                        }
                    }
                    if !status.isEmpty { AccountStatusBanner(text:status) }
                    if busy { ProgressView("Aguarde") }
                }
                if page=="LOGIN" { HStack {Spacer();command("Esqueci minha senha","RECOVER",bridge).font(HypouBrand.font(size:12,weight:.medium))} }
                if page != "HOME" { AccountSubmitButton(page:page) { Task { await run("SUBMIT",bridge) } }.disabled(!AccountEntryCopy.entryReady(page,email:email,password:password,confirmation:confirmation,code:code,accepted:accepted) || (page=="INTERESTS" && interests.isEmpty) || (page=="EDIT_PROFILE" && !AccountEntryCopy.profileReady(name,bio)) || (page == "DELETE_CONFIRM" && (!accepted || (needsApple && social?.providers.contains("apple") != true)))) }
                if page == "LOGIN" {
                    if let social,!social.providers.isEmpty {
                        VStack(spacing:16) {
                            Text("Ou continue com").font(HypouBrand.font(size:12,weight:.medium)).foregroundStyle(AccountLook.muted)
                            HStack(spacing:20) { ForEach(social.providers,id:\.self) { provider in
                                Button {Task {await runSocial(provider,social,bridge)}} label:{
                                    Group {if provider=="apple" { Image(systemName:"apple.logo") } else { Text("G").fontWeight(.bold) }}
                                    .font(.system(size:24)).frame(width:56,height:56).background(AccountLook.authCard,in:Circle())
                                    .overlay(Circle().strokeBorder(.white.opacity(0.15),lineWidth:1))
                                }.buttonStyle(.plain).accessibilityLabel("Continuar com "+provider.capitalized)
                            } }
                        }.frame(maxWidth:.infinity)
                    }
                    HStack(spacing:4) { Text("Ainda não tem conta?").foregroundStyle(AccountLook.muted);command("Criar conta","REGISTER",bridge).tint(AccountLook.pink) }
                        .font(HypouBrand.font(size:14,weight:.semibold)).frame(maxWidth:.infinity)
                } else if page == "REGISTER" {
                    HStack(spacing:4){Text("Já tem conta?").foregroundStyle(AccountLook.muted);command("Entrar","BACK",bridge).tint(AccountLook.pink)}
                        .font(HypouBrand.font(size:14,weight:.semibold)).frame(maxWidth:.infinity)
                } else if page == "HOME" {
                    if handoff.pendingOwner == nil,settings==nil,let owner {
                        let ticket=AccountSettingsTicket(owner:owner,id:securityEpoch)
                        Button("Alterar senha"){Task{await runSecurity(.password,ticket:ticket,fromSheet:false,bridge:bridge)}}.buttonStyle(AccountLookRowStyle())
                        AccountSessionControls(logout:{Task{await runSecurity(.logout,ticket:ticket,fromSheet:false,bridge:bridge)}},requestDeletion:{Task{await runSecurity(.deleteRequest,ticket:ticket,fromSheet:false,bridge:bridge)}}).id(ticket.id)
                    }
                } else {
                    if page.hasSuffix("_CODE") { AccountResendButton(until:resendUntil) { Task { await run("RESEND",bridge) } } }
                    if page == "LOAD_PROFILE" { command("Sair","LOGOUT",bridge) } else { command(page=="RECOVER" ? "Voltar ao login" : "Voltar","BACK",bridge) }
                }
            }.disabled(busy || !restored)
            .task {
                guard !restored else { return }
                await run("RESTORE",bridge)
                guard !Task.isCancelled else { return }
                restored=true
                // A guest's explicit create-account selection is only a local navigation
                // command. Never replace a restored owner, pending callback or another page.
                if initialGuestRegistration {
                    onGuestRegistrationConsumed?()
                    if page=="LOGIN",owner==nil,(incomingURL != nil ? incomingURL?.wrappedValue : standaloneURL)==nil {
                        await run("REGISTER",bridge)
                    }
                }
                await drainCallback(bridge)
            }
            .onDisappear {authorizationEpoch=UUID()}
            .onChange(of: incomingURL?.wrappedValue) { _ in Task { await drainCallback(bridge) } }
            .onChange(of: busy) { isBusy in if !isBusy { Task { await drainCallback(bridge) } } }
            .sheet(item:$settingsTicket) {ticket in
                if let settings {NativeAccountSettingsPanel(bridge:settings,owner:ticket.owner,onSecurityAction:{action in Task{await runSecurity(action,ticket:ticket,fromSheet:true,bridge:bridge)}}).id(ticket.id)}
            }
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
    @MainActor private func profileCreateAction(expected:String?,source:AccountProfilePortfolio?)->(()->Void)? {
        guard let expected,let callback=onCreateListing,let source else{return nil}
        return {
            guard self.owner==expected,page=="HOME",handoff.pendingOwner==nil,!busy,source.permits(expected) else{return}
            callback(expected)
        }
    }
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
    @MainActor private func runSecurity(_ action:AccountSettingsAction,ticket:AccountSettingsTicket,fromSheet:Bool,bridge:AccountBridge) async {
        guard restored,!busy,page=="HOME",owner==ticket.owner,handoff.pendingOwner==nil,
              (incomingURL != nil ? incomingURL?.wrappedValue : standaloneURL)==nil else{return}
        if fromSheet {guard settingsTicket==ticket else{return}}
        else {guard settings==nil,securityEpoch==ticket.id else{return}}
        busy=true;settingsTicket=nil;securityEpoch=UUID();defer{busy=false}
        do {let result=try await bridge.settingsAction(action:action.rawValue,expectedOwner:ticket.owner);apply(result)}
        catch {if !Task.isCancelled{status="Não foi possível confirmar a operação."}}
    }
    @MainActor private func run(_ action:String,_ bridge:AccountBridge) async {
        guard !busy else { return };busy = true;defer { busy = false }
        do {
            if action=="SUBMIT",page=="DELETE_CONFIRM" {
                guard restored,accepted,let expected=owner else{return}
                let epoch=authorizationEpoch
                var appleCode:String?
                if needsApple {
                    guard let social,social.providers.contains("apple") else {status="Autorize com a Apple para continuar.";return}
                    appleCode=try await social.authorize("apple").authorizationCode
                    guard let appleCode,!appleCode.isEmpty else {status="A Apple não confirmou a autorização.";return}
                }
                guard !Task.isCancelled,epoch==authorizationEpoch,owner==expected,page=="DELETE_CONFIRM",accepted,
                      (incomingURL != nil ? incomingURL?.wrappedValue : standaloneURL)==nil else{return}
                apply(try await bridge.confirmDeletion(expectedOwner:expected,accepted:true,appleCode:appleCode))
                return
            }
            let result = try await bridge.submit(action:action,email:email,password:password,confirm:confirmation,code:code,accepted:accepted,name:name,location:location,bio:bio,interests:Array(interests),appleCode:nil)
            apply(result)
        } catch { if !Task.isCancelled {status = "Não foi possível confirmar a operação."} }
    }
    @MainActor private func runSocial(_ provider:String,_ social:NativeAccountSocial,_ bridge:AccountBridge) async {
        guard restored,!busy,owner==nil,page=="LOGIN" || page=="REGISTER",
              (incomingURL != nil ? incomingURL?.wrappedValue : standaloneURL)==nil else{return}
        let epoch=authorizationEpoch,startPage=page
        busy=true;defer{busy=false}
        do {
            let receipt=try await social.authorize(provider)
            guard !Task.isCancelled,epoch==authorizationEpoch,page==startPage,owner==nil,
                  (incomingURL != nil ? incomingURL?.wrappedValue : standaloneURL)==nil else{return}
            let result=try await bridge.social(provider:provider,idToken:receipt.idToken,nonce:receipt.nonce,providerAccess:receipt.accessToken)
            guard epoch==authorizationEpoch,!Task.isCancelled else{return}
            apply(result)
        } catch {if epoch==authorizationEpoch,!Task.isCancelled {status="Autorização indisponível."}}
    }
    @MainActor private func apply(_ result:NativeAccountState) {
            let notifyHost=handoff.receive(previousPage:page,previousOwner:owner,page:result.page,owner:result.userId,status:result.status,hasDestinations:onOnboardingDestination != nil)
            if result.page != page || result.userId != owner { resendUntil=nil }
            if result.resendConfirmed { resendUntil=Date().addingTimeInterval(60) }
            onboardingProfileEditor=result.onboardingProfileEditor
            needsApple=result.needsApple
            if result.page != page || result.userId != owner { password = "";confirmation = "";code = "";accepted = false;interests.removeAll();name = result.name;bio = result.bio;location = result.location;email = result.email }
            // Refresh confirmed profile values even when HOME reloads in place; never erase an active draft on failure.
            if result.page == "HOME" { name=result.name; location=result.location; bio=result.bio; email=result.email }
            if owner != result.userId || page != result.page || handoff.pendingOwner != nil {settingsTicket=nil;securityEpoch=UUID()}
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
    static func codeProblem(_ value:String) -> String? {
        guard !value.isEmpty else {return nil}
        guard value.utf8.allSatisfy({ 48...57 ~= $0 }) else {
            return "Use apenas números de 0 a 9."
        }
        if value.utf8.count > 6 {return "O código tem mais de seis dígitos. Apague os números extras."}
        if value.utf8.count < 6 {return "Digite os seis números do código."}
        return nil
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
        case "SIGNUP_CODE","RECOVERY_CODE": return "Confirmar"
        case "RESET_PASSWORD","CHANGE_PASSWORD": return "Salvar nova senha"
        case "LOAD_PROFILE": return "Tentar novamente"
        case "EDIT_PROFILE": return "Salvar perfil"
        case "INTERESTS": return "Salvar interesses"
        case "DELETE_CONFIRM": return "Excluir minha conta"
        default: return "Continuar"
        }
    }
}

private extension View {
    func accountPrompt(_ label: String, whenEmpty: Bool) -> some View {
        self.background(alignment: .leading) {
            if whenEmpty {
                Text(label).foregroundStyle(Color(white: 0.68)).lineLimit(1)
                    .allowsHitTesting(false).accessibilityHidden(true)
            }
        }
    }
}

private struct AccountEntryFields: View {
    let page:String
    @State private var showsPassword=false
    @Environment(\.scenePhase) private var phase
    @Binding var email:String
    @Binding var password:String
    @Binding var confirmation:String
    @Binding var code:String
    @Binding var accepted:Bool
    var body: some View {
        Group {
            if ["LOGIN","REGISTER","RECOVER"].contains(page) {
                AccountLookField("envelope",auth:AccountLook.authImage(page)){
                    TextField("",text:$email).accessibilityLabel("Seu e-mail").accountPrompt("Seu e-mail",whenEmpty:email.isEmpty)
                        .textContentType(.emailAddress).keyboardType(.emailAddress)
                        .textInputAutocapitalization(.never).disableAutocorrection(true).accessibilityIdentifier("account.email")
                }
            }
            if ["LOGIN","REGISTER","CHANGE_PASSWORD","RESET_PASSWORD"].contains(page) {
                AccountLookField("lock",auth:AccountLook.authImage(page)){
                    let label=page == "LOGIN" ? "Sua senha" : page=="REGISTER" ? "Senha (mín. 12 caracteres)" : "Nova senha"
                    Group{
                        if showsPassword {
                            TextField("",text:$password).accessibilityLabel(label).accountPrompt(label,whenEmpty:password.isEmpty)
                                .textInputAutocapitalization(.never).disableAutocorrection(true)
                        } else {
                            SecureField("",text:$password).accessibilityLabel(label).accountPrompt(label,whenEmpty:password.isEmpty)
                        }
                    }.textContentType(page == "LOGIN" ? .password : .newPassword).accessibilityIdentifier("account.password")
                    if AccountLook.authImage(page){
                        Button {showsPassword.toggle()} label:{
                            Image(systemName:showsPassword ? "eye.slash" : "eye").foregroundStyle(AccountLook.pink)
                                .frame(minWidth:44,minHeight:44)
                        }.buttonStyle(.plain).accessibilityLabel(showsPassword ? "Ocultar senha" : "Mostrar senha")
                    }
                }
            }
            if ["REGISTER","CHANGE_PASSWORD","RESET_PASSWORD"].contains(page) {
                AccountLookField("lock",auth:AccountLook.authImage(page)){
                    SecureField("",text:$confirmation).accessibilityLabel("Confirme a senha").accountPrompt("Confirme a senha",whenEmpty:confirmation.isEmpty)
                        .textContentType(.newPassword).accessibilityIdentifier("account.confirm")
                }
                if !confirmation.isEmpty && confirmation != password { Text("As senhas não coincidem.").font(.footnote).foregroundStyle(.secondary) }
                Text("Use pelo menos 12 caracteres, com letras e números.").font(.footnote).foregroundStyle(.secondary)
            }
            if page == "REGISTER" {
                Toggle("Li e aceito os Termos de Uso e a Política de Privacidade",isOn:$accepted)
                    .font(HypouBrand.font(size:13,weight:.medium)).frame(minHeight:44)
                    .accessibilityIdentifier("account.terms")
                VStack(alignment:.leading,spacing:0) {
                    Link("Termos de Uso",destination:AccountPublicPage.terms.url)
                        .accessibilityIdentifier("account.terms.read").frame(minHeight:44,alignment:.leading)
                    Link("Política de Privacidade",destination:AccountPublicPage.privacy.url)
                        .accessibilityIdentifier("account.privacy.read").frame(minHeight:44,alignment:.leading)
                }.font(HypouBrand.font(size:13,weight:.semibold))
            }
            if page.hasSuffix("_CODE") {
                AccountOneTimeCodeField(code:Binding(get:{code},set:{code=AccountEntryCopy.normalizeCode($0)}))
                if let problem=AccountEntryCopy.codeProblem(code) {
                    Text(problem).font(.footnote).foregroundStyle(.secondary)
                        .accessibilityIdentifier("account.code.hint")
                }
            }
        }.onChange(of:page){_ in showsPassword=false}
         .onChange(of:phase){newPhase in if newPhase != .active {showsPassword=false}}
    }
}

private struct AccountCodeHeading: View {
    let page:String
    let email:String
    var body: some View {
        VStack(spacing:10) {
            Image(systemName:"envelope.badge")
                .font(.system(size:23,weight:.medium)).foregroundStyle(AccountLook.cyan)
                .frame(width:56,height:56).background(AccountLook.cyan.opacity(0.10),in:Circle())
                .overlay(Circle().strokeBorder(AccountLook.cyan.opacity(0.20)))
                .accessibilityHidden(true)
            Text(page=="SIGNUP_CODE" ? "Confirme seu e-mail" : "Código de recuperação")
                .font(HypouBrand.font(size:20,weight:.bold)).accessibilityAddTraits(.isHeader)
            Text(page=="SIGNUP_CODE" && !email.isEmpty ? "Enviamos um código de 6 dígitos para" : "Digite o código de seis dígitos que enviamos para seu e-mail.")
                .font(HypouBrand.font(size:14,weight:.regular)).foregroundStyle(AccountLook.muted)
            if !email.isEmpty {
                Text(email).font(HypouBrand.font(size:14,weight:.medium))
                    .textSelection(.enabled)
            }
        }.frame(maxWidth:.infinity).multilineTextAlignment(.center).padding(.bottom,10)
    }
}

private struct AccountOneTimeCodeField: View {
    @Binding var code:String
    @FocusState private var focused:Bool
    @Environment(\.sizeCategory) private var sizeCategory
    private func field(usesSlots:Bool) -> some View {
        TextField(usesSlots ? "" : "Código de seis dígitos",text:$code)
            .accessibilityLabel("Código de seis dígitos")
            .keyboardType(.numberPad).textContentType(.oneTimeCode)
            .textInputAutocapitalization(.never).disableAutocorrection(true)
            .focused($focused).accessibilityIdentifier("account.code")
    }
    var body: some View {
        if sizeCategory.isAccessibilityCategory {
            AccountLookField("number",auth:false){ field(usesSlots:false) }
        } else {
            let digits=Array(code.prefix(6))
            HStack(spacing:0) {
                ForEach(0..<6,id:\.self) { index in
                    let current=focused && index==min(digits.count,5)
                    Text(index < digits.count ? String(digits[index]) : " ")
                        .font(.body.monospacedDigit().weight(.medium))
                        .frame(maxWidth:.infinity,minHeight:44)
                        .overlay(alignment:.trailing) {
                            if index < 5 { Rectangle().fill(.white.opacity(0.6)).frame(width:1) }
                        }
                        .overlay(Rectangle().strokeBorder(current ? AccountLook.cyan : .clear,lineWidth:2))
                }
            }.overlay(RoundedRectangle(cornerRadius:6).strokeBorder(.white.opacity(0.6),lineWidth:1.5))
                .clipShape(RoundedRectangle(cornerRadius:6))
                .frame(maxWidth:264)
                .accessibilityHidden(true).allowsHitTesting(false)
                // Keep a single native input above the visible slots so AutoFill, paste,
                // the edit menu and VoiceOver work without per-slot focus or auto-submit.
                .overlay {field(usesSlots:true).foregroundStyle(.clear).tint(.clear).padding(.horizontal,8)
                    .frame(maxWidth:.infinity,minHeight:44).contentShape(Rectangle())
                    // The entire segmented tap surface activates the one native input.
                    .simultaneousGesture(TapGesture().onEnded { _ in focused = true })}
                .frame(maxWidth:.infinity)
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
        AccountOnboardingRail(active:1)
        Text("O que te ").foregroundColor(.white).font(HypouBrand.font(size:30,weight:.bold)) +
            Text("interessa?").foregroundColor(AccountLook.cyan).font(HypouBrand.font(size:30,weight:.bold))
        Text("Escolha as categorias que mais te interessam. Isso personaliza sua experiência.")
            .foregroundStyle(AccountLook.muted)
        HStack {Spacer();Button(known.count==choices.count ? "Limpar todas" : "Selecionar todas"){
            selection=known.count==choices.count ? [] : Set(choices)
        }.buttonStyle(.plain).font(HypouBrand.font(size:12,weight:.semibold)).foregroundStyle(AccountLook.cyan)
            .padding(.horizontal,12).padding(.vertical,8)
            .background(AccountLook.cyan.opacity(0.05),in:Capsule())
            .overlay(Capsule().strokeBorder(AccountLook.cyan.opacity(0.3),lineWidth:1))
            .accessibilityIdentifier("account.interests.all")}
        LazyVGrid(columns:[GridItem(.flexible(),spacing:12),GridItem(.flexible(),spacing:12)],spacing:12) {
            ForEach(choices,id:\.self) { item in
                let selected=selection.contains(item)
                Button {
                    if selected { selection.remove(item) } else { selection.insert(item) }
                } label: {
                    HStack(spacing:8) {
                        Text(AccountLook.categories.firstIndex(of:item).map{AccountLook.emoji[$0]} ?? "📦")
                            .font(.system(size:20)).accessibilityHidden(true)
                        Text(item).font(HypouBrand.font(size:14,weight:selected ? .semibold : .medium))
                            .foregroundStyle(.white.opacity(selected ? 1 : 0.6)).lineLimit(1)
                        Spacer(minLength:0)
                        if selected {Image(systemName:"checkmark.circle.fill").foregroundStyle(AccountLook.cyan).accessibilityHidden(true)}
                    }.padding(.horizontal,12).frame(minHeight:50).background(AccountLook.card,in:RoundedRectangle(cornerRadius:16))
                        .overlay(RoundedRectangle(cornerRadius:16).strokeBorder(selected ? AccountLook.cyan : Color.white.opacity(0.05),lineWidth:1))
                }.buttonStyle(.plain).accessibilityAddTraits(selected ? .isSelected : [])
            }
        }
        if !known.isEmpty {
            Text(known.count==1 ? "1 categoria selecionada" : "\(known.count) categorias selecionadas")
                .font(HypouBrand.font(size:14,weight:.regular)).foregroundStyle(AccountLook.muted)
                .frame(maxWidth:.infinity).accessibilityIdentifier("account.interests.count")
        }
    }
}

private struct AccountOnboardingFinish: View {
    let destination:(AccountNextDestination)->Void
    let hasDestinations:Bool
    var body: some View {
        AccountOnboardingRail(active:2)
        VStack(spacing:22){
            Image(systemName:"checkmark.circle").font(.system(size:56))
                .foregroundStyle(AccountLook.cyan).frame(width:112,height:112).background(AccountLook.cyan.opacity(0.10),in:Circle())
                .accessibilityHidden(true)
            VStack(spacing:12){
                (Text("Tudo ").foregroundColor(.white)+Text("pronto!").foregroundColor(AccountLook.cyan))
                    .font(HypouBrand.font(size:36,weight:.bold)).accessibilityAddTraits(.isHeader)
                Text("Seu perfil está configurado. Agora é hora de descobrir trocas incríveis.").foregroundStyle(AccountLook.muted)
            }
        }.multilineTextAlignment(.center).frame(maxWidth:.infinity).padding(.vertical,36)
        if hasDestinations {
            Button {destination(.explore)} label:{Label("EXPLORAR TROCAS",systemImage:"paperplane.fill")}
                .buttonStyle(AccountLookCTA(kind:.primary)).accessibilityIdentifier("account.finish.explore")
            Button {destination(.createItem)} label:{Label("Cadastrar meu primeiro item",systemImage:"shippingbox")}
                .buttonStyle(AccountLookCTA(kind:.secondary)).accessibilityIdentifier("account.finish.create")
        }
    }
}

private struct AccountEditProfileButton:View {
    let action:()->Void
    init(action:@escaping ()->Void){self.action=action}
    var body:some View{
        Button(action:action){
            HStack(spacing:10){
                Text("Editar Perfil")
                Image(systemName:"pencil").foregroundStyle(AccountLook.cyan)
            }.font(HypouBrand.font(size:14,weight:.semibold)).padding(.horizontal,16).frame(minHeight:46)
                .background(AccountLook.card,in:RoundedRectangle(cornerRadius:12))
                .overlay(RoundedRectangle(cornerRadius:12).strokeBorder(.white.opacity(0.15),lineWidth:1))
        }.buttonStyle(.plain).frame(maxWidth:.infinity).accessibilityIdentifier("account.profile.edit")
    }
}

private struct AccountCreateListingButton:View {
    let action:()->Void
    var body:some View {
        Button(action:action) {
            Label("Cadastrar novo item",systemImage:"plus.circle")
                .multilineTextAlignment(.center)
        }.buttonStyle(AccountLookCTA(kind:.primary))
            .accessibilityIdentifier("account.profile.createListing")
    }
}

private struct AccountProfileSummary: View {
    let name:String, email:String, location:String, bio:String
    var body: some View {
        let initials=name.split(whereSeparator:{ $0.isWhitespace }).prefix(2).compactMap{ $0.first }.map(String.init).joined().uppercased()
        VStack(spacing:0){
            Circle().fill(Color(white:0.175)).padding(3).frame(width:96,height:96)
                .overlay(Circle().strokeBorder(.white.opacity(0.15),lineWidth:1))
                .overlay {
                    if initials.isEmpty {
                        Image(systemName:"person").font(.system(size:28)).foregroundStyle(.white.opacity(0.7))
                    } else {
                        Text(initials).font(HypouBrand.font(size:24,weight:.semibold))
                    }
                }.accessibilityHidden(true)
            Text(name.isEmpty ? "Sem nome" : name).font(HypouBrand.font(size:24,weight:.bold))
                .tracking(-0.6).accessibilityIdentifier("account.profile.name").padding(.top,16)
            if !location.isEmpty {
                HStack(spacing:6) {
                    Image(systemName:"mappin.and.ellipse").font(.system(size:14)).accessibilityHidden(true)
                    Text(location).font(HypouBrand.font(size:14,weight:.regular))
                }.foregroundStyle(.white.opacity(0.65)).padding(.top,4)
            }
            if !bio.isEmpty {
                Text(bio).font(HypouBrand.font(size:14,weight:.regular)).foregroundStyle(.white.opacity(0.65))
                    .accessibilityLabel("Bio: "+bio).padding(.top,8).frame(maxWidth:320)
            }
        }.multilineTextAlignment(.center).frame(maxWidth:.infinity)
    }
}

private struct AccountProfileFields: View {
    @Binding var name:String
    @Binding var location:String
    @Binding var bio:String
    var onboarding:Bool=false
    var body: some View {
        if onboarding {AccountOnboardingRail(active:0)}
        VStack(spacing:12) {
            (Text(onboarding ? "Crie " : "Editar ").foregroundColor(.white)+Text(onboarding ? "seu perfil" : "perfil").foregroundColor(AccountLook.cyan))
                .font(HypouBrand.font(size:30,weight:.bold)).accessibilityAddTraits(.isHeader)
            if onboarding {Text("Para começar a trocar, precisamos saber quem você é.").foregroundStyle(AccountLook.muted)}
            Image(systemName:"person.crop.circle").font(.system(size:44)).foregroundStyle(AccountLook.cyan.opacity(0.7))
                .frame(width:128,height:128).background(AccountLook.card,in:Circle())
                .overlay(Circle().strokeBorder(AccountLook.cyan,lineWidth:2)).accessibilityHidden(true)
        }.frame(maxWidth:.infinity).multilineTextAlignment(.center).padding(.bottom,8)
        Text("NOME COMPLETO").font(HypouBrand.font(size:12,weight:.semibold)).tracking(2).foregroundStyle(AccountLook.muted)
        AccountLookField("person",auth:false){
            TextField("Ex: Alessandro Silva",text:$name).textContentType(.name).accessibilityLabel("Nome completo").accessibilityIdentifier("account.profile.editName")
        }
        Text("LOCALIZAÇÃO PRINCIPAL").font(HypouBrand.font(size:12,weight:.semibold)).tracking(2).foregroundStyle(AccountLook.muted)
        AccountLookField("mappin",auth:false){
            TextField("Ex: São Paulo, SP",text:$location).accessibilityLabel("Localização principal").accessibilityIdentifier("account.profile.location")
        }
        Text("Usamos sua localização para mostrar trocas perto de você. Nunca compartilhamos seu endereço exato.")
            .font(HypouBrand.font(size:12,weight:.regular)).foregroundStyle(AccountLook.muted)
        Text("Bio").font(.subheadline)
        TextEditor(text:$bio).frame(minHeight:84).accessibilityLabel("Bio").accessibilityIdentifier("account.profile.bio")
        Text("\(bio.utf16.count)/500").font(.caption).foregroundStyle(.secondary)
        if name.trimmingCharacters(in:.whitespacesAndNewlines).utf16.count > 80 {Text("Use até 80 caracteres no nome.").font(.footnote)}
    }
}

private struct AccountSettingsCard<Content:View>:View{
    let title:String
    let content:Content
    init(_ title:String,@ViewBuilder content:()->Content){self.title=title;self.content=content()}
    var body:some View{
        VStack(alignment:.leading,spacing:8){
            Text(title).font(HypouBrand.font(size:12,weight:.medium)).foregroundStyle(AccountLook.muted).padding(.leading,16)
            VStack(alignment:.leading,spacing:10){content}.padding(12).frame(maxWidth:.infinity,alignment:.leading)
                .background(Color.white.opacity(0.04),in:RoundedRectangle(cornerRadius:16))
        }
    }
}
private struct AccountReminderRow: View {
    @Binding var enabled:Bool
    var body: some View {
        Toggle(isOn:$enabled) {
            VStack(alignment:.leading,spacing:4) {
                Text("Lembrete de proposta").font(HypouBrand.font(size:15,weight:.medium))
                Text("Lembrar de montar uma oferta ao voltar ao Explorar.")
                    .font(HypouBrand.font(size:12,weight:.regular)).foregroundStyle(AccountLook.muted)
            }
        }.frame(minHeight:60).accessibilityIdentifier("account.settings.reminder")
    }
}
private struct AccountSessionControls: View {
    let logout:()->Void, requestDeletion:()->Void
    @State private var confirmingLogout=false
    var body: some View {
        Button(action:{confirmingLogout=true}) {
            Text("Sair da conta")
                .frame(maxWidth:.infinity,minHeight:44,alignment:.leading)
                .contentShape(Rectangle())
        }.buttonStyle(AccountLookRowStyle()).accessibilityIdentifier("account.logout")
            .alert("Sair da conta?",isPresented:$confirmingLogout) {
                Button("Continuar na conta",role:.cancel) {}
                Button("Sair",role:.destructive,action:logout)
            } message:{Text("Para usar a conta novamente, será preciso entrar de novo.")}
        Button(role:.destructive,action:requestDeletion) {
            Text("Solicitar exclusão da conta")
                .frame(maxWidth:.infinity,minHeight:44,alignment:.leading)
                .contentShape(Rectangle())
        }.accessibilityIdentifier("account.delete.request")
    }
}

private struct AccountRemovalFields: View {
    @Binding var accepted:Bool
    let needsApple:Bool, appleAvailable:Bool
    var body: some View {
        Group {
            Text("A exclusão da conta é permanente. Seus itens, trocas e dados serão apagados. Esta ação não pode ser desfeita.").font(.body)
            Link(destination:AccountPublicPage.deletionInformation.url) {
                Text("Como a exclusão de conta funciona")
                    .frame(minHeight:44,alignment:.leading).contentShape(Rectangle())
            }.accessibilityIdentifier("account.delete.information")
            Toggle("Confirmo a exclusão permanente",isOn:$accepted).accessibilityIdentifier("account.delete.consent")
            if needsApple && !appleAvailable {
                Label("Esta conta precisa de uma nova confirmação da Apple para ser excluída. O login Apple não está habilitado nesta versão.",systemImage:"info.circle").font(.footnote)
            }
        }
    }
}

// One glass control per surface; no glass on content, field chrome or destructive actions.
private struct AccountSettingsNavigationButton: View {
    let action: () -> Void
    @Environment(\.accessibilityReduceTransparency) private var reduceTransparency

    private var control: some View {
        Button(action:action) {
            Image(systemName:"gearshape").font(.system(size:20))
                .foregroundStyle(.white.opacity(0.75)).frame(width:44,height:44)
                .contentShape(Rectangle())
        }
    }

    @ViewBuilder private var styledControl: some View {
        #if os(iOS) && compiler(>=6.2) && !HYPOU_ISIM
        if #available(iOS 26.0, *), !reduceTransparency {
            control.buttonStyle(.glass).buttonBorderShape(.circle)
        } else {
            control.buttonStyle(.plain)
        }
        #else
        control.buttonStyle(.plain)
        #endif
    }

    var body: some View {
        styledControl.accessibilityLabel("Configurações").accessibilityIdentifier("account.settings")
    }
}

private struct AccountOTPConfirmButton: View {
    let label: String
    let perform: () -> Void
    // Content CTA preserves the opaque brand fill and high-contrast dark title.
    // Liquid Glass remains reserved for navigation and toolbar controls.
    var body: some View {
        Button(label,action:perform).buttonStyle(AccountLookCTA(kind:.primary))
    }
}

private struct AccountSubmitButton: View {
    let page: String
    let perform: () -> Void
    @Environment(\.accessibilityReduceTransparency) private var reduceTransparency
    var body: some View {
        Group {
            if page == "DELETE_CONFIRM" {
                Button(role:.destructive,action:perform) {
                    Text(AccountEntryCopy.action(page)).frame(minHeight:44).contentShape(Rectangle())
                }.buttonStyle(.bordered)
            } else if AccountLook.authImage(page) {
                Button(action:perform){Label(AccountEntryCopy.action(page),systemImage:"arrow.right.square")}
                    .buttonStyle(AccountLookCTA(kind:.auth))
            } else if page == "SIGNUP_CODE" || page == "RECOVERY_CODE" {
                AccountOTPConfirmButton(label:AccountEntryCopy.action(page),perform:perform)
            } else {
                Button(page=="INTERESTS" ? "PRÓXIMO" : AccountEntryCopy.action(page),action:perform)
                    .buttonStyle(AccountLookCTA(kind:.primary))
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
        _stage=State(initialValue:["LOGIN","REGISTER","RECOVER","SIGNUP_CODE","RECOVERY_CODE","RESET_PASSWORD","PROFILE","EDIT_PROFILE","ONBOARD_PROFILE","SETTINGS","CHANGE_PASSWORD","DELETE_CONFIRM","DELETE_APPLE","INTERESTS","WELCOME","RESEND_ACK","RESEND_OFFLINE","PROFILE_RETRY","MEMBER_PROFILE"].contains(initialStage) ? initialStage:"LOGIN")
    }
    public var body: some View {
        #if DEBUG && canImport(HypouShared)
        if stage=="MEMBER_PROFILE" {AccountMemberProfileFixture()}
        else {entry}
        #else
        entry
        #endif
    }
    private var entry:some View {
        AccountLookCanvas(page:stage) {
            if AccountLook.authImage(stage){AccountAuthHeading(compact:stage=="REGISTER")}
            else if stage=="RECOVER" { AccountRecoveryHeading() }
            else if stage.hasSuffix("_CODE") { AccountCodeHeading(page:stage,email:email) }
            if stage=="PROFILE" || stage=="SETTINGS" {
                Text(stage=="PROFILE" ? "Perfil" : "Configurações").font(HypouBrand.font(size:stage=="PROFILE" ? 28 : 20,weight:.bold)).accessibilityAddTraits(.isHeader)
            }
            VStack(alignment:.leading,spacing:14) {
                if stage=="INTERESTS" {
                    AccountInterestsFields(choices:AccountLook.categories,selection:$demoInterests)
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
                    AccountEditProfileButton {stage="EDIT_PROFILE"}
                    AccountCreateListingButton {notice="Prévia local: formulário de anúncio não aberto, nenhum item cadastrado."}
                    Button("Preferências e bloqueios"){stage="SETTINGS"}.accessibilityIdentifier("account.settings")
                } else if stage=="EDIT_PROFILE" || stage=="ONBOARD_PROFILE" {
                    AccountProfileFields(name:$sampleName,location:$sampleLocation,bio:$sampleBio,onboarding:stage=="ONBOARD_PROFILE")
                    AccountSubmitButton(page:"EDIT_PROFILE"){notice="Prévia local: o perfil não foi salvo."}.disabled(!AccountEntryCopy.profileReady(sampleName,sampleBio))
                } else if stage=="SETTINGS" {
                    AccountSettingsCard("Conta") {
                        Button {stage="CHANGE_PASSWORD"} label:{
                            HStack {Text("Alterar senha");Spacer();Image(systemName:"chevron.right").foregroundStyle(AccountLook.muted)}
                        }.buttonStyle(AccountLookRowStyle()).accessibilityIdentifier("account.settings.password")
                    }
                    AccountSettingsCard("Preferências"){
                        AccountReminderRow(enabled:$demoReminder)
                        Text("Sem leitura de preferências reais.").font(.caption).foregroundStyle(AccountLook.muted)
                    }
                    AccountSessionControls(logout:{notice="Prévia local: saída não executada."},requestDeletion:{stage="DELETE_CONFIRM"})
                } else if stage=="DELETE_CONFIRM" || stage=="DELETE_APPLE" {
                    AccountRemovalFields(accepted:$accepted,needsApple:stage=="DELETE_APPLE",appleAvailable:false)
                    AccountSubmitButton(page:"DELETE_CONFIRM"){notice="Prévia local: exclusão não solicitada."}.disabled(!accepted || stage=="DELETE_APPLE")
                } else {
                    AccountEntryFields(page:stage,email:$email,password:$password,confirmation:$confirmation,code:$code,accepted:$accepted)
                    if stage=="LOGIN" {HStack {Spacer();Button("Esqueci minha senha"){stage="RECOVER"}.font(HypouBrand.font(size:12,weight:.medium))}}
                    AccountSubmitButton(page:stage){ notice="Prévia local: nenhum dado foi enviado." }
                        .disabled(!AccountEntryCopy.entryReady(stage,email:email,password:password,confirmation:confirmation,code:code,accepted:accepted))
                }
                if !notice.isEmpty {AccountStatusBanner(text:notice)}
            }
            if stage=="LOGIN" {
                HStack(spacing:4) {
                    Text("Ainda não tem conta?").foregroundStyle(AccountLook.muted)
                    Button("Criar conta"){stage="REGISTER"}.tint(AccountLook.pink)
                }.font(HypouBrand.font(size:14,weight:.semibold)).frame(maxWidth:.infinity)
            } else if stage=="REGISTER" {
                HStack(spacing:4){Text("Já tem conta?").foregroundStyle(AccountLook.muted);Button("Entrar"){stage="LOGIN"}.tint(AccountLook.pink)}
                    .font(HypouBrand.font(size:14,weight:.semibold)).frame(maxWidth:.infinity)
            }
            Text("Prévia local • sem conexão").font(.footnote).foregroundStyle(.secondary).frame(maxWidth:.infinity)
        }.onChange(of:stage) { _ in password="";confirmation="";code="";accepted=false;notice="" }
    }
}

#if canImport(HypouShared)
import PhotosUI
import ImageIO
import UniformTypeIdentifiers
/// Shared by the authenticated host and the deterministic, explicitly offline fixture.
@MainActor private struct AccountMemberProfileContent:View {
    let name:String,email:String,location:String,bio:String
    let owner:String?
    let source:AccountProfilePortfolio?
    let refreshID:UUID?
    let onEdit:()->Void
    let onCreate:(()->Void)?
    let onWishes:(()->Void)?
    var body:some View {
        VStack(alignment:.leading,spacing:14) {
            VStack(spacing:24){
                AccountProfileSummary(name:name,email:email,location:location,bio:bio)
                AccountEditProfileButton(action:onEdit)
            }.padding(.bottom,10)
            if let owner,let source,source.permits(owner) {
                if source.hasStats { AccountProfileStatsView(source:source,owner:owner).id(source.scope) }
                if let onCreate { AccountCreateListingButton(action:onCreate) }
                AccountPortfolioView(source:source,owner:owner,onWishes:onWishes).id(refreshID).id(source.scope)
            } else if source==nil,let onWishes {
                Button("Meus desejos",action:onWishes).buttonStyle(AccountLookRowStyle()).accessibilityIdentifier("account.wishes")
            }
        }
    }
}
#if DEBUG
@MainActor private struct AccountMemberProfileFixture:View {
    @State private var data=AccountProfilePortfolio.fixture()
    @State private var notice=""
    var body:some View {
        AccountLookCanvas(page:"HOME",profileHome:true) {
            HStack(spacing:12) {
                Text("Perfil").font(HypouBrand.font(size:28,weight:.bold)).tracking(-0.7).accessibilityAddTraits(.isHeader)
                Spacer(minLength:0)
                AccountSettingsNavigationButton {notice="Prévia local: configurações não alteradas."}
            }.frame(minHeight:56)
            AccountMemberProfileContent(name:"Pessoa de teste",email:"fixture@example.invalid",location:"Cidade de teste",bio:"Bio de demonstração",
                owner:AccountProfilePortfolio.fixtureOwner,source:data,refreshID:nil,
                onEdit:{notice="Prévia local: perfil não alterado."},
                onCreate:{notice="Prévia local: nenhum item foi cadastrado."},
                onWishes:{notice="Prévia local: nenhum desejo foi modificado."})
            if !notice.isEmpty {AccountStatusBanner(text:notice)}
            Text("Prévia local • sem conexão").font(.footnote).foregroundStyle(.secondary).frame(maxWidth:.infinity)
        }
    }
}
#endif

/// The host may opt in only with the DurableMarketplace from the same verified MemberViews.
/// It passes that view's stable scope ID and a closure checking whether that member is still current.
/// All profile reads remain within this member scope; no write command or public profile stats are used here.
@MainActor
public final class AccountProfilePortfolio {
    public let scope:UUID
    private let owner:UUID?
    private let market:DurableMarketplace?
    private let stats:ProfileStatsReader?
    private let member:HostMember?
    private let onOpenSaved:((String)->Void)?
    #if DEBUG
    private var isFixture=false
    fileprivate static let fixtureOwner="aaaaaaaa-0000-0000-0000-000000000001"
    fileprivate static func fixture()->AccountProfilePortfolio { AccountProfilePortfolio() }
    private init(){
        owner=UUID(uuidString:Self.fixtureOwner);scope=UUID();market=nil;stats=nil;member=nil;onOpenSaved=nil
        stillCurrent={true};isFixture=true
    }
    #endif
    fileprivate var hasStats:Bool {
        #if DEBUG
        if isFixture{return true}
        #endif
        return stats != nil
    }
    private let stillCurrent:@MainActor ()->Bool
    public init(owner:String,scope:UUID,market:DurableMarketplace,stats:ProfileStatsReader?=nil,
                member:HostMember?=nil,onOpenSaved:((String)->Void)?=nil,stillCurrent:@escaping @MainActor ()->Bool){
        self.owner=UUID(uuidString:owner);self.scope=scope;self.market=market;self.stats=stats;self.member=member;self.onOpenSaved=onOpenSaved;self.stillCurrent=stillCurrent
    }
    private enum NotAvailable:Error{case stale}
    fileprivate func permits(_ expected:String)->Bool {
        guard let owner,UUID(uuidString:expected)==owner,stillCurrent() else{return false}
        #if DEBUG
        if isFixture{return true}
        #endif
        guard let market else{return false}
        do{try market.requireActiveOwner(expectedOwner:owner.uuidString.lowercased());return true}
        catch{return false}
    }
    private func requireContext(_ expected:String) throws{
        try Task.checkCancellation()
        guard permits(expected) else{throw NotAvailable.stale}
    }
    fileprivate func readStats(expected:String) async throws -> ProfileStats {
        try requireContext(expected)
        #if DEBUG
        if isFixture{return ProfileStats(totalTrades:3,totalProposals:7,ratingCount:2,ratingTenths:45)}
        #endif
        guard let stats else{throw NotAvailable.stale}
        let result=try await stats.load(expectedOwner:expected)
        try requireContext(expected)
        return result
    }
    fileprivate func openSaved(expected:String,id:UUID){
        guard permits(expected) else{return}
        onOpenSaved?(id.uuidString.lowercased())
    }
    fileprivate func readRatings(expected:String,before:ProfileRatingCursor?) async throws -> AccountRatingsPage {
        try requireContext(expected)
        #if DEBUG
        if isFixture {
            return AccountRatingsPage(rows:[
                AccountRatingRow(id:"fixture-rating-1",name:"Pessoa de teste 1",score:5,comment:"Ótima troca!",itemName:"Violão"),
                AccountRatingRow(id:"fixture-rating-2",name:"Pessoa de teste 2",score:4,comment:"Tudo certo.",itemName:nil)
            ],next:nil)
        }
        #endif
        guard let stats else{throw NotAvailable.stale}
        let page=try await stats.receivedRatings(expectedOwner:expected,before:before)
        try requireContext(expected)
        return AccountRatingsPage(rows:page.rows.map{row in AccountRatingRow(id:row.id,name:row.raterName ?? "Usuário",score:Int(row.score),comment:row.comment,itemName:row.itemName)},next:page.next)
    }
    fileprivate func read(expected:String,kind:AccountPortfolioKind,before:MarketCursor?) async throws -> AccountPortfolioPage {
        try requireContext(expected)
        #if DEBUG
        if isFixture {
            switch kind {
            case .items:return AccountPortfolioPage(rows:[AccountPortfolioRow(id:UUID(uuidString:"aaaaaaaa-0000-0000-0000-000000000002")!,title:"Violão de estudo",detail:"Instrumentos",value:"R$ 250,00")],next:nil)
            case .saved:return AccountPortfolioPage(rows:[AccountPortfolioRow(id:UUID(uuidString:"aaaaaaaa-0000-0000-0000-000000000003")!,title:"Bicicleta",detail:"Esportes",value:"R$ 780,00")],next:nil)
            case .wishes:return AccountPortfolioPage(rows:[AccountPortfolioRow(id:UUID(uuidString:"aaaaaaaa-0000-0000-0000-000000000004")!,title:"Fone de ouvido",detail:"Eletrônicos",value:"Ativo")],next:nil)
            }
        }
        #endif
        guard let market else{throw NotAvailable.stale}
        let out:AccountPortfolioPage
        switch kind {
        case .items:
            let source=try await market.listings()
            out=AccountPortfolioPage(rows:source.compactMap {row in
                guard let id=UUID(uuidString:row.id),!row.name.isEmpty else{return nil}
                let price=Decimal(Int(row.priceCents))/Decimal(100)
                return AccountPortfolioRow(id:id,title:row.name,detail:row.category,
                    value:row.priceCents>=0 ? price.formatted(.currency(code:"BRL").locale(Locale(identifier:"pt_BR"))) : nil)
            },next:nil)
        case .saved:
            guard let member else{throw NotAvailable.stale}
            let source=try await member.profileSavedCatalog(expectedOwner:expected)
            out=AccountPortfolioPage(rows:source.compactMap {row in
                guard let id=UUID(uuidString:row.id),!row.name.isEmpty else{return nil}
                return AccountPortfolioRow(id:id,title:row.name,detail:row.category,
                    value:ExploreRules.shared.formatCents(cents:row.cents),imageURL:row.imageUrls.first)
            },next:nil)
        case .wishes:
            let page=try await market.wishPage(before:before)
            out=AccountPortfolioPage(rows:page.rows.compactMap {row in
                guard let id=UUID(uuidString:row.id),!row.name.isEmpty else{return nil}
                return AccountPortfolioRow(id:id,title:row.name,detail:row.details,value:row.active ? "Ativo" : "Pausado")
            },next:page.next)
        }
        try requireContext(expected)
        return out
    }
}

@MainActor private struct AccountProfileStatsView:View {
    let source:AccountProfilePortfolio
    let owner:String
    @State private var metrics:ProfileStats?
    @State private var showingRatings=false
    @State private var loading=false
    @State private var failed=false
    @State private var generation=UUID()
    @ViewBuilder private func statistic(_ value:String,_ title:String)->some View {
        VStack(spacing:4){
            Text(value).font(HypouBrand.font(size:20,weight:.semibold)).monospacedDigit().multilineTextAlignment(.center)
            Text(title).font(HypouBrand.font(size:12,weight:.medium)).foregroundStyle(AccountLook.muted).multilineTextAlignment(.center)
        }.frame(maxWidth:.infinity,minHeight:48).accessibilityElement(children:.combine)
    }
    private var rating:String {
        guard let metrics,metrics.ratingCount>0 else{return "—"}
        let score=metrics.ratingTenths
        return String(score/10)+","+String(score%10)+" ★"
    }
    var body:some View {
        Group {
            if source.permits(owner) {
                VStack(spacing:8){
                    HStack(spacing:8){
                        statistic(metrics.map{String($0.totalTrades)} ?? "—","Trocas")
                        Button {
                            if source.permits(owner){showingRatings=true}
                        } label:{statistic(rating,"Avaliações")}
                        .buttonStyle(.plain).accessibilityIdentifier("account.profile.ratings")
                        statistic(metrics.map{String($0.totalProposals)} ?? "—","Propostas")
                    }.padding(.vertical,12).overlay(alignment:.top){Rectangle().fill(.white.opacity(0.1)).frame(height:1)}
                     .overlay(alignment:.bottom){Rectangle().fill(.white.opacity(0.1)).frame(height:1)}
                    if loading {ProgressView("Carregando estatísticas")}
                    if failed {
                        Text("Não foi possível carregar as estatísticas.").foregroundStyle(AccountLook.muted)
                        Button("Tentar novamente"){Task{await load()}}.frame(minHeight:44)
                    }
                } // Do not propagate a parent accessibility ID to the actionable ratings button.
            }
        }.task{await load()}
         .sheet(isPresented:$showingRatings){
            if source.permits(owner){
                if #available(iOS 16.0,*) {
                    AccountRatingsPanel(source:source,owner:owner).presentationDetents([.large]).presentationDragIndicator(.visible)
                } else {AccountRatingsPanel(source:source,owner:owner)}
            }
         }
         .onDisappear{generation=UUID();metrics=nil;showingRatings=false;loading=false;failed=false}
    }
    private func load() async {
        guard !loading,source.permits(owner) else{return}
        metrics=nil;loading=true;failed=false
        let stamp=generation
        defer {if generation==stamp {loading=false}}
        do {
            let result=try await source.readStats(expected:owner)
            guard !Task.isCancelled,generation==stamp,source.permits(owner) else{return}
            metrics=result
        } catch {
            guard !Task.isCancelled,generation==stamp,source.permits(owner) else{return}
            failed=true
        }
    }
}

private struct AccountRatingRow:Identifiable {
    let id:String,name:String,score:Int
    let comment:String?,itemName:String?
}
private struct AccountRatingsPage {
    let rows:[AccountRatingRow]
    let next:ProfileRatingCursor?
}
@MainActor private struct AccountRatingsPanel:View {
    let source:AccountProfilePortfolio
    let owner:String
    @Environment(\.dismiss) private var dismiss
    @State private var rows:[AccountRatingRow]=[]
    @State private var next:ProfileRatingCursor?
    @State private var loaded=false
    @State private var waiting=false
    @State private var error=false
    @State private var generation=UUID()
    var body:some View {
        NavigationView {
            ScrollView {
                if source.permits(owner) {
                    VStack(alignment:.leading,spacing:12) {
                        if waiting {ProgressView("Carregando avaliações…")}
                        if error {
                            Text("Não foi possível carregar as avaliações.").foregroundStyle(AccountLook.muted)
                            Button("Tentar novamente"){Task{await load(older:!rows.isEmpty && next != nil)}}.frame(minHeight:44)
                        }
                        if loaded && rows.isEmpty && !error {Text("Você ainda não recebeu avaliações.").foregroundStyle(AccountLook.muted).frame(maxWidth:.infinity)}
                        ForEach(rows){row in
                            VStack(alignment:.leading,spacing:8){
                                HStack {
                                    Text(row.name.isEmpty ? "Usuário" : row.name).font(HypouBrand.font(size:16,weight:.semibold))
                                    Spacer()
                                    Label(String(row.score)+",0",systemImage:"star.fill").foregroundStyle(AccountLook.cyan)
                                }
                                if let comment=row.comment,!comment.isEmpty {Text(comment).foregroundStyle(AccountLook.muted)}
                                if let item=row.itemName,!item.isEmpty {Text("Troca envolvendo "+item).font(.caption).foregroundStyle(AccountLook.muted)}
                            }.padding(16).frame(maxWidth:.infinity,alignment:.leading)
                              .background(AccountLook.card,in:RoundedRectangle(cornerRadius:20))
                              .overlay(RoundedRectangle(cornerRadius:20).strokeBorder(.white.opacity(0.10),lineWidth:1))
                        }
                        if next != nil && !error {
                            Button("Carregar mais avaliações"){Task{await load(older:true)}}.disabled(waiting).frame(minHeight:44)
                        }
                    }.padding(20)
                }
            }.background(AccountLook.backdrop).foregroundStyle(.white).tint(AccountLook.cyan)
                .navigationTitle("Avaliações recebidas").navigationBarTitleDisplayMode(.inline)
                .toolbar { ToolbarItem(placement:.cancellationAction){Button("Fechar"){dismiss()}} }
        }.navigationViewStyle(.stack).environment(\.colorScheme,.dark)
            .task {await load(older:false)}
            .onDisappear{generation=UUID();rows=[];next=nil;loaded=false;waiting=false;error=false}
    }
    private func load(older:Bool) async {
        guard !waiting,source.permits(owner),!older || next != nil else{return}
        waiting=true;error=false
        let stamp=generation
        defer{if generation==stamp{waiting=false}}
        do {
            let page=try await source.readRatings(expected:owner,before:older ? next : nil)
            guard !Task.isCancelled,generation==stamp,source.permits(owner) else{return}
            var known=Set(older ? rows.map(\.id):[])
            let added=page.rows.filter{known.insert($0.id).inserted}
            guard !older || !added.isEmpty || (page.rows.isEmpty && page.next==nil) else{error=true;next=nil;return}
            rows=(older ? rows:[])+added;next=page.next;loaded=true
        } catch {
            guard !Task.isCancelled,generation==stamp,source.permits(owner) else{return}
            self.error=true
        }
    }
}

private enum AccountPortfolioKind:String,CaseIterable,Hashable {
    case items="Meus Itens"
    case saved="Itens Salvos"
    case wishes="Meus desejos"
    var identifier:String {
        switch self {case .items:return "items";case .saved:return "saved";case .wishes:return "wishes"}
    }
    var loadingMessage:String {
        switch self {case .items:return "Carregando seus itens";case .saved:return "Carregando itens salvos";case .wishes:return "Carregando seus desejos"}
    }
    var emptyTitle:String {
        switch self {case .items:return "Seu primeiro item muda tudo";case .saved:return "Nenhum item salvo";case .wishes:return "O que você procura?"}
    }
    var emptyDetail:String {
        switch self {
        case .items:return "Cadastre algo parado em casa para aparecer no Explorar e receber propostas."
        case .saved:return "Salve itens no Explorar para voltar a eles depois."
        case .wishes:return "Adicione um desejo para encontrar anúncios em Explorar e receber avisos de novos matches."
        }
    }
}

private struct AccountPortfolioRow:Identifiable {
    let id:UUID
    let title:String
    let detail:String
    let value:String?
    var imageURL:String?=nil
}

private struct AccountPortfolioPage {
    let rows:[AccountPortfolioRow]
    let next:MarketCursor?
}

@MainActor
private struct AccountPortfolioView:View {
    let source:AccountProfilePortfolio
    let owner:String
    let onWishes:(()->Void)?
    @State private var mode:AccountPortfolioKind = .items
    var body:some View {
        VStack(alignment:.leading,spacing:12) {
            ScrollView(.horizontal,showsIndicators:false) {
              HStack(alignment:.top,spacing:16) {
                ForEach(AccountPortfolioKind.allCases,id:\.self){part in
                    Button {mode=part} label:{
                        VStack(spacing:0){
                            Text(part.rawValue).font(HypouBrand.font(size:14,weight:.semibold))
                                .foregroundStyle(.white.opacity(mode==part ? 1 : 0.65)).frame(minHeight:43)
                            Rectangle().fill(mode==part ? AccountLook.cyan : Color.clear).frame(height:2)
                        }.fixedSize(horizontal:true,vertical:false)
                    }.buttonStyle(.plain).accessibilityAddTraits(mode==part ? .isSelected : [])
                     .accessibilityIdentifier("account.portfolio."+part.identifier)
                }
              }.padding(.horizontal,4)
            }.frame(maxWidth:.infinity,alignment:.leading)
                .overlay(alignment:.bottom){Rectangle().fill(Color.white.opacity(0.10)).frame(height:1)}
            if mode == .wishes,let onWishes {
                Button("Adicionar desejo",action:onWishes).buttonStyle(AccountLookRowStyle()).accessibilityIdentifier("account.wishes")
            }
            AccountPortfolioRows(source:source,owner:owner,kind:mode).id(mode)
        }
    }
}

@MainActor
private struct AccountPortfolioRows:View {
    let source:AccountProfilePortfolio
    let owner:String
    let kind:AccountPortfolioKind
    @State private var rows:[AccountPortfolioRow]=[]
    @State private var next:MarketCursor?
    @State private var loaded=false
    @State private var waiting=false
    @State private var error=false
    @State private var generation=UUID()
    var body:some View {
        Group {
            if source.permits(owner) {
                if waiting {ProgressView(kind.loadingMessage)}
                if error {
                    Text("Não foi possível carregar esta lista.").foregroundStyle(AccountLook.muted)
                    Button("Tentar novamente"){Task{await load(older:false)}}
                } else if loaded && rows.isEmpty {
                    VStack(spacing:10) {
                        Text(kind.emptyTitle)
                            .font(HypouBrand.font(size:16,weight:.bold))
                        Text(kind.emptyDetail)
                            .font(HypouBrand.font(size:14,weight:.regular)).foregroundStyle(AccountLook.muted)
                            .frame(maxWidth:280)
                    }.multilineTextAlignment(.center).padding(20).frame(maxWidth:.infinity)
                    .background(AccountLook.card,in:RoundedRectangle(cornerRadius:20))
                    .overlay(RoundedRectangle(cornerRadius:20).strokeBorder(.white.opacity(0.10),lineWidth:1))
                }
                LazyVStack(alignment:.leading,spacing:10){
                    ForEach(rows){row in
                        if kind == .saved {
                            Button {source.openSaved(expected:owner,id:row.id)} label:{portfolioRow(row)}
                                .buttonStyle(.plain).accessibilityLabel("Abrir anúncio "+row.title)
                                .accessibilityIdentifier("account.saved."+row.id.uuidString.lowercased())
                        } else {portfolioRow(row)}
                    }
                }
                if next != nil {Button("Ver mais desejos"){Task{await load(older:true)}}.disabled(waiting)}
            }
        }.task {await load(older:false)}
        .onDisappear {generation=UUID();rows=[];next=nil;loaded=false;waiting=false;error=false}
    }
    private func portfolioRow(_ row:AccountPortfolioRow)->some View {
        HStack(spacing:12){
            if kind == .saved {
                Group {
                    if let raw=row.imageURL,let url=URL(string:raw),url.scheme=="https",url.host != nil {
                        AsyncImage(url:url){phase in
                            if let image=phase.image {image.resizable().scaledToFill()}
                            else {Text("Sem foto").font(.caption2).foregroundStyle(AccountLook.muted)}
                        }
                    } else {Text("Sem foto").font(.caption2).foregroundStyle(AccountLook.muted)}
                }.frame(width:80,height:80).background(AccountLook.card).clipShape(RoundedRectangle(cornerRadius:12))
                 .accessibilityHidden(true)
            }
            VStack(alignment:.leading,spacing:6){
                Text(row.title).font(HypouBrand.font(size:16,weight:.semibold))
                if !row.detail.isEmpty {
                    Text(row.detail).font(HypouBrand.font(size:13,weight:.regular)).foregroundStyle(AccountLook.muted).lineLimit(2)
                }
                if let value=row.value {Text(value).font(HypouBrand.font(size:14,weight:.semibold))}
            }.frame(maxWidth:.infinity,alignment:.leading)
            if kind == .saved {Image(systemName:"chevron.right").foregroundStyle(AccountLook.muted).accessibilityHidden(true)}
        }.padding(12).frame(maxWidth:.infinity,minHeight:44,alignment:.leading)
         .background(Color.white.opacity(0.025),in:RoundedRectangle(cornerRadius:20))
         .overlay(RoundedRectangle(cornerRadius:20).strokeBorder(.white.opacity(0.10),lineWidth:1))
    }
    private func load(older:Bool) async {
        guard !waiting,source.permits(owner),!older || next != nil else{return}
        waiting=true;error=false
        let stamp=generation
        defer{if generation==stamp {waiting=false}}
        do {
            let page=try await source.read(expected:owner,kind:kind,before:older ? next : nil)
            guard !Task.isCancelled,generation==stamp,source.permits(owner) else{return}
            var known=Set(older ? rows.map(\.id) : [])
            rows=(older ? rows:[])+page.rows.filter{known.insert($0.id).inserted}
            next=page.next;loaded=true
        } catch {
            guard !Task.isCancelled,generation==stamp,source.permits(owner) else{return}
            self.error=true
        }
    }
}

private struct AccountAboutPanel: View {
    var body: some View {
        AccountLookCanvas(page:"ABOUT") {
            Text("Encontre itens, descubra interesses em comum e combine trocas com outras pessoas.")
                .foregroundStyle(AccountLook.muted)
            if let version=Bundle.main.object(forInfoDictionaryKey:"CFBundleShortVersionString") as? String,
                !version.isEmpty {
                Text("Versão "+version).font(HypouBrand.font(size:13,weight:.medium))
                    .foregroundStyle(AccountLook.muted)
            }
        }.navigationTitle("Sobre o Hypou").navigationBarTitleDisplayMode(.inline)
    }
}

private struct HostPushEnabledKey:EnvironmentKey {static let defaultValue=false}
private struct HostPushActionKey:EnvironmentKey {
    static let defaultValue:(@MainActor (String,Bool) async throws -> Void)?=nil
}
extension EnvironmentValues {
    var hostPushEnabled:Bool {
        get {self[HostPushEnabledKey.self]} set {self[HostPushEnabledKey.self]=newValue}
    }
    var hostPushAction:(@MainActor (String,Bool) async throws -> Void)? {
        get {self[HostPushActionKey.self]} set {self[HostPushActionKey.self]=newValue}
    }
}
private struct NativeAccountSettingsPanel: View {
    @Environment(\.hostPushAction) private var hostPushAction
    @Environment(\.hostPushEnabled) private var pushEnabled
    @State private var pushBusy=false
    @State private var pushMessage=""

    let bridge:SettingsBridge
    let owner:String
    let onSecurityAction:(AccountSettingsAction)->Void
    @Environment(\.dismiss) private var dismiss
    @State private var draft:InterestDraft?
    @State private var reminder:Bool?
    @State private var reminderBusy=false
    @State private var busy=false
    @State private var picker=false
    @State private var message=""
    @ViewBuilder var body: some View {
        #if os(iOS) && compiler(>=6.2) && !HYPOU_ISIM
        if #available(iOS 26.0, *) {
            NavigationStack { settingsContent }
        } else {
            legacyNavigation
        }
        #else
        legacyNavigation
        #endif
    }

    private var legacyNavigation: some View {
        NavigationView { settingsContent }.navigationViewStyle(.stack)
    }

    // Keep the system toolbar unstyled: the SDK chooses its native toolbar material.
    private var settingsContent: some View {
        AccountLookCanvas(page:"SETTINGS") {
            AccountSettingsCard("Conta") {
                Button {onSecurityAction(.password)} label:{
                    HStack {Text("Alterar senha");Spacer();Image(systemName:"chevron.right").foregroundStyle(AccountLook.muted)}
                }.buttonStyle(AccountLookRowStyle()).accessibilityIdentifier("account.settings.password").disabled(reminderBusy)
                Button("Selecionar nova foto"){picker=true}.buttonStyle(AccountLookRowStyle())
                NavigationLink(destination:AccountBlockedPeoplePanel(bridge:bridge,owner:owner).id(owner)) {
                    HStack{ Text("Pessoas bloqueadas");Spacer();Image(systemName:"chevron.right").foregroundStyle(AccountLook.muted) }
                }.buttonStyle(AccountLookRowStyle())
            }
            if pushEnabled,let action=hostPushAction {
                AccountSettingsCard("Notificações deste iPhone") {
                    Button("Ativar ou atualizar notificações"){setPush(true,action)}
                        .accessibilityIdentifier("account.settings.push.enable")
                    Button("Desativar notificações"){setPush(false,action)}
                        .accessibilityIdentifier("account.settings.push.disable")
                    if !pushMessage.isEmpty {Text(pushMessage).font(.footnote)}
                }.disabled(pushBusy)
            }
            AccountSettingsCard("Preferências") {
                if let reminder {
                    AccountReminderRow(enabled:Binding(get:{reminder},set:{v in Task{await updateReminder(v)}}))
                } else if reminderBusy { ProgressView("Carregando lembrete") }
                else {Button("Tentar carregar o lembrete novamente"){Task{await updateReminder(nil)}}}
            }.disabled(reminderBusy)
            if busy { ProgressView("Aguarde") }
            if !message.isEmpty {Text(message)}
            if let current=draft,current.phase != "LOAD" {
                AccountSettingsCard("Interesses") {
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
            AccountSettingsCard("Informações") {
                Link(destination:AccountPublicPage.terms.url){Text("Termos de uso")}.buttonStyle(AccountLookRowStyle())
                Link(destination:AccountPublicPage.privacy.url){Text("Política de privacidade")}.buttonStyle(AccountLookRowStyle())
                NavigationLink(destination:AccountAboutPanel()) {
                    HStack{Text("Sobre o Hypou");Spacer();Image(systemName:"chevron.right").foregroundStyle(AccountLook.muted)}
                }.buttonStyle(AccountLookRowStyle()).accessibilityIdentifier("account.about")
            }
            AccountSessionControls(logout:{onSecurityAction(.logout)},requestDeletion:{onSecurityAction(.deleteRequest)}).disabled(reminderBusy)
        }
        .disabled(busy).navigationTitle("Configurações").toolbar {ToolbarItem(placement:.confirmationAction){Button("Fechar"){dismiss()}}}
        .task(id:owner){reminder=nil; await updateReminder(nil); await refresh()}
        .sheet(isPresented:$picker){ AccountAvatarPicker { bytes in
            picker=false
            guard let bytes else {message="Nenhuma foto válida selecionada.";return}
            let k=KotlinByteArray(size:Int32(bytes.count));for(i,b) in bytes.enumerated(){k.set(index:Int32(i),value:Int8(bitPattern:b))}
            Task {await savePhoto(k)}
        } }
    }
    @MainActor private func setPush(_ enable:Bool,_ action:@escaping @MainActor (String,Bool) async throws->Void) {
        guard !pushBusy else{return}
        pushBusy=true;pushMessage=""
        Task { @MainActor in
            defer {pushBusy=false}
            do {try await action(owner,enable);pushMessage=enable ? "Notificações ativadas." : "Notificações desativadas."}
            catch {pushMessage="Não foi possível confirmar a alteração. Confira a permissão em Ajustes e tente novamente."}
        }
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
