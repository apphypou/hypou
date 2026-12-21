import SwiftUI
import HypouShared

/// Host-owned profile entry. A missing authenticated capability is not replaced by demo data.
public struct MarketWishesScreen:View {
    let repository:any MarketRepository
    public init(repository:any MarketRepository){self.repository=repository}
    public var body:some View {Group{
        if let api=repository as? any MarketWishManagement {MarketWishesContent(service:ManagedWishAdapter(api:api))}
        else{Text("Meus desejos indisponíveis nesta sessão.")}
    }.id(ObjectIdentifier(repository as AnyObject))}
}
private struct ManagedWishAdapter:MarketWishesUIService {
    let api:any MarketWishManagement
    func page(_ before:MarketWishMarker?)async throws->MarketWishDisplayPage{
        let page=try await api.wishPage(before:before.map{MarketCursor(timestamp:$0.time,id:$0.id)})
        return MarketWishDisplayPage(rows:page.rows.map{MarketWishDisplay(id:$0.id,name:$0.name,details:$0.details,active:$0.active,version:$0.version)},next:page.next.map{MarketWishMarker(time:$0.timestamp,id:$0.id)})
    }
    func save(_ id:String,name:String,details:String,version:String?)async throws{
        try await api.saveManagedWish(wish:MarketWish(id:id,name:name,details:details,version:version))
    }
    func change(_ row:MarketWishDisplay,active:Bool)async throws{try await api.setWishActive(id:row.id,version:row.version,active:active)}
    func remove(_ row:MarketWishDisplay)async throws{try await api.deleteWish(id:row.id,version:row.version)}
}
