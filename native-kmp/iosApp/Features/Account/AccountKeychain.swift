#if canImport(HypouShared) && canImport(Security)
import Foundation
import Security
import HypouShared

/// Project-scoped Keychain entry. No sync, backup migration, UserDefaults or logging.
public final class NativeAccountVault: NSObject, AccountVault {
    private let service: String
    public init(namespace: String) throws {
        guard namespace.range(of: #"^[A-Za-z0-9_-]{1,64}$"#,options:.regularExpression) != nil else { throw VaultFailure.invalidConfiguration }
        service = "app.hypou.native." + namespace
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
#endif
