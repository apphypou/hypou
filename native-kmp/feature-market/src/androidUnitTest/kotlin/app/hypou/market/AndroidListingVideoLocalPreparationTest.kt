package app.hypou.market

import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest
import java.util.concurrent.CountDownLatch
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.*

/** Host-only synthetic bytes and synthetic frame evidence; no real video,
 * Android decoder, Ktor client, provider or backend is executed here.
 */
class AndroidListingVideoLocalPreparationTest {
    private fun id(n:Int)="00000000-0000-4000-8000-"+n.toString().padStart(12,'0')
    private val scope=ListingVideoScope("https://fixture.example.invalid",id(1),id(2))
    private val upload=id(5)
    private val key="l-"+scope.item
    private val listing=MarketListing(scope.item,"Câmera","Descrição","Eletrônicos","used","São Paulo",10000,2,
        listOf(MarketPhoto(id(4),false,12)),true)
    private val video="synthetic preview bytes".encodeToByteArray()
    private val frame=ListingVideoFrameVerifier{_,_->ListingVideoFrameEvidence.Decoded(1,1)}
    private fun digest(bytes:ByteArray)=MessageDigest.getInstance("SHA-256").digest(bytes)
        .joinToString(""){(it.toInt() and 255).toString(16).padStart(2,'0')}
    private fun vaultRoot(root:File)=File(root,"hypou-listing-video-v1")
    private fun committed(root:File)=vaultRoot(root).walkTopDown().filter{it.isDirectory && it.name==upload}.toList()
    private fun <T> fixture(block:suspend (File)->T):T=runBlocking {
        val root=Files.createTempDirectory("listing-local-preparation-test").toFile()
        try{withTimeout(15_000){block(root)}}finally{check(root.deleteRecursively())}
    }
    private class Replay:MarketReplay {
        var calls=0
        var waiting:suspend ()->Unit={}
        override suspend fun priorOffer(requestId:String):String?=error("No offer")
        override suspend fun writeListing(listing:MarketListing,journal:MarketProgress?,retry:Boolean):MarketModeration {
            calls++
            waiting()
            val p=assertNotNull(journal);p.record("media");p.record("moderation")
            return MarketModeration("queued","Synthetic")
        }
    }
    private fun service(store:MarketFileStore,replay:Replay)=DurableMarketplace(scope.owner,
        RemoteMarketplace(scope.owner,scope.origin,MarketTransport{error("No network")}),replay,store,store)
    private fun preparation(root:File,store:MarketFileStore,service:DurableMarketplace,
        decoder:ListingVideoFrameVerifier=frame):AndroidListingVideoLocalPreparation {
        val binding=ListingOwnerConnectionBinding(scope.origin,scope.owner,store,store){
            runCatching{service.requireActiveOwner(scope.owner)}.isSuccess
        }
        return service.buildHeldListingOwnerOperation{actualWrites->
            AndroidListingVideoLocalPreparation(binding,store,actualWrites,AndroidListingVideoVault(root),decoder)
        }
    }
    private fun observed(store:MarketFileStore):ListingVideoJournalV2=
        ListingVideoJournalV2.decode(assertNotNull(store.read(scope.owner,key)),scope,key)
    private fun local(result:ListingOwnerOperationResult<ListingVideoLocalPreparationState>)=
        assertIs<ListingOwnerOperationResult.Completed<ListingVideoLocalPreparationState>>(result).value
    private suspend fun <T> preview(root:File,identity:Any,current:()->Boolean={true},
        opens:()->Unit={},block:suspend (ListingVideoPreviewLease)->T):T=coroutineScope {
        val lease=ListingVideoPreviewLease(root,scope,identity,MutableStateFlow(false),current,this)
        try {
            lease.capture(open={opens();ListingVideoPreviewSource(ListingVideoFormat.MP4,ByteArrayInputStream(video))},
                verifier={frame})
            block(lease)
        }finally{lease.close()}
    }

