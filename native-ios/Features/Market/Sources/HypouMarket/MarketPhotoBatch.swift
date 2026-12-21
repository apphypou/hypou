import Foundation

/// Platform boundary only. All listing validation and publishing rules remain in the shared KMP layer.
public struct MarketPhotoImport {
    public let images:[Data]
    public let failures:Int
}
public enum MarketPhotoBatch {
    public static let limit=10
    public static func remaining(existing:Int)->Int {limit-min(limit,max(0,existing))}
    /// Decode one bounded input at a time, preserving the order in which it was picked.
    /// Cancellation is atomic to the editor: no incomplete selection is appended.
    public static func prepare(existing:Int,selected:Int,load:(Int) async throws ->Data) async throws ->MarketPhotoImport {
        var images=[Data](),failures=0
        for i in 0..<min(max(0,selected),remaining(existing:existing)) {
            try Task.checkCancellation()
            do{let bytes=try await load(i);try Task.checkCancellation()
                guard (4...10*1024*1024).contains(bytes.count) else{failures+=1;continue};images.append(bytes)
            }catch is CancellationError{throw CancellationError()}catch{try Task.checkCancellation();failures+=1}
        }
        try Task.checkCancellation();return MarketPhotoImport(images:images,failures:failures)
    }
}
/// Single-resume adaptor for asynchronous item-provider callbacks (including a callback arriving after timeout).
final class MarketPhotoLoadBox: @unchecked Sendable {
    private let lock=NSLock()
    private var result:Result<Data,Error>?, wait:CheckedContinuation<Data,Error>?, stop:(()->Void)?
    private var aborted=false, finished=false
    func install(_ continuation:CheckedContinuation<Data,Error>)->Bool {
        lock.lock();if finished{let final=result ?? .failure(CancellationError());result=nil;lock.unlock();continuation.resume(with:final);return false}
        wait=continuation;lock.unlock();return true
    }
    func onAbort(_ cancel:@escaping()->Void){lock.lock();if !finished {stop=cancel;lock.unlock()}else{let shouldCancel=aborted;lock.unlock();if shouldCancel{cancel()}}}
    func finish(_ value:Result<Data,Error>,abort:Bool=false){
        lock.lock();guard !finished else{lock.unlock();return};finished=true;if wait==nil{result=value};aborted=abort
        let continuation=wait,cancel=stop;wait=nil;stop=nil;lock.unlock()
        if abort{cancel?()};continuation?.resume(with:value)
    }
}
