package app.hypou.market

import java.io.File
import java.nio.file.Files
import java.security.MessageDigest
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.*

/** Host fixture: real private owner gate, fake journal/vault and fake GET.
 * No migration, remote write, storage object or real image/provider. */
class AndroidListingVideoPhotoIntentBridgeTest {
    private fun id(n:Int)="00000000-0000-4000-8000-"+n.toString().padStart(12,'0')
    private val scope=ListingVideoScope("https://fixture.example.invalid",id(1),id(2))
    private val key="l-"+scope.item
    private fun jpeg(n:Int)=byteArrayOf(0xff.toByte(),0xd8.toByte(),n.toByte(),0xff.toByte(),0xd9.toByte())
    private val listing=MarketListing(scope.item,"Câmera","Descrição","Eletrônicos","used","São Paulo",10000,2,
        listOf(MarketPhoto(id(4),false,5),MarketPhoto(id(5),false,5)),true)
    private fun digest(bytes:ByteArray)=MessageDigest.getInstance("SHA-256").digest(bytes)
        .joinToString(""){(it.toInt() and 255).toString(16).padStart(2,'0')}
    private fun row(images:Any?=emptyList<Any?>()):Map<String,Any?> = mapOf(
        "id" to scope.item,"user_id" to scope.owner,"status" to "pending_moderation","deleted_at" to null,
        "name" to "Câmera","description" to "Descrição","location" to "São Paulo","category" to "Eletrônicos",
        "condition" to "used","stock_quantity" to 2L,"reserved_quantity" to 0L,"market_value" to 10000L,
        "margin_up" to 15L,"margin_down" to 10L,"item_videos" to emptyList<Any?>(),"item_images" to images)
    private fun reply(r:Map<String,Any?> = row())=MarketReply(200,listOf(r),listOf(r))
    private fun pending(upload:String=id(6)):ListingVideoJournalV2 {
        val staged=ListingVideoJournalV2.reserve(scope,upload,listing)
            .recordStage(ListingVideoDraft(upload,ListingVideoFormat.MP4,1024,"c".repeat(64),true)).claimItemWrite()
        return staged.observePending(assertNotNull(pendingListingVideoAdmission(scope,listing,reply())))
    }
    private class Local(val scope:ListingVideoScope):MarketJournalStorage,MarketPhotoVault {
        var raw:String?=null
        var writes=0;var loads=0
        val jpeg=mutableMapOf<String,ByteArray>()
        var forceConflict=false
        var after:()->Unit={}
        override fun read(owner:String,key:String):String? {
            assertEquals(scope.owner,owner);assertEquals("l-"+scope.item,key);return raw
        }
        override fun keys(owner:String):List<String> = error("No queue")
        override fun replace(owner:String,key:String,expected:String?,next:String?):Boolean {
            assertEquals(scope.owner,owner);assertEquals("l-"+scope.item,key)
            assertNotNull(next);writes++
            if(forceConflict||raw!=expected)return false
            raw=next;after();return true
        }
        override fun stage(owner:String,id:String,jpeg:ByteArray)=error("No stage")
        override fun load(owner:String,id:String):ByteArray? {
            assertEquals(scope.owner,owner);loads++;return jpeg[id]?.copyOf()
        }
        override fun remove(owner:String,id:String)=error("No deletion")
    }
    private class Sink(private val handler:suspend (MarketRequest)->MarketReply):MarketTransport {
        val requests=mutableListOf<MarketRequest>()
        override suspend fun send(request:MarketRequest):MarketReply {
            requests+=request
            assertEquals("GET",request.method)
            assertEquals("rest/v1/items",request.path)
            assertTrue(request.body.isEmpty());assertTrue(request.headers.isEmpty())
            return handler(request)
        }
    }
    private fun fixtureLocal(record:ListingVideoJournalV2=pending())=Local(scope).also{
        it.raw=record.encode();it.jpeg[id(4)]=jpeg(11);it.jpeg[id(5)]=jpeg(22)
    }
    private fun reader(sink:Sink,current:()->Boolean={true})=
        OwnedListingVideoEmptyPhotosReader(scope.origin,scope.owner,sink,current)
    private fun binding(local:Local,current:()->Boolean={true})=
        ListingOwnerConnectionBinding(scope.origin,scope.owner,local,local,current)
    private fun fixture(block:suspend (AndroidListingOwnerOperationGate)->Unit):Unit=runBlocking {
        val root=Files.createTempDirectory("photo-intent-bridge-test").toFile()
        try{withTimeout(10_000){block(AndroidListingOwnerOperationGate(root))}}
        finally{check(root.deleteRecursively())}
    }
    private val get=MarketRequest("GET","rest/v1/items",query=mapOf(
        "id" to "eq."+scope.item,"user_id" to "eq."+scope.owner,
        "deleted_at" to "is.null","status" to "eq.pending_moderation",
        "select" to "id,user_id,status,deleted_at,name,description,location,category,condition,stock_quantity,reserved_quantity,market_value,margin_up,margin_down,item_videos(id,user_id,item_id,video_url,thumbnail_url),item_images(id,item_id,image_url,position,focal_x,focal_y,focal_scale)"
    ))

