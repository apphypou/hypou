import Foundation

/// Local editor state only. No API, persistent URL, upload method, or automatic retry.
struct MarketVideoDraftScope: Equatable {
    let owner:UUID
    let item:UUID
    let editor:UUID
}
struct MarketVideoDraftTicket: Equatable {
    let scope:MarketVideoDraftScope
    let generation:UUID
}
struct MarketPreparedVideo: Equatable {
    static let maxBytes = 50 * 1024 * 1024
    let id:UUID
    let mp4:Data
    /// Only accepts output from the iOS validation/encoding boundary. This is a size/container
    /// check, not a substitute for validating that AVFoundation decoded a video frame.
    init(id:UUID=UUID(),mp4:Data)throws{
        guard mp4.count>=12,mp4.count<=Self.maxBytes,
              mp4.dropFirst(4).prefix(4).elementsEqual([0x66,0x74,0x79,0x70]) else{throw MarketError("Vídeo inválido ou maior que 50 MB.")}
        self.id=id;self.mp4=mp4
    }
}
/// Keep this value inside one owner-bound editor. A different editor or account cannot complete
/// a stale asynchronous import or inherit the prior selection's consent.
struct MarketVideoDraftGate {
    private(set) var scope:MarketVideoDraftScope?
    private(set) var ticket:MarketVideoDraftTicket?
    private(set) var prepared:MarketPreparedVideo?
    private var consented:UUID?
    mutating func begin(_ current:MarketVideoDraftScope)->MarketVideoDraftTicket {
        clear();scope=current
        let next=MarketVideoDraftTicket(scope:current,generation:UUID());ticket=next;return next
    }
    @discardableResult mutating func accept(_ result:MarketPreparedVideo,ticket completed:MarketVideoDraftTicket,current:MarketVideoDraftScope)->Bool {
        guard scope==current,ticket==completed,completed.scope==current else{return false}
        ticket=nil;prepared=result;consented=nil;return true
    }
    @discardableResult mutating func authorize(current:MarketVideoDraftScope,id:UUID,confirmed:Bool)->Bool {
        guard scope==current,prepared?.id==id,ticket==nil else{return false}
        consented=confirmed ? id:nil;return confirmed
    }
    /// No write is performed; this is only a predicate for the future exact reviewed payload.
    func isAuthorized(current:MarketVideoDraftScope,id:UUID)->Bool {
        scope==current && ticket==nil && prepared?.id==id && consented==id
    }
    mutating func clear(){scope=nil;ticket=nil;prepared=nil;consented=nil}
}
