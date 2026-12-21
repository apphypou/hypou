import Foundation

/// No raw row is exposed. A matching Phoenix signal can only request a fresh authenticated read.
enum ChatRealtimeScope:Equatable {
    case inbox(UUID), conversation(UUID)
    var topic:String {
        switch self{
        case let .inbox(account):return "realtime:inbox:"+account.uuidString.lowercased()
        case let .conversation(id):return "realtime:messages:"+id.uuidString.lowercased()
        }
    }
    private func scoped(_ table:String,_ column:String,_ id:UUID)->[String:String] {
        ["event":"*","schema":"public","table":table,"filter":column+"=eq."+id.uuidString.lowercased()]
    }
    var subscriptions:[[String:String]] {
        switch self {
        case let .conversation(id):return [scoped("messages","conversation_id",id)]
        case let .inbox(account):
            // Mirror 839519f src/hooks/useMessages.ts, not an unfiltered global messages feed.
            return [scoped("matches","user_a_id",account),scoped("matches","user_b_id",account),
                    scoped("messages","recipient_id",account),scoped("messages","sender_id",account)]
        }
    }
}
struct ChatRealtimeFrames {
    enum Action:Equatable{case ignore, invalidated, reconnect}
    private(set) var joined=false
    let topic:String
    init(_ scope:ChatRealtimeScope){topic=scope.topic}
    mutating func consume(_ packet:Data)->Action{
        guard let frame=(try? JSONSerialization.jsonObject(with:packet)) as? [String:Any],
              frame["topic"] as? String == topic,let event=frame["event"] as? String else{return .ignore}
        switch event {
        case "phx_reply" where frame["ref"] as? String=="1":
            guard (frame["payload"] as? [String:Any])?["status"] as? String=="ok" else{joined=false;return .reconnect}
            joined=true;return .invalidated // cover the snapshot/join gap after first connection and reconnect
        case "postgres_changes": return joined ? .invalidated:.ignore
        case "phx_close","phx_error":joined=false;return .reconnect
        default:return .ignore
        }
    }
}
