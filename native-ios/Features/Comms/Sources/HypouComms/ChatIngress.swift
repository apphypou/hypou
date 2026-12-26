import Foundation

public enum IOSChatDestination:Equatable,Sendable {
    case inbox, conversation(UUID), inspectIncomingCall(UUID)
}
public struct IOSChatIngressIntent:Equatable,Sendable {
    fileprivate enum Target:Equatable,Sendable {case inbox,thread(UUID),ring(UUID,expectedThread:UUID?)}
    fileprivate let target:Target, delivery:UUID?, foreground:Bool
    private init(_ target:Target,delivery:UUID?=nil,foreground:Bool=false){self.target=target;self.delivery=delivery;self.foreground=foreground}
    public static func conversation(_ id:UUID)->Self {Self(.thread(id))}
    /// APNs puts typed application fields next to aps. Never follow body, title, aps.thread-id,
    /// a URL in the payload, or a user identifier as authority. Unknown kinds belong to other tabs.
    public static func tap(_ fields:[AnyHashable:Any])->Self? {
        guard let kind=fields["type"] as? String,["message","call","missed_call"].contains(kind) else{return nil}
        let delivery=id(fields["delivery_id"])
        guard let raw=fields["conversation_id"] else{return Self(.inbox,delivery:delivery)}
        guard let thread=id(raw) else{return nil}
        return Self(.thread(thread),delivery:delivery)
    }
    public static func foreground(_ fields:[AnyHashable:Any])->Self? {
        guard fields["type"] as? String=="call",let call=id(fields["call_session_id"]) else{return nil}
        let thread=id(fields["conversation_id"]);if fields["conversation_id"] != nil && thread==nil{return nil}
        return Self(.ring(call,expectedThread:thread),delivery:id(fields["delivery_id"]),foreground:true)
    }
    func withRequestIdentifier(_ value:String)->Self{
        Self(target,delivery:delivery ?? Self.id(value),foreground:foreground)
    }
    private static func id(_ value:Any?)->UUID?{
        guard let s=value as? String,s.utf8.count==36,let v=UUID(uuidString:s),v.uuidString.caseInsensitiveCompare(s) == .orderedSame else{return nil};return v
    }
    /// Pass the exact HTTPS hosts registered by this particular app target, never a remote-config
    /// wildcard. No credentials, ports, query, fragments, percent-encoding or arbitrary schemes.
    public static func link(_ url:URL,associatedHosts:Set<String>,allowHypouChatScheme:Bool=false)->Self?{
        guard let c=URLComponents(url:url,resolvingAgainstBaseURL:false),c.user==nil,c.password==nil,
              c.query==nil,c.fragment==nil,c.port==nil,!c.percentEncodedPath.contains("%") else{return nil}
        let path:String
        if c.scheme?.lowercased()=="https",let host=c.host?.lowercased(),associatedHosts.contains(host){path=c.percentEncodedPath}
        else if allowHypouChatScheme,c.scheme?.lowercased()=="hypou",c.host?.lowercased()=="chat"{path="/chat"+c.percentEncodedPath}
        else{return nil}
        if path=="/chat" || path=="/chat/"{return Self(.inbox)}
        let parts=path.components(separatedBy:"/");guard parts.count==3,parts[0].isEmpty,parts[1]=="chat",let thread=id(parts[2]) else{return nil}
        return Self(.thread(thread))
    }
}
#if canImport(UserNotifications)
import UserNotifications
extension IOSChatIngressIntent {
    /// An action other than the default tap (including dismiss/answer) cannot mutate or join a call.
    public static func tap(_ response:UNNotificationResponse)->Self?{
        guard response.actionIdentifier==UNNotificationDefaultActionIdentifier else{return nil}
        return tap(response.notification.request.content.userInfo)?.withRequestIdentifier(response.notification.request.identifier)
    }
    public static func foreground(_ notification:UNNotification)->Self?{
        foreground(notification.request.content.userInfo)?.withRequestIdentifier(notification.request.identifier)
    }
}
#endif

