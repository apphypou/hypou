package app.hypou.market

import kotlin.test.*

class ListingVideoPhotoPhaseV3Test {
    private fun id(n:Int)="00000000-0000-4000-8000-"+n.toString().padStart(12,'0')
    private val scope=ListingVideoScope("https://fixture.example.invalid",id(1),id(2))
    private val listing=MarketListing(scope.item,"Câmera","Descrição","Eletrônicos","used","São Paulo",10000,2,
        listOf(MarketPhoto(id(4),false,12),MarketPhoto(id(5),false,16)),true)
    private val p0=ListingVideoPhotoFingerprint(id(4),0,12,"a".repeat(64))
    private val p1=ListingVideoPhotoFingerprint(id(5),1,16,"b".repeat(64))
    private val manifest=ListingVideoPhotoManifest.freeze(scope,listing,listOf(p0,p1))
    private fun row(images:Any?=emptyList<Any?>()):Map<String,Any?> = mapOf(
        "id" to scope.item,"user_id" to scope.owner,"status" to "pending_moderation","deleted_at" to null,
        "name" to "Câmera","description" to "Descrição","location" to "São Paulo","category" to "Eletrônicos",
        "condition" to "used","stock_quantity" to 2L,"reserved_quantity" to 0L,"market_value" to 10000L,
        "margin_up" to 15L,"margin_down" to 10L,"item_videos" to emptyList<Any?>(),"item_images" to images)
    private fun reply(r:Map<String,Any?> = row())=MarketReply(200,listOf(r),listOf(r))
    private fun pending(upload:String=id(6)):ListingVideoJournalV2 {
        val draft=ListingVideoDraft(upload,ListingVideoFormat.MP4,1024,"c".repeat(64),true)
        val initial=ListingVideoJournalV2.reserve(scope,upload,listing).recordStage(draft).claimItemWrite()
        return initial.observePending(assertNotNull(pendingListingVideoAdmission(scope,listing,reply())))
    }
    private fun image(photo:ListingVideoPhotoFingerprint,rowId:String):Map<String,Any?> = mapOf(
        "id" to rowId,"item_id" to scope.item,"image_url" to photo.url(scope),
        "position" to photo.position.toLong(),"focal_x" to 50.0,"focal_y" to 50L,"focal_scale" to 1)
    private fun objectProof(intent:ListingVideoPhotoPhaseV3,photo:ListingVideoPhotoFingerprint)=assertNotNull(
        verifyListingVideoPhotoObjectMeasured(intent,photo,200,photo.path(intent.scope),"image/jpeg",photo.byteCount.toLong(),photo.sha256))
    private fun exact(intent:ListingVideoPhotoPhaseV3)=assertNotNull(verifiedListingVideoPhotos(intent,
        reply(row(listOf(image(p1,id(8)),image(p0,id(7))))),listOf(objectProof(intent,p1),objectProof(intent,p0))))
    private fun begin(record:ListingVideoJournalV2=pending())=ListingVideoPhotoPhaseV3.begin(record,manifest,
        assertNotNull(emptyPendingVideoPhotos(record,reply())))

    @Test fun orderedManifestIsExactAndCannotAdoptChangedListingOrPhoto() {
        assertTrue(manifest.matches(scope,listing))
        assertFalse(manifest.matches(scope.copy(owner=id(9)),listing))
        assertFalse(manifest.matches(scope,listing.copy(name="Changed")))
        for(bad in listOf(listOf(p1,p0),listOf(p0),listOf(p0,p0),listOf(p0,p1.copy(byteCount=17)),
            listOf(p0,p1.copy(position=0)),listOf(p0,p1.copy(photoId=id(9))))) {
            assertFails{ListingVideoPhotoManifest.freeze(scope,listing,bad)}
        }
        assertFails{ListingVideoPhotoManifest.freeze(scope,listing.copy(consent=false),listOf(p0,p1))}
        assertFails{ListingVideoPhotoManifest.freeze(scope,listing.copy(editing=true),listOf(p0,p1))}
        assertFails{p0.copy(sha256="BAD")}
        assertFails{p0.copy(byteCount=3)}
    }

