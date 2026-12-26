import XCTest
@testable import HypouMarket

final class MarketTests: XCTestCase {
    func draft() -> ListingDraft {
        var d=ListingDraft(); d.name="Violão"; d.category="Instrumentos"; d.description="Acústico."
        d.priceCents=100; d.location="Itamarandiba"; d.photos=[.init(jpeg:Data([1]))]; d.consent=true; return d
    }
    func testListingBoundariesAndConsent() throws {
        var d=draft(); try d.validate(); d.priceCents=99; XCTAssertThrowsError(try d.validate())
        d.priceCents=2147483647; d.stock=9999; try d.validate()
        d.stock=10000; XCTAssertThrowsError(try d.validate())
        d.stock=1; d.priceCents+=1; XCTAssertThrowsError(try d.validate())
        d.priceCents=100; d.consent=false; XCTAssertThrowsError(try d.validate())
        d.consent=true; d.photos=[]; XCTAssertThrowsError(try d.validate())
    }
    func testOfferQuantitiesAndLimits() throws {
        let target=UUID(), item=UUID(); XCTAssertThrowsError(try MarketOffer(target:target,lines:[]))
        _=try MarketOffer(target:target,lines:[],cash:50)
        for lines in [[OfferLine(item,0)], [OfferLine(item,10000)], [OfferLine(item),OfferLine(item)], [OfferLine(target)], (0..<4).map { _ in OfferLine(UUID()) }] {
            XCTAssertThrowsError(try MarketOffer(target:target,lines:lines))
        }
    }
    func testProposalCashIsNeverIncludedWhileHidden() {
        XCTAssertFalse(MarketOfferDraftProjection.includesCash(enabled:false,required:false))
        XCTAssertTrue(MarketOfferDraftProjection.includesCash(enabled:true,required:false))
        XCTAssertTrue(MarketOfferDraftProjection.includesCash(enabled:false,required:true))
    }
    func testReloadRejectsMissingOrReducedInventoryRatherThanAdjustingOffer() {
        XCTAssertTrue(MarketOfferDraftProjection.selectionIsCurrent(["a":2],available:["a":2]))
        XCTAssertFalse(MarketOfferDraftProjection.selectionIsCurrent(["a":2],available:["a":1]))
        XCTAssertFalse(MarketOfferDraftProjection.selectionIsCurrent(["a":1],available:[:]))
        XCTAssertTrue(MarketOfferDraftProjection.selectionIsCurrent([:],available:[:]))
    }
    func testSignedPhotoPreviewsAreLimitedToPublishedPhotosInCurrentDraft() throws {
        let kept=UUID(), replaced=UUID(), absent=UUID(), insecure=UUID()
        let signed=try XCTUnwrap(URL(string:"https://example.invalid/preview"))
        let insecureURL=try XCTUnwrap(URL(string:"http://example.invalid/preview"))
        let photos=[ListingPhoto(id:kept,remoteURL:"photo"),ListingPhoto(id:replaced,jpeg:Data([1])),
                    ListingPhoto(id:insecure,remoteURL:"photo")]
        let result=MarketOfferDraftProjection.matchingPreviews([kept:signed,replaced:signed,absent:signed,insecure:insecureURL],photos:photos)
        XCTAssertEqual(result,[kept:signed])
    }
    func testActionsAreScopedToParticipantAndStatus() {
        var t=Trade(title:"Item",status:"proposal",sideA:false)
        XCTAssertEqual(t.actions,[.accept,.reject]); t.sideA=true; XCTAssertEqual(t.actions,[.cancel])
        t.status="accepted"; t.confirmedB=true; XCTAssertTrue(t.actions.contains(.confirm))
        t.confirmedA=true; XCTAssertFalse(t.actions.contains(.confirm)); t.status="completed"; XCTAssertTrue(t.actions.isEmpty)
    }
    func testFixtureEditingPreservesIDAndResetsConsent() async throws {
        let store=FixtureMarket(); var d=draft(); let state=try await store.save(d); XCTAssertEqual(state,.queued)
        d.name="Violão revisado"; d.isEdit=true; _=try await store.save(d)
        let rows=await store.listings(); XCTAssertEqual(rows.count,1); XCTAssertEqual(rows.first?.id,d.id); XCTAssertEqual(rows.first?.consent,false)
    }
    func testSubmissionReceiptCanBeReplayed() async throws {
        let backend=Recorder(); let expected=UUID(), item=UUID(), target=UUID(), attempt=UUID()
        let service=try SupabaseMarketplace(user:UUID(),origin:URL(string:"https://example.invalid")!) { req in
            await backend.record(req); if req.path.hasSuffix("get_proposal_submission_receipt") { return try JSONEncoder().encode(expected) }
            throw MarketError("Resposta perdida")
        }
        let offer=try MarketOffer(requestID:attempt,target:target,lines:[OfferLine(item,2)],cash:7900)
        let found=try await service.offer(offer); XCTAssertEqual(found,expected)
        let calls=await backend.all(); XCTAssertEqual(calls.map(\.path),["rest/v1/rpc/create_proposal_with_receipt","rest/v1/rpc/get_proposal_submission_receipt"])
        let req=try XCTUnwrap(calls.first?.body); let body=try XCTUnwrap(try JSONSerialization.jsonObject(with:req) as? [String:Any])
        XCTAssertEqual(body["p_request_id"] as? String,attempt.uuidString.lowercased()); XCTAssertEqual(body["p_quantities"] as? [Int],[2])
        XCTAssertEqual(body["p_my_item_ids"] as? [String],[item.uuidString.lowercased()]); XCTAssertEqual(body["p_cash_amount_cents"] as? Int,7900)
    }
    func testPhotoUploadRetryVerifiesObjectAndSkipsRecordedPhoto() async throws {
        let backend=Recorder(); let p=draft(); let owner=UUID()
        let s=try SupabaseMarketplace(user:owner,origin:URL(string:"https://example.invalid")!) { req in
            await backend.record(req)
            switch (req.method,req.path) {
            case ("GET","rest/v1/item_images"): return Data("[]".utf8)
            case ("POST",_) where req.path.hasPrefix("storage/"): throw MarketError("Resposta de upload perdida")
            case ("GET",_) where req.path.hasPrefix("storage/"): return Data("{}".utf8)
            case ("POST","functions/v1/moderate-item"): return Data(#"{"queued":true,"approved":false,"reason":""}"#.utf8)
            default:return Data("[{}]".utf8)
            }
        }
        let state=try await s.save(p); XCTAssertEqual(state,.queued)
        let calls=await backend.all(); XCTAssertEqual(calls.count,6)
        let key=[owner,p.id,p.photos[0].id].map { $0.uuidString.lowercased() }.joined(separator:"/")+".jpg"
        XCTAssertEqual(calls[2].path,"storage/v1/object/item-images/"+key); XCTAssertEqual(calls[3].path,"storage/v1/object/info/authenticated/item-images/"+key)
        let photoBody=try XCTUnwrap(try JSONSerialization.jsonObject(with:XCTUnwrap(calls[4].body)) as? [String:Any])
        XCTAssertEqual(photoBody["image_url"] as? String,"https://example.invalid/functions/v1/item-media/item-images/"+key)
    }
    func testNoConsentMeansNoTransport() async throws {
        let recorder=Recorder(); let s=try SupabaseMarketplace(user:UUID(),origin:URL(string:"https://example.invalid")!) { req in await recorder.record(req); return Data() }
        var d=draft(); d.consent=false
        do { _=try await s.review(d); XCTFail("Consent required") } catch {}
        do { _=try await s.save(d); XCTFail("Consent required") } catch {}
        let calls=await recorder.all(); XCTAssertTrue(calls.isEmpty)
    }
    func testWishConcurrency() async throws {
        let s=FixtureMarket(); var w=TradeWish(); w.name="TV"; try await s.saveWish(w)
        let list=await s.wishes(); var current=try XCTUnwrap(list.first); current.details="LED"
        try await s.saveWish(current)
        do { try await s.saveWish(current); XCTFail("Expected stale revision") } catch {}
    }
}
private actor Recorder {
    private var requests:[MarketRequest]=[]
    func record(_ r: MarketRequest) { requests.append(r) }
    func all() -> [MarketRequest] { requests }
}
