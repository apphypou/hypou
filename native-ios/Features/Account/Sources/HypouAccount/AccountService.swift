import Foundation
#if canImport(FoundationNetworking)
import FoundationNetworking
#endif
import HypouCore

/// All account writes pass through a single gate across actor suspension points.
/// Recovery credentials stay in memory and are never exposed as a signed-in account.
public actor AccountService: AccessTokenProviding {
    private let base: URL
    private let key: String
    private let transport: any HTTPTransport
    private let vault: any AccountVault
    private let clearCaches: @Sendable (UUID?) async -> Void
    private let deviceToken: @Sendable () async -> String?
    private let forgetDeviceToken: @Sendable () async -> Void
    private var session: AccountSession?
    private var recovery: AccountSession?
    private var loaded = false, busy = false

    public init(baseURL: URL, publicKey: String, vault: any AccountVault, transport: any HTTPTransport = AccountTransport(),
                clearCaches: @escaping @Sendable (UUID?) async -> Void,
                deviceToken: @escaping @Sendable () async -> String? = { nil },
                forgetDeviceToken: @escaping @Sendable () async -> Void = {}) throws {
        guard baseURL.scheme == "https", baseURL.host != nil, baseURL.user == nil, baseURL.password == nil,
              baseURL.query == nil, baseURL.fragment == nil, ["","/"].contains(baseURL.path), !publicKey.isEmpty,
              !publicKey.hasPrefix("sb_secret_") else { throw AccountFailure.configuration }
        base = baseURL; key = publicKey; self.vault = vault; self.transport = transport
        self.clearCaches = clearCaches; self.deviceToken = deviceToken; self.forgetDeviceToken = forgetDeviceToken
    }
    private func lock() throws { guard !busy else { throw AccountFailure.busy }; busy = true }
    private func load() throws { if !loaded { session = try vault.load(); loaded = true } }
    private func install(_ next: AccountSession?) async throws {
        try load()
        let old = session?.user.id
        try vault.store(next)
        session = next; recovery = nil
        if next == nil || old != next?.user.id { await clearCaches(old) }
    }
    private func request(_ method: String, _ path: String, _ body: [String: Any]? = nil, token: String? = nil,
                         query: [URLQueryItem] = [], prefer: String? = nil, timeout: TimeInterval = 12) async throws -> Data {
        guard var parts = URLComponents(url: base.appendingPathComponent(path), resolvingAgainstBaseURL: false) else { throw AccountFailure.configuration }
        if !query.isEmpty { parts.queryItems = query }
        guard let url = parts.url else { throw AccountFailure.configuration }
        var req = URLRequest(url: url, cachePolicy: .reloadIgnoringLocalCacheData, timeoutInterval: timeout)
        req.httpMethod = method; req.setValue(key, forHTTPHeaderField: "apikey")
        if let token { req.setValue("Bearer " + token, forHTTPHeaderField: "Authorization") }
        if let prefer { req.setValue(prefer, forHTTPHeaderField: "Prefer") }
        if let body { req.setValue("application/json", forHTTPHeaderField: "Content-Type"); req.httpBody = try JSONSerialization.data(withJSONObject: body) }
        let (data, response) = try await transport.send(req)
        guard (200..<300).contains(response.statusCode) else {
            let details = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any]
            switch details?["error_code"] as? String ?? details?["code"] as? String ?? "" {
            case "email_not_confirmed": throw AccountFailure.unconfirmed
            case "invalid_credentials","otp_expired","invalid_grant": throw AccountFailure.invalidCredentials
            case "same_password": throw AccountFailure.samePassword
            case "user_already_exists","email_exists": throw AccountFailure.duplicate
            case "refresh_token_not_found","refresh_token_already_used","session_not_found": throw AccountFailure.unauthorized
            default: break
            }
            if response.statusCode == 429 { throw AccountFailure.rateLimited }
            if response.statusCode == 401 || response.statusCode == 403 { throw AccountFailure.unauthorized }
            throw AccountFailure.unavailable
        }
        return data
    }
    private func decode(_ data: Data) throws -> AccountSession {
        let s = try JSONDecoder().decode(AccountSession.self, from: data)
        guard !s.accessToken.isEmpty, !s.refreshToken.isEmpty, s.expiresAt > Date().timeIntervalSince1970 else { throw AccountFailure.receipt }
        return s
    }
    private func active() async throws -> AccountSession {
        try load(); guard let current = session else { throw AccountFailure.unauthorized }
        if current.expiresAt > Date().timeIntervalSince1970 + 60 { return current }
        do {
            let data = try await request("POST", "auth/v1/token", ["refresh_token":current.refreshToken], query: [.init(name:"grant_type",value:"refresh_token")])
            let renewed = try decode(data)
            guard renewed.user.id == current.user.id else { throw AccountFailure.unauthorized }
            try await install(renewed); return renewed
        } catch AccountFailure.unauthorized { try await install(nil); throw AccountFailure.unauthorized }
    }
    public func restoredSession() async throws -> AccountSession? {
        try lock(); defer { busy = false }; try load()
        guard session != nil else { return nil }; return try await active()
    }
    public func accessToken() async throws -> String? {
        try load()
        // Returning the old identity while logging out or switching accounts could expose private data.
        guard !busy else { throw AccountFailure.busy }
        guard session != nil else { return nil }
        if let s = session, s.expiresAt > Date().timeIntervalSince1970 + 60 { return s.accessToken }
        try lock(); defer { busy = false }; return try await active().accessToken
    }
    public func login(email: String, password: String) async throws -> AccountSession {
        try lock(); defer { busy = false }; let email = try AccountRules.email(email)
        let data = try await request("POST","auth/v1/token",["email":email,"password":password],query:[.init(name:"grant_type",value:"password")])
        let s = try decode(data); try await install(s); return s
    }
    public func signup(email: String, password: String, terms: Bool) async throws -> SignupResult {
        try lock(); defer { busy = false }
        guard terms else { throw AccountFailure.input("Aceite os Termos de Uso para continuar.") }
        try AccountRules.password(password); let email = try AccountRules.email(email)
        let data = try await request("POST","auth/v1/signup",["email":email,"password":password,"data":["display_name":"","terms_accepted":true] as [String:Any]],
                                     query:[.init(name:"redirect_to",value:"hypou://auth-callback/onboarding")])
        if let s = try? decode(data) { try await install(s); return .signedIn(s) }
        let user = try JSONDecoder().decode(AccountSession.User.self, from:data)
        guard user.identities?.isEmpty != true else { throw AccountFailure.duplicate }
        return .confirmEmail
    }
    public func sendCode(email: String, purpose: CodePurpose) async throws {
        try lock(); defer { busy = false }; let email = try AccountRules.email(email)
        switch purpose {
        case .signup: _ = try await request("POST","auth/v1/resend",["type":"signup","email":email])
        case .recovery:
            recovery = nil
            _ = try await request("POST","auth/v1/recover",["email":email],query:[.init(name:"redirect_to",value:"hypou://auth-callback/reset-password")])
        }
    }
    public func verify(email: String, code: String, purpose: CodePurpose) async throws -> AccountSession? {
        try lock(); defer { busy = false }; let email = try AccountRules.email(email); try AccountRules.otp(code)
        let data = try await request("POST","auth/v1/verify",["email":email,"token":code,"type":purpose.rawValue]); let s = try decode(data)
        if purpose == .recovery { recovery = s; return nil }
        try await install(s); return s
    }
    public func resetPassword(_ value: String) async throws -> AccountSession {
        try lock(); defer { busy = false }; try AccountRules.password(value)
        guard let s = recovery, s.expiresAt > Date().timeIntervalSince1970 else { throw AccountFailure.unauthorized }
        let data = try await request("PUT","auth/v1/user",["password":value],token:s.accessToken)
        guard try JSONDecoder().decode(AccountSession.User.self, from:data).id == s.user.id else { throw AccountFailure.receipt }
        try await install(s); return s
    }
    public func discardRecovery() { recovery = nil }
    public func changePassword(_ value: String) async throws {
        try lock(); defer { busy = false }; try AccountRules.password(value)
        let s = try await active()
        let data = try await request("PUT","auth/v1/user",["password":value],token:s.accessToken)
        guard try JSONDecoder().decode(AccountSession.User.self, from:data).id == s.user.id else { throw AccountFailure.receipt }
    }
    public func exchange(_ credential: ProviderCredential, provider: Provider) async throws -> AccountSession {
        try lock(); defer { busy = false }
        guard !credential.idToken.isEmpty, provider != .apple || !(credential.nonce ?? "").isEmpty else { throw AccountFailure.invalidCredentials }
        var body = ["provider":provider.rawValue,"id_token":credential.idToken]
        if let n = credential.nonce { body["nonce"] = n }
        if let t = credential.accessToken { body["access_token"] = t }
        let data = try await request("POST","auth/v1/token",body,query:[.init(name:"grant_type",value:"id_token")])
        let s = try decode(data); try await install(s); return s
    }
    /// External Google UI is presented by ASWebAuthenticationSession, not an embedded web view.
    public func googleAuthorizationURL(challenge: String) throws -> URL {
        guard challenge.range(of: #"^[A-Za-z0-9_-]{43}$"#, options: .regularExpression) != nil,
              var c = URLComponents(url:base.appendingPathComponent("auth/v1/authorize"),resolvingAgainstBaseURL:false) else { throw AccountFailure.configuration }
        c.queryItems = [.init(name:"provider",value:"google"),.init(name:"redirect_to",value:"hypou://auth-callback/google"),
                        .init(name:"code_challenge",value:challenge),.init(name:"code_challenge_method",value:"s256")]
        guard let url = c.url else { throw AccountFailure.configuration }; return url
    }
    public static func callbackCode(_ url: URL) throws -> String {
        guard let c = URLComponents(url:url,resolvingAgainstBaseURL:false), c.scheme == "hypou", c.host == "auth-callback",
              c.path == "/google", c.user == nil, c.password == nil, c.port == nil, c.fragment == nil,
              !(c.queryItems ?? []).contains(where:{ ["error","error_code","error_description"].contains($0.name) }) else { throw AccountFailure.invalidCredentials }
        let codes = (c.queryItems ?? []).filter { $0.name == "code" }
        guard codes.count == 1, let code = codes[0].value, !code.isEmpty else { throw AccountFailure.invalidCredentials }; return code
    }
    public func completeGoogleAuthorization(callback: URL, verifier: String) async throws -> AccountSession {
        try lock(); defer { busy = false }; let code = try Self.callbackCode(callback)
        let data = try await request("POST","auth/v1/token",["auth_code":code,"code_verifier":verifier],query:[.init(name:"grant_type",value:"pkce")])
        let s = try decode(data); try await install(s); return s
    }
    public func logout() async throws {
        try lock(); defer { busy = false }; let s = try await active()
        if let push = await deviceToken() {
            _ = try await request("POST","rest/v1/rpc/unregister_device_token",["p_token":push],token:s.accessToken)
            await forgetDeviceToken()
        }
        _ = try await request("POST","auth/v1/logout",token:s.accessToken,query:[.init(name:"scope",value:"global")])
        try await install(nil)
    }
    public func deleteAccount(appleAuthorizationCode: String? = nil) async throws {
        try lock(); defer { busy = false }; let s = try await active()
        guard let identities = s.user.identities else { throw AccountFailure.receipt }
        let apple = identities.contains { $0.provider == "apple" }
        guard !apple || !(appleAuthorizationCode ?? "").isEmpty else { throw AccountFailure.input("Confirme sua identidade com a Apple.") }
        let body: [String:String] = apple ? ["apple_authorization_code":appleAuthorizationCode ?? ""] : [:]
        let data = try await request("POST","functions/v1/delete-account",body,token:s.accessToken,timeout:apple ? 40 : 12)
        struct Receipt: Decodable { let success: Bool }
        guard try JSONDecoder().decode(Receipt.self, from:data).success else { throw AccountFailure.receipt }
        await forgetDeviceToken(); try await install(nil)
    }
    public func profile() async throws -> AccountProfile? {
        try lock(); defer { busy = false }; let s = try await active()
        let data = try await request("GET","rest/v1/profiles",token:s.accessToken,query:[
            .init(name:"select",value:"user_id,display_name,bio,location,onboarding_completed"), .init(name:"user_id",value:"eq."+s.user.id.uuidString.lowercased()), .init(name:"limit",value:"1")])
        let rows = try JSONDecoder().decode([AccountProfile].self, from:data)
        if let p = rows.first, p.userID != s.user.id { throw AccountFailure.receipt }; return rows.first
    }
    public func saveProfile(name: String, bio: String, location: String) async throws -> AccountProfile {
        try lock(); defer { busy = false }; let s = try await active()
        let name = name.trimmingCharacters(in:.whitespacesAndNewlines)
        guard !name.isEmpty, name.utf16.count <= 80, bio.utf16.count <= 500 else { throw AccountFailure.input("Use até 80 caracteres no nome e 500 na bio.") }
        let data = try await request("POST","rest/v1/profiles",["user_id":s.user.id.uuidString.lowercased(),"display_name":name,"bio":bio,"location":location],
                                     token:s.accessToken,query:[.init(name:"on_conflict",value:"user_id")],prefer:"resolution=merge-duplicates,return=representation")
        guard let p = try JSONDecoder().decode([AccountProfile].self, from:data).first, p.userID == s.user.id, p.displayName == name else { throw AccountFailure.receipt }
        return p
    }
    public func completeOnboarding(categories: Set<String>) async throws {
        try lock(); defer { busy = false }; let s = try await active()
        guard !categories.isEmpty, categories.isSubset(of: Set(AccountRules.categories)) else { throw AccountFailure.input("Selecione ao menos um dos interesses da lista.") }
        _ = try await request("POST","rest/v1/rpc/replace_user_categories",["p_user_id":s.user.id.uuidString.lowercased(),"p_categories":categories.sorted()] as [String:Any],token:s.accessToken)
        let data = try await request("PATCH","rest/v1/profiles",["onboarding_completed":true],token:s.accessToken,
                                     query:[.init(name:"user_id",value:"eq."+s.user.id.uuidString.lowercased())],prefer:"return=representation")
        guard let p = try JSONDecoder().decode([AccountProfile].self, from:data).first, p.userID == s.user.id, p.onboardingCompleted == true else { throw AccountFailure.receipt }
    }
}
