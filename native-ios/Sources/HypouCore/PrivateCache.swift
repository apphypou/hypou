import Foundation

/// Feature caches use the lease captured at request start. Stale responses cannot
/// repopulate a new session, even when the same account signs in again.
public actor PrivateCache<Value: Sendable> {
    public struct Lease: Equatable, Sendable {
        fileprivate let generation: UUID
    }
    private var account: String?
    private var lease = Lease(generation: UUID())
    private var values: [String: Value] = [:]
    private var insertionOrder: [String] = []
    private let limit: Int
    public init(limit: Int = 128) { self.limit = max(1, limit) }
    @discardableResult public func setAccount(_ id: String?) -> Lease? {
        if account != id {
            values.removeAll(); insertionOrder.removeAll()
            lease = Lease(generation: UUID()); account = id
        }
        return account == nil ? nil : lease
    }
    public func get(_ key: String, in scope: Lease) -> Value? {
        scope == lease && account != nil ? values[key] : nil
    }
    public func put(_ value: Value, for key: String, in scope: Lease) {
        guard scope == lease, account != nil else { return }
        if values[key] == nil {
            if insertionOrder.count >= limit { values.removeValue(forKey: insertionOrder.removeFirst()) }
            insertionOrder.append(key)
        }
        values[key] = value
    }
}
