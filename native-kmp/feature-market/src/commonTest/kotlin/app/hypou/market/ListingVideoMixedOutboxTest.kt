package app.hypou.market

import kotlinx.coroutines.test.runTest
import kotlin.test.*

class ListingVideoMixedOutboxTest {
    private fun id(n:Int)="00000000-0000-4000-8000-"+n.toString().padStart(12,'0')
    private val origin="https://fixture.example.invalid"
    private val owner=id(1)
    private val sharedUpper="ABCDEF00-0000-4000-8000-000000000004"
    private val shared=sharedUpper.lowercase()
    private val separate=id(6)
    private val old=MarketListing(id(2),"Câmera","Descrição","Eletrônicos","used","São Paulo",10000,2,
        listOf(MarketPhoto(sharedUpper,false,12),MarketPhoto(separate,false,12)),true)
    private val video=old.copy(id=id(3),name="Filmadora",photos=listOf(MarketPhoto(shared,false,12)))
    private val oldKey="l-"+old.id
    private val videoKey="l-"+video.id

    private class Local(val owner:String):MarketJournalStorage,MarketPhotoVault {
        val records=mutableMapOf<String,String>()
        val removed=mutableListOf<String>()
        var reads=0;var writes=0
        var readHook:(String)->Unit={}
        var keyHook:()->Unit={}
        var extraListed:List<String> = emptyList()
        override fun read(owner:String,key:String):String? {assertEquals(this.owner,owner);reads++;readHook(key);return records[key]}
        override fun keys(owner:String):List<String> {assertEquals(this.owner,owner);keyHook();return records.keys.toList()+extraListed}
        override fun replace(owner:String,key:String,expected:String?,next:String?):Boolean {
            assertEquals(this.owner,owner);writes++
            if(records[key]!=expected)return false
            if(next==null)records.remove(key)else records[key]=next
            return true
        }
        override fun stage(owner:String,id:String,jpeg:ByteArray)=error("No media")
        override fun load(owner:String,id:String):ByteArray {assertEquals(this.owner,owner);return ByteArray(12)}
        override fun remove(owner:String,id:String){assertEquals(this.owner,owner);removed+=id}
    }
    private class Replay:MarketReplay {
        val calls=mutableListOf<Pair<MarketListing,Boolean>>()
        override suspend fun priorOffer(requestId:String):String?=error("No offer retry")
        override suspend fun writeListing(listing:MarketListing,journal:MarketProgress?,retry:Boolean):MarketModeration {
            calls+=listing to retry
            val progress=assertNotNull(journal)
            progress.record("media");progress.record("moderation")
            return MarketModeration("queued","Em análise")
        }
    }
    private fun service(local:Local,replay:Replay,enable:Boolean=true):DurableMarketplace {
        val remote=RemoteMarketplace(owner,origin,MarketTransport{error("No network")})
        val service=DurableMarketplace(owner,remote,replay,local,local)
        if(enable)service.bindHeldVideoRecords(origin)
        return service
    }
    private fun videoRaw(whose:String=owner,base:String=origin,done:Boolean=false):String {
        val reserve=ListingVideoJournalV2.reserve(ListingVideoScope(base,whose,video.id),id(5),video).encode()
        if(!done)return reserve
        // Synthetic terminal shape deliberately not trusted as a real receipt.
        val fields=unpacked(reserve).toMutableList()
        fields[7]="DONE";fields[8]="MP4";fields[9]="1024";fields[10]="a".repeat(64)
        fields[11]=id(7);fields[12]="queued";fields[13]="Synthetic"
        return packed(fields)
    }
    private fun blockedRaw(vararg changes:Pair<Int,String>):String {
        val fields=unpacked(videoRaw()).toMutableList()
        changes.forEach{(index,value)->fields[index]=value}
        return packed(fields)
    }

    @Test fun defaultLegacyReaderAndBytesDoNotChange()=runTest {
        val local=Local(owner);val replay=Replay();val s=service(local,replay,false)
        val simple=old.copy(photos=listOf(MarketPhoto(id(4),false,12)))
        assertEquals("queued",s.save(simple).state)
        val golden="1:17:listing164:36:00000000-0000-4000-8000-0000000000026:Câmera9:Descrição11:Eletrônicos4:used9:São Paulo5:100001:22:102:155:false36:00000000-0000-4000-8000-0000000000045:false2:124:done6:queued10:Em análise"
        assertEquals(golden,local.records[oldKey])
        assertEquals(1,replay.calls.size)
        local.records[videoKey]=videoRaw()
        assertFails{s.pending()}
        assertEquals(golden,local.records[oldKey])
        assertEquals(1,replay.calls.size)
        assertTrue(local.removed.isEmpty())
    }

