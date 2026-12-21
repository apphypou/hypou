import Foundation

public struct ExploreListing: Identifiable, Equatable, Sendable {
    public let id: UUID
    public let sellerID: UUID
    public let name: String
    public let description: String
    public let category: String
    public let condition: String?
    public let location: String
    /// The backend stores integer centavos. Never round through floating point.
    public let cents: Int
    public let images: [URL]
    public init(id: UUID, sellerID: UUID, name: String, description: String = "", category: String,
                condition: String? = nil, location: String = "", cents: Int, images: [URL] = []) {
        self.id = id; self.sellerID = sellerID; self.name = name; self.description = description
        self.category = category; self.condition = condition; self.location = location; self.cents = cents
        self.images = images
    }
}

public struct ExploreSeller: Identifiable, Equatable, Sendable {
    public let id: UUID
    public let name: String
    public let location: String
    public let biography: String
    public init(id: UUID, name: String, location: String = "", biography: String = "") {
        self.id = id; self.name = name; self.location = location; self.biography = biography
    }
}

public enum ExploreOrder: String, CaseIterable, Codable, Sendable {
    case recent = "Recentes", low = "Menor valor", high = "Maior valor"
}

public struct ExploreQuery: Equatable, Codable, Sendable {
    public var term = ""
    public var categories = Set<String>()
    public var minimum = 0
    public var maximum: Int? = nil
    public var condition: String? = nil
    public var order = ExploreOrder.recent
    public init() {}
    public static let categoryOptions = ["Celulares", "Carros & Motos", "Moda", "Itens de Casa", "Imóveis",
                                         "Videogames", "Eletrônicos", "Esportes", "Livros", "Instrumentos", "Ferramentas", "Outros"]
    public static let conditions = ["new": "Novo", "like_new": "Seminovo", "used": "Usado", "worn": "Bem usado"]
    public static func parseCents(_ raw: String) -> Int? {
        var s = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        if s.hasPrefix("R$") { s = String(s.dropFirst(2)).trimmingCharacters(in: .whitespaces) }
        if s.range(of: #"^[0-9]+\.[0-9]{1,2}$"#, options: .regularExpression) != nil {
            s = s.replacingOccurrences(of: ".", with: ",")
        }
        guard s.range(of: #"^(?:[0-9]+|[0-9]{1,3}(?:\.[0-9]{3})+)(?:,[0-9]{1,2})?$"#,
                      options: .regularExpression) != nil else { return nil }
        let pieces = s.replacingOccurrences(of: ".", with: "").components(separatedBy: ",")
        let fraction = pieces.count == 2 ? pieces[1].padding(toLength: 2, withPad: "0", startingAt: 0) : "00"
        guard let value = Int(pieces[0] + fraction), value <= 9_007_199_254_740_991 else { return nil }
        return value
    }
    public func matches(_ item: ExploreListing) -> Bool {
        guard categories.isEmpty || categories.contains(item.category), item.cents >= minimum,
              maximum.map({ item.cents <= $0 }) ?? true,
              condition.map({ item.condition == $0 }) ?? true else { return false }
        let needle = term.trimmingCharacters(in: .whitespacesAndNewlines)
        return needle.isEmpty || [item.name, item.category, item.description, item.location].contains {
            $0.range(of: needle, options: [.caseInsensitive, .diacriticInsensitive]) != nil
        }
    }
}
public struct ExploreCursor: Equatable, Sendable {
    public var offset: Int
    public var seen: [UUID]
    public init(offset: Int = 0, seen: [UUID] = []) { self.offset = offset; self.seen = seen }
}
public struct ExplorePage: Equatable, Sendable {
    public let items: [ExploreListing]
    public let next: ExploreCursor?
    public init(items: [ExploreListing], next: ExploreCursor?) { self.items = items; self.next = next }
}
/// Return nil only for confirmed absence. Throw on timeout, offline or authorization failures.
public protocol ExploreServing: Sendable {
    func page(_ query: ExploreQuery, after: ExploreCursor?) async throws -> ExplorePage
    func listing(id: UUID) async throws -> ExploreListing?
    func seller(id: UUID) async throws -> ExploreSeller?
}

/// Session-local state. A navigation drill-down must not rebuild or replace the feed.
/// A new account gets a new instance; no listing data is persisted on disk.
public struct ExploreFeed: Sendable {
    public private(set) var items: [ExploreListing] = []
    public private(set) var dismissed: Set<UUID> = []
    public private(set) var next: ExploreCursor?
    public private(set) var loaded = false
    public private(set) var location: UUID?
    public init() {}
    public mutating func apply(_ page: ExplorePage, replacing: Bool) {
        var merged = replacing ? [] : items
        var seen = Set(merged.map(\.id))
        for item in page.items where !dismissed.contains(item.id) && seen.insert(item.id).inserted { merged.append(item) }
        items = merged
        next = page.next == next && !replacing ? nil : page.next
        loaded = true
    }
    public mutating func focus(_ id: UUID) { location = id }
    public mutating func dismiss(_ id: UUID) {
        dismissed.insert(id); items.removeAll { $0.id == id }
        if location == id { location = nil }
    }
    public mutating func newQuery() { items = []; loaded = false; next = nil; location = nil }
}

public struct ExploreFixtureService: ExploreServing {
    private let items: [ExploreListing]
    private let profiles: [ExploreSeller]
    private let size: Int
    public init(items: [ExploreListing], sellers: [ExploreSeller], pageSize: Int = 2) {
        self.items = items; self.profiles = sellers; size = min(100, max(1, pageSize))
    }
    public static let smoke: Self = {
        let owner = UUID(uuidString: "10000000-0000-4000-8000-000000000000")!
        let rows = [("Bicicleta de passeio", "Esportes", 78000), ("Guitarra azul", "Instrumentos", 125000),
                    ("Coleção de livros", "Livros", 9000)]
        let listings = rows.enumerated().map { index, row in
            ExploreListing(id: UUID(uuidString: "20000000-0000-4000-8000-00000000000" + String(index))!,
                           sellerID: owner, name: row.0, description: "Item demonstrativo para testes.", category: row.1,
                           condition: "used", location: "Minas Gerais", cents: row.2)
        }
        return Self(items: listings, sellers: [ExploreSeller(id: owner, name: "Perfil de demonstração", location: "Minas Gerais")])
    }()
    public func page(_ query: ExploreQuery, after cursor: ExploreCursor?) async throws -> ExplorePage {
        var rows = items.filter(query.matches)
        if query.order != .recent { rows.sort { query.order == .low ? $0.cents < $1.cents : $0.cents > $1.cents } }
        let start = min(max(0, cursor?.offset ?? 0), rows.count), end = min(start + size, rows.count)
        return ExplorePage(items: Array(rows[start..<end]), next: end < rows.count ? .init(offset: end) : nil)
    }
    public func listing(id: UUID) async throws -> ExploreListing? { items.first { $0.id == id } }
    public func seller(id: UUID) async throws -> ExploreSeller? { profiles.first { $0.id == id } }
}
