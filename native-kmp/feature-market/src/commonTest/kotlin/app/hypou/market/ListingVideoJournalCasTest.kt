package app.hypou.market

import kotlinx.coroutines.CancellationException
import kotlin.test.*

class ListingVideoJournalCasTest {
    private fun id(n:Int)="00000000-0000-4000-8000-"+n.toString().padStart(12,'0')
    private val scope=ListingVideoScope("https://fixture.example.invalid",id(1),id(2))
    private val listing=MarketListing(id(2),"Câmera","Descrição","Eletrônicos","used","São Paulo",10000,2,
        listOf(MarketPhoto(id(4),false,12)),true)
    private val draft=ListingVideoDraft(id(5),ListingVideoFormat.MP4,1024L,"a".repeat(64),true)
    private val key="l-"+id(2)

    private class Fake:MarketJournalStorage {
        val records=mutableMapOf<Pair<String,String>,String>()
        var reads=0;var writes=0;var deletes=0
        var before:()->Unit={}
        var after:()->Unit={}
        var readHook:()->Unit={}
        override fun read(owner:String,key:String):String? {
            reads++;readHook();return records[owner to key]
        }
        override fun keys(owner:String):List<String> = error("No separate queue or enumeration")
        override fun replace(owner:String,key:String,expected:String?,next:String?):Boolean {
            writes++;before()
            if(records[owner to key]!=expected)return false
            if(next==null){deletes++;records.remove(owner to key)}else records[owner to key]=next
            after();return true
        }
    }
    private fun adapter(store:Fake,owner:String=scope.owner,origin:String=scope.origin,
        current:()->Boolean={true})=ListingVideoJournalCas(origin,owner,store,current)
    private fun advanced(r:ListingVideoCasResult)=assertIs<ListingVideoCasResult.Advanced>(r).record
    private fun found(r:ListingVideoCasRead)=assertIs<ListingVideoCasRead.Found>(r).record
    private fun ticket(r:ListingVideoCasResult)=assertIs<ListingVideoCasResult.Claimed>(r).ticket
    private fun staged(c:ListingVideoJournalCas)=advanced(c.recordStage(advanced(c.reserve(listing,draft.uploadId)),draft))

    private fun row(rel:Any?=emptyList<Any?>()):Map<String,Any?> = mapOf(
        "id" to id(2),"user_id" to scope.owner,"status" to "pending_moderation","deleted_at" to null,
        "name" to "Câmera","description" to "Descrição","location" to "São Paulo","category" to "Eletrônicos",
        "condition" to "used","stock_quantity" to 2L,"reserved_quantity" to 0L,"market_value" to 10000L,"margin_up" to 15L,
        "margin_down" to 10L,"item_videos" to rel)
    private fun response(r:Map<String,Any?>)=MarketReply(200,listOf(r),listOf(r))
    private fun plan()=assertIs<ListingVideoPlan.Replace>(planListingVideo(scope,
        ListingVideoIntent.Replace(observeListingVideo(scope,200,listOf(row())),draft,null)))
    private fun absent()=assertNotNull(pendingListingVideoAdmission(scope,listing,response(row())))
    private fun exact(p:ListingVideoPlan.Replace)=assertNotNull(pendingListingVideoAdmission(scope,listing,
        response(row(listOf(mapOf("id" to id(3),"item_id" to id(2),"user_id" to scope.owner,
            "video_url" to p.newUrl,"thumbnail_url" to null)))),p))
    private fun objectProof(p:ListingVideoPlan.Replace)=assertNotNull(verifyListingVideoObjectRead(p,scope,200,
        scope.proposedPath(draft),draft.format.mime,draft.byteCount,draft.sha256))
    private fun moderation():ListingVideoModerationReceipt {
        val row=mapOf("status" to "pending_moderation","queued" to true,
            "moderation_reason" to null,"moderation_reason_code" to null)
        return assertNotNull(listingVideoModerationReceipt(scope,
            MarketRequest("POST","rest/v1/rpc/my_item_moderation_receipt",body=mapOf("p_item_id" to scope.item)),
            response(row)))
    }

