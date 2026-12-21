#if canImport(Security)
import Foundation
import Security

/// Bind this namespace to the app + Supabase project. Never synchronize tokens to iCloud.
public struct AccountKeychain: AccountVault {
    private let service: String
    public init(namespace: String) throws {
        guard !namespace.isEmpty else { throw AccountFailure.configuration }
        service = namespace + ".session.v1"
    }
    private var query: [String:Any] {
        [kSecClass as String:kSecClassGenericPassword,kSecAttrService as String:service,kSecAttrAccount as String:"current",kSecAttrSynchronizable as String:false]
    }
    public func load() throws -> AccountSession? {
        var q = query; q[kSecReturnData as String] = true; q[kSecMatchLimit as String] = kSecMatchLimitOne
        var item: CFTypeRef?; let status = SecItemCopyMatching(q as CFDictionary,&item)
        if status == errSecItemNotFound { return nil }
        guard status == errSecSuccess, let data = item as? Data else { throw AccountFailure.unavailable }
        return try JSONDecoder().decode(AccountSession.self, from:data)
    }
    public func store(_ session: AccountSession?) throws {
        guard let session else {
            let status = SecItemDelete(query as CFDictionary)
            guard status == errSecSuccess || status == errSecItemNotFound else { throw AccountFailure.unavailable }; return
        }
        let attributes: [String:Any] = [kSecValueData as String:try JSONEncoder().encode(session),
                                        kSecAttrAccessible as String:kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly]
        let status = SecItemUpdate(query as CFDictionary,attributes as CFDictionary)
        if status == errSecSuccess { return }
        guard status == errSecItemNotFound, SecItemAdd(query.merging(attributes) { _,v in v } as CFDictionary,nil) == errSecSuccess else { throw AccountFailure.unavailable }
    }
}
#endif
