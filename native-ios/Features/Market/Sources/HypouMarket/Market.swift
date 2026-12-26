import Foundation

public struct MarketError: LocalizedError, Equatable {
    public let errorDescription: String?
    public init(_ reason: String) { errorDescription = reason }
}
public enum ListingCondition: String, Codable, CaseIterable { case new, likeNew = "like_new", used, worn
    public var label: String { switch self { case .new: return "Novo"; case .likeNew: return "Seminovo"; case .used: return "Usado"; case .worn: return "Bem usado" } }
}
public struct ListingPhoto: Identifiable, Equatable {
    public let id: UUID
    public let jpeg: Data?
    public let remoteURL: String?
    public init(id: UUID = UUID(), jpeg: Data) { self.id = id; self.jpeg = jpeg; self.remoteURL = nil }
    public init(id: UUID, remoteURL: String) { self.id = id; self.jpeg = nil; self.remoteURL = remoteURL }
}
public struct ListingDraft: Identifiable, Equatable {
    public static let categories = ["Celulares","Carros & Motos","Moda","Itens de Casa","Imóveis","Videogames","Eletrônicos","Esportes","Livros","Instrumentos","Ferramentas","Outros"]
    public var id = UUID(), name = "", description = "", category = "", condition = ListingCondition.used
    public var priceCents = 0, stock = 1, location = "", marginUp = 15, marginDown = 10
    public var photos: [ListingPhoto] = [], consent = false, isEdit = false
    public var displayedOwnerStatus:String?, displayedAvailable:Int?, displayedReserved:Int?
    public var minimumEditableStock:Int {min(9999,max(1,displayedReserved ?? 0))}
    public var isRestockingEmptyListing:Bool {isEdit && displayedOwnerStatus=="inactive" && displayedAvailable==0 && displayedReserved==0}
    /// Matches EditarItem.tsx:146; a suggested restock is a draft only, never a remote mutation.
    public func preparedForEditor()->ListingDraft{var copy=self;if copy.isEdit && copy.stock==0{copy.stock=1};return copy}
    public var editContext: String?
    public init() {}
    public func validate(requireConsent: Bool = true) throws {
        let title = name.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !title.isEmpty, title.utf16.count <= 120 else { throw MarketError("Informe um nome de até 120 caracteres.") }
        guard Self.categories.contains(category) else { throw MarketError("Selecione uma categoria.") }
        guard !location.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty,
              !description.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty,
              description.utf16.count <= 5000 else { throw MarketError("Informe a localização e uma descrição de até 5000 caracteres.") }
        guard (100...2_147_483_647).contains(priceCents), (minimumEditableStock...9999).contains(stock) else { throw MarketError("Valor ou quantidade fora dos limites.") }
        guard (0...50).contains(marginUp), (0...50).contains(marginDown) else { throw MarketError("Margem inválida.") }
        guard (1...10).contains(photos.count), Set(photos.map(\.id)).count == photos.count else { throw MarketError("Adicione de 1 a 10 fotos distintas.") }
        guard photos.allSatisfy({ p in p.jpeg.map { !$0.isEmpty && $0.count <= 10*1024*1024 } ?? (p.remoteURL?.isEmpty == false) }) else { throw MarketError("Foto inválida ou maior que 10 MB.") }
        guard !requireConsent || consent else { throw MarketError("Autorize o envio dos dados do anúncio para análise por IA.") }
    }
}
/// Presentation gating mirrors SelectItemDialog.tsx: hidden cash must contribute zero.
public enum MarketOfferDraftProjection {
    public static func includesCash(enabled:Bool,required:Bool)->Bool { enabled || required }
    /// Avoid silently reducing the quantity after a reload; require deliberate reselection.
    public static func selectionIsCurrent(_ selected:[String:Int],available:[String:Int])->Bool {
        selected.count<=3 && selected.allSatisfy{ id,quantity in
            guard let stock=available[id] else{return false}
            return quantity>0 && quantity<=stock
        }
    }
    /// Never surface a signed preview for a photo that is absent or locally replaced.
    public static func matchingPreviews(_ previews:[UUID:URL],photos:[ListingPhoto])->[UUID:URL] {
        let published=Set(photos.filter{$0.jpeg==nil}.map(\.id))
        return previews.filter{published.contains($0.key) && $0.value.scheme=="https"}
    }
}
public struct OfferLine: Equatable, Hashable { public let id: UUID; public let quantity: Int
    public init(_ id: UUID, _ quantity: Int = 1) { self.id = id; self.quantity = quantity }
}
public struct MarketOffer: Equatable {
    public let requestID: UUID, target: UUID, lines: [OfferLine], cash: Int
    public init(requestID: UUID = UUID(), target: UUID, lines: [OfferLine], cash: Int = 0) throws {
        guard (0...2_147_483_647).contains(cash), !lines.isEmpty || cash > 0, lines.count <= 3,
              Set(lines.map(\.id)).count == lines.count,
              lines.allSatisfy({ (1...9999).contains($0.quantity) && $0.id != target }) else { throw MarketError("Selecione até três itens diferentes com quantidade válida ou informe um valor em dinheiro.") }
        self.requestID = requestID; self.target = target; self.lines = lines; self.cash = cash
    }
}
public enum TradeAction: String, CaseIterable, Identifiable {
    case accept = "accept_match", reject = "reject_match", cancel = "cancel_match", confirm = "confirm_trade_delivery"
    public var id: Self { self }
    public var label: String { switch self { case .accept: return "Aceitar proposta"; case .reject: return "Recusar proposta"; case .cancel: return "Cancelar negociação"; case .confirm: return "Confirmar entrega" } }
}
/// A read captured before a newer refresh or owner retirement must not repopulate a proposal list.
internal enum MarketProposalReadGate {
    static func accepts(captured:UUID,current:UUID,leaseActive:Bool,cancelled:Bool)->Bool {
        captured==current && leaseActive && !cancelled
    }
}
public struct Trade: Identifiable, Equatable {
    public let id: UUID; public var title: String, status: String, sideA: Bool, confirmedA: Bool, confirmedB: Bool
    public var otherDisplayName:String?
    public init(id: UUID = UUID(), title: String, status: String, sideA: Bool, confirmedA: Bool = false, confirmedB: Bool = false, otherDisplayName:String?=nil) {
        self.id=id; self.title=title; self.status=status; self.sideA=sideA; self.confirmedA=confirmedA; self.confirmedB=confirmedB;self.otherDisplayName=otherDisplayName
    }
    public var confirmed: Bool { sideA ? confirmedA : confirmedB }
    public var actions: [TradeAction] {
        switch status { case "proposal": return sideA ? [.cancel] : [.accept,.reject]
        case "accepted": return confirmed ? [.cancel] : [.confirm,.cancel]; default: return [] }
    }
    public var statusLabel: String {
        switch status { case "accepted": return confirmed ? "Aguardando a outra pessoa" : ((sideA ? confirmedB : confirmedA) ? "Falta sua confirmação" : "Aguardando entrega")
        case "proposal": return sideA ? "Proposta enviada" : "Proposta recebida"
        case "cancelled": return "Cancelada"; case "rejected": return "Recusada"; case "completed": return "Concluída"; default: return status }
    }
}
public struct PriceReview: Equatable { public let warning: String?; public init(warning: String? = nil) { self.warning = warning } }
public enum ListingResult: Equatable { case approved, queued, saved, rejected(String) }
public protocol MarketOwnedListingService {
    var supportsOwnedListingRemoval:Bool {get}
    func removeOwnedListing(_ id:UUID,userConfirmed:Bool) async throws
    func isOwnedListingRemoved(_ id:UUID) async throws->Bool
}
public protocol MarketVideoPreviewProviding {
    var supportsOwnedVideoPreview:Bool {get}
    func videoPreview(for item:UUID) async throws -> URL?
}
public protocol MarketPhotoPreviewProviding {
    func previews(for item:UUID) async throws -> [UUID:URL]
}
public struct TradeWish: Identifiable, Equatable {
    public var id = UUID(), name = "", details = ""
    public var version: String?
    public init() {}
    public func validate() throws {
        guard (2...120).contains(name.trimmingCharacters(in:.whitespacesAndNewlines).utf16.count), details.utf16.count <= 500 else { throw MarketError("Informe um nome de 2 a 120 caracteres e detalhes de até 500 caracteres.") }
    }
}
public protocol MarketplaceService {
    func wishes() async throws -> [TradeWish]
    func saveWish(_ wish: TradeWish) async throws
    func listings() async throws -> [ListingDraft]
    func trades() async throws -> [Trade]
    func review(_ draft: ListingDraft) async throws -> PriceReview
    func save(_ draft: ListingDraft) async throws -> ListingResult
    func offer(_ offer: MarketOffer) async throws -> UUID
    func act(_ action: TradeAction, on trade: Trade) async throws
}
/// In-memory smoke environment. Never sends data over the network.
public actor FixtureMarket: MarketplaceService,MarketOwnedListingService {
    public nonisolated var supportsOwnedListingRemoval:Bool{true}
    private var removed=Set<UUID>()
    public func removeOwnedListing(_ id:UUID,userConfirmed:Bool) throws {guard userConfirmed else{throw MarketError("Confirme a remoção.")};if removed.contains(id){return};guard inventory.contains(where:{$0.id==id})else{throw MarketError("Anúncio não encontrado.")};inventory.removeAll{$0.id==id};removed.insert(id)}
    public func isOwnedListingRemoved(_ id:UUID)throws->Bool{if removed.contains(id){return true};guard inventory.contains(where:{$0.id==id})else{throw MarketError("Anúncio não encontrado.")};return false}
    private var inventory: [ListingDraft] = []
    private var matches = [Trade(title: "Bicicleta urbana", status: "proposal", sideA: false)]
    private var desires: [TradeWish] = []
    public func wishes() -> [TradeWish] { desires }
    public func saveWish(_ wish: TradeWish) throws {
        try wish.validate()
        if let previous = desires.first(where: {$0.id == wish.id}), previous.version != wish.version { throw MarketError("Desejo modificado. Recarregue.") }
        var saved = wish; saved.version = UUID().uuidString
        desires.removeAll { $0.id == wish.id }; desires.append(saved)
    }
    private var receipts: [UUID: UUID] = [:]
    public init() {}
    public func listings() -> [ListingDraft] { inventory }
    public func trades() -> [Trade] { matches }
    public func review(_ draft: ListingDraft) throws -> PriceReview { try draft.validate(); return .init() }
    public func save(_ draft: ListingDraft) throws -> ListingResult {
        try draft.validate(); var saved = draft; saved.isEdit = true; saved.consent = false; saved.displayedOwnerStatus="pending_moderation";saved.displayedAvailable=draft.stock;saved.displayedReserved=0
        inventory.removeAll { $0.id == saved.id }; inventory.append(saved); return .queued
    }
    public func offer(_ offer: MarketOffer) -> UUID {
        if let receipt = receipts[offer.requestID] { return receipt }
        let trade = Trade(title: "Oferta de demonstração", status: "proposal", sideA: true)
        matches.insert(trade, at: 0); receipts[offer.requestID] = trade.id; return trade.id
    }
    public func act(_ action: TradeAction, on trade: Trade) throws {
        guard let i = matches.firstIndex(where: { $0.id == trade.id }), matches[i].actions.contains(action) else { throw MarketError("Esta ação não está disponível.") }
        switch action { case .accept: matches[i].status = "accepted"; case .cancel: matches[i].status = "cancelled"; case .reject: matches[i].status = "rejected"
        case .confirm:
            if matches[i].sideA { matches[i].confirmedA = true } else { matches[i].confirmedB = true }
            if matches[i].confirmedA && matches[i].confirmedB { matches[i].status = "completed" }
        }
    }
}
