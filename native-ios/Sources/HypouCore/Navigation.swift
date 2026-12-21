import Foundation

/// Same four top-level destinations as src/components/BottomNav.tsx.
public enum HypouTab: String, CaseIterable, Hashable, Sendable {
    case explore, trades, chat, profile
    public var title: String {
        switch self { case .explore: return "Explorar"; case .trades: return "Trocas"
        case .chat: return "Chat"; case .profile: return "Perfil" }
    }
    public var symbol: String {
        switch self { case .explore: return "safari"; case .trades: return "arrow.left.arrow.right"
        case .chat: return "bubble.left.and.bubble.right"; case .profile: return "person.crop.circle" }
    }
}

public enum HypouRoute: Equatable, Sendable {
    case explore, item(String), trades, trade(String), chat, conversation(String)
    case profile, advertiser(String), settings, createItem, editItem(String)
    public var tab: HypouTab {
        switch self { case .explore, .item, .advertiser: return .explore
        case .trades, .trade: return .trades
        case .chat, .conversation: return .chat
        case .profile, .settings, .createItem, .editItem: return .profile }
    }
    public var requiresSession: Bool {
        switch self { case .explore, .item: return false; default: return true }
    }
    /// Only product destinations, not arbitrary URLs or authentication callbacks.
    /// Inject configured universal-link hosts; no internet hosts trusted by default.
    public static func parse(_ url: URL, allowedWebHosts: Set<String> = []) -> Self? {
        guard let c = URLComponents(url: url, resolvingAgainstBaseURL: false),
              c.user == nil, c.password == nil, c.port == nil,
              let scheme = c.scheme?.lowercased(), let host = c.host?.lowercased() else { return nil }
        let raw: String
        switch scheme {
        case "https" where allowedWebHosts.contains(host): raw = c.percentEncodedPath
        case "hypou": raw = "/" + host + c.percentEncodedPath
        default: return nil
        }
        guard raw.hasPrefix("/"), !raw.contains("//") else { return nil }
        let parts = raw.split(separator: "/").map(String.init)
        if parts.count == 1 {
            switch parts[0] {
            case "explorar", "shorts", "busca": return .explore
            case "partidas": return .trades
            case "chat": return .chat
            case "meu-perfil": return .profile
            case "configuracoes": return .settings
            case "novo-item": return .createItem
            default: return nil
            }
        }
        guard parts.count == 2, let id = parts[1].removingPercentEncoding,
              !id.isEmpty, id.utf8.count <= 128,
              id.utf8.allSatisfy({ (65...90).contains($0) || (97...122).contains($0) || (48...57).contains($0) || $0 == 45 || $0 == 95 }) else { return nil }
        switch parts[0] { case "item": return .item(id); case "match": return .trade(id)
        case "chat": return .conversation(id); case "usuario": return .advertiser(id)
        case "editar-item": return .editItem(id); default: return nil }
    }
}

/// Pending private navigation resumes after sign-in, never after switching between two signed-in accounts.
public struct HypouNavigation: Equatable, Sendable {
    public private(set) var route: HypouRoute = .explore
    public private(set) var pending: HypouRoute?
    public private(set) var userID: String?
    public init() {}
    public mutating func open(_ target: HypouRoute) {
        if target.requiresSession && userID == nil { pending = target; route = .profile }
        else { pending = nil; route = target }
    }
    public mutating func setUser(_ id: String?) {
        guard id != userID else { return }
        let previous = userID
        userID = id
        if previous == nil, id != nil, let destination = pending { route = destination }
        else { route = .explore }
        pending = nil
    }
}
