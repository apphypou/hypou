package app.hypou.market

import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.*

/** Host-only fixture: real private file/CAS/gate, synthetic local bytes/frame
 * and fake MarketTransport. No HTTP or actual Android media/provider.
 */
class AndroidListingVideoPendingItemPhaseTest {
    private fun id(n:Int)="00000000-0000-4000-8000-"+n.toString().padStart(12,'0')
    private val scope=ListingVideoScope("https://fixture.example.invalid",id(1),id(2))
    private val key="l-"+scope.item
    private val upload=id(5)
    private val jpeg=byteArrayOf(0xff.toByte(),0xd8.toByte(),1,2,3,0xff.toByte(),0xd9.toByte())
    private val video="synthetic".encodeToByteArray()
    private val listing=MarketListing(scope.item,"Câmera","Descrição","Eletrônicos","used","São Paulo",10000,2,
        listOf(MarketPhoto(id(4),false,jpeg.size)),true)
    private class Sink(private val response:suspend (Int,MarketRequest)->MarketReply):MarketTransport {
        val calls=mutableListOf<MarketRequest>()
        override suspend fun send(request:MarketRequest):MarketReply{
            calls+=request;return response(calls.size,request)
        }
    }
    private class LegacyReplay:MarketReplay {
        var wait:suspend ()->Unit={}
        var calls=0
        override suspend fun priorOffer(requestId:String):String?=error("No offer")
        override suspend fun writeListing(listing:MarketListing,journal:MarketProgress?,retry:Boolean):MarketModeration {
            calls++;wait()
            val progress=assertNotNull(journal)
            progress.record("media");progress.record("moderation")
            return MarketModeration("queued","Synthetic")
        }
    }
    private fun <T> fixture(block:suspend (File)->T):T=runBlocking {
        val root=Files.createTempDirectory("listing-video-pending-item-test").toFile()
        try{withTimeout(15_000){block(root)}}finally{check(root.deleteRecursively())}
    }
    private fun pending():MarketReply {
        val row=mapOf("id" to scope.item,"user_id" to scope.owner,"status" to "pending_moderation",
            "deleted_at" to null,"name" to "Câmera","description" to "Descrição","location" to "São Paulo",
            "category" to "Eletrônicos","condition" to "used","stock_quantity" to 2L,"reserved_quantity" to 0L,
            "market_value" to 10000L,"margin_up" to 15L,"margin_down" to 10L,"item_videos" to emptyList<Any?>())
        return MarketReply(200,listOf(row),listOf(row))
    }
    private fun record(store:MarketFileStore)=ListingVideoJournalV2.decode(assertNotNull(store.read(scope.owner,key)),scope,key)
    private suspend fun seed(root:File,store:MarketFileStore,photo:ByteArray?=jpeg) {
        val cas=ListingVideoJournalCas(scope.origin,scope.owner,store){true}
        val reserved=assertIs<ListingVideoCasResult.Advanced>(cas.reserve(listing,upload)).record
        val draft=AndroidListingVideoVault(root).stage(scope,upload,ListingVideoFormat.MP4,
            {ByteArrayInputStream(video)},ListingVideoFrameVerifier{_,_->ListingVideoFrameEvidence.Decoded(1,1)})
        assertIs<ListingVideoCasResult.Advanced>(cas.recordStage(reserved,draft))
        if(photo!=null)store.stage(scope.owner,id(4),photo)
    }
    private fun service(store:MarketFileStore,remote:RemoteMarketplace,replay:LegacyReplay)=
        DurableMarketplace(scope.owner,remote,replay,store,store)
    private fun phase(root:File,store:MarketFileStore,remote:RemoteMarketplace,service:DurableMarketplace):
        AndroidListingVideoPendingItemPhase {
        val binding=ListingOwnerConnectionBinding(scope.origin,scope.owner,store,store){
            runCatching{service.requireActiveOwner(scope.owner)}.isSuccess
        }
        return service.buildHeldListingOwnerOperation{actualWrites->
            AndroidListingVideoPendingItemPhase(binding,store,actualWrites,AndroidListingVideoVault(root),
                laneFactory={current->remote.listingVideoPendingItemLane(current)})
        }
    }
    private fun setup(root:File,store:MarketFileStore,sink:Sink):AndroidListingVideoPendingItemPhase {
        val remote=RemoteMarketplace(scope.owner,scope.origin,sink)
        return phase(root,store,remote,service(store,remote,LegacyReplay()))
    }
    private fun local(result:ListingOwnerOperationResult<ListingVideoPendingItemPhaseState>)=
        assertIs<ListingOwnerOperationResult.Completed<ListingVideoPendingItemPhaseState>>(result).value

