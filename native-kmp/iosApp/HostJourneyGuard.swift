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
}
