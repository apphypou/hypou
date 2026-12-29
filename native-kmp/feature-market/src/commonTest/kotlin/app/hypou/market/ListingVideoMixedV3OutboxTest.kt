package app.hypou.market

import kotlinx.coroutines.test.runTest
import kotlin.test.*

/** Dormant mixed v1/v2/v3 inspection and cleanup protection only.
 * Synthetic records/receipts; no actual migration or network/media.
 */
class ListingVideoMixedV3OutboxTest {
    private fun id(n:Int)="00000000-0000-4000-8000-"+n.toString().padStart(12,'0')
    private val owner=id(1)
    private val origin="https://fixture.example.invalid"
    private val sharedUpper="ABCDEF00-0000-4000-8000-000000000004"
    private val shared=sharedUpper.lowercase()
    private val second=id(6)
    private val unique=id(7)
    private val old=MarketListing(id(2),"Câmera","Descrição","Eletrônicos","used","São Paulo",10000,2,
        listOf(MarketPhoto(sharedUpper,false,12),MarketPhoto(second,false,12),MarketPhoto(unique,false,12)),true)
    private val video=old.copy(id=id(3),name="Filmadora",photos=listOf(MarketPhoto(shared,false,12)))
    private val olderVideo=old.copy(id=id(8),name="Outra câmera",photos=listOf(MarketPhoto(second,false,12)))
    private val oldKey="l-"+old.id
    private val videoKey="l-"+video.id
    private val v2Key="l-"+olderVideo.id

    private class Local(private val owner:String):MarketJournalStorage,MarketPhotoVault {
        val records=mutableMapOf<String,String>()
        val removed=mutableListOf<String>()
        var writes=0
        var readHook:(String)->Unit={}
        override fun read(owner:String,key:String):String?{assertEquals(this.owner,owner);readHook(key);return records[key]}
        override fun keys(owner:String):List<String>{assertEquals(this.owner,owner);return records.keys.toList()}
        override fun replace(owner:String,key:String,expected:String?,next:String?):Boolean{
            assertEquals(this.owner,owner);writes++
            if(records[key]!=expected)return false
            if(next==null)records.remove(key)else records[key]=next
            return true
        }
        override fun stage(owner:String,id:String,jpeg:ByteArray)=error("No media")
        override fun load(owner:String,id:String):ByteArray{assertEquals(this.owner,owner);return ByteArray(12)}
        override fun remove(owner:String,id:String){assertEquals(this.owner,owner);removed+=id}
    }
    private class Replay:MarketReplay {
        val calls=mutableListOf<Pair<MarketListing,Boolean>>()
        override suspend fun priorOffer(requestId:String):String?=error("No offer")
        override suspend fun writeListing(listing:MarketListing,journal:MarketProgress?,retry:Boolean):MarketModeration{
            calls+=listing to retry
            val p=assertNotNull(journal);p.record("media");p.record("moderation")
            return MarketModeration("queued","Em análise")
        }
    }
    private fun service(local:Local,replay:Replay,bind:Boolean=true):DurableMarketplace {
        val remote=RemoteMarketplace(owner,origin,MarketTransport{error("No network")})
        val s=DurableMarketplace(owner,remote,replay,local,local)
        if(bind)s.bindHeldVideoRecords(origin)
        return s
    }
    private fun response(scope:ListingVideoScope,listing:MarketListing,images:Any?):MarketReply{
        val row=mapOf("id" to scope.item,"user_id" to scope.owner,"status" to "pending_moderation","deleted_at" to null,
            "name" to listing.name,"description" to listing.detailsText,"location" to listing.location,
            "category" to listing.category,"condition" to listing.condition,
            "stock_quantity" to listing.stock.toLong(),"reserved_quantity" to 0L,"market_value" to listing.priceCents.toLong(),
            "margin_up" to listing.marginUp.toLong(),"margin_down" to listing.marginDown.toLong(),
            "item_videos" to emptyList<Any?>(),"item_images" to images)
        return MarketReply(200,listOf(row),listOf(row))
    }
    private fun v2()=ListingVideoJournalV2.reserve(ListingVideoScope(origin,owner,olderVideo.id),id(9),olderVideo).encode()
    private fun v3(ready:Boolean=false,recordOwner:String=owner,recordOrigin:String=origin):String {
        val scope=ListingVideoScope(recordOrigin,recordOwner,video.id)
        val draft=ListingVideoDraft(id(5),ListingVideoFormat.MP4,1024,"b".repeat(64),true)
        val empty=response(scope,video,emptyList<Any?>())
        val pending=ListingVideoJournalV2.reserve(scope,draft.uploadId,video).recordStage(draft).claimItemWrite()
            .observePending(assertNotNull(pendingListingVideoAdmission(scope,video,empty)))
        val fingerprint=ListingVideoPhotoFingerprint(shared,0,12,"a".repeat(64))
        val manifest=ListingVideoPhotoManifest.freeze(scope,video,listOf(fingerprint))
        val intent=ListingVideoPhotoPhaseV3.begin(pending,manifest,assertNotNull(emptyPendingVideoPhotos(pending,empty)))
        if(!ready)return intent.encode()
        val image=mapOf("id" to id(10),"item_id" to scope.item,"image_url" to fingerprint.url(scope),
            "position" to 0L,"focal_x" to 50L,"focal_y" to 50L,"focal_scale" to 1L)
        val objectProof=assertNotNull(verifyListingVideoPhotoObjectMeasured(intent,fingerprint,
            200,fingerprint.path(scope),"image/jpeg",12,fingerprint.sha256))
        val proof=assertNotNull(verifiedListingVideoPhotos(intent,response(scope,video,listOf(image)),listOf(objectProof)))
        return intent.observePhotos(proof).encode()
    }

