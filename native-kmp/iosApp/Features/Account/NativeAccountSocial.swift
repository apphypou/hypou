#if os(iOS)
import Foundation
import UIKit
import AuthenticationServices
import CryptoKit
import Security
#if canImport(GoogleSignIn)
import GoogleSignIn
#endif

public struct AccountSocialReceipt {
    public let idToken: String
    public var nonce: String? = nil, accessToken: String? = nil, authorizationCode:String? = nil
}
private enum AccountFailure: Error { case unavailable, busy, invalidCredentials }
@MainActor
public final class NativeAccountSocial: NSObject, ASAuthorizationControllerPresentationContextProviding, ASAuthorizationControllerDelegate {
    private let window:UIWindow
    private let presenter:UIViewController
    private let googleEnabled:Bool
    private let appleEnabled:Bool
    private var authorizing=false
    private var apple:ASAuthorizationController?
    private var continuation:CheckedContinuation<AccountSocialReceipt,Error>?
    private var nonce:String?
    /// Enable Google only when the product links GoogleSignIn-iOS and has configured its public client IDs and URL scheme.
    public init(window:UIWindow,presenter:UIViewController,googleEnabled:Bool=false,appleEnabled:Bool=false){self.window=window;self.presenter=presenter;self.googleEnabled=googleEnabled;self.appleEnabled=appleEnabled}
    public var providers:[String] {
        #if canImport(GoogleSignIn)
        return (appleEnabled ? ["apple"] : []) + (googleEnabled ? ["google"] : [])
        #else
        return appleEnabled ? ["apple"] : []
        #endif
    }
    public func presentationAnchor(for controller:ASAuthorizationController)->ASPresentationAnchor {window}
    public func authorize(_ provider:String) async throws -> AccountSocialReceipt {
        guard !authorizing else { throw AccountFailure.busy }
        guard providers.contains(provider) else { throw AccountFailure.unavailable }
        authorizing=true
        defer { authorizing=false }
        if provider=="apple" {return try await appleCredential()}
        #if canImport(GoogleSignIn)
        if provider=="google" && googleEnabled {
            let raw=try random()
            let digest=SHA256.hash(data:Data(raw.utf8)).map { String(format:"%02x",$0) }.joined()
            let result=try await GIDSignIn.sharedInstance.signIn(withPresenting:presenter,hint:nil,additionalScopes:nil,nonce:digest)
            guard let token=result.user.idToken?.tokenString else {throw AccountFailure.invalidCredentials}
            return AccountSocialReceipt(idToken:token,nonce:raw,accessToken:result.user.accessToken.tokenString)
        }
        #endif
        throw AccountFailure.unavailable
    }
    private func random() throws -> String {
        var bytes = [UInt8](repeating:0,count:32)
        let status = bytes.withUnsafeMutableBytes { SecRandomCopyBytes(kSecRandomDefault,$0.count,$0.baseAddress!) }
        guard status == errSecSuccess else { throw AccountFailure.unavailable }
        return Data(bytes).base64EncodedString().replacingOccurrences(of:"+",with:"-").replacingOccurrences(of:"/",with:"_").replacingOccurrences(of:"=",with:"")
    }
    private func appleCredential() async throws -> AccountSocialReceipt {
        guard apple == nil else { throw AccountFailure.busy }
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
