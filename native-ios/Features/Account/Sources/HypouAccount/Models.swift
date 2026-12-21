import Foundation
#if canImport(FoundationNetworking)
import FoundationNetworking
#endif
import HypouCore

public struct AccountSession: Codable, Sendable, Equatable {
    public struct User: Codable, Sendable, Equatable {
        public let id: UUID
        public let email: String?
        public let identities: [Identity]?
        public struct Identity: Codable, Sendable, Equatable { public let provider: String }
    }
    public let accessToken: String
    let refreshToken: String
    let expiresAt: TimeInterval
    public let user: User
    enum CodingKeys: String, CodingKey {
        case accessToken = "access_token", refreshToken = "refresh_token", expiresAt = "expires_at", user
    }
}
public struct AccountProfile: Codable, Equatable, Sendable {
    public let userID: UUID
    public let displayName: String?
    public let bio, location: String?
    public let onboardingCompleted: Bool?
    enum CodingKeys: String, CodingKey {
        case userID = "user_id", displayName = "display_name", bio, location, onboardingCompleted = "onboarding_completed"
    }
}
public enum SignupResult: Sendable { case confirmEmail, signedIn(AccountSession) }
public enum CodePurpose: String, Sendable { case signup, recovery }
public enum Provider: String, Sendable { case apple, google }
public struct ProviderCredential: Sendable {
    public let idToken: String
    public let nonce, accessToken, authorizationCode: String?
    public init(idToken: String, nonce: String? = nil, accessToken: String? = nil, authorizationCode: String? = nil) {
        self.idToken = idToken; self.nonce = nonce; self.accessToken = accessToken; self.authorizationCode = authorizationCode
    }
}
public protocol AccountVault: Sendable {
    func load() throws -> AccountSession?
    func store(_ session: AccountSession?) throws
}
public enum AccountFailure: Error, LocalizedError, Equatable {
    case input(String), configuration, unavailable, unauthorized, unconfirmed, duplicate, invalidCredentials, samePassword, rateLimited, busy, receipt
    public var errorDescription: String? {
        switch self {
        case .input(let reason): return reason
        case .configuration: return "Conecte um ambiente de teste para usar sua conta."
        case .unavailable: return "Serviço indisponível. Tente novamente."
        case .unauthorized: return "Entre novamente para continuar."
        case .unconfirmed: return "Confirme o código enviado para seu e-mail."
        case .duplicate: return "Use o login ou a recuperação de senha para continuar."
        case .invalidCredentials: return "E-mail, senha ou código inválido."
        case .samePassword: return "Essa senha já está em uso."
        case .rateLimited: return "Aguarde antes de tentar novamente."
        case .busy: return "Aguarde a operação em andamento."
        case .receipt: return "Não foi possível confirmar a alteração."
        }
    }
}
public enum AccountRules {
    public static let categories = ["Celulares","Carros & Motos","Moda","Itens de Casa","Imóveis","Videogames","Eletrônicos","Esportes","Livros","Instrumentos","Ferramentas","Outros"]
    static func email(_ value: String) throws -> String {
        let value = value.trimmingCharacters(in: .whitespacesAndNewlines)
        guard value.range(of: #"^[^\s@]+@[^\s@]+\.[^\s@]+$"#, options: .regularExpression) != nil else { throw AccountFailure.input("Informe um e-mail válido.") }
        return value
    }
    static func password(_ value: String) throws {
        guard value.utf16.count >= 12, value.range(of: "[A-Za-z]", options: .regularExpression) != nil,
              value.range(of: "[0-9]", options: .regularExpression) != nil else { throw AccountFailure.input("Use pelo menos 12 caracteres, com letras e números.") }
    }
    static func otp(_ value: String) throws {
        guard value.utf8.count == 6 && value.utf8.allSatisfy({ (48...57).contains($0) }) else { throw AccountFailure.input("Digite os seis dígitos do código.") }
    }
}
/// A caller may supply the app's shared transport. This default never leaks credentials to a redirect, cache or cookie jar.
public final class AccountTransport: NSObject, HTTPTransport, URLSessionTaskDelegate, @unchecked Sendable {
    public override init() { super.init() }
    public func send(_ request: URLRequest) async throws -> (Data, HTTPURLResponse) {
        let config = URLSessionConfiguration.ephemeral
        config.urlCache = nil; config.httpShouldSetCookies = false; config.urlCredentialStorage = nil
        let client = URLSession(configuration: config, delegate: self, delegateQueue: nil)
        defer { client.finishTasksAndInvalidate() }
        let (data, response) = try await client.data(for: request)
        guard let response = response as? HTTPURLResponse else { throw AccountFailure.unavailable }
        return (data, response)
    }
    public func urlSession(_ session: URLSession, task: URLSessionTask, willPerformHTTPRedirection response: HTTPURLResponse,
                           newRequest request: URLRequest, completionHandler: @escaping (URLRequest?) -> Void) { completionHandler(nil) }
}