    @Test fun confirmedReservationBeforeDurableStageUsesExactlyTheVerifiedPreview()=fixture { root ->
        val store=MarketFileStore(root);val replay=Replay();val service=service(store,replay)
        var decodes=0;var opens=0;val identity=Any()
        val stage=preparation(root,store,service,ListingVideoFrameVerifier{file,_->
            decodes++
            val before=observed(store)
            assertEquals(ListingVideoJournalPhase.RESERVED,before.phase)
            assertEquals(upload,before.uploadId)
            assertEquals(digest(video),digest(file.readBytes()))
            ListingVideoFrameEvidence.Decoded(1,1)
        })
        preview(root,identity,opens={opens++}){p->
            assertFalse(vaultRoot(root).exists())
            val result=assertIs<ListingVideoLocalPreparationState.VerifiedStaged>(
                local(stage.reserveAndStageConfirmed(listing,upload,true,p,identity){true}))
            assertEquals(ListingVideoJournalPhase.STAGED,result.record.phase)
            assertEquals(upload,result.record.uploadId)
            val draft=assertNotNull(result.record.staged)
            assertEquals(digest(video),draft.sha256)
            val raw=assertNotNull(store.read(scope.owner,key))
            val inspected=assertIs<ListingVideoLocalPreparationState.VerifiedStaged>(local(stage.inspect(scope.item){true}))
            assertEquals(result.record.encode(),inspected.record.encode())
            assertEquals(raw,store.read(scope.owner,key))
            assertEquals(1,committed(root).size)
            assertEquals(1,opens);assertEquals(1,decodes);assertEquals(0,replay.calls)
        }
    }

    @Test fun consentOrPreviewIdentityMismatchCannotReserveOrStage()=fixture { root ->
        val store=MarketFileStore(root);val replay=Replay();val stage=preparation(root,store,service(store,replay))
        val identity=Any()
        preview(root,identity){p->
            assertFailsWith<IllegalArgumentException>{stage.reserveAndStageConfirmed(listing,upload,false,p,identity){true}}
            assertFailsWith<IllegalArgumentException>{
                stage.reserveAndStageConfirmed(listing.copy(consent=false),upload,true,p,identity){true}}
            assertEquals(ListingOwnerOperationResult.LeaseClosed,
                stage.reserveAndStageConfirmed(listing,upload,true,p,Any()){true})
            assertNull(store.read(scope.owner,key));assertFalse(vaultRoot(root).exists())
            assertEquals(0,replay.calls)
        }
    }

    @Test fun uncapturedOrFailedPreviewCannotCreateReservedTombstone()=fixture { root ->
        val store=MarketFileStore(root);val replay=Replay();val stage=preparation(root,store,service(store,replay))
        val identity=Any()
        coroutineScope {
            val p=ListingVideoPreviewLease(root,scope,identity,MutableStateFlow(false),{true},this)
            try {
                assertEquals(ListingVideoLocalPreparationState.Held,
                    local(stage.reserveAndStageConfirmed(listing,upload,true,p,identity){true}))
                assertNull(store.read(scope.owner,key));assertFalse(vaultRoot(root).exists())
                assertFails {
                    p.capture(open={ListingVideoPreviewSource(ListingVideoFormat.MP4,ByteArrayInputStream(video))},
                        verifier={ListingVideoFrameVerifier{_,_->ListingVideoFrameEvidence.Unknown}})
                }
                assertEquals(ListingVideoLocalPreparationState.Held,
                    local(stage.reserveAndStageConfirmed(listing,upload,true,p,identity){true}))
                assertNull(store.read(scope.owner,key));assertFalse(vaultRoot(root).exists())
                assertEquals(0,replay.calls)
            }finally{p.close()}
        }
    }

