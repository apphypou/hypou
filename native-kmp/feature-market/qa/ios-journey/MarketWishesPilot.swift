import SwiftUI
import Foundation

// Disposable local executable: uses the exact shipping view; no HypouShared, accounts, files or network.
@main struct MarketWishesPilot:App {
    private let service=LocalWishPreview()
    var body:some Scene {WindowGroup{NavigationView{MarketWishesContent(service:service)}}}
}
private actor LocalWishPreview:MarketWishesUIService {
    var rows=[MarketWishDisplay(id:"wish-1",name:"Violão",details:"Acústico",active:true,version:"1")]
    func page(_ before:MarketWishMarker?)async throws->MarketWishDisplayPage{MarketWishDisplayPage(rows:rows,next:nil)}
    func save(_ id:String,name:String,details:String,version:String?)async throws{rows.removeAll{$0.id==id};rows.append(.init(id:id,name:name,details:details,active:true,version:"demo"))}
    func change(_ row:MarketWishDisplay,active:Bool)async throws{
        guard let i=rows.firstIndex(where:{$0.id==row.id})else{return}
        rows[i]=MarketWishDisplay(id:row.id,name:row.name,details:row.details,active:active,version:row.version+"1")
    }
    func remove(_ row:MarketWishDisplay)async throws{rows.removeAll{$0.id==row.id}}
}