// Internal, fixture-tested admission policy until staging can provide a trusted
// delivery-to-recipient receipt. The actual APNs contract spreads data at top level;
// its user_id is not forwarded by send-push. Never infer recipient from the signed-in
// user, APNs alert text, or a newly selected account. No host or delegate calls this.
struct IOSChatRemoteTapHint:Equatable,Sendable {
    let delivery:UUID,thread:UUID
    let kind:String
    init?(fields:[AnyHashable:Any],isRemote:Bool,isDefaultAction:Bool) {
        func id(_ key:String)->UUID? {
            guard let raw=fields[key] as? String,raw.utf8.count==36,
                  let uuid=UUID(uuidString:raw),uuid.uuidString.caseInsensitiveCompare(raw) == .orderedSame else{return nil}
            return uuid
        }
        guard isRemote,isDefaultAction,let kind=fields["type"] as? String,
              ["message","call","missed_call"].contains(kind),
              let delivery=id("delivery_id"),let thread=id("conversation_id") else{return nil}
        self.delivery=delivery;self.thread=thread;self.kind=kind
    }
}
/// This proof is NOT a wire format or permission from a payload. A future
/// authenticated delivery-receipt read must supply the tuple; never construct it
/// from notification fields alone. Today the only producers are offline tests.
struct IOSChatRemoteTapProof:Equatable,Sendable {
    let recipient:UUID,delivery:UUID,thread:UUID
}

public protocol IOSChatIngressAuthority:Sendable {
    var userID:UUID {get}
    func verifyChatMember(conversation:UUID) async throws -> Bool
    /// Returns the canonical conversation only for a currently ringing call addressed to this member.
    func ringingConversation(call:UUID) async throws -> UUID?
}
/// Create per SIGNED-IN session only. Never queue pre-auth or previous-account intents.
@MainActor public final class IOSChatIngress {
    public enum Result:Equatable,Sendable {case destination(IOSChatDestination), ignored, unavailable}
    private struct Receipt:Hashable{let id:UUID;let foreground:Bool}
    private let authority:any IOSChatIngressAuthority
    private var epoch=UUID(),closed=false,current:IOSChatIngressIntent?,receipts=[Receipt]()
    public init(authority:any IOSChatIngressAuthority){self.authority=authority}
    public func cancelPending(){epoch=UUID();current=nil}
    public func close(){closed=true;cancelPending();receipts.removeAll()}
    /// A remote tap can only navigate after a verified receipt and membership read.
    /// No queue/replay across account boundaries or before account admission.
    func resolveRemoteTap(_ hint:IOSChatRemoteTapHint,proof:IOSChatRemoteTapProof?,
                          stagingEnabled:Bool,stillCurrent:@MainActor ()->Bool) async -> Result {
        guard stagingEnabled,!Task.isCancelled,!closed,stillCurrent(),
              let proof,proof.recipient==authority.userID,proof.delivery==hint.delivery,
              proof.thread==hint.thread else{return .ignored}
        guard let intent=IOSChatIngressIntent.tap(["type":hint.kind,"delivery_id":hint.delivery.uuidString,
                                                   "conversation_id":hint.thread.uuidString]) else{return .ignored}
        let result=await resolve(intent)
        guard !Task.isCancelled,!closed,stillCurrent() else{return .ignored}
        return result
    }
    public func resolve(_ intent:IOSChatIngressIntent) async -> Result {
        guard !Task.isCancelled,!closed,current != intent else{return .ignored}
        let receipt=intent.delivery.map{Receipt(id:$0,foreground:intent.foreground)}
        if let receipt,receipts.contains(receipt){return .ignored}
        // A foreground ring is a hint. It must never supersede an explicit link/tap still validating.
        if intent.foreground,let previous=current,!previous.foreground{return .ignored}
        let ticket=UUID();epoch=ticket;current=intent
        defer{if epoch==ticket{current=nil}}
        func live()->Bool{!Task.isCancelled && !closed && epoch==ticket}
        do {
            let target:IOSChatDestination
            switch intent.target {
            case .inbox:target = .inbox
            case let .thread(id):
                guard try await authority.verifyChatMember(conversation:id),live() else{return .ignored}
                target = .conversation(id)
            case let .ring(call,expected):
                guard let thread=try await authority.ringingConversation(call:call),live(),expected==nil || thread==expected,
                      try await authority.verifyChatMember(conversation:thread),live() else{return .ignored}
                target = .inspectIncomingCall(call) // presentation only; never accept, start media, or request a room token
            }
            guard live() else{return .ignored}
            if let receipt{receipts.append(receipt);if receipts.count>64{receipts.removeFirst(receipts.count-64)}}
            return .destination(target)
        }catch{return live() ? .unavailable:.ignored}
    }
}