    @Test fun passiveMixedInventoryDistinguishesLegacyOfferAndHeldVideoAndDoesNotMutate()=runTest {
        val local=Local(owner);val replay=Replay();val s=service(local,replay)
        s.save(old)
        local.records[videoKey]=videoRaw()
        local.records["o-fixture"]="1:15:offer123:36:00000000-0000-4000-8000-00000000000736:00000000-0000-4000-8000-0000000000081:036:00000000-0000-4000-8000-0000000000021:14:done36:00000000-0000-4000-8000-0000000000090:"
        local.records[WishAttempts.KEY]="opaque wish"
        val before=local.records.toMap();val writes=local.writes
        val rows=s.pending().associateBy{it.key}
        assertEquals(3,rows.size)
        assertEquals(MarketPendingAttempt(oldKey,"listing","Câmera",true,true),rows[oldKey])
        assertEquals(MarketPendingAttempt(videoKey,"listing-video","Vídeo reservado: Filmadora",false,true),rows[videoKey])
        assertEquals("offer",rows["o-fixture"]?.kind)
        assertEquals(before,local.records);assertEquals(writes,local.writes)
        assertEquals(1,replay.calls.size);assertTrue(local.removed.isEmpty())
        assertFails{s.bindHeldVideoRecords("https://other.invalid")}
        assertEquals(rows,s.pending().associateBy{it.key})
    }

    @Test fun v2SameKeySaveResumeAndAcknowledgeAlwaysHeldEvenTerminal()=runTest {
        for(done in listOf(false,true)) {
            val local=Local(owner);val replay=Replay();val s=service(local,replay)
            val raw=videoRaw(done=done)
            local.records[videoKey]=raw
            assertFalse(s.pending().single().completed)
            assertFails{s.save(video)}
            assertFails{s.resume(videoKey,true)}
            assertFails{s.acknowledge(videoKey)}
            assertEquals(raw,local.records[videoKey]);assertEquals(0,local.writes)
            assertTrue(replay.calls.isEmpty());assertTrue(local.removed.isEmpty())
        }
    }

    @Test fun v1ExplicitResumeStillUsesOriginalReplayBesideHeldV2()=runTest {
        val local=Local(owner);val replay=Replay();val s=service(local,replay)
        val simple=old.copy(photos=listOf(MarketPhoto(id(4),false,12)))
        val gold="1:17:listing164:36:00000000-0000-4000-8000-0000000000026:Câmera9:Descrição11:Eletrônicos4:used9:São Paulo5:100001:22:102:155:false36:00000000-0000-4000-8000-0000000000045:false2:12"
        local.records[oldKey]=gold+"7:pending0:0:"
        local.records[videoKey]=videoRaw()
        assertFails{s.resume(oldKey,false)}
        assertTrue(replay.calls.isEmpty())
        assertEquals("queued",s.resume(oldKey,true).state)
        assertEquals(listOf(simple to true),replay.calls)
        assertEquals(gold+"4:done6:queued10:Em análise",local.records[oldKey])
        assertEquals(videoRaw(),local.records[videoKey])
    }

    @Test fun v1AcknowledgementKeepsCaseEquivalentPhotoSharedWithV2()=runTest {
        val local=Local(owner);val replay=Replay();val s=service(local,replay)
        s.save(old)
        local.records[videoKey]=videoRaw()
        s.acknowledge(oldKey)
        assertNull(local.records[oldKey])
        assertEquals(videoRaw(),local.records[videoKey])
        assertEquals(listOf(separate),local.removed)
        assertEquals(1,replay.calls.size)
    }

