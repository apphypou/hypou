#if os(iOS)
import Foundation
import SwiftUI
import HypouShared
import HypouMarket

/// The signed-in composition owns the transport and its token. The feature only supplies local JPEG data for explicit upload requests.
public final class MarketDeviceSession {
    public let service:DurableMarketplace
    private var connection:MarketConnection?
    private let ownerID:String
    @MainActor fileprivate func leaseIsCurrent()->Bool {
        do {try service.requireActiveOwner(expectedOwner:ownerID);return true}catch{return false}
    }
    public init(owner:UUID,factory:any MarketConnectionFactory) throws {
        let disk=MarketDeviceStore(),id=owner.uuidString.lowercased()
        let bridged=MarketAppleStorageAdapter(port:disk)
        let active=try factory.build(journal:bridged,vault:bridged)
        let service=active.repository
        do {try service.requireActiveOwner(expectedOwner:id)} catch {active.close();throw error}
        connection=active;self.service=service;ownerID=id
        stage={ photo,bytes in try disk.stageData(owner:id,id:photo,bytes:bytes,checkLease:{try service.requireActiveOwner(expectedOwner:id)}) }
    }
    public func close(){service.closeProposalSession();connection?.close();connection=nil}
    fileprivate let stage:(String,Data)throws->Void
    public init(owner:UUID, origin:URL, makeTransport: (@escaping (String)throws->Data)->any HypouShared.MarketTransport) throws {
        guard origin.scheme=="https",origin.host != nil,origin.user==nil,origin.password==nil,origin.query==nil,origin.fragment==nil,["","/"].contains(origin.path) else {
            throw NSError(domain:"Hypou.Market",code:1,userInfo:[NSLocalizedDescriptionKey:"Origem inválida."])
        }
        let disk=MarketDeviceStore(), id=owner.uuidString.lowercased()
        let wire=makeTransport { photo in
            guard let bytes=try disk.uploadBytes(owner:id,id:photo) else {throw NSError(domain:"Hypou.Market",code:2,userInfo:[NSLocalizedDescriptionKey:"Foto local indisponível."])}
            return bytes
        }
        let api=RemoteMarketplace(owner:id,origin:origin.absoluteString.trimmingCharacters(in:CharacterSet(charactersIn:"/")),transport:wire)
        let guarded=ScopedProposalMarket(owner:id,remote:api,wire:wire)
        let bridged=MarketAppleStorageAdapter(port:disk)
        let service=DurableMarketplace(owner:id,api:guarded,replay:guarded,store:bridged,media:bridged);self.service=service;ownerID=id
        stage={ photo,bytes in try disk.stageData(owner:id,id:photo,bytes:bytes,checkLease:{try service.requireActiveOwner(expectedOwner:id)}) }
    }
}
public extension MarketScreen {
    init(session:MarketDeviceSession,visual:MarketVisualTheme?=nil,onExplore:(()->Void)?=nil) {
        self.init(repository:session.service,stagePhoto:session.stage,visual:visual,onExplore:onExplore,leaseIsCurrent:{session.leaseIsCurrent()})
    }
}
public extension MarketProposalScreen {
    init(target:UUID,expectedSeller:UUID?=nil,session:MarketDeviceSession,visual:MarketVisualTheme?=nil) {
        self.init(target:target,expectedSeller:expectedSeller,repository:session.service,stagePhoto:session.stage,visual:visual)
    }
}

public extension MarketCreateListingScreen {
    init(session:MarketDeviceSession,visual:MarketVisualTheme?=nil){self.init(repository:session.service,stagePhoto:session.stage,visual:visual)}
}
#endif
