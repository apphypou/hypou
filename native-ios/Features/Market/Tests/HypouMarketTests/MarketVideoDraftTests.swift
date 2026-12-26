import Foundation
import XCTest
@testable import HypouMarket

final class MarketVideoDraftTests:XCTestCase {
    let scope=MarketVideoDraftScope(owner:UUID(),item:UUID(),editor:UUID())
    // A minimal ftyp signature is sufficient for the platform-neutral boundary test only.
    func prepared()throws->MarketPreparedVideo{try MarketPreparedVideo(mp4:Data([0,0,0,12,0x66,0x74,0x79,0x70,0x69,0x73,0x6f,0x6d]))}
    func testLocalBytesMustBeBoundedAndMP4Shaped()throws{
        XCTAssertThrowsError(try MarketPreparedVideo(mp4:Data()))
        XCTAssertThrowsError(try MarketPreparedVideo(mp4:Data(repeating:0,count:12)))
        var huge=Data(repeating:0,count:MarketPreparedVideo.maxBytes+1);huge[4]=0x66;huge[5]=0x74;huge[6]=0x79;huge[7]=0x70
        XCTAssertThrowsError(try MarketPreparedVideo(mp4:huge))
        XCTAssertEqual(try prepared().mp4.count,12)
    }
    func testOnlyExactPreparedSelectionCanBeConsented()throws{
        var gate=MarketVideoDraftGate();let ticket=gate.begin(scope),video=try prepared()
        XCTAssertFalse(gate.authorize(current:scope,id:video.id,confirmed:true))
        XCTAssertTrue(gate.accept(video,ticket:ticket,current:scope))
        XCTAssertFalse(gate.isAuthorized(current:scope,id:video.id))
        XCTAssertFalse(gate.authorize(current:scope,id:UUID(),confirmed:true))
        XCTAssertTrue(gate.authorize(current:scope,id:video.id,confirmed:true))
        XCTAssertTrue(gate.isAuthorized(current:scope,id:video.id))
        XCTAssertFalse(gate.authorize(current:scope,id:video.id,confirmed:false))
        XCTAssertFalse(gate.isAuthorized(current:scope,id:video.id))
    }
    func testNewSelectionRejectsPriorCallbackAndConsent()throws{
        var gate=MarketVideoDraftGate();let older=gate.begin(scope),first=try prepared()
        XCTAssertTrue(gate.accept(first,ticket:older,current:scope))
        XCTAssertTrue(gate.authorize(current:scope,id:first.id,confirmed:true))
        let next=gate.begin(scope),second=try prepared()
        XCTAssertFalse(gate.accept(first,ticket:older,current:scope))
        XCTAssertFalse(gate.isAuthorized(current:scope,id:first.id))
        XCTAssertTrue(gate.accept(second,ticket:next,current:scope))
        XCTAssertFalse(gate.isAuthorized(current:scope,id:second.id))
    }
    func testChangedAccountItemOrEditorCannotCompleteOrAuthorize()throws{
        let other=[MarketVideoDraftScope(owner:UUID(),item:scope.item,editor:scope.editor),
                   MarketVideoDraftScope(owner:scope.owner,item:UUID(),editor:scope.editor),
                   MarketVideoDraftScope(owner:scope.owner,item:scope.item,editor:UUID())]
        for changed in other{
            var gate=MarketVideoDraftGate();let ticket=gate.begin(scope),video=try prepared()
            XCTAssertFalse(gate.accept(video,ticket:ticket,current:changed))
            XCTAssertTrue(gate.accept(video,ticket:ticket,current:scope))
            XCTAssertFalse(gate.authorize(current:changed,id:video.id,confirmed:true))
            XCTAssertTrue(gate.authorize(current:scope,id:video.id,confirmed:true))
            XCTAssertFalse(gate.isAuthorized(current:changed,id:video.id))
        }
    }
    func testClosingEditorDiscardsBytesAndLateCallback()throws{
        var gate=MarketVideoDraftGate();let ticket=gate.begin(scope),video=try prepared();gate.clear()
        XCTAssertFalse(gate.accept(video,ticket:ticket,current:scope))
        XCTAssertNil(gate.prepared)
        XCTAssertFalse(gate.isAuthorized(current:scope,id:video.id))
    }
}
