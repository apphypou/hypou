#if os(iOS)
import Foundation
import UIKit
import AuthenticationServices
import CryptoKit
import Security

@MainActor
public final class AccountSocialPresenter: NSObject, ASWebAuthenticationPresentationContextProviding, ASAuthorizationControllerPresentationContextProviding, ASAuthorizationControllerDelegate {
    private let window: UIWindow
    private var web: ASWebAuthenticationSession?
    private var apple: ASAuthorizationController?
    private var continuation: CheckedContinuation<ProviderCredential,Error>?
    private var nonce: String?
    public init(window: UIWindow) { self.window = window }
    public func presentationAnchor(for session: ASWebAuthenticationSession) -> ASPresentationAnchor { window }
    public func presentationAnchor(for controller: ASAuthorizationController) -> ASPresentationAnchor { window }

    private func random() throws -> String {
        var bytes = [UInt8](repeating:0,count:32)
        let status = bytes.withUnsafeMutableBytes { SecRandomCopyBytes(kSecRandomDefault,$0.count,$0.baseAddress!) }
        guard status == errSecSuccess else { throw AccountFailure.unavailable }
        return Data(bytes).base64EncodedString().replacingOccurrences(of:"+",with:"-").replacingOccurrences(of:"/",with:"_").replacingOccurrences(of:"=",with:"")
    }
    public func google(service: AccountService) async throws -> AccountSession {
        guard web == nil, apple == nil else { throw AccountFailure.busy }
        let verifier = try random()
        let challenge = Data(SHA256.hash(data:Data(verifier.utf8))).base64EncodedString().replacingOccurrences(of:"+",with:"-").replacingOccurrences(of:"/",with:"_").replacingOccurrences(of:"=",with:"")
        let url = try await service.googleAuthorizationURL(challenge:challenge)
        let callback: URL = try await withCheckedThrowingContinuation { continuation in
            let web = ASWebAuthenticationSession(url:url,callbackURLScheme:"hypou") { [weak self] url, error in
                Task { @MainActor in
                    guard let self, self.web != nil else { return }
                    self.web = nil
                    if let url { continuation.resume(returning:url) } else { continuation.resume(throwing:error ?? AccountFailure.invalidCredentials) }
                }
            }
            self.web = web; web.presentationContextProvider = self
            if !web.start() { self.web = nil; continuation.resume(throwing:AccountFailure.unavailable) }
        }
        return try await service.completeGoogleAuthorization(callback:callback,verifier:verifier)
    }
    public func appleCredential() async throws -> ProviderCredential {
        guard web == nil, apple == nil else { throw AccountFailure.busy }
        let raw = try random()
        let request = ASAuthorizationAppleIDProvider().createRequest()
        request.requestedScopes = [.email,.fullName]
        request.nonce = SHA256.hash(data:Data(raw.utf8)).map { String(format:"%02x",$0) }.joined()
        let controller = ASAuthorizationController(authorizationRequests:[request])
        apple = controller; nonce = raw; controller.presentationContextProvider = self; controller.delegate = self
        defer { apple = nil; nonce = nil; continuation = nil }
        return try await withCheckedThrowingContinuation { continuation = $0; controller.performRequests() }
    }
    public func authorizationController(controller: ASAuthorizationController, didCompleteWithAuthorization authorization: ASAuthorization) {
        guard let c = continuation else { return }; continuation = nil
        guard let item = authorization.credential as? ASAuthorizationAppleIDCredential, let data = item.identityToken,
              let id = String(data:data,encoding:.utf8), let n = nonce else { c.resume(throwing:AccountFailure.invalidCredentials); return }
        c.resume(returning:.init(idToken:id,nonce:n,authorizationCode:item.authorizationCode.flatMap { String(data:$0,encoding:.utf8) }))
    }
    public func authorizationController(controller: ASAuthorizationController, didCompleteWithError error: Error) {
        continuation?.resume(throwing:error); continuation = nil
    }
}
#endif