    @Test fun validV3IntentOrReadyCanBeInspectedBesideV1AndV2WithoutMutation()=runTest {
        for(ready in listOf(false,true)){
            val local=Local(owner);val replay=Replay();val s=service(local,replay)
            s.save(old);local.records[v2Key]=v2();local.records[videoKey]=v3(ready)
            val before=local.records.toMap();val writes=local.writes
            val rows=s.pending().associateBy{it.key}
            assertEquals(3,rows.size)
            assertEquals(MarketPendingAttempt(oldKey,"listing","Câmera",true,true),rows[oldKey])
            assertEquals(MarketPendingAttempt(v2Key,"listing-video","Vídeo reservado: Outra câmera",false,true),rows[v2Key])
            assertEquals(MarketPendingAttempt(videoKey,"listing-video","Fotos de vídeo reservadas: Filmadora",false,true),rows[videoKey])
            assertEquals(before,local.records);assertEquals(writes,local.writes)
            assertEquals(1,replay.calls.size);assertTrue(local.removed.isEmpty())
        }
    }

    @Test fun v3SameKeySaveResumeAndAcknowledgeAlwaysHeldIncludingReady()=runTest {
        for(ready in listOf(false,true)){
            val local=Local(owner);val replay=Replay();val s=service(local,replay)
            val raw=v3(ready);local.records[videoKey]=raw
            assertFalse(s.pending().single().completed)
            assertFails{s.save(video)}
            assertFails{s.resume(videoKey,true)}
            assertFails{s.acknowledge(videoKey)}
            assertEquals(raw,local.records[videoKey]);assertEquals(0,local.writes)
            assertTrue(local.removed.isEmpty());assertTrue(replay.calls.isEmpty())
        }
    }

    @Test fun v1AcknowledgementProtectsRefsSharedWithBothHeldVersions()=runTest {
        val local=Local(owner);val replay=Replay();val s=service(local,replay)
        s.save(old);local.records[v2Key]=v2();local.records[videoKey]=v3(true)
        s.acknowledge(oldKey)
        assertNull(local.records[oldKey]);assertEquals(v2(),local.records[v2Key])
        assertEquals(v3(true),local.records[videoKey]);assertEquals(listOf(unique),local.removed)
        assertEquals(1,replay.calls.size)
    }