    @Test fun confirmedFreshBridgeMeasuresOrderedBytesAndOneCasOneUseTicket()=fixture {gate->
        val before=pending();val local=fixtureLocal(before);val sink=Sink{reply()}
        gate.run(scope,5000,{true}){lease->
            val bridge=AndroidListingVideoPhotoIntentBridge(binding(local),local,local,lease)
            assertIs<ListingVideoPhotoBridgeRead.HeldV2>(bridge.read())
            val ticket=assertIs<ListingVideoPhotoBridgeResult.Claimed>(
                bridge.claimConfirmedFreshPhotos(before,true,reader(sink))).ticket
            val record=assertNotNull(ticket.take())
            assertEquals(ListingVideoPhotoPhase.PHOTOS_INTENT,record.phase)
            assertEquals(before.encode(),record.original.encode())
            assertEquals(listOf(id(4),id(5)),record.manifest.photos.map{it.photoId})
            assertEquals(listOf(0,1),record.manifest.photos.map{it.position})
            assertEquals(listOf(digest(jpeg(11)),digest(jpeg(22))),record.manifest.photos.map{it.sha256})
            assertEquals(record.encode(),local.raw)
            assertEquals(ListingVideoPhotoResumePolicy.READ_PHOTOS_ONLY,
                assertIs<ListingVideoPhotoBridgeRead.FoundV3>(bridge.read()).record.resumePolicy())
            assertNull(ticket.take())
            assertEquals(ListingVideoPhotoBridgeResult.Conflict,bridge.claimConfirmedFreshPhotos(before,true,reader(sink)))
            assertEquals(listOf(get),sink.requests);assertEquals(1,local.writes);assertEquals(2,local.loads)
        }
    }

    @Test fun existingHeldV2WrongPhaseWrongRecordOrNoReviewCannotBridge()=fixture {gate->
        val before=pending();val local=fixtureLocal(before);val sink=Sink{error("No GET")}
        gate.run(scope,5000,{true}){lease->
            val bridge=AndroidListingVideoPhotoIntentBridge(binding(local),local,local,lease)
            assertFailsWith<IllegalArgumentException>{bridge.claimConfirmedFreshPhotos(before,false,reader(sink))}
            assertEquals(ListingVideoPhotoBridgeResult.Conflict,bridge.claimConfirmedFreshPhotos(pending(id(9)),true,reader(sink)))
            val ready=before.recordPhotosReady(assertNotNull(pendingListingVideoAdmission(scope,listing,reply())))
            local.raw=ready.encode()
            assertEquals(ListingVideoPhotoBridgeResult.Held,bridge.claimConfirmedFreshPhotos(ready,true,reader(sink)))
            assertEquals(ready.encode(),local.raw);assertEquals(0,local.writes);assertEquals(0,local.loads)
            assertTrue(sink.requests.isEmpty())
        }
    }

    @Test fun missingInvalidOrChangedLengthLocalJpegCannotClaimOrReadRemote()=fixture {gate->
        for(mode in 0..2){
            val before=pending();val local=fixtureLocal(before);val sink=Sink{error("No GET")}
            when(mode){0->local.jpeg.remove(id(5));1->local.jpeg[id(5)]=ByteArray(5);else->local.jpeg[id(5)]=jpeg(22)+1.toByte()}
            gate.run(scope,5000,{true}){lease->
                val bridge=AndroidListingVideoPhotoIntentBridge(binding(local),local,local,lease)
                assertEquals(ListingVideoPhotoBridgeResult.Held,bridge.claimConfirmedFreshPhotos(before,true,reader(sink)))
                assertEquals(before.encode(),local.raw);assertEquals(0,local.writes)
                assertTrue(sink.requests.isEmpty())
            }
        }
    }

