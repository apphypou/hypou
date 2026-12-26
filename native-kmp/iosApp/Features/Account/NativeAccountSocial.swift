#if os(iOS)
import Foundation
import UIKit
import SwiftUI
import AuthenticationServices
import CryptoKit
import Security
#if HYPOU_GOOGLE_SDK_LINKED && !canImport(GoogleSignIn)
#error("The opt-in Google staging target must link GoogleSignIn.")
#endif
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
    fileprivate weak var window:UIWindow?
    private var activeWindow:UIWindow?
    private var pendingGoogle=false
    private static weak var googleOwner:NativeAccountSocial?
    private let googleScheme:String?
    private let googleEnabled:Bool
    private let appleEnabled:Bool
    private var authorizing=false
    private var apple:ASAuthorizationController?
    private var continuation:CheckedContinuation<AccountSocialReceipt,Error>?
    private var nonce:String?
    private init(apple:Bool,googleScheme:String?) {
        self.appleEnabled=apple;self.googleEnabled=googleScheme != nil;self.googleScheme=googleScheme
    }
    static func staging(bundle:Bundle = .main)->NativeAccountSocial? {
        guard bundle.object(forInfoDictionaryKey:"HypouStagingEnabled") as? String == "YES" else{return nil}
        #if DEBUG && HYPOU_STAGING_APPLE_LOGIN
        let apple=true
        #else
        let apple=false
        #endif
        #if DEBUG && HYPOU_STAGING_GOOGLE_LOGIN && canImport(GoogleSignIn)
        let scheme=AccountSocialConfiguration.googleScheme(bundle.infoDictionary ?? [:])
        #else
        let scheme:String?=nil
        #endif
        return apple || scheme != nil ? NativeAccountSocial(apple:apple,googleScheme:scheme) : nil
    }
    func handleGoogle(_ url:URL)->Bool {
        #if canImport(GoogleSignIn)
        guard Self.googleOwner === self,pendingGoogle,let scheme=googleScheme,url.scheme==scheme else{return false}
        // The Google SDK validates its own pending OAuth response; never interpret URL tokens here.
        return GIDSignIn.sharedInstance.handle(url)
        #else
        return false
        #endif
    }
    public var providers:[String] {
        #if canImport(GoogleSignIn)
        return (appleEnabled ? ["apple"] : []) + (googleEnabled ? ["google"] : [])
        #else
        return appleEnabled ? ["apple"] : []
        #endif
    }
    public func presentationAnchor(for controller:ASAuthorizationController)->ASPresentationAnchor {activeWindow ?? ASPresentationAnchor()}
    public func authorize(_ provider:String) async throws -> AccountSocialReceipt {
        guard !authorizing else { throw AccountFailure.busy }
        guard providers.contains(provider) else { throw AccountFailure.unavailable }
        guard let window,window.isKeyWindow,window.windowScene?.activationState == .foregroundActive,
              let presenter=window.rootViewController,presenter.viewIfLoaded?.window === window,
              presenter.presentedViewController == nil else {throw AccountFailure.unavailable}
        authorizing=true;activeWindow=window
        defer { authorizing=false;activeWindow=nil;pendingGoogle=false }
        if provider=="apple" {return try await appleCredential()}
        #if canImport(GoogleSignIn)
        if provider=="google" && googleEnabled {
            let raw=try random()
            let digest=SHA256.hash(data:Data(raw.utf8)).map { String(format:"%02x",$0) }.joined()
            guard Self.googleOwner == nil else{throw AccountFailure.busy}
            Self.googleOwner=self;pendingGoogle=true
            defer {if Self.googleOwner === self {Self.googleOwner=nil}}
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
        guard controller === apple, let c = continuation else { return }; continuation = nil
        guard let item = authorization.credential as? ASAuthorizationAppleIDCredential, let data = item.identityToken,
              let id = String(data:data,encoding:.utf8), let n = nonce else { c.resume(throwing:AccountFailure.invalidCredentials); return }
        c.resume(returning:.init(idToken:id,nonce:n,authorizationCode:item.authorizationCode.flatMap { String(data:$0,encoding:.utf8) }))
    }
    public func authorizationController(controller: ASAuthorizationController, didCompleteWithError error: Error) {
        guard controller === apple, let c=continuation else{return};continuation=nil;c.resume(throwing:error)
    }
}

/// This view supplies only its own scene's window; it never searches all connected scenes.
@MainActor struct AccountSocialWindowReader:UIViewRepresentable {
    let social:NativeAccountSocial
    final class Anchor:UIView {
        weak var social:NativeAccountSocial?
        override func didMoveToWindow(){super.didMoveToWindow();social?.window=window}
    }
    func makeUIView(context:Context)->Anchor {let v=Anchor();v.isUserInteractionEnabled=false;v.social=social;return v}
    func updateUIView(_ v:Anchor,context:Context){v.social=social;social.window=v.window}
}
#endif

import Foundation
enum AccountSocialConfiguration {
    static func googleScheme(_ info:[String:Any])->String? {
        let suffix=".apps.googleusercontent.com"
        func valid(_ id:String)->Bool {
            guard id.hasSuffix(suffix) else{return false}
            let p=id.dropLast(suffix.count)
            return !p.isEmpty && p.utf8.allSatisfy {(48...57).contains($0) || (65...90).contains($0) || (97...122).contains($0) || $0 == 45}
        }
        guard let ios=info["GIDClientID"] as? String,valid(ios),
              let server=info["GIDServerClientID"] as? String,valid(server),ios != server,
              let types=info["CFBundleURLTypes"] as? [[String:Any]] else{return nil}
        let reverse=ios.split(separator:".").reversed().joined(separator:".")
        return types.contains {($0["CFBundleURLSchemes"] as? [String])?.contains(reverse)==true} ? reverse : nil
    }
}