    @Test fun busyPreviewCannotReserveAndLaterExplicitReadySaveStillWorks()=fixture { root ->
        val store=MarketFileStore(root);val replay=Replay();val stage=preparation(root,store,service(store,replay))
        val identity=Any()
        coroutineScope {
            val p=ListingVideoPreviewLease(root,scope,identity,MutableStateFlow(false),{true},this)
            val entered=CompletableDeferred<Unit>();val release=CountDownLatch(1)
            try {
                val capture=async{
                    p.capture(open={
                        entered.complete(Unit)
                        release.await()
                        ListingVideoPreviewSource(ListingVideoFormat.MP4,ByteArrayInputStream(video))
                    },verifier={frame})
                }
                entered.await()
                try{
                    assertEquals(ListingVideoLocalPreparationState.Held,
                        local(stage.reserveAndStageConfirmed(listing,upload,true,p,identity){true}))
                    assertNull(store.read(scope.owner,key));assertFalse(vaultRoot(root).exists())
                }finally{release.countDown()}
                capture.await()
                assertIs<ListingVideoLocalPreparationState.VerifiedStaged>(
                    local(stage.reserveAndStageConfirmed(listing,upload,true,p,identity){true}))
                assertEquals(upload,observed(store).uploadId)
                assertEquals(0,replay.calls)
            }finally{release.countDown();p.close()}
        }
    }

    @Test fun alteredCapturedSnapshotFailsBeforeAnyReservation()=fixture { root ->
        val store=MarketFileStore(root);val replay=Replay();val stage=preparation(root,store,service(store,replay))
        val identity=Any()
        preview(root,identity){p->
            val raw=File(root,"hypou-listing-video-preview-v1").walkTopDown().single{it.isFile && it.name=="bytes"}
            // Same inode and length but different digest is not the verified snapshot.
            raw.writeBytes(video.copyOf().also{it[0]=0})
            assertEquals(ListingVideoLocalPreparationState.Held,
                local(stage.reserveAndStageConfirmed(listing,upload,true,p,identity){true}))
            assertNull(store.read(scope.owner,key));assertFalse(vaultRoot(root).exists())
            assertEquals(0,replay.calls)
        }
    }

    @Test fun occupiedLegacyListingNeverStagesOrOverwrites()=fixture { root ->
        val store=MarketFileStore(root);val replay=Replay();val service=service(store,replay)
        store.stage(scope.owner,id(4),ByteArray(12))
        service.save(listing)
        val raw=assertNotNull(store.read(scope.owner,key))
        val stage=preparation(root,store,service)
        val identity=Any()
        preview(root,identity){p->
            assertEquals(ListingVideoLocalPreparationState.Held,
                local(stage.reserveAndStageConfirmed(listing,upload,true,p,identity){true}))
            assertEquals(raw,store.read(scope.owner,key))
            assertFalse(vaultRoot(root).exists());assertEquals(1,replay.calls)
        }
    }

    @Test fun failedDecoderLeavesReservedTombstoneAndExplicitReadNeverRetries()=fixture { root ->
        val store=MarketFileStore(root);val replay=Replay();val service=service(store,replay)
        var attempts=0
        val stage=preparation(root,store,service,ListingVideoFrameVerifier{_,_->
            attempts++;ListingVideoFrameEvidence.Unknown
        })
        val identity=Any()
        preview(root,identity){p->
            assertEquals(ListingVideoLocalPreparationState.Held,
                local(stage.reserveAndStageConfirmed(listing,upload,true,p,identity){true}))
            val before=observed(store)
            assertEquals(ListingVideoJournalPhase.RESERVED,before.phase);assertEquals(upload,before.uploadId)
            assertEquals(ListingVideoLocalPreparationState.Held,
                local(stage.reserveAndStageConfirmed(listing,id(9),true,p,identity){true}))
            val read=assertIs<ListingVideoLocalPreparationState.ReservedHeld>(local(stage.inspect(scope.item){true}))
            assertEquals(before.encode(),read.record.encode())
            assertEquals(before.encode(),store.read(scope.owner,key))
            assertEquals(1,attempts);assertEquals(0,replay.calls)
        }
    }