    @Test fun v1FreshRevisionCleanupAlsoProtectsCanonicalV3AndV2Refs()=runTest {
        val local=Local(owner);val replay=Replay();val s=service(local,replay)
        s.save(old);local.records[v2Key]=v2();local.records[videoKey]=v3()
        val revision=Revision(old.id,"active",0,old.fields().mapValues{it.value.toString()},
            old.photos.map{MarketRules.uuid(it.id)})
        val edit=old.copy(name="Editado",photos=listOf(MarketPhoto(id(11),false,12)),
            editing=true,editContext=revision.token())
        assertEquals("queued",s.save(edit).state)
        assertEquals(listOf(old to false,edit to false),replay.calls)
        assertEquals(listOf(unique),local.removed);assertEquals(v2(),local.records[v2Key])
        assertEquals(v3(),local.records[videoKey])
    }

    @Test fun malformedForeignWrongKeyOrManifestMismatchBlocksEveryCleanup()=runTest {
        val badManifest=unpacked(v3()).toMutableList()
        val photoFields=unpacked(badManifest[3]).toMutableList()
        photoFields[0]=id(9);badManifest[3]=packed(photoFields)
        val badReady=unpacked(v3(true)).toMutableList()
        badReady[5]=packed(listOf(id(10),id(10)))
        val variants=listOf(videoKey to "1:3broken",videoKey to v3(recordOwner=id(9)),
            videoKey to v3(recordOrigin="https://foreign.invalid"),"l-"+id(11) to v3(),
            videoKey to packed(badManifest),videoKey to packed(badReady))
        for((key,raw) in variants){
            val local=Local(owner);val replay=Replay();val s=service(local,replay)
            s.save(old);local.records[key]=raw
            val before=local.records.toMap();val writes=local.writes
            assertFails{s.pending()}
            assertFails{s.acknowledge(oldKey)}
            assertEquals(before,local.records);assertEquals(writes,local.writes)
            assertTrue(local.removed.isEmpty());assertEquals(1,replay.calls.size)
        }
    }

    @Test fun defaultV1BytesAndOptOutBehaviorRemainUnchanged()=runTest {
        val local=Local(owner);val replay=Replay();val s=service(local,replay,false)
        val simple=old.copy(photos=listOf(MarketPhoto(id(4),false,12)))
        assertEquals("queued",s.save(simple).state)
        val gold="1:17:listing164:36:00000000-0000-4000-8000-0000000000026:Câmera9:Descrição11:Eletrônicos4:used9:São Paulo5:100001:22:102:155:false36:00000000-0000-4000-8000-0000000000045:false2:124:done6:queued10:Em análise"
        assertEquals(gold,local.records[oldKey])
        local.records[videoKey]=v3()
        assertFails{s.pending()}
        assertFails{s.acknowledge(oldKey)}
        assertEquals(gold,local.records[oldKey]);assertTrue(local.removed.isEmpty())
        assertEquals(1,replay.calls.size)
    }

    @Test fun retiredLeaseDuringV3ReadCannotReturnInventoryOrDeleteSharedPhoto()=runTest {
        for(cleanup in listOf(false,true)){
            val local=Local(owner);val replay=Replay();val s=service(local,replay)
            s.save(old);local.records[videoKey]=v3()
            val before=local.records.toMap();val writes=local.writes
            local.readHook={if(it==videoKey)s.closeProposalSession()}
            if(cleanup)assertFails{s.acknowledge(oldKey)} else assertFails{s.pending()}
            assertEquals(before,local.records);assertEquals(writes,local.writes)
            assertTrue(local.removed.isEmpty());assertEquals(1,replay.calls.size)
        }
    }
}