    @Test fun nonemptyForeignOrMissingImageRelationHoldsWithoutCas()=fixture {gate->
        for(r in listOf(row(listOf(mapOf("id" to id(8)))),row()-"item_images",row()+("user_id" to id(9)),
            row()+("reserved_quantity" to 1L))){
            val before=pending();val local=fixtureLocal(before);val sink=Sink{reply(r)}
            gate.run(scope,5000,{true}){lease->
                val bridge=AndroidListingVideoPhotoIntentBridge(binding(local),local,local,lease)
                assertEquals(ListingVideoPhotoBridgeResult.Held,bridge.claimConfirmedFreshPhotos(before,true,reader(sink)))
                assertEquals(before.encode(),local.raw);assertEquals(0,local.writes)
                assertEquals(listOf(get),sink.requests)
            }
        }
    }

    @Test fun conflictAndLostCasAcknowledgementDoNotIssueASecondIntent()=fixture {gate->
        for(lost in listOf(false,true)){
            val before=pending();val local=fixtureLocal(before);val sink=Sink{reply()}
            if(lost)local.after={error("lost CAS acknowledgement")}else local.forceConflict=true
            gate.run(scope,5000,{true}){lease->
                val bridge=AndroidListingVideoPhotoIntentBridge(binding(local),local,local,lease)
                assertEquals(if(lost)ListingVideoPhotoBridgeResult.Unconfirmed else ListingVideoPhotoBridgeResult.Conflict,
                    bridge.claimConfirmedFreshPhotos(before,true,reader(sink)))
                if(lost){
                    val read=assertIs<ListingVideoPhotoBridgeRead.FoundV3>(bridge.read())
                    assertEquals(ListingVideoPhotoResumePolicy.READ_PHOTOS_ONLY,read.record.resumePolicy())
                    assertEquals(ListingVideoPhotoBridgeResult.Conflict,bridge.claimConfirmedFreshPhotos(before,true,reader(sink)))
                }else{
                    assertEquals(before.encode(),local.raw)
                    assertIs<ListingVideoPhotoBridgeRead.HeldV2>(bridge.read())
                }
                assertEquals(1,local.writes);assertEquals(listOf(get),sink.requests)
            }
        }
    }

    @Test fun retiredAfterFreshReadOrAfterCommitNeverReturnsTicket()=fixture {gate->
        for(afterCommit in listOf(false,true)){
            val before=pending();val local=fixtureLocal(before);var current=true
            val sink=Sink{if(!afterCommit)current=false;reply()}
            if(afterCommit)local.after={current=false}
            val outcome=gate.run(scope,5000,{current}){lease->
                val bridge=AndroidListingVideoPhotoIntentBridge(binding(local){current},local,local,lease)
                assertEquals(ListingVideoPhotoBridgeResult.Unconfirmed,
                    bridge.claimConfirmedFreshPhotos(before,true,reader(sink){current}))
                "not a ticket"
            }
            assertEquals(ListingOwnerOperationResult.LeaseClosed,outcome)
            assertEquals(if(afterCommit)1 else 0,local.writes)
            if(afterCommit){
                gate.run(scope,5000,{true}){lease->
                    val bridge=AndroidListingVideoPhotoIntentBridge(binding(local),local,local,lease)
                    assertEquals(ListingVideoPhotoResumePolicy.READ_PHOTOS_ONLY,
                        assertIs<ListingVideoPhotoBridgeRead.FoundV3>(bridge.read()).record.resumePolicy())
                    assertEquals(ListingVideoPhotoBridgeResult.Conflict,bridge.claimConfirmedFreshPhotos(before,true,reader(sink)))
                }
            }else assertEquals(before.encode(),local.raw)
            assertEquals(listOf(get),sink.requests)
        }
    }

    @Test fun unconsumedTicketExpiresWithLeaseOrChangedRawNeverReplays()=fixture {gate->
        for(change in listOf(false,true)){
            val before=pending();val local=fixtureLocal(before);val sink=Sink{reply()}
            var ticket:ListingVideoPhotoIntentTicket?=null
            gate.run(scope,5000,{true}){lease->
                val bridge=AndroidListingVideoPhotoIntentBridge(binding(local),local,local,lease)
                ticket=assertIs<ListingVideoPhotoBridgeResult.Claimed>(
                    bridge.claimConfirmedFreshPhotos(before,true,reader(sink))).ticket
                if(change){local.raw="changed";assertNull(ticket!!.take())}
            }
            assertNull(assertNotNull(ticket).take())
            assertEquals(1,local.writes);assertEquals(listOf(get),sink.requests)
        }
    }
}
