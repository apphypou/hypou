package app.hypou.market

import java.io.File
import java.nio.file.Files
import java.security.MessageDigest
import kotlinx.coroutines.runBlocking
import kotlin.test.*

/** Actual local MarketFileStore/owner mutex/private vault, synthetic media and
 * synthetic independent remote receipt shapes. No Android decoder, provider,
 * network, backend or production account. */
class AndroidListingVideoCompletionBridgeTest {
    private fun id(n:Int)="00000000-0000-4000-8000-"+n.toString().padStart(12,'0')
    private val scope=ListingVideoScope("https://fixture.example.invalid",id(1),id(2))
    private val key="l-"+scope.item
    private val video="synthetic video fixture".encodeToByteArray()
    private val photoBytes=byteArrayOf(0xff.toByte(),0xd8.toByte(),1,2,0xff.toByte(),0xd9.toByte())
    private fun digest(bytes:ByteArray)=MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") {
        (it.toInt() and 255).toString(16).padStart(2,'0')
    }
    private val photo=ListingVideoPhotoFingerprint(id(3),0,photoBytes.size,digest(photoBytes))
    private val listing=MarketListing(scope.item,"Câmera","Descrição","Eletrônicos","used","São Paulo",10000,1,
        listOf(MarketPhoto(photo.photoId,false,photo.byteCount)),true)
    private fun reply(images:List<Any?> = emptyList()):MarketReply {
        val row=mapOf("id" to scope.item,"user_id" to scope.owner,"status" to "pending_moderation","deleted_at" to null,
            "name" to listing.name,"description" to listing.detailsText,"location" to listing.location,
            "category" to listing.category,"condition" to listing.condition,"stock_quantity" to 1L,
            "reserved_quantity" to 0L,"market_value" to 10000L,"margin_up" to 15L,"margin_down" to 10L,
            "item_videos" to emptyList<Any?>(),"item_images" to images)
        return MarketReply(200,listOf(row),listOf(row))
    }
    private fun ready(draft:ListingVideoDraft):ListingVideoPhotoPhaseV3 {
        val intended=ListingVideoJournalV2.reserve(scope,draft.uploadId,listing).recordStage(draft).claimItemWrite()
        val pending=intended.observePending(assertNotNull(pendingListingVideoAdmission(scope,listing,reply())))
        val intent=ListingVideoPhotoPhaseV3.begin(pending,ListingVideoPhotoManifest.freeze(scope,listing,listOf(photo)),
            assertNotNull(emptyPendingVideoPhotos(pending,reply())))
        val r=reply(listOf(mapOf("id" to id(4),"item_id" to scope.item,"image_url" to photo.url(scope),
            "position" to 0L,"focal_x" to 50L,"focal_y" to 50L,"focal_scale" to 1L)))
        val objectProof=assertNotNull(verifyListingVideoPhotoObjectMeasured(intent,photo,200,photo.path(scope),"image/jpeg",
            photo.byteCount.toLong(),photo.sha256))
        val ready=intent.observePhotos(assertNotNull(verifiedListingVideoPhotos(intent,r,listOf(objectProof))))
        return ready
    }
    private fun snapshot(w:ListingVideoCompletionReadWitness,ready:ListingVideoPhotoPhaseV3,
        before:ListingVideoCompletionV4?=null):ListingVideoCompletionSnapshot {
        val r=reply(listOf(mapOf("id" to id(4),"item_id" to scope.item,"image_url" to photo.url(scope),
            "position" to 0L,"focal_x" to 50L,"focal_y" to 50L,"focal_scale" to 1L)))
        val proof=assertNotNull(verifyListingVideoCompletionPhotoMeasured(w,ready,photo,200,photo.path(scope),"image/jpeg",
            photo.byteCount.toLong(),photo.sha256))
        return assertNotNull(verifyListingVideoCompletionSnapshot(w,ready,before,r,listOf(proof),false))
    }
    private class NoReplay:MarketReplay {
        override suspend fun priorOffer(requestId:String):String?=error("No network")
        override suspend fun writeListing(listing:MarketListing,journal:MarketProgress?,retry:Boolean):MarketModeration=error("No network")
    }
    private fun <T> fixture(block:suspend (File,MarketFileStore,ListingOwnerConnectionBinding,AndroidListingOwnerOperationCoordinator)->T):T=runBlocking {
        val root=Files.createTempDirectory("listing-v4-local-").toFile()
        try {
            val store=MarketFileStore(root)
            val repo=DurableMarketplace(scope.owner,RemoteMarketplace(scope.owner,scope.origin,MarketTransport{error("No network")}),
                NoReplay(),store,store)
            val binding=ListingOwnerConnectionBinding(scope.origin,scope.owner,store,store){
                runCatching{repo.requireActiveOwner(scope.owner)}.isSuccess
            }
            val coordinator=repo.buildHeldListingOwnerOperation{AndroidListingOwnerOperationCoordinator(binding,store,it)}
            block(root,store,binding,coordinator)
        }finally{check(root.deleteRecursively())}
    }
    @Test fun missingExactPrivateVideoCannotUpgradeV3OrClaimObject()=fixture {_,store,binding,coordinator->
        val draft=ListingVideoDraft(id(5),ListingVideoFormat.MP4,video.size.toLong(),digest(video),true)
        val ready=ready(draft);assertTrue(store.replace(scope.owner,key,null,ready.encode()))
        val result=coordinator.run(scope.item,30_000,{true}){lease->
            val bridge=AndroidListingVideoCompletionBridge(binding,store,lease)
            bridge.begin(ready,snapshot(assertNotNull(bridge.readForBegin(ready)),ready),true)
        }
        assertEquals(ListingVideoCompletionCasResult.Unconfirmed,
            assertIs<ListingOwnerOperationResult.Completed<ListingVideoCompletionCasResult>>(result).value)
        assertEquals(ready.encode(),store.read(scope.owner,key))
    }
    @Test fun exactLocalVaultAndSameOwnerLeaseAreRequiredAndTicketExpiresAtExit()=fixture {root,store,binding,coordinator->
        val vault=AndroidListingVideoVault(root)
        val draft=vault.stage(scope,id(5),ListingVideoFormat.MP4,{video.inputStream()},
            ListingVideoFrameVerifier{_,_->ListingVideoFrameEvidence.Decoded(1,1)})
        val ready=ready(draft)
        assertTrue(store.replace(scope.owner,key,null,ready.encode()))
        val result=coordinator.run(scope.item,30_000,{true}){lease->
            val bridge=AndroidListingVideoCompletionBridge(binding,store,lease)
            val before=assertIs<ListingVideoCompletionCasResult.Advanced>(
                bridge.begin(ready,snapshot(assertNotNull(bridge.readForBegin(ready)),ready),true)).record
            val measured=snapshot(assertNotNull(bridge.readForTransition(before)),ready,before)
            val ticket=assertIs<ListingVideoCompletionCasResult.Claimed>(bridge.claimObjectWrite(before,measured,true)).ticket
            assertFails{bridge.claimObjectWrite(before,measured,true)}
            ticket
        }
        val ticket=assertIs<ListingOwnerOperationResult.Completed<ListingVideoCompletionEffectTicket>>(result).value
        assertNull(ticket.take())
        val stored=ListingVideoCompletionV4.decode(assertNotNull(store.read(scope.owner,key)),scope,key)
        assertEquals(ListingVideoCompletionPhase.OBJECT_INTENT,stored.phase)
        assertTrue(vault.verify(scope,draft))
    }
}
