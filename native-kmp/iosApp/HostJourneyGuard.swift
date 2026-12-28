import Foundation
struct HostJourneyChoice {
    let owner:UUID;let create:Bool
    init?(owner:String,create:Bool){guard let id=UUID(uuidString:owner) else{return nil};self.owner=id;self.create=create}
    func verified(for user:String)->Self?{UUID(uuidString:user)==owner ? self : nil}
}

struct HostJourneyRetry {
    private var choice:HostJourneyChoice?
    private var deadline:TimeInterval=0
    mutating func remember(_ next:HostJourneyChoice,now:TimeInterval=ProcessInfo.processInfo.systemUptime){choice=next;deadline=now+180}
    mutating func discard(){choice=nil;deadline=0}
    mutating func identityChanged(_ hint:String?){guard let hint,choice?.verified(for:hint) != nil else{discard();return}}
    mutating func consume(for owner:String,explicit:Bool,now:TimeInterval=ProcessInfo.processInfo.systemUptime)->HostJourneyChoice? {
        defer{discard()};guard explicit,now<=deadline else{return nil};return choice?.verified(for:owner)
    }
}
enum HostPublicItemLink {
    static func id(_ url:URL)->String? {
        let prefix="https://app.hypou.app/item/"
        let absolute=url.absoluteString
        guard absolute.hasPrefix(prefix) else{return nil}
        let raw=String(absolute.dropFirst(prefix.count))
        guard let id=UUID(uuidString:raw),id.uuidString.lowercased()==raw.lowercased() else{return nil}
        return id.uuidString.lowercased()
    }
}

/// Scene-local presentation fence. Never holds an identity, token, member or credential.
/// Only a fresh account restoration can grant membership. Leaving guest is explicit.
final class HostSceneRoute {
    private(set) var revision:UInt64=0
    private(set) var isGuest=false
    func selectGuest(){revision += 1;isGuest=true}
    func selectAccount(){revision += 1;isGuest=false}
    func accepts(_ stamp:UInt64)->Bool{!isGuest && stamp==revision}
    func acceptsChatNavigation(_ stamp:UInt64,sameMember:Bool)->Bool{sameMember && accepts(stamp)}
}

// BEGIN profile create admission policy (pure, Linux testable)
enum HostProfileCreateGate {
    static func authorizedOwner(requested:String,member:String,sameMember:Bool,selectedTab:Int,routeCurrent:Bool,sheetOccupied:Bool)->UUID? {
        guard sameMember,selectedTab==3,routeCurrent,!sheetOccupied,
              let requestedID=UUID(uuidString:requested),let memberID=UUID(uuidString:member),requestedID==memberID else{return nil}
        return requestedID
    }
}
// END profile create admission policy

/// Scope by member instance and scene route, never by reusable account UUID alone.
struct HostBadgeScope: Hashable {
    let member:UUID
    let route:UInt64
}
enum HostBadgeTab:Int,CaseIterable {case trades=1,chat=2}
struct HostBadgeRefreshKey:Equatable {
    let scope:HostBadgeScope?
    let active:Bool
    let selected:Int
    let modal:Bool
}
enum HostBadgeReceipt:Equatable {case exact(Int), unavailable}
struct HostBadgePolicy {
    struct Ticket:Equatable {
        fileprivate let scope:HostBadgeScope
        fileprivate let tab:HostBadgeTab
        fileprivate let nonce:UUID
    }
    private var scope:HostBadgeScope?
    private var pending:[HostBadgeTab:Ticket]=[:]
    private var receipts:[HostBadgeTab:HostBadgeReceipt]=[:]
    private var lastStart:[HostBadgeTab:TimeInterval]=[:]
    static let autoInterval:TimeInterval=30
    static let retryInterval:TimeInterval=2
    mutating func bind(_ next:HostBadgeScope?) {
        guard next != scope else{return}
        scope=next;pending.removeAll();receipts.removeAll();lastStart.removeAll()
    }
    mutating func begin(_ tab:HostBadgeTab,scope expected:HostBadgeScope,now:TimeInterval,
                        retry:Bool=false)->Ticket? {
        guard scope==expected,pending[tab]==nil,now.isFinite else{return nil}
        if retry && receipts[tab] != .unavailable{return nil}
        if let previous=lastStart[tab],now-previous < (retry ? Self.retryInterval:Self.autoInterval){return nil}
        let ticket=Ticket(scope:expected,tab:tab,nonce:UUID())
        pending[tab]=ticket;lastStart[tab]=now
        receipts.removeValue(forKey:tab) // Loading is unknown, not zero or a previous total.
        return ticket
    }
    @discardableResult mutating func finish(_ ticket:Ticket,receipt:HostBadgeReceipt)->Bool {
        guard scope==ticket.scope,pending[ticket.tab]==ticket else{return false}
        pending.removeValue(forKey:ticket.tab)
        if case .exact(let n)=receipt,n<0 {receipts[ticket.tab] = .unavailable}
        else {receipts[ticket.tab]=receipt}
        return true
    }
    mutating func cancel(_ ticket:Ticket) {
        guard scope==ticket.scope,pending[ticket.tab]==ticket else{return}
        pending.removeValue(forKey:ticket.tab)
    }
    mutating func cancelPending(){pending.removeAll()}
    func counts(for expected:HostBadgeScope?)->[Int:Int] {
        guard let expected,scope==expected else{return [:]}
        var confirmed:[Int:Int]=[:]
        for (tab,receipt) in receipts {if case .exact(let n)=receipt {confirmed[tab.rawValue]=n}}
        return confirmed
    }
    func errors(for expected:HostBadgeScope?)->Set<Int> {
        guard let expected,scope==expected else{return []}
        return Set(receipts.compactMap{entry in entry.value == .unavailable ? entry.key.rawValue:nil})
    }
}