    @Test fun v1AndInvalidBytesOccupySameKeyWithoutMutation() {
        val store=Fake()
        val c=adapter(store)
        val v1="1:17:listing164:36:00000000-0000-4000-8000-0000000000026:Câmera9:Descrição11:Eletrônicos4:used9:São Paulo5:100001:22:102:155:false36:00000000-0000-4000-8000-0000000000045:false2:127:pending0:0:"
        for(raw in listOf(v1,"broken","1:21:2","")) {
            store.records[scope.owner to key]=raw
            assertEquals(ListingVideoCasRead.Occupied,c.read(scope.item))
            assertEquals(ListingVideoCasResult.Conflict,c.reserve(listing,draft.uploadId))
            assertEquals(raw,store.records[scope.owner to key])
        }
        assertEquals(0,store.deletes)
        assertEquals(4,store.writes) // four conditional CAS misses, no mutation
    }

    @Test fun sameKeyOnlyOneAdapterCanClaimAndTicketIsNotRestored() {
        val store=Fake()
        val c=adapter(store);val other=adapter(store)
        assertEquals(ListingVideoCasRead.Absent,c.read(scope.item))
        val initial=staged(c)
        val snapshot=found(other.read(scope.item))
        assertEquals(initial.encode(),snapshot.encode())
        assertEquals(ListingVideoCasResult.Conflict,other.reserve(listing,id(6)))
        val first=ticket(c.claimItemWrite(initial))
        assertEquals(ListingVideoCasResult.Conflict,other.claimItemWrite(snapshot))
        assertEquals(scope,first.scope)
        val persisted=found(other.read(scope.item))
        assertEquals(ListingVideoResumePolicy.READ_ITEM_ONLY,persisted.resumePolicy())
        assertFails { other.claimItemWrite(persisted) }
        assertEquals(persisted.encode(),assertNotNull(first.take()).encode())
        assertNull(first.take())
        assertEquals(draft.uploadId,persisted.uploadId)
        assertEquals(1,store.records.size);assertEquals(0,store.deletes)
    }

    @Test fun expiredLeaseBeforeCasAndAfterCommitNeverProducesTicket() {
        val store=Fake()
        var live=true
        val c=adapter(store,current={live})
        val a=staged(c)
        val writes=store.writes
        live=false
        assertEquals(ListingVideoCasResult.Unconfirmed,c.claimItemWrite(a))
        assertEquals(writes,store.writes)
        assertEquals(ListingVideoCasRead.Unconfirmed,c.read(scope.item))
        live=true
        store.after={live=false}
        assertEquals(ListingVideoCasResult.Unconfirmed,c.claimItemWrite(a))
        assertEquals(writes+1,store.writes)
        assertEquals(ListingVideoCasRead.Unconfirmed,c.read(scope.item))
        val reopened=found(adapter(store).read(scope.item))
        assertEquals(ListingVideoResumePolicy.READ_ITEM_ONLY,reopened.resumePolicy())
        assertEquals(ListingVideoJournalPhase.ITEM_INTENT,reopened.phase)
    }

    @Test fun ticketCannotBeUsedAfterMemberLeaseChanges() {
        val store=Fake();var live=true
        val c=adapter(store,current={live})
        val t=ticket(c.claimItemWrite(staged(c)))
        live=false
        assertNull(t.take())
        live=true // even if a bad caller resurrects its current callback, ticket is retired
        assertNull(t.take())
        assertEquals(ListingVideoResumePolicy.READ_ITEM_ONLY,found(c.read(scope.item)).resumePolicy())
    }

    @Test fun reconciledIntentOrUncertainReadRetiresOldUnconsumedTicket() {
        val store=Fake()
        val c=adapter(store);val other=adapter(store)
        val ticket=ticket(c.claimItemWrite(staged(c)))
        val observed=found(other.read(scope.item))
        // A different adapter reconciles the immutable intent with actual scoped
        // pending-row evidence. The old unconsumed ticket must not dispatch later.
        val pending=advanced(other.observePending(observed,absent()))
        assertEquals(ListingVideoJournalPhase.PENDING_OBSERVED,pending.phase)
        assertNull(ticket.take())
        assertNull(ticket.take())
        assertEquals(1,store.records.size)
        val secondStore=Fake();val second=adapter(secondStore)
        val uncertain=ticket(second.claimItemWrite(staged(second)))
        secondStore.readHook={error("cannot reread exact intent")}
        assertNull(uncertain.take())
        secondStore.readHook={}
        assertNull(uncertain.take())
        assertEquals(ListingVideoResumePolicy.READ_ITEM_ONLY,found(second.read(scope.item)).resumePolicy())
    }

