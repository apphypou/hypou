import XCTest
import Foundation
@testable import HypouMarket

final class MarketPhotoBatchTests:XCTestCase {
    private func file(_ n:Int)->Data{Data([255,216,UInt8(n),255,217])}
    func testPickerUsesRemainingCapacityAndPreservesSelectionOrder() async throws {
        var requested=[Int]()
        let result=try await MarketPhotoBatch.prepare(existing:8,selected:5){i in requested.append(i);return self.file(i)}
        XCTAssertEqual(requested,[0,1]);XCTAssertEqual(result.images,[file(0),file(1)]);XCTAssertEqual(result.failures,0)
    }
    func testUnknownOrCorruptInputDoesNotDiscardGoodAdjacentPhotos() async throws {
        struct Broken:Error{};var seen=[Int]()
        let result=try await MarketPhotoBatch.prepare(existing:0,selected:4){i in
            seen.append(i);if i==1{throw Broken()};if i==2{return Data()};return self.file(i)}
        XCTAssertEqual(seen,[0,1,2,3]);XCTAssertEqual(result.images,[file(0),file(3)]);XCTAssertEqual(result.failures,2)
    }
    func testFullDraftAndEmptyPickDoNotReadAnyProvider() async throws {
        var attempts=0
        for pair in [(10,5),(11,5),(0,0),(0,-4)] {
            let result=try await MarketPhotoBatch.prepare(existing:pair.0,selected:pair.1){_ in attempts+=1;return self.file(1)}
            XCTAssertTrue(result.images.isEmpty);XCTAssertEqual(result.failures,0)
        }
        XCTAssertEqual(attempts,0);XCTAssertEqual(MarketPhotoBatch.remaining(existing:-2),10)
    }
    func testCancelledBatchReturnsNoPartialSelection() async throws {
        let task=Task { try await MarketPhotoBatch.prepare(existing:0,selected:4){i in
            if i==1 {withUnsafeCurrentTask{$0?.cancel()}}
            if i>1 {XCTFail("Read after cancellation")};return self.file(i)
        }}
        do{_=try await task.value;XCTFail("Partial batch must not reach the draft")}catch is CancellationError{}
    }
    func testCancellationBeforeProviderRegistersResumesAndCancelsLateProgress()async throws{
        let box=MarketPhotoLoadBox();box.finish(.failure(CancellationError()),abort:true)
        var count=0;box.onAbort{count+=1};XCTAssertEqual(count,1)
        do{let _:Data=try await withCheckedThrowingContinuation{c in XCTAssertFalse(box.install(c))};XCTFail("Cancelled")}
        catch is CancellationError{}
        box.finish(.success(file(1))) // late iCloud callback cannot restore cancelled output
    }
    func testTimeoutLateSuccessAndDuplicateCompletionReturnExactlyOnce()async throws {
        struct Timeout:Error{};let box=MarketPhotoLoadBox();var stops=0;box.onAbort{stops+=1}
        do{let _:Data=try await withCheckedThrowingContinuation{c in
            XCTAssertTrue(box.install(c));box.finish(.failure(Timeout()),abort:true);box.finish(.success(file(3)));box.finish(.failure(Timeout()),abort:true)
        };XCTFail("Expected timeout")}catch is Timeout{}
        XCTAssertEqual(stops,1)
    }
    func testProviderCompletionBeforeCancelDoesNotCancelSuccessfulLoad()async throws{
        let box=MarketPhotoLoadBox()
        let bytes:Data=try await withCheckedThrowingContinuation{c in
            XCTAssertTrue(box.install(c));box.finish(.success(file(4)));box.finish(.failure(CancellationError()),abort:true)
        }
        var lateStops=0;box.onAbort{lateStops+=1};XCTAssertEqual(bytes,file(4));XCTAssertEqual(lateStops,0)
    }
}
