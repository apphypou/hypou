package app.hypou.market

import kotlinx.coroutines.test.runTest
import kotlin.test.*

/** Dormant mixed v1/v2/v3/v4 inspection and cleanup protection only.
 * Synthetic records/receipts; no actual migration or network/media.
 */
class ListingVideoMixedV4OutboxTest {
    private fun id(n:Int)="00000000-0000-4000-8000-"+n.toString().padStart(12,'0')
    private val owner=id(1)
    private val origin="https://fixture.example.invalid"
    private val sharedUpper="ABCDEF00-0000-4000-8000-000000000004"
    private val shared=sharedUpper.lowercase()
    private val second=id(6)
    private val unique=id(7)
    private val orphan=id(11)
    private val old=MarketListing(id(2),"Câmera","Descrição","Eletrônicos","used","São Paulo",10000,2,
        listOf(MarketPhoto(sharedUpper,false,12),MarketPhoto(second,false,12),MarketPhoto(unique,false,12),MarketPhoto(orphan,false,12)),true)
    private val video=old.copy(id=id(3),name="Filmadora",photos=listOf(MarketPhoto(shared,false,12)))
    private val olderVideo=old.copy(id=id(8),name="Outra câmera",photos=listOf(MarketPhoto(second,false,12)))
    private val completingVideo=old.copy(id=id(12),name="Vídeo em conclusão",photos=listOf(MarketPhoto(unique,false,12)))
    private val completionKey="l-"+completingVideo.id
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
    private fun response(scope:ListingVideoScope,listing:MarketListing,images:Any?,videos:List<Any?> = emptyList(),status:String="pending_moderation"):MarketReply{
        val row=mapOf("id" to scope.item,"user_id" to scope.owner,"status" to status,"deleted_at" to null,
            "name" to listing.name,"description" to listing.detailsText,"location" to listing.location,
            "category" to listing.category,"condition" to listing.condition,
            "stock_quantity" to listing.stock.toLong(),"reserved_quantity" to 0L,"market_value" to listing.priceCents.toLong(),
            "margin_up" to listing.marginUp.toLong(),"margin_down" to listing.marginDown.toLong(),
            "item_videos" to videos,"item_images" to images)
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

    private fun v4(recordOwner:String=owner,recordOrigin:String=origin):List<ListingVideoCompletionV4> {
        val scope=ListingVideoScope(recordOrigin,recordOwner,completingVideo.id)
        val draft=ListingVideoDraft(id(13),ListingVideoFormat.MP4,1024,"b".repeat(64),true)
        val empty=response(scope,completingVideo,emptyList<Any?>())
        val pending=ListingVideoJournalV2.reserve(scope,draft.uploadId,completingVideo).recordStage(draft).claimItemWrite()
            .observePending(assertNotNull(pendingListingVideoAdmission(scope,completingVideo,empty)))
        val fingerprint=ListingVideoPhotoFingerprint(unique,0,12,"a".repeat(64))
        val manifest=ListingVideoPhotoManifest.freeze(scope,completingVideo,listOf(fingerprint))
        val intent=ListingVideoPhotoPhaseV3.begin(pending,manifest,assertNotNull(emptyPendingVideoPhotos(pending,empty)))
        val image=mapOf("id" to id(14),"item_id" to scope.item,"image_url" to fingerprint.url(scope),
            "position" to 0L,"focal_x" to 50L,"focal_y" to 50L,"focal_scale" to 1L)
        val photoProof=assertNotNull(verifyListingVideoPhotoObjectMeasured(intent,fingerprint,
            200,fingerprint.path(scope),"image/jpeg",12,fingerprint.sha256))
        val photoReply=response(scope,completingVideo,listOf(image))
        val photos= intent.observePhotos(assertNotNull(verifiedListingVideoPhotos(intent,photoReply,listOf(photoProof))))
        val local=Local(recordOwner)
        local.records[completionKey]=photos.encode()
        val cas=ListingVideoCompletionV4Cas(scope,local){true}
        fun witness(before:ListingVideoCompletionV4?=null)=assertNotNull(
            if(before==null)cas.readForBegin(photos) else cas.readForTransition(before))
        fun photoMeasured(w:ListingVideoCompletionReadWitness)=assertNotNull(
            verifyListingVideoCompletionPhotoMeasured(w,photos,fingerprint,200,fingerprint.path(scope),"image/jpeg",
                12,fingerprint.sha256))
        fun snapshot(w:ListingVideoCompletionReadWitness,before:ListingVideoCompletionV4?=null,
            present:MarketReply?=null,moderation:ListingVideoCompletionModerationReceipt?=null)=assertNotNull(
            verifyListingVideoCompletionSnapshot(w,photos,before,present ?:photoReply,listOf(photoMeasured(w)),
                present!=null,if(present!=null)id(15) else null,moderation))
        fun objectProof(w:ListingVideoCompletionReadWitness,before:ListingVideoCompletionV4)=assertNotNull(
            verifyListingVideoCompletionObjectMeasured(w,before,200,scope.proposedPath(draft),draft.format.mime,draft.byteCount,draft.sha256))
        fun advanced(result:ListingVideoCompletionCasResult)=assertIs<ListingVideoCompletionCasResult.Advanced>(result).record
        fun claimed(result:ListingVideoCompletionCasResult)=assertNotNull(assertIs<ListingVideoCompletionCasResult.Claimed>(result).ticket.take())
        val first=advanced(cas.begin(photos,snapshot(witness()),true))
        val plan=first.plan
        var w=witness(first)
        val objectIntent=claimed(cas.claimObjectWrite(first,snapshot(w,first),true))
        w=witness(objectIntent)
        val objectObserved=advanced(cas.observeObject(objectIntent,snapshot(w,objectIntent),objectProof(w,objectIntent)))
        w=witness(objectObserved)
        val rowIntent=claimed(cas.claimRowWrite(objectObserved,snapshot(w,objectObserved),objectProof(w,objectObserved),true))
        val video=mapOf("id" to id(15),"user_id" to scope.owner,"item_id" to scope.item,
            "video_url" to plan.newUrl,"thumbnail_url" to plan.thumbnailUrl)
        val presentReply=response(scope,completingVideo,listOf(image),listOf(video))
        w=witness(rowIntent)
        val rowObserved=advanced(cas.observeRow(rowIntent,snapshot(w,rowIntent,presentReply),objectProof(w,rowIntent)))
        w=witness(rowObserved)
        val moderationIntent=claimed(cas.claimModeration(rowObserved,snapshot(w,rowObserved,presentReply),objectProof(w,rowObserved),true))
        w=witness(moderationIntent)
        val m=mapOf("status" to "pending_moderation","moderation_reason" to null,"moderation_reason_code" to null,"queued" to true)
        val moderation=assertNotNull(verifyListingVideoCompletionModeration(w,moderationIntent,
            MarketRequest("POST","rest/v1/rpc/my_item_moderation_receipt",body=mapOf("p_item_id" to scope.item)),
            MarketReply(200,listOf(m),listOf(m))))
        val terminal=snapshot(w,moderationIntent,presentReply,moderation)
        val done=advanced(cas.observeModeration(moderationIntent,moderation,terminal,objectProof(w,moderationIntent)))
        return listOf(first,objectIntent,objectObserved,rowIntent,rowObserved,moderationIntent,done)
    }

    @Test fun allSevenV4PhasesAreHeldBesideV1V2V3AndNeverUseOrdinaryMutation()=runTest {
        for(stage in v4()){
            val local=Local(owner);val replay=Replay();val s=service(local,replay)
            s.save(old);local.records[v2Key]=v2();local.records[videoKey]=v3(true);local.records[completionKey]=stage.encode()
            val before=local.records.toMap();val writes=local.writes
            val rows=s.pending().associateBy{it.key}
            assertEquals(4,rows.size)
            assertEquals(MarketPendingAttempt(oldKey,"listing","Câmera",true,true),rows[oldKey])
            assertEquals(MarketPendingAttempt(v2Key,"listing-video","Vídeo reservado: Outra câmera",false,true),rows[v2Key])
            assertEquals(MarketPendingAttempt(videoKey,"listing-video","Fotos de vídeo reservadas: Filmadora",false,true),rows[videoKey])
            assertEquals(MarketPendingAttempt(completionKey,"listing-video","Conclusão de vídeo reservada: Vídeo em conclusão",false,true),rows[completionKey])
            assertFails{s.save(completingVideo)}
            assertFails{s.resume(completionKey,true)}
            assertFails{s.acknowledge(completionKey)}
            assertEquals(before,local.records);assertEquals(writes,local.writes)
            assertEquals(1,replay.calls.size);assertTrue(local.removed.isEmpty())
        }
    }
    @Test fun v1AcknowledgementRetainsAllSharedV2V3V4JpegsIncludingTerminal()=runTest {
        for(stage in listOf(v4().first(),v4().last())){
            val local=Local(owner);val replay=Replay();val s=service(local,replay)
            s.save(old);local.records[v2Key]=v2();local.records[videoKey]=v3(true);local.records[completionKey]=stage.encode()
            s.acknowledge(oldKey)
            assertNull(local.records[oldKey]);assertEquals(v2(),local.records[v2Key])
            assertEquals(v3(true),local.records[videoKey]);assertEquals(stage.encode(),local.records[completionKey])
            assertEquals(listOf(orphan),local.removed);assertEquals(1,replay.calls.size)
        }
    }
    @Test fun v1FreshRevisionKeepsV4PhotoRefsAndOldCanonicalProtection()=runTest {
        val local=Local(owner);val replay=Replay();val s=service(local,replay)
        val stage=v4().last();s.save(old);local.records[v2Key]=v2();local.records[videoKey]=v3();local.records[completionKey]=stage.encode()
        val revision=Revision(old.id,"active",0,old.fields().mapValues{it.value.toString()},
            old.photos.map{MarketRules.uuid(it.id)})
        val edit=old.copy(name="Editado",photos=listOf(MarketPhoto(id(16),false,12)),editing=true,editContext=revision.token())
        assertEquals("queued",s.save(edit).state)
        assertEquals(listOf(old to false,edit to false),replay.calls)
        assertEquals(listOf(orphan),local.removed);assertEquals(v2(),local.records[v2Key])
        assertEquals(v3(),local.records[videoKey]);assertEquals(stage.encode(),local.records[completionKey])
    }
    @Test fun malformedForeignWrongKeyOrInvalidNestedV3BlocksInventoryAndEveryCleanup()=runTest {
        val stage=v4().last();val raw=stage.encode()
        val fields=unpacked(raw).toMutableList()
        val nested=unpacked(fields[2]).toMutableList()
        nested[5]=packed(listOf(id(14),id(14)));fields[2]=packed(nested)
        val invalid=packed(fields)
        val variants=listOf(completionKey to "1:4broken",completionKey to v4(recordOwner=id(99)).last().encode(),
            completionKey to v4(recordOrigin="https://foreign.invalid").last().encode(),"l-"+id(17) to raw,
            completionKey to invalid,completionKey to raw+"0:")
        for((key,bad) in variants){
            val local=Local(owner);val replay=Replay();val s=service(local,replay)
            s.save(old);local.records[key]=bad
            val before=local.records.toMap();val writes=local.writes
            assertFails{s.pending()};assertFails{s.acknowledge(oldKey)}
            assertEquals(before,local.records);assertEquals(writes,local.writes)
            assertTrue(local.removed.isEmpty());assertEquals(1,replay.calls.size)
        }
    }
    @Test fun defaultOptOutAndRetiredOrVanishedV4ReadFailClosedWithoutCleanup()=runTest {
        val stage=v4().last()
        for(mode in listOf("optout","retired","vanished")){
            val local=Local(owner);val replay=Replay();val s=service(local,replay,mode!="optout")
            s.save(old);local.records[completionKey]=stage.encode()
            val before=local.records.toMap();val writes=local.writes
            local.readHook={key->if(key==completionKey)when(mode){
                "retired"->s.closeProposalSession()
                "vanished"->local.records.remove(completionKey)
            }}
            assertFails{s.acknowledge(oldKey)}
            assertEquals(before[oldKey],local.records[oldKey]);assertEquals(writes,local.writes)
            assertTrue(local.removed.isEmpty());assertEquals(1,replay.calls.size)
        }
    }
}
