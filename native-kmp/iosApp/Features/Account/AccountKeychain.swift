// Shared by the real Keychain adapter and its offline input-contract tests; no secret values needed.
internal enum AccountKeychainName {
    static func valid(_ value:String) -> Bool {
        let bytes=value.utf8
        return (1...64).contains(bytes.count) && bytes.allSatisfy { c in
            (65...90).contains(c) || (97...122).contains(c) || (48...57).contains(c) || c == 45 || c == 95
        }
    }
}

#if canImport(Security)
import Foundation
import Security

/// Project-scoped Keychain entry. No sync, backup migration, UserDefaults or logging.
public final class NativeAccountVault: NSObject {
    private let service: String
    public init(namespace: String, pushJournal:Bool=false) throws {
        guard AccountKeychainName.valid(namespace) else { throw VaultFailure.invalidConfiguration }
        service = (pushJournal ? "app.hypou.native.push." : "app.hypou.native.") + namespace
    }
    private enum VaultFailure: Error { case invalidConfiguration, unavailable }
    private var query: [String:Any] { [kSecClass as String:kSecClassGenericPassword,kSecAttrService as String:service,kSecAttrAccount as String:"session",kSecAttrSynchronizable as String:false] }
    public func load() throws -> String? {
        var q=query;q[kSecReturnData as String]=true;q[kSecMatchLimit as String]=kSecMatchLimitOne
        var result:CFTypeRef?
        let status=SecItemCopyMatching(q as CFDictionary,&result)
        if status==errSecItemNotFound{return nil}
        guard status==errSecSuccess,let data=result as? Data,let value=String(data:data,encoding:.utf8) else {throw VaultFailure.unavailable}
        return value
    }
    public func store(session: String?) throws {
        guard let session else {
            let status=SecItemDelete(query as CFDictionary)
            guard status==errSecSuccess || status==errSecItemNotFound else {throw VaultFailure.unavailable};return
        }
        let attrs:[String:Any]=[kSecValueData as String:Data(session.utf8),kSecAttrAccessible as String:kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly]
        let status=SecItemUpdate(query as CFDictionary,attrs as CFDictionary)
        if status==errSecSuccess{return}
        guard status==errSecItemNotFound,SecItemAdd(query.merging(attrs){_,v in v} as CFDictionary,nil)==errSecSuccess else {throw VaultFailure.unavailable}
    }
}
#if canImport(HypouShared)
import HypouShared
extension NativeAccountVault: AccountVaultCallbacks {
    public func readSession()->AccountVaultReadResult {
        do {return AccountVaultReadResult(available:true,session:try load())}
        catch {return AccountVaultReadResult(available:false,session:nil)}
    }
    public func writeSession(session:String?)->Bool {
        do {try store(session:session);return true}catch{return false}
    }
}
#endif
#endif

#if canImport(HypouShared) && canImport(Security)
import CryptoKit
/// For AccountEmailLinks use a dedicated NativeAccountVault(namespace: "<project>-pkce").
public final class NativeAccountPKCE: NSObject, AccountPKCEFactory {
    public func make() throws -> AccountPKCE {
        var bytes=[UInt8](repeating:0,count:32)
        let result=bytes.withUnsafeMutableBytes{ SecRandomCopyBytes(kSecRandomDefault,$0.count,$0.baseAddress!) }
        guard result==errSecSuccess else { throw NSError(domain:"HypouAccount",code:1) }
        func urlSafe(_ data:Data)->String {data.base64EncodedString().replacingOccurrences(of:"+",with:"-").replacingOccurrences(of:"/",with:"_").replacingOccurrences(of:"=",with:"")}
        let verifier=urlSafe(Data(bytes));let challenge=urlSafe(Data(SHA256.hash(data:Data(verifier.utf8))))
        return AccountPKCE(verifier:verifier,challenge:challenge)
    }
}
public final class NativeAccountPreferences:NSObject,AccountPreferencesCallbacks {
    private let defaults:UserDefaults
    public init(defaults:UserDefaults){self.defaults=defaults}
    public func reminderDisabled()throws->Bool{defaults.bool(forKey:"hypou:disable-pending-resume")}
    public func setReminderDisabled(disabled:Bool)throws {defaults.set(disabled,forKey:"hypou:disable-pending-resume")}
    public func clearPendingProposal()throws {defaults.removeObject(forKey:"hypou:pending-like-item")}
    public func readReminderDisabled()->AccountPreferencesReadResult {
        do {return AccountPreferencesReadResult(available:true,disabled:try reminderDisabled())}
        catch {return AccountPreferencesReadResult(available:false,disabled:false)}
    }
    public func writeReminderDisabled(disabled:Bool)->Bool {
        do {try setReminderDisabled(disabled:disabled);return true}catch{return false}
    }
    public func removePendingProposal()->Bool {
        do {try clearPendingProposal();return true}catch{return false}
    }
}
#endif