    @Test fun startRequiresExactPendingAndExplicitEmptyPhotoRelation() {
        val record=pending()
        assertNotNull(emptyPendingVideoPhotos(record,reply()))
        for(bad in listOf(row()-"item_images",row()+("item_images" to null),
            row()+("item_images" to listOf(image(p0,id(7)))),row()+("item_images" to emptyMap<String,Any>()),
            row()+("reserved_quantity" to 1L),row()+("user_id" to id(9)),row()+("status" to "active"))) {
            assertNull(emptyPendingVideoPhotos(record,reply(bad)))
        }
        val prior=assertNotNull(emptyPendingVideoPhotos(record,reply()))
        assertFails{ListingVideoPhotoPhaseV3.begin(pending(id(9)),manifest,prior)}
        val alreadyReady=record.recordPhotosReady(assertNotNull(pendingListingVideoAdmission(scope,listing,reply())))
        assertNull(emptyPendingVideoPhotos(alreadyReady,reply()))
        assertFails{ListingVideoPhotoPhaseV3.begin(alreadyReady,manifest,prior)}
    }

    @Test fun objectReceiptRequiresExactIntentPhotoBytesPathMimeAndNotHead() {
        val intent=begin()
        val other=begin(pending(id(9)))
        val receipt=objectProof(intent,p0)
        assertTrue(receipt.matches(intent,p0))
        assertFalse(receipt.matches(other,p0))
        assertFalse(receipt.matches(intent,p1))
        assertFalse(receipt.matches(intent,p0.copy(position=1)))
        val ready=intent.observePhotos(exact(intent))
        assertFalse(receipt.matches(ready,p0))
        assertNull(verifyListingVideoPhotoObjectMeasured(ready,p0,200,p0.path(scope),"image/jpeg",12,p0.sha256))
        for(status in listOf(0,201,204,206,301,404,500))assertNull(
            verifyListingVideoPhotoObjectMeasured(intent,p0,status,p0.path(scope),"image/jpeg",12,p0.sha256))
        assertNull(verifyListingVideoPhotoObjectMeasured(intent,p0,200,p0.path(scope.copy(owner=id(9))),"image/jpeg",12,p0.sha256))
        assertNull(verifyListingVideoPhotoObjectMeasured(intent,p0,200,p0.path(scope)+"/x","image/jpeg",12,p0.sha256))
        assertNull(verifyListingVideoPhotoObjectMeasured(intent,p0,200,p0.path(scope),"image/png",12,p0.sha256))
        assertNull(verifyListingVideoPhotoObjectMeasured(intent,p0,200,p0.path(scope),"image/jpeg",11,p0.sha256))
        assertNull(verifyListingVideoPhotoObjectMeasured(intent,p0,200,p0.path(scope),"image/jpeg",12,p1.sha256))
    }