    @Test fun retiredAfterVaultRenameLeavesReservedRecordAndExactBytesForHeldInspection()=fixture { root ->
        val store=MarketFileStore(root);val replay=Replay();val service=service(store,replay)
        val stage=preparation(root,store,service)
        val identity=Any()
        // Synthetic deterministic fault: retire after the target rename is
        // visible but before the preview can commit STAGED. Production route
        // generation would be a sticky signal, not a filesystem poll.
        val current={committed(root).isEmpty()}
        preview(root,identity,current=current){p->
            val result=stage.reserveAndStageConfirmed(listing,upload,true,p,identity,current)
            assertEquals(ListingOwnerOperationResult.LeaseClosed,result)
            assertEquals(1,committed(root).size)
            val before=observed(store)
            assertEquals(ListingVideoJournalPhase.RESERVED,before.phase)
            assertEquals(upload,before.uploadId)
            val expected=ListingVideoDraft(upload,ListingVideoFormat.MP4,video.size.toLong(),digest(video),true)
            assertTrue(AndroidListingVideoVault(root).verify(scope,expected))
            val read=assertIs<ListingVideoLocalPreparationState.ReservedHeld>(local(stage.inspect(scope.item){true}))
            assertEquals(before.encode(),read.record.encode())
            assertEquals(before.encode(),store.read(scope.owner,key));assertEquals(1,committed(root).size)
            assertEquals(0,replay.calls)
        }
        assertEquals(1,committed(root).size) // preview cleanup is NOT durable-stage cleanup
    }

    @Test fun inspectRejectsTamperedPrivateBytesWithoutDeletingOrChangingRecord()=fixture { root ->
        val store=MarketFileStore(root);val replay=Replay();val stage=preparation(root,store,service(store,replay))
        val identity=Any()
        preview(root,identity){p->
            assertIs<ListingVideoLocalPreparationState.VerifiedStaged>(
                local(stage.reserveAndStageConfirmed(listing,upload,true,p,identity){true}))
            val raw=assertNotNull(store.read(scope.owner,key))
            val bytes=File(committed(root).single(),"bytes")
            bytes.writeBytes(video.copyOf().also{it[0]=0})
            assertEquals(ListingVideoLocalPreparationState.Held,local(stage.inspect(scope.item){true}))
            assertEquals(raw,store.read(scope.owner,key));assertTrue(bytes.exists())
            assertEquals(0,replay.calls)
        }
    }

    @Test fun actualLegacyRepositoryWriteMutexBlocksLocalReservation()=fixture { root ->
        val store=MarketFileStore(root);val replay=Replay();val service=service(store,replay)
        val stage=preparation(root,store,service);val identity=Any()
        val entered=CompletableDeferred<Unit>();val release=CompletableDeferred<Unit>()
        replay.waiting={entered.complete(Unit);release.await()}
        val old=listing.copy(id=id(9))
        store.stage(scope.owner,id(4),ByteArray(12))
        preview(root,identity){p->
            coroutineScope {
                val legacy=async {service.save(old)}
                entered.await()
                try{
                    assertEquals(ListingOwnerOperationResult.Busy,
                        stage.reserveAndStageConfirmed(listing,upload,true,p,identity){true})
                    assertNull(store.read(scope.owner,key));assertFalse(vaultRoot(root).exists())
                }finally{release.complete(Unit)}
                assertEquals("queued",legacy.await().state)
            }
            assertIs<ListingVideoLocalPreparationState.VerifiedStaged>(
                local(stage.reserveAndStageConfirmed(listing,upload,true,p,identity){true}))
            assertEquals(1,replay.calls)
        }
    }

    @Test fun inspectLaterIntentIsOnlyHeldMetadataNoTicketOrMutation()=fixture { root ->
        val store=MarketFileStore(root);val replay=Replay();val stage=preparation(root,store,service(store,replay))
        val identity=Any()
        preview(root,identity){p->
            val staged=assertIs<ListingVideoLocalPreparationState.VerifiedStaged>(
                local(stage.reserveAndStageConfirmed(listing,upload,true,p,identity){true})).record
            // Synthetic persisted intent fixture, no backend effect or ticket.
            val intent=staged.claimItemWrite()
            assertTrue(store.replace(scope.owner,key,staged.encode(),intent.encode()))
            val read=assertIs<ListingVideoLocalPreparationState.HeldPhase>(local(stage.inspect(scope.item){true}))
            assertEquals(intent.encode(),read.record.encode())
            assertEquals(ListingVideoResumePolicy.READ_ITEM_ONLY,read.record.resumePolicy())
            assertEquals(intent.encode(),store.read(scope.owner,key));assertEquals(0,replay.calls)
        }
    }
}