    @Test fun completeStagedMediaOneIntentThenExactReadbackAndNoStorageOrModerationCalls()=fixture {root->
        val store=MarketFileStore(root);seed(root,store)
        val sink=Sink{n,request->
            assertEquals(ListingVideoJournalPhase.ITEM_INTENT,record(store).phase)
            assertEquals("rest/v1/items",request.path)
            if(n==1)MarketReply(201)else pending()
        }
        val phase=setup(root,store,sink)
        val result=assertIs<ListingVideoPendingItemPhaseState.PendingObserved>(
            local(phase.createFromStaged(scope.item,true){true}))
        assertEquals(ListingVideoJournalPhase.PENDING_OBSERVED,result.record.phase)
        assertEquals(result.record.encode(),store.read(scope.owner,key))
        assertEquals(listOf("POST","GET"),sink.calls.map{it.method})
        assertEquals(ListingVideoPendingItemPhaseState.Held,local(phase.createFromStaged(scope.item,true){true}))
        assertEquals(ListingVideoPendingItemPhaseState.Held,local(phase.verifyOutstanding(scope.item){true}))
        assertEquals(2,sink.calls.size)
        assertContentEquals(jpeg,store.load(scope.owner,id(4)))
        assertTrue(AndroidListingVideoVault(root).verify(scope,assertNotNull(result.record.staged)))
    }

    @Test fun missingOrInvalidJpegOrChangedVideoNeverClaimsItemIntent()=fixture {root->
        for(mode in 0..2){
            val dir=File(root,"mode"+mode);assertTrue(dir.mkdir())
            val store=MarketFileStore(dir)
            seed(dir,store,when(mode){0->null;1->ByteArray(jpeg.size);else->jpeg})
            if(mode==2)File(dir,"hypou-listing-video-v1").walkTopDown().single{it.isFile && it.name=="bytes"}
                .writeBytes(video.copyOf().also{it[0]=0})
            val before=record(store).encode()
            val sink=Sink{_,_->error("No remote calls")}
            val phase=setup(dir,store,sink)
            assertEquals(ListingVideoPendingItemPhaseState.Held,local(phase.createFromStaged(scope.item,true){true}))
            assertEquals(before,store.read(scope.owner,key))
            assertTrue(sink.calls.isEmpty())
        }
    }

    @Test fun uncertainEmptyReadHoldsIntentAndExplicitVerificationNeverResends()=fixture {root->
        val store=MarketFileStore(root);seed(root,store)
        val sink=Sink{n,_->when(n){1->MarketReply(0);2->MarketReply(200,emptyList(),emptyList<Any?>());else->pending()}}
        val phase=setup(root,store,sink)
        assertEquals(ListingVideoPendingItemPhaseState.Held,local(phase.createFromStaged(scope.item,true){true}))
        val raw=record(store)
        assertEquals(ListingVideoJournalPhase.ITEM_INTENT,raw.phase)
        assertEquals(ListingVideoResumePolicy.READ_ITEM_ONLY,raw.resumePolicy())
        assertEquals(ListingVideoPendingItemPhaseState.Held,local(phase.createFromStaged(scope.item,true){true}))
        assertEquals(listOf("POST","GET"),sink.calls.map{it.method})
        assertIs<ListingVideoPendingItemPhaseState.PendingObserved>(local(phase.verifyOutstanding(scope.item){true}))
        assertEquals(listOf("POST","GET","GET"),sink.calls.map{it.method})
    }

    @Test fun routeRetiredAfterPostLeavesIntentUntilFreshVerifyOnly()=fixture {root->
        val store=MarketFileStore(root);seed(root,store);var current=true
        val sink=Sink{n,_->if(n==1){current=false;MarketReply(201)}else pending()}
        val phase=setup(root,store,sink)
        assertEquals(ListingOwnerOperationResult.LeaseClosed,phase.createFromStaged(scope.item,true){current})
        assertEquals(ListingVideoJournalPhase.ITEM_INTENT,record(store).phase)
        assertEquals(listOf("POST"),sink.calls.map{it.method})
        assertEquals(ListingOwnerOperationResult.LeaseClosed,phase.verifyOutstanding(scope.item){current})
        assertIs<ListingVideoPendingItemPhaseState.PendingObserved>(local(phase.verifyOutstanding(scope.item){true}))
        assertEquals(listOf("POST","GET"),sink.calls.map{it.method})
    }

    @Test fun actualLegacyWriteMutexBlocksAndConsentIsRequiredBeforeClaim()=fixture {root->
        val store=MarketFileStore(root);seed(root,store)
        val sink=Sink{_,_->error("No remote calls")}
        val remote=RemoteMarketplace(scope.owner,scope.origin,sink)
        val replay=LegacyReplay();val service=service(store,remote,replay)
        val phase=phase(root,store,remote,service)
        assertFailsWith<IllegalArgumentException>{phase.createFromStaged(scope.item,false){true}}
        val entered=CompletableDeferred<Unit>();val release=CompletableDeferred<Unit>()
        replay.wait={entered.complete(Unit);release.await()}
        coroutineScope {
            val saving=async{service.save(listing.copy(id=id(9)))}
            entered.await()
            try{
                assertEquals(ListingOwnerOperationResult.Busy,phase.createFromStaged(scope.item,true){true})
                assertEquals(ListingVideoJournalPhase.STAGED,record(store).phase)
                assertTrue(sink.calls.isEmpty())
            }finally{release.complete(Unit)}
            assertEquals("queued",saving.await().state)
        }
        assertEquals(1,replay.calls)
    }
}