    @Test fun exactImageRowsAndObjectReceiptsAreBothRequiredAndBoundToIntent() {
        val intent=begin()
        val proof=exact(intent)
        assertEquals(listOf(id(7),id(8)),proof.rowIds)
        val receipts=listOf(objectProof(intent,p0),objectProof(intent,p1))
        val a=image(p0,id(7));val b=image(p1,id(8))
        val badFirst=listOf(a- "id",a+("id" to id(8)),a+("item_id" to id(9)),a+("position" to 0.0),
            a+("position" to 1L),a+("image_url" to p0.url(scope)+"?token=x"),a+("focal_x" to 50.1),
            a+("focal_y" to "50"),a+("focal_scale" to 1.1),a+("extra" to true))
        for(bad in badFirst)assertNull(verifiedListingVideoPhotos(intent,reply(row(listOf(bad,b))),receipts))
        for(rel in listOf(null,emptyList<Any?>(),listOf(a),listOf(a,b,a),listOf(a,"invalid")))assertNull(
            verifiedListingVideoPhotos(intent,reply(row(rel)),receipts))
        assertNull(verifiedListingVideoPhotos(intent,reply(row(listOf(a,b))+("user_id" to id(9))),receipts))
        assertNull(verifiedListingVideoPhotos(intent,reply(row(listOf(a,b))+("reserved_quantity" to 1L)),receipts))
        val other=begin(pending(id(9)))
        for(bad in listOf(emptyList(),listOf(receipts[0]),listOf(receipts[0],receipts[0]),
            listOf(receipts[0],objectProof(other,p1))))assertNull(
            verifiedListingVideoPhotos(intent,reply(row(listOf(a,b))),bad))
        assertNull(verifiedListingVideoPhotos(other,reply(row(listOf(a,b))),receipts))
        val ready=intent.observePhotos(proof)
        assertNull(verifiedListingVideoPhotos(ready,reply(row(listOf(a,b))),receipts))
        assertFails{other.observePhotos(proof)}
        // Old raw v2 cannot be decoded into a v3 intent used by the classifier.
        assertFails{ListingVideoPhotoPhaseV3.decode(intent.original.encode(),scope,intent.key)}
    }

    @Test fun v3IntentAndReadyRoundTripWithoutReinterpretingHeldV2() {
        val original=pending()
        val originalRaw=original.encode()
        val intent=begin(original)
        assertEquals(ListingVideoPhotoResumePolicy.READ_PHOTOS_ONLY,intent.resumePolicy())
        assertTrue(intent.rowIds.isEmpty())
        assertEquals(original.key,intent.key)
        val ready=intent.observePhotos(exact(intent))
        assertEquals(ListingVideoPhotoResumePolicy.HELD_READY_FOR_NEXT_STAGE,ready.resumePolicy())
        assertEquals(listOf(id(7),id(8)),ready.rowIds)
        for(phase in listOf(intent,ready)){
            val decoded=ListingVideoPhotoPhaseV3.decode(phase.encode(),scope,original.key)
            assertEquals(phase.encode(),decoded.encode())
            assertEquals(originalRaw,decoded.original.encode())
            assertEquals(manifest.photos,decoded.manifest.photos)
            assertFails{ListingVideoJournalV2.decode(phase.encode(),scope,original.key)}
        }
        assertFails{ListingVideoPhotoPhaseV3.decode(originalRaw,scope,original.key)}
        assertFails{ready.observePhotos(exact(intent))}
        assertFails{intent.observePhotos(exact(begin(pending(id(9)))))}
        assertEquals(originalRaw,original.encode())
    }

    @Test fun v3CorruptionScopeAndFalseReadyAreRejected() {
        val intent=begin()
        val ready=intent.observePhotos(exact(intent))
        val f=unpacked(ready.encode())
        for((index,value) in listOf(0 to "2",1 to "offer",3 to "bad",4 to "PHOTOS_INTENT",
            4 to "UNKNOWN",5 to packed(listOf(id(7))),5 to packed(listOf(id(7),id(7))),5 to packed(listOf("bad",id(8))))){
            val changed=f.toMutableList().also{it[index]=value}
            assertFails{ListingVideoPhotoPhaseV3.decode(packed(changed),scope,intent.key)}
        }
        assertFails{ListingVideoPhotoPhaseV3.decode(ready.encode(),scope.copy(owner=id(9)),intent.key)}
        assertFails{ListingVideoPhotoPhaseV3.decode(ready.encode(),scope.copy(origin="https://other.invalid"),intent.key)}
        assertFails{ListingVideoPhotoPhaseV3.decode(ready.encode(),scope,"l-"+id(9))}
        assertFails{ListingVideoPhotoPhaseV3.decode(ready.encode()+"0:",scope,intent.key)}
    }
}
