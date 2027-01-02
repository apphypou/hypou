package app.hypou.market

import kotlin.test.*

class ListingVideoCompletionV4Test {
    private fun id(n:Int)="00000000-0000-4000-8000-"+n.toString().padStart(12,'0')
    private val scope=ListingVideoScope("https://fixture.example.invalid",id(1),id(2))
    private val listing=MarketListing(scope.item,"Câmera","Descrição","Eletrônicos","used","São Paulo",10000,2,
        listOf(MarketPhoto(id(4),false,12),MarketPhoto(id(5),false,16)),true)
    private val p0=ListingVideoPhotoFingerprint(id(4),0,12,"a".repeat(64))
    private val p1=ListingVideoPhotoFingerprint(id(5),1,16,"b".repeat(64))
    private val manifest=ListingVideoPhotoManifest.freeze(scope,listing,listOf(p0,p1))
    private fun image(photo:ListingVideoPhotoFingerprint,rowId:String):Map<String,Any?> = mapOf(
        "id" to rowId,"item_id" to scope.item,"image_url" to photo.url(scope),
        "position" to photo.position.toLong(),"focal_x" to 50.0,"focal_y" to 50L,"focal_scale" to 1)
    private fun row(images:List<Any?> = listOf(image(p1,id(8)),image(p0,id(7))),
        videos:List<Any?> = emptyList(),status:String="pending_moderation"):Map<String,Any?> = mapOf(
        "id" to scope.item,"user_id" to scope.owner,"status" to status,"deleted_at" to null,
        "name" to "Câmera","description" to "Descrição","location" to "São Paulo","category" to "Eletrônicos",
        "condition" to "used","stock_quantity" to 2L,"reserved_quantity" to 0L,"market_value" to 10000L,
        "margin_up" to 15L,"margin_down" to 10L,"item_videos" to videos,"item_images" to images)
    private fun reply(r:Map<String,Any?> = row())=MarketReply(200,listOf(r),listOf(r))
    private fun ready(upload:String=id(6)):ListingVideoPhotoPhaseV3 {
        val draft=ListingVideoDraft(upload,ListingVideoFormat.MP4,1024,"c".repeat(64),true)
        val reserve=ListingVideoJournalV2.reserve(scope,upload,listing).recordStage(draft).claimItemWrite()
        val initial=reply(row(images=emptyList()))
        val pending=reserve.observePending(assertNotNull(pendingListingVideoAdmission(scope,listing,initial)))
        val intent=ListingVideoPhotoPhaseV3.begin(pending,manifest,assertNotNull(emptyPendingVideoPhotos(pending,initial)))
        return intent.observePhotos(assertNotNull(verifiedListingVideoPhotos(intent,reply(),receipts(intent))))
    }
    private fun receipts(intent:ListingVideoPhotoPhaseV3)=listOf(p0,p1).map { photo->
        assertNotNull(verifyListingVideoPhotoObjectMeasured(intent,photo,200,photo.path(scope),"image/jpeg",
            photo.byteCount.toLong(),photo.sha256))
    }
    private fun video(ready:ListingVideoPhotoPhaseV3,id:String=id(9)):Map<String,Any?> {
        val plan=listingVideoCompletionPlan(ready)
        return mapOf("id" to id,"user_id" to scope.owner,"item_id" to scope.item,
            "video_url" to plan.newUrl,"thumbnail_url" to plan.thumbnailUrl)
    }
    private inner class Journal(var raw:String?):MarketJournalStorage {
        var writes=0;var reads=0;var lostAck=false;var tamper=false;var cancelRead=false
        var afterReplace:()->Unit={}
        override fun keys(owner:String)=if(raw==null)emptyList() else listOf("l-"+scope.item)
        override fun read(owner:String,key:String):String? {
            check(owner==scope.owner && key=="l-"+scope.item);reads++;if(cancelRead)throw kotlinx.coroutines.CancellationException("synthetic");return if(tamper)"invalid" else raw
        }
        override fun replace(owner:String,key:String,expected:String?,next:String?):Boolean {
            check(owner==scope.owner && key=="l-"+scope.item)
            check(next!=null);writes++
            if(expected!=raw)return false
            raw=next;afterReplace()
            if(lostAck)error("lost CAS acknowledgement")
            return true
        }
    }
    private inner class Flow(val photos:ListingVideoPhotoPhaseV3=ready()) {
        var live=true;var currentHook:()->Unit={}
        val journal=Journal(photos.encode())
        val cas=ListingVideoCompletionV4Cas(scope,journal){currentHook();live}
        fun witness(before:ListingVideoCompletionV4?=null)=assertNotNull(
            if(before==null)cas.readForBegin(photos) else cas.readForTransition(before))
        fun objects(w:ListingVideoCompletionReadWitness)=listOf(p0,p1).map{photo->
            assertNotNull(verifyListingVideoCompletionPhotoMeasured(w,photos,photo,200,photo.path(scope),"image/jpeg",
                photo.byteCount.toLong(),photo.sha256))
        }
        fun snapshot(w:ListingVideoCompletionReadWitness,before:ListingVideoCompletionV4?=null,expectVideo:Boolean=false,
            status:String="pending_moderation",rowId:String=id(9),moderation:ListingVideoCompletionModerationReceipt?=null)=
            assertNotNull(verifyListingVideoCompletionSnapshot(w,photos,before,reply(row(videos=if(expectVideo)listOf(video(photos,rowId))else emptyList(),status=status)),
                objects(w),expectVideo,if(expectVideo)rowId else null,moderation))
        fun objectProof(w:ListingVideoCompletionReadWitness,before:ListingVideoCompletionV4):ListingVideoCompletionObjectReceipt {
            val plan=before.plan
            return assertNotNull(verifyListingVideoCompletionObjectMeasured(w,before,200,scope.proposedPath(plan.draft),
                plan.draft.format.mime,plan.draft.byteCount,plan.draft.sha256))
        }
        fun moderation(w:ListingVideoCompletionReadWitness,before:ListingVideoCompletionV4,status:String,queued:Boolean):ListingVideoCompletionModerationReceipt {
            val r=mapOf("status" to status,"moderation_reason" to null,"moderation_reason_code" to null,"queued" to queued)
            return assertNotNull(verifyListingVideoCompletionModeration(w,before,MarketRequest("POST","rest/v1/rpc/my_item_moderation_receipt",
                body=mapOf("p_item_id" to scope.item)),MarketReply(200,listOf(r),listOf(r))))
        }
        fun advanced(result:ListingVideoCompletionCasResult)=assertIs<ListingVideoCompletionCasResult.Advanced>(result).record
        fun claimed(result:ListingVideoCompletionCasResult)=assertNotNull(assertIs<ListingVideoCompletionCasResult.Claimed>(result).ticket.take())
        fun begin()=advanced(cas.begin(photos,snapshot(witness()),true))
        fun objectIntent(before:ListingVideoCompletionV4):ListingVideoCompletionV4 {
            val w=witness(before);return claimed(cas.claimObjectWrite(before,snapshot(w,before),true))
        }
        fun objectObserved(before:ListingVideoCompletionV4):ListingVideoCompletionV4 {
            val w=witness(before);return advanced(cas.observeObject(before,snapshot(w,before),objectProof(w,before)))
        }
        fun rowIntent(before:ListingVideoCompletionV4):ListingVideoCompletionV4 {
            val w=witness(before);return claimed(cas.claimRowWrite(before,snapshot(w,before),objectProof(w,before),true))
        }
        fun rowObserved(before:ListingVideoCompletionV4):ListingVideoCompletionV4 {
            val w=witness(before);return advanced(cas.observeRow(before,snapshot(w,before,true),objectProof(w,before)))
        }
        fun moderationIntent(before:ListingVideoCompletionV4):ListingVideoCompletionV4 {
            val w=witness(before);return claimed(cas.claimModeration(before,snapshot(w,before,true),objectProof(w,before),true))
        }
        fun beforeModeration()=moderationIntent(rowObserved(rowIntent(objectObserved(objectIntent(begin())))))
    }
    @Test fun exactFallbackAndAllPhasesRetainImmutableV3Manifest() {
        val f=Flow();val p=f.photos
        val start=f.begin()
        assertEquals(p0.url(scope),start.plan.thumbnailUrl);assertNull(start.plan.expected)
        assertEquals(scope.proposedUrl(start.plan.draft),start.plan.newUrl)
        val oi=f.objectIntent(start);val oo=f.objectObserved(oi);val ri=f.rowIntent(oo)
        val ro=f.rowObserved(ri);val mi=f.moderationIntent(ro)
        val w=f.witness(mi);val rec=f.moderation(w,mi,"pending_moderation",true)
        val done=f.advanced(f.cas.observeModeration(mi,rec,f.snapshot(w,mi,true,moderation=rec),f.objectProof(w,mi)))
        val stages=listOf(start,oi,oo,ri,ro,mi,done)
        assertEquals(ListingVideoCompletionPhase.entries,stages.map{it.phase})
        assertEquals(listOf(ListingVideoCompletionResume.EXPLICIT_CONTINUE,ListingVideoCompletionResume.READ_OBJECT_ONLY,
            ListingVideoCompletionResume.EXPLICIT_CONTINUE,ListingVideoCompletionResume.READ_ROW_ONLY,
            ListingVideoCompletionResume.EXPLICIT_CONTINUE,ListingVideoCompletionResume.READ_MODERATION_ONLY,
            ListingVideoCompletionResume.TERMINAL),stages.map{it.resumePolicy()})
        for(stage in stages){
            val restored=ListingVideoCompletionV4.decode(stage.encode(),scope,p.key)
            assertEquals(stage.encode(),restored.encode());assertEquals(p.encode(),restored.photos.encode())
            assertEquals(listOf(id(7),id(8)),restored.photos.rowIds)
            assertEquals(listOf(p0,p1),restored.photos.manifest.photos)
        }
        assertEquals("queued",done.moderation?.state);assertEquals(7,f.journal.writes)
    }
    @Test fun freshSnapshotRejectsPhotoRowReplacementMissingBytesOrOwnerChange() {
        val f=Flow();val p=f.photos;val w=f.witness();val objects=f.objects(w);val good=row()
        for(bad in listOf(good+("user_id" to id(99)),good+("reserved_quantity" to 1L),
            good+("market_value" to 10001L),good+("status" to "active"),
            good+("item_images" to listOf(image(p0,id(10)),image(p1,id(8)))),
            good+("item_images" to listOf(image(p0,id(7)),image(p1,id(7)))),
            good-"item_images",good-"item_videos",good+("item_videos" to listOf(video(p))))) {
            assertNull(verifyListingVideoCompletionSnapshot(w,p,null,reply(bad),objects,false))
        }
        val other=Flow(ready(id(11)));val wrong=other.objects(other.witness())
        for(bad in listOf(emptyList(),listOf(objects[0]),listOf(objects[0],objects[0]),wrong)){
            assertNull(verifyListingVideoCompletionSnapshot(w,p,null,reply(),bad,false))
        }
    }
    @Test fun presentSnapshotRequiresExactOwnedVideoAndCanonicalFirstPhoto() {
        val f=Flow();val p=f.photos;val before=f.rowIntent(f.objectObserved(f.objectIntent(f.begin())))
        val w=f.witness(before);val objects=f.objects(w);val v=video(p)
        assertNotNull(verifyListingVideoCompletionSnapshot(w,p,before,reply(row(videos=listOf(v))),objects,true,id(9)))
        for(bad in listOf(v+("thumbnail_url" to p1.url(scope)),v+("thumbnail_url" to null),v+("thumbnail_url" to p0.url(scope)+"?x=1"),
            v+("user_id" to id(99)),v+("item_id" to id(99)),v+("video_url" to v["video_url"].toString()+"?token=x"),
            v+("id" to id(10)),v-"thumbnail_url")) {
            assertNull(verifyListingVideoCompletionSnapshot(w,p,before,reply(row(videos=listOf(bad))),objects,true,id(9)))
        }
        assertNull(verifyListingVideoCompletionSnapshot(w,p,before,reply(row(videos=listOf(v,v))),objects,true))
        assertNull(pendingListingVideoAdmission(scope,listing,reply(row(videos=listOf(v))),listingVideoCompletionPlan(p)))
    }
    @Test fun phaseTransitionsRejectCrossPlanProofAndNeverReclaimRestoredIntent() {
        val f=Flow();val start=f.begin();val foreign=Flow(ready(id(11)))
        val foreignStart=foreign.begin()
        val w=f.witness(start);val own=f.snapshot(w,start)
        assertFails{f.cas.claimObjectWrite(start,foreign.snapshot(foreign.witness(foreignStart),foreignStart),true)}
        val oi=f.objectIntent(start)
        assertFalse(w.isCurrent());assertFails{oi.claimObjectWrite(own)}
        val restored=ListingVideoCompletionV4.decode(oi.encode(),scope,f.photos.key)
        assertEquals(ListingVideoCompletionResume.READ_OBJECT_ONLY,restored.resumePolicy())
        val w2=f.witness(restored)
        assertFails{f.cas.claimObjectWrite(restored,f.snapshot(w2,restored),true)}
        val oo=f.objectObserved(restored);val ri=f.rowIntent(oo);val ro=f.rowObserved(ri)
        val w3=f.witness(ro)
        assertFails{f.cas.claimModeration(ro,f.snapshot(w3,ro,true,rowId=id(10)),f.objectProof(w3,ro),true)}
        val mi=f.moderationIntent(ro);val w4=f.witness(mi)
        assertFails{f.cas.claimModeration(mi,f.snapshot(w4,mi,true),f.objectProof(w4,mi),true)}
    }
    @Test fun terminalRequiresRealReceiptExactStatusRowsPhotosAndSameVideoBytes() {
        for((status,queued,state) in listOf(Triple("pending_moderation",true,"queued"),
            Triple("active",false,"approved"),Triple("rejected",false,"rejected"))) {
            val f=Flow();val p=f.photos;val mi=f.beforeModeration();val w=f.witness(mi)
            val rec=f.moderation(w,mi,status,queued);val objects=f.objects(w);val o=f.objectProof(w,mi)
            val r=reply(row(videos=listOf(video(p)),status=status))
            val terminal=assertNotNull(verifyListingVideoCompletionSnapshot(w,p,mi,r,objects,true,id(9),rec))
            assertNull(verifyListingVideoCompletionSnapshot(w,p,mi,reply(row(videos=listOf(video(p,id(10))),status=status)),objects,true,id(9),rec))
            assertNull(verifyListingVideoCompletionSnapshot(w,p,mi,r,listOf(objects[0]),true,id(9),rec))
            val wrongStatus=if(status=="active")"rejected" else "active"
            assertNull(verifyListingVideoCompletionSnapshot(w,p,mi,reply(row(videos=listOf(video(p)),status=wrongStatus)),objects,true,id(9),rec))
            if(status=="pending_moderation")assertFails{f.cas.observeModeration(mi,rec,f.snapshot(w,mi,true),o)}
            val other=f.witness(mi);assertFails{f.cas.observeModeration(mi,rec,terminal,f.objectProof(other,mi))}
            assertFails{f.cas.observeModeration(mi,rec,terminal,o)}
            val latest=f.witness(mi);val newer=f.moderation(latest,mi,status,queued)
            val fresh=f.snapshot(latest,mi,true,status=status,moderation=newer)
            assertEquals(state,f.advanced(f.cas.observeModeration(mi,newer,fresh,f.objectProof(latest,mi))).moderation?.state)
        }
    }
    @Test fun crossPhaseCrossReadAndCrossCasReceiptsCannotAdvanceEvenWithSameRaw() {
        val f=Flow();val p=f.photos
        val initialWitness=f.witness();val initial=f.snapshot(initialWitness);val oldObjects=f.objects(initialWitness)
        val start=f.advanced(f.cas.begin(p,initial,true))
        assertFalse(initialWitness.isCurrent())
        assertFails{start.claimObjectWrite(initial)}
        val w=f.witness(start)
        assertNull(verifyListingVideoCompletionSnapshot(w,p,start,reply(),oldObjects,false))
        val other=ListingVideoCompletionV4Cas(scope,f.journal){true};val foreignWitness=assertNotNull(other.readForTransition(start))
        assertFails{f.cas.claimObjectWrite(start,f.snapshot(foreignWitness,start),true)}
        val oi=f.objectIntent(start)
        val a=f.witness(oi)
        val one=f.snapshot(a,oi);val oldSamePhase=f.objectProof(a,oi);val oldPhotos=f.objects(a)
        val b=f.witness(oi);val different=f.objectProof(b,oi)
        assertFalse(a.isCurrent())
        assertNull(verifyListingVideoCompletionSnapshot(a,p,oi,reply(),f.objects(b),false))
        assertNull(verifyListingVideoCompletionSnapshot(b,p,oi,reply(),oldPhotos,false))
        assertFails{f.cas.observeObject(oi,one,different)}
        assertFails{f.cas.observeObject(oi,one,oldSamePhase)}
        val c=f.witness(oi);val fresh=f.snapshot(c,oi)
        val oldObject=f.objectProof(c,oi)
        val oo=f.advanced(f.cas.observeObject(oi,fresh,oldObject))
        val next=f.witness(oo);val current=f.snapshot(next,oo)
        assertFails{f.cas.claimRowWrite(oo,current,oldObject,true)}
        val latest=f.witness(oo)
        assertEquals(ListingVideoCompletionPhase.ROW_INTENT,f.claimed(f.cas.claimRowWrite(oo,f.snapshot(latest,oo),f.objectProof(latest,oo),true)).phase)
    }
    @Test fun sameKeyCasClaimsOnceAndRestoredIntentNeverIssuesAnotherTicket() {
        val f=Flow();val begun=f.begin();val w=f.witness(begun);val snapshot=f.snapshot(w,begun)
        assertFails{f.cas.claimObjectWrite(begun,snapshot,false)}
        val latest=f.witness(begun)
        val ticket=assertIs<ListingVideoCompletionCasResult.Claimed>(f.cas.claimObjectWrite(begun,f.snapshot(latest,begun),true)).ticket
        val restored=ListingVideoCompletionV4.decode(checkNotNull(f.journal.raw),scope,f.photos.key)
        assertEquals(ListingVideoCompletionResume.READ_OBJECT_ONLY,restored.resumePolicy())
        assertEquals(restored.encode(),ticket.take()?.encode());assertNull(ticket.take())
        assertFails{f.cas.claimObjectWrite(restored,f.snapshot(f.witness(restored),restored),true)}
        assertFails{f.cas.claimObjectWrite(begun,snapshot,true)}
        assertEquals(2,f.journal.writes)
    }
    @Test fun restoredReadAttemptExpiresAnUntakenFreshEffectTicket() {
        val f=Flow();val before=f.begin();val w=f.witness(before)
        val ticket=assertIs<ListingVideoCompletionCasResult.Claimed>(f.cas.claimObjectWrite(before,f.snapshot(w,before),true)).ticket
        val restored=ListingVideoCompletionV4.decode(checkNotNull(f.journal.raw),scope,f.photos.key)
        assertNotNull(f.cas.readForTransition(restored))
        assertNull(ticket.take());assertNull(ticket.take())
        assertEquals(2,f.journal.writes)
    }
    @Test fun reentrantReadDuringCommitCannotMintOrDispatchStaleAuthority() {
        val f=Flow();val before=f.begin();val witness=f.witness(before);val snapshot=f.snapshot(witness,before)
        var calls=0;var attempted=false
        f.currentHook={
            // The reducer validates the witness through two current checks.
            // Reenter at the subsequent commit-specific current check.
            if(++calls==3){attempted=true;assertNull(f.cas.readForTransition(before))}
        }
        assertEquals(ListingVideoCompletionCasResult.Unconfirmed,f.cas.claimObjectWrite(before,snapshot,true))
        f.currentHook={}
        assertTrue(attempted);assertEquals(before.encode(),f.journal.raw);assertEquals(1,f.journal.writes)
        val fresh=f.witness(before);val measured=f.snapshot(fresh,before)
        f.journal.afterReplace={
            attempted=true
            val stored=ListingVideoCompletionV4.decode(checkNotNull(f.journal.raw),scope,f.photos.key)
            assertNull(f.cas.readForTransition(stored))
        }
        assertEquals(ListingVideoCompletionCasResult.Unconfirmed,f.cas.claimObjectWrite(before,measured,true))
        assertEquals(2,f.journal.writes)
        assertEquals(ListingVideoCompletionPhase.OBJECT_INTENT,
            ListingVideoCompletionV4.decode(checkNotNull(f.journal.raw),scope,f.photos.key).phase)
    }
    @Test fun lostCasReadbackOrRetiredLeaseNeverGrantsEffectAndNeverRollsBack() {
        for(mode in listOf("lost","tamper","retire")){
            val f=Flow();val before=f.begin();val w=f.witness(before);val snapshot=f.snapshot(w,before)
            when(mode){
                "lost"->f.journal.lostAck=true
                "tamper"->f.journal.afterReplace={f.journal.tamper=true}
                "retire"->f.journal.afterReplace={f.live=false}
            }
            assertEquals(ListingVideoCompletionCasResult.Unconfirmed,f.cas.claimObjectWrite(before,snapshot,true))
            val stored=ListingVideoCompletionV4.decode(checkNotNull(f.journal.raw),scope,f.photos.key)
            assertEquals(ListingVideoCompletionPhase.OBJECT_INTENT,stored.phase);assertEquals(2,f.journal.writes)
        }
    }
    @Test fun ticketChecksExactCurrentRawAndCannotBeRearmed() {
        val f=Flow();val before=f.begin();val w=f.witness(before)
        val ticket=assertIs<ListingVideoCompletionCasResult.Claimed>(f.cas.claimObjectWrite(before,f.snapshot(w,before),true)).ticket
        f.live=false;assertNull(ticket.take());f.live=true;assertNull(ticket.take())
        val other=Flow();val b=other.begin();val x=other.witness(b)
        val t=assertIs<ListingVideoCompletionCasResult.Claimed>(other.cas.claimObjectWrite(b,other.snapshot(x,b),true)).ticket
        other.journal.raw=b.encode();assertNull(t.take());assertNull(t.take())
    }
    @Test fun canceledOrFailedNewReadNeverRearmsPreviousWitness() {
        val f=Flow();val before=f.begin();val w=f.witness(before)
        val snapshot=f.snapshot(w,before)
        f.journal.cancelRead=true
        assertFailsWith<kotlinx.coroutines.CancellationException>{f.cas.readForTransition(before)}
        f.journal.cancelRead=false
        assertFalse(w.isCurrent())
        assertFails{f.cas.claimObjectWrite(before,snapshot,true)}
        val fresh=f.witness(before)
        f.journal.cancelRead=true
        assertFailsWith<kotlinx.coroutines.CancellationException>{fresh.isCurrent()}
        f.journal.cancelRead=false
        assertFalse(fresh.isCurrent())
        val current=f.witness(before)
        assertEquals(ListingVideoCompletionPhase.OBJECT_INTENT,
            f.claimed(f.cas.claimObjectWrite(before,f.snapshot(current,before),true)).phase)
    }
    @Test fun decoderRejectsScopeCorruptionOldVersionAndImpossibleFields() {
        val f=Flow();val p=f.photos;val raw=f.begin().encode()
        assertFails{ListingVideoCompletionV4.decode(p.encode(),scope,p.key)}
        assertFails{ListingVideoCompletionV4.decode(raw,scope.copy(owner=id(99)),p.key)}
        assertFails{ListingVideoCompletionV4.decode(raw,scope,"l-"+id(99))}
        assertFails{ListingVideoCompletionV4.decode(raw+"0:",scope,p.key)}
        for((index,value) in listOf(0 to "3",1 to "listing",2 to p.original.encode(),
            3 to "ROW_OBSERVED",3 to "DONE",4 to id(9),5 to "queued",6 to "reason")){
            val fields=unpacked(raw).toMutableList();fields[index]=value
            assertFails{ListingVideoCompletionV4.decode(packed(fields),scope,p.key)}
        }
    }
}
