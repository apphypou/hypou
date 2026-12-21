import Foundation
#if canImport(FoundationNetworking)
import FoundationNetworking
#endif

public protocol AccessTokenProviding: Sendable {
    func accessToken() async throws -> String?
}
public protocol HTTPTransport: Sendable {
    func send(_ request: URLRequest) async throws -> (Data, HTTPURLResponse)
}
public enum HypouAPIError: Error, Equatable {
    case invalidOrigin, invalidPath, signInRequired, invalidResponse, status(Int)
}

/// Never forwards bearer credentials across redirects (incl. to another host).
private final class NoRedirect: NSObject, URLSessionTaskDelegate, @unchecked Sendable {
    func urlSession(_ session: URLSession, task: URLSessionTask,
                    willPerformHTTPRedirection response: HTTPURLResponse,
                    newRequest request: URLRequest,
                    completionHandler: @escaping (URLRequest?) -> Void) { completionHandler(nil) }
}
public final class NativeHTTPTransport: HTTPTransport, @unchecked Sendable {
    private let session: URLSession
    public init() {
        let config = URLSessionConfiguration.ephemeral
        config.urlCache = nil
        config.httpCookieStorage = nil
        config.httpShouldSetCookies = false
        config.timeoutIntervalForRequest = 20
        session = URLSession(configuration: config, delegate: NoRedirect(), delegateQueue: nil)
    }
    deinit { session.invalidateAndCancel() }
    public func send(_ request: URLRequest) async throws -> (Data, HTTPURLResponse) {
        let (data, response) = try await session.data(for: request)
        guard let http = response as? HTTPURLResponse else { throw HypouAPIError.invalidResponse }
        return (data, http)
    }
}

/// Only a public client key belongs here. Provision credentials at composition, never in source.
public struct HypouAPIClient: Sendable {
    private let origin: URL
    private let clientKey: String?
    private let tokens: (any AccessTokenProviding)?
    private let transport: any HTTPTransport
    public init(origin: URL, publicKey: String? = nil, tokens: (any AccessTokenProviding)? = nil,
                transport: any HTTPTransport = NativeHTTPTransport()) throws {
        guard let c = URLComponents(url: origin, resolvingAgainstBaseURL: false),
              c.scheme?.lowercased() == "https", c.host?.isEmpty == false,
              c.user == nil, c.password == nil, c.query == nil, c.fragment == nil,
              c.path.isEmpty || c.path == "/" else { throw HypouAPIError.invalidOrigin }
        self.origin = origin; self.clientKey = publicKey; self.tokens = tokens; self.transport = transport
    }
    /// POST/PUT/DELETE are not retried. Pass unencoded, individual path segments; queries are encoded by Foundation.
    public func data(_ method: Method, path: [String], query: [URLQueryItem] = [],
                     json: Data? = nil, authenticated: Bool = true) async throws -> Data {
        guard !path.isEmpty, path.allSatisfy({ !$0.isEmpty && $0 != "." && $0 != ".." &&
            $0.rangeOfCharacter(from: CharacterSet(charactersIn: "/\\%?#").union(.controlCharacters)) == nil }) else { throw HypouAPIError.invalidPath }
        var url = origin
        for part in path { url.appendPathComponent(part) }
        guard var c = URLComponents(url: url, resolvingAgainstBaseURL: false) else { throw HypouAPIError.invalidPath }
        if !query.isEmpty { c.queryItems = query }
        guard let target = c.url else { throw HypouAPIError.invalidPath }
        var request = URLRequest(url: target)
        request.httpMethod = method.rawValue; request.httpBody = json
        request.setValue("application/json", forHTTPHeaderField: "Accept")
        if json != nil { request.setValue("application/json", forHTTPHeaderField: "Content-Type") }
        request.setValue(clientKey, forHTTPHeaderField: "apikey")
        if authenticated {
            guard let token = try await tokens?.accessToken(), !token.isEmpty else { throw HypouAPIError.signInRequired }
            request.setValue("Bearer " + token, forHTTPHeaderField: "Authorization")
        }
        let (data, response) = try await transport.send(request)
        guard (200..<300).contains(response.statusCode) else { throw HypouAPIError.status(response.statusCode) }
        return data
    }
    public enum Method: String, Sendable { case get = "GET", post = "POST", patch = "PATCH", put = "PUT", delete = "DELETE" }
}