    @Test fun interruptedCasAcknowledgementIsNeverAssumedAndDoesNotRetry() {
        for(afterCommit in listOf(false,true)) {
            val store=Fake();val c=adapter(store)
            val a=staged(c);val previous=store.writes
            if(afterCommit)store.after={error("lost acknowledgement")}else store.before={error("failed write")}
            assertEquals(ListingVideoCasResult.Unconfirmed,c.claimItemWrite(a))
            assertEquals(previous+1,store.writes)
            val loaded=found(adapter(store).read(scope.item))
            assertEquals(if(afterCommit)ListingVideoJournalPhase.ITEM_INTENT else ListingVideoJournalPhase.STAGED,loaded.phase)
            // Reading the result does not issue another CAS or a dispatch ticket.
            assertEquals(previous+1,store.writes)
        }
        val store=Fake();val c=adapter(store);val a=staged(c)
        store.after={throw CancellationException("member closed")}
        assertFailsWith<CancellationException>{c.claimItemWrite(a)}
        assertEquals(ListingVideoResumePolicy.READ_ITEM_ONLY,found(adapter(store).read(scope.item)).resumePolicy())
    }

    @Test fun foreignOwnerAndOriginCannotAdoptOrAdvanceReservation() {
        val store=Fake();val a=adapter(store);val original=staged(a)
        val foreign=adapter(store,owner=id(9))
        val wrongOrigin=adapter(store,origin="https://other.invalid")
        assertEquals(ListingVideoCasRead.Absent,foreign.read(scope.item))
        assertEquals(ListingVideoCasRead.Occupied,wrongOrigin.read(scope.item))
        val writes=store.writes
        assertFails { foreign.claimItemWrite(original) }
        assertFails { wrongOrigin.claimItemWrite(original) }
        assertEquals(writes,store.writes)
        assertEquals(ListingVideoCasResult.Conflict,wrongOrigin.reserve(listing,id(6)))
        assertEquals(original.encode(),store.records[scope.owner to key])
        val other=advanced(foreign.reserve(listing,id(6)))
        assertEquals(id(9),other.scope.owner);assertEquals(id(6),other.uploadId)
        assertEquals(original.encode(),store.records[scope.owner to key])
    }

    @Test fun allFourEffectsNeedFreshCasAndExactReceiptsToReachTerminal() {
        val store=Fake();val c=adapter(store);val other=adapter(store)
        val a=staged(c);val p=plan();val bytes=objectProof(p)
        val item=ticket(c.claimItemWrite(a))
        val b=assertNotNull(item.take())
        assertEquals(ListingVideoCasResult.Conflict,other.claimItemWrite(a))
        val pending=advanced(c.observePending(b,absent()))
        val photos=advanced(c.recordPhotosReady(pending,absent()))
        val obj=ticket(c.claimObjectWrite(photos,absent(),p))
        val objectIntent=assertNotNull(obj.take())
        assertEquals(ListingVideoCasResult.Conflict,other.claimObjectWrite(photos,absent(),p))
        val objectReady=advanced(c.observeObject(objectIntent,p,bytes))
        val row=ticket(c.claimRowWrite(objectReady,absent(),p,bytes))
        val rowIntent=assertNotNull(row.take())
        assertEquals(ListingVideoCasResult.Conflict,other.claimRowWrite(objectReady,absent(),p,bytes))
        val rowReady=advanced(c.observeRow(rowIntent,exact(p),p,bytes))
        assertFails { c.claimModeration(rowReady,absent(),p,bytes) }
        val mod=ticket(c.claimModeration(rowReady,exact(p),p,bytes))
        val modIntent=assertNotNull(mod.take())
        assertEquals(ListingVideoCasResult.Conflict,other.claimModeration(rowReady,exact(p),p,bytes))
        val terminal=advanced(c.observeModeration(modIntent,moderation()))
        assertEquals("queued",terminal.moderation?.state)
        assertEquals(terminal.encode(),found(other.read(scope.item)).encode())
        assertEquals(ListingVideoResumePolicy.TERMINAL,terminal.resumePolicy())
        assertEquals(0,store.deletes);assertEquals(1,store.records.size)
    }
}