    @Test fun v1FreshRevisionCleanupAlsoKeepsMixedReferences()=runTest {
        val local=Local(owner);val replay=Replay();val s=service(local,replay)
        s.save(old);local.records[videoKey]=videoRaw()
        val revision=Revision(old.id,"active",0,old.fields().mapValues{it.value.toString()},
            old.photos.map{MarketRules.uuid(it.id)})
        val edit=old.copy(name="Editado",photos=listOf(MarketPhoto(id(9),false,12)),
            editing=true,editContext=revision.token())
        assertEquals("queued",s.save(edit).state)
        assertEquals(listOf(old to false,edit to false),replay.calls)
        assertEquals(listOf(separate),local.removed)
        assertEquals(videoRaw(),local.records[videoKey])
    }

    @Test fun malformedForeignOrWrongKeyBlocksAllCleanupBeforeDeletingAnything()=runTest {
        val invalid=listOf("1:2broken",videoRaw(whose=id(9)),videoRaw(base="https://foreign.invalid"),
            blockedRaw(4 to id(9)),blockedRaw(0 to "9"),blockedRaw(5 to "not-a-uuid"))
        for(raw in invalid) {
            val local=Local(owner);val replay=Replay();val s=service(local,replay)
            s.save(old)
            local.records[videoKey]=raw
            val before=local.records.toMap();val writes=local.writes
            assertFails{s.pending()}
            assertFails{s.acknowledge(oldKey)}
            assertEquals(before,local.records);assertEquals(writes,local.writes)
            assertTrue(local.removed.isEmpty());assertEquals(1,replay.calls.size)
        }
    }

    @Test fun malformedReferencePreventsFreshRevisionCleanupAndReplay()=runTest {
        val local=Local(owner);val replay=Replay();val s=service(local,replay)
        s.save(old);local.records[videoKey]="1:2broken"
        val revision=Revision(old.id,"active",0,old.fields().mapValues{it.value.toString()},
            old.photos.map{MarketRules.uuid(it.id)})
        val edit=old.copy(name="Editado",photos=listOf(MarketPhoto(id(9),false,12)),
            editing=true,editContext=revision.token())
        // Existing v1 replacement order persists the fresh draft BEFORE scanning
        // photo references. A malformed neighbor must not send it or delete JPEGs.
        assertFails{s.save(edit)}
        assertEquals(1,replay.calls.size);assertTrue(local.removed.isEmpty())
        assertEquals("1:2broken",local.records[videoKey])
    }
    @Test fun retiredLeaseCannotReturnAnOldMixedInventory()=runTest {
        val local=Local(owner);val replay=Replay();val s=service(local,replay)
        s.save(old);local.records[videoKey]=videoRaw()
        val before=local.records.toMap();val writes=local.writes
        local.readHook={if(it==videoKey)s.closeProposalSession()}
        assertFails{s.pending()}
        assertEquals(before,local.records);assertEquals(writes,local.writes)
        assertTrue(local.removed.isEmpty());assertEquals(1,replay.calls.size)
    }

    @Test fun interruptedOrInconsistentEnumerationNeverHidesRecordOrDeletesSharedBytes()=runTest {
        for(mode in 0..3) {
            val local=Local(owner);val replay=Replay();val s=service(local,replay)
            s.save(old);local.records[videoKey]=videoRaw()
            when(mode){
                0 -> local.keyHook={error("list interrupted")}
                1 -> local.readHook={if(it==videoKey)error("read interrupted")}
                2 -> local.extraListed=listOf("l-"+id(8)) // listed, no matching raw record
                3 -> local.records["l-notuuid"]=videoRaw() // mismatched key/scope
            }
            val before=local.records.toMap();val writes=local.writes
            assertFails{s.pending()}
            assertFails{s.acknowledge(oldKey)}
            assertEquals(before,local.records);assertEquals(writes,local.writes)
            assertTrue(local.removed.isEmpty());assertEquals(1,replay.calls.size)
        }
    }

    @Test fun retiredLeaseAfterMixedReferenceScanCannotDeleteLocalPhoto()=runTest {
        val local=Local(owner);val replay=Replay();val s=service(local,replay)
        s.save(old);local.records[videoKey]=videoRaw()
        val before=local.records.toMap();val writes=local.writes
        local.readHook={if(it==videoKey)s.closeProposalSession()}
        assertFails{s.acknowledge(oldKey)}
        assertEquals(before,local.records);assertEquals(writes,local.writes)
        assertTrue(local.removed.isEmpty());assertEquals(1,replay.calls.size)
    }

}
