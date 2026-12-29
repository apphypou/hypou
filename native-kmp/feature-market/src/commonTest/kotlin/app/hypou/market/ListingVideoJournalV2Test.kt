package app.hypou.market

import kotlinx.coroutines.test.runTest
import kotlin.test.*

class ListingVideoJournalV2Test {
    private fun id(n: Int) = "00000000-0000-4000-8000-" + n.toString().padStart(12, '0')
    private val binding = ListingVideoScope("https://fixture.example.invalid", id(1), id(2))
    private val listing = MarketListing(id(2), "Câmera", "Descrição", "Eletrônicos", "used",
        "São Paulo", 10000, 2, listOf(MarketPhoto(id(4), false, 12)), true)
    private val draft = ListingVideoDraft(id(5), ListingVideoFormat.MP4, 1024L, "a".repeat(64), true)
    private val otherDraft = draft.copy(uploadId = id(6))
    private val key = "l-" + id(2)
    private fun row(rel: Any? = emptyList<Any?>()) : Map<String,Any?> = mapOf(
        "id" to id(2), "user_id" to id(1), "status" to "pending_moderation", "deleted_at" to null,
        "name" to "Câmera", "description" to "Descrição", "location" to "São Paulo",
        "category" to "Eletrônicos", "condition" to "used", "stock_quantity" to 2L, "reserved_quantity" to 0L,
        "market_value" to 10000L, "margin_up" to 15L, "margin_down" to 10L, "item_videos" to rel)
    private fun reply(row: Map<String,Any?> = row()) = MarketReply(200, listOf(row), listOf(row))
    private fun plan(d: ListingVideoDraft = draft) = assertIs<ListingVideoPlan.Replace>(
        planListingVideo(binding, ListingVideoIntent.Replace(
            observeListingVideo(binding, 200, listOf(row())), d, null)))
    private fun proof(p: ListingVideoPlan.Replace = plan()) = assertNotNull(
        verifyListingVideoObjectRead(p, binding, 200, binding.proposedPath(p.draft),
            p.draft.format.mime, p.draft.byteCount, p.draft.sha256))
    private fun absent() = assertNotNull(pendingListingVideoAdmission(binding, listing, reply()))
    private fun video(d: ListingVideoDraft = draft, rowId: String = id(3)) = mapOf("id" to rowId,
        "item_id" to id(2), "user_id" to id(1), "video_url" to binding.proposedUrl(d), "thumbnail_url" to null)
    private fun exact(p: ListingVideoPlan.Replace = plan(), rowId: String = id(3)) =
        assertNotNull(pendingListingVideoAdmission(binding, listing, reply(row(listOf(video(p.draft, rowId)))), p))
    private fun readModeration() = MarketRequest("POST", "rest/v1/rpc/my_item_moderation_receipt",
        body = mapOf("p_item_id" to binding.item))
    private fun moderationRow(status:String="pending_moderation", queued:Boolean=true,
        reason:String?=null, code:String?=null):Map<String,Any?> = mapOf("status" to status,
        "moderation_reason" to reason, "moderation_reason_code" to code, "queued" to queued)
    private fun moderationReply(row:Map<String,Any?> = moderationRow()) =
        MarketReply(200, listOf(row), listOf(row))
    private fun moderation() = assertNotNull(listingVideoModerationReceipt(binding, readModeration(),
        moderationReply()))
    private fun reserved() = ListingVideoJournalV2.reserve(binding, draft.uploadId, listing)
    private fun stages(): List<ListingVideoJournalV2> {
        val p = plan(); val bytes = proof(p); val absent = absent(); val observed = exact(p)
        val a = reserved()
        val b = a.recordStage(draft)
        val c = b.claimItemWrite()
        val d = c.observePending(absent)
        val e = d.recordPhotosReady(absent)
        val f = e.claimObjectWrite(absent, p)
        val g = f.observeObject(p, bytes)
        val h = g.claimRowWrite(absent, p, bytes)
        val i = h.observeRow(observed, p, bytes)
        val j = i.claimModeration(observed, p, bytes)
        val k = j.observeModeration(moderation())
        return listOf(a,b,c,d,e,f,g,h,i,j,k)
    }

    @Test fun everyPhaseRoundTripsAndAnOutstandingIntentIsReadOnly() {
        val all = stages()
        assertEquals(ListingVideoJournalPhase.entries, all.map { it.phase })
        val policies = listOf(ListingVideoResumePolicy.EXPLICIT_CONTINUE, ListingVideoResumePolicy.EXPLICIT_CONTINUE,
            ListingVideoResumePolicy.READ_ITEM_ONLY, ListingVideoResumePolicy.EXPLICIT_CONTINUE,
            ListingVideoResumePolicy.EXPLICIT_CONTINUE, ListingVideoResumePolicy.READ_OBJECT_ONLY,
            ListingVideoResumePolicy.EXPLICIT_CONTINUE, ListingVideoResumePolicy.READ_ROW_ONLY,
            ListingVideoResumePolicy.EXPLICIT_CONTINUE, ListingVideoResumePolicy.READ_MODERATION_ONLY,
            ListingVideoResumePolicy.TERMINAL)
        all.forEachIndexed { index, original ->
            val decoded = ListingVideoJournalV2.decode(original.encode(), binding, key)
            assertEquals(original.encode(), decoded.encode())
            assertEquals(binding, decoded.scope); assertEquals(draft.uploadId, decoded.uploadId)
            assertEquals(listing, decoded.listing); assertEquals(policies[index], decoded.resumePolicy())
        }
        assertEquals(MarketModeration("queued","Anúncio recebido e aguardando análise"), all.last().moderation)
        assertNull(all[9].moderation)
        assertEquals(id(3), all.last().rowId)
    }

    @Test fun mutationIntentCannotBeClaimedAgainOrSkipARequiredProof() {
        val all = stages(); val p = plan(); val absent = absent(); val observed = exact(); val bytes = proof()
        assertFails { all[0].claimItemWrite() }
        assertFails { all[2].claimItemWrite() }
        assertFails { all[3].claimObjectWrite(absent, p) }
        assertFails { all[5].claimObjectWrite(absent, p) }
        assertFails { all[5].observeObject(p, proof(plan(otherDraft))) }
        assertFails { all[6].claimRowWrite(observed, p, bytes) }
        assertFails { all[7].claimRowWrite(absent, p, bytes) }
        assertFails { all[7].observeRow(absent,p,bytes) }
        assertFails { all[7].observeRow(exact(plan(otherDraft)),p,bytes) }
        assertFails { all[7].claimModeration(observed,p,bytes) }
        assertFails { all[8].claimModeration(exact(rowId=id(9)),p,bytes) }
        assertFails { all[8].observeModeration(moderation()) }
        assertFails { all[9].claimModeration(observed,p,bytes) }
        assertFails { all[10].observeModeration(moderation()) }
    }

    @Test fun codecRejectsForeignAndMalformedRecords() {
        val raw = stages()[8].encode()
        assertFails { ListingVideoJournalV2.decode(raw, binding.copy(owner=id(9)), key) }
        assertFails { ListingVideoJournalV2.decode(raw, binding.copy(item=id(9)), key) }
        assertFails { ListingVideoJournalV2.decode(raw, binding.copy(origin="https://other.invalid"), key) }
        assertFails { ListingVideoJournalV2.decode(raw, binding, "l-" + id(9)) }
        val fields = unpacked(raw)
        val changes = mapOf(0 to "1", 1 to "offer", 2 to "https://other.invalid",
            3 to id(9), 4 to id(9), 5 to "bad", 7 to "NOT_A_PHASE", 8 to "bad", 9 to "01024",
            10 to "x".repeat(64), 11 to "", 12 to "queued", 13 to "false success")
        for ((index, value) in changes) {
            val mutated = fields.toMutableList().also { it[index] = value }
            assertFails("field " + index) { ListingVideoJournalV2.decode(packed(mutated), binding, key) }
        }
        assertFails { ListingVideoJournalV2.decode(raw + "0:", binding, key) }
        assertFails { ListingVideoJournalV2.decode("9".repeat(48_001), binding, key) }
        assertFails { ListingVideoJournalV2.reserve(binding, draft.uploadId, listing.copy(consent=false)) }
        assertFails { ListingVideoJournalV2.reserve(binding, draft.uploadId, listing.copy(editing=true)) }
        assertFails { ListingVideoJournalV2.reserve(binding, draft.uploadId, listing.copy(id=id(9))) }
    }

    @Test fun pendingAdmissionRequiresEveryScopeAndExactFieldAndEnvelope() {
        assertNotNull(pendingListingVideoAdmission(binding, listing, reply()))
        val mutations: Map<String,Any?> = mapOf("id" to id(9), "user_id" to id(9),
            "status" to "active", "deleted_at" to "deleted", "name" to "wrong",
            "description" to "wrong", "location" to "wrong", "category" to "wrong",
            "condition" to "wrong", "stock_quantity" to 2.1, "reserved_quantity" to 1L, "market_value" to "10000",
            "margin_up" to 14L, "margin_down" to 11L, "item_videos" to listOf(video()))
        for ((field, value) in mutations) {
            assertNull(pendingListingVideoAdmission(binding, listing, reply(row() + (field to value))), field)
            assertNull(pendingListingVideoAdmission(binding, listing, reply(row() - field)), field)
        }
        for (reserved in listOf(null, -1L, 0.0, 0.5, "0", false)) {
            assertNull(pendingListingVideoAdmission(binding, listing, reply(row() + ("reserved_quantity" to reserved))))
        }
        for (bad in listOf(MarketReply(204), MarketReply(403), MarketReply(200, listOf(row())),
            MarketReply(200, listOf(row()), row()), MarketReply(200, emptyList(), emptyList<Any?>()),
            MarketReply(200, listOf(row(),row()), listOf(row(),row())))) {
            assertNull(pendingListingVideoAdmission(binding, listing, bad))
        }
        val p = plan()
        assertNull(pendingListingVideoAdmission(binding, listing, reply(), p))
        assertNull(pendingListingVideoAdmission(binding, listing, reply(row(listOf(video(otherDraft)))),p))
        assertNull(pendingListingVideoAdmission(binding, listing, reply(row(listOf(video(), video()))),p))
        assertNull(pendingListingVideoAdmission(binding, listing, reply(row(listOf(video()))),p,id(9)))
        assertEquals(id(3), exact(p).rowId)
    }

    @Test fun moderationReadIsExplicitAndDoesNotEquateQueuedWithApproved() {
        val req = readModeration()
        assertNull(listingVideoModerationReceipt(binding, req.copy(body=mapOf("p_item_id" to id(9))),
            moderationReply()))
        assertNull(listingVideoModerationReceipt(binding, req.copy(path="functions/v1/moderate-item"),
            moderationReply()))
        val exactRow = moderationRow()
        for (field in exactRow.keys) {
            assertNull(listingVideoModerationReceipt(binding, req, moderationReply(exactRow - field)), field)
        }
        for (bad in listOf(
            MarketReply(204), MarketReply(403),
            MarketReply(200,value=exactRow), // object, not TABLE array
            MarketReply(200,listOf(exactRow),null),
            MarketReply(200,listOf(exactRow),listOf(moderationRow("active",false))),
            MarketReply(200,emptyList(),emptyList<Any?>()),
            MarketReply(200,listOf(exactRow,exactRow),listOf(exactRow,exactRow)),
            moderationReply(mapOf("queued" to true)),
            moderationReply(mapOf("status" to "active")),
            moderationReply(mapOf("approved" to true)),
            moderationReply(exactRow + ("extra" to null)),
            moderationReply(exactRow + ("status" to null)),
            moderationReply(exactRow + ("status" to 7)),
            moderationReply(exactRow + ("queued" to null)),
            moderationReply(exactRow + ("queued" to "true")),
            moderationReply(exactRow + ("moderation_reason" to 5)),
            moderationReply(exactRow + ("moderation_reason_code" to false)),
            moderationReply(moderationRow("active",true)),
            moderationReply(moderationRow("rejected",true)),
            moderationReply(moderationRow("pending_moderation",false)),
            moderationReply(moderationRow("deleted",false))
        )) assertNull(listingVideoModerationReceipt(binding,req,bad))
        assertEquals(MarketModeration("queued","Anúncio recebido e aguardando análise"), moderation().outcome)
        assertEquals(MarketModeration("approved",""), assertNotNull(listingVideoModerationReceipt(binding, req,
            moderationReply(moderationRow("active",false)))).outcome)
        assertEquals(MarketModeration("rejected","Motivo"), assertNotNull(listingVideoModerationReceipt(binding, req,
            moderationReply(moderationRow("rejected",false,"Motivo","policy")))).outcome)
        assertEquals(MarketModeration("approved","Motivo"), assertNotNull(listingVideoModerationReceipt(binding, req,
            moderationReply(moderationRow("active",false,"Motivo","ok")))).outcome)
    }

    @Test fun actualV1PhotoJournalBytesAndReplayRemainUnchanged() = runTest {
        val values = mutableMapOf<String,String>()
        val writes = mutableListOf<String>()
        val store = object : MarketJournalStorage {
            override fun read(owner:String,key:String):String? { assertEquals(binding.owner,owner);return values[key] }
            override fun keys(owner:String):List<String> { assertEquals(binding.owner,owner);return values.keys.toList() }
            override fun replace(owner:String,key:String,expected:String?,next:String?):Boolean {
                assertEquals(binding.owner,owner)
                if (values[key]!=expected) return false
                if (next==null) values.remove(key) else { values[key]=next; writes.add(next) }
                return true
            }
        }
        val local = object : MarketPhotoVault {
            override fun stage(owner:String,id:String,jpeg:ByteArray) = error("No media")
            override fun load(owner:String,id:String) = ByteArray(12)
            override fun remove(owner:String,id:String) = Unit
        }
        val remote = RemoteMarketplace(binding.owner,binding.origin,MarketTransport { error("No network") })
        var calls = 0
        val replay = object : MarketReplay {
            override suspend fun priorOffer(requestId:String):String? = error("No offer replay")
            override suspend fun writeListing(listing:MarketListing,journal:MarketProgress?,retry:Boolean):MarketModeration {
                calls++
                assertEquals(this@ListingVideoJournalV2Test.listing,listing)
                assertFalse(retry)
                val progress = assertNotNull(journal)
                assertEquals("pending",progress.phase()); progress.record("media"); progress.record("moderation")
                return MarketModeration("queued","Em análise")
            }
        }
        val service = DurableMarketplace(binding.owner,remote,replay,store,local)
        assertEquals(MarketModeration("queued","Em análise"),service.save(listing))
        val gold = "1:17:listing164:36:00000000-0000-4000-8000-0000000000026:Câmera9:Descrição11:Eletrônicos4:used9:São Paulo5:100001:22:102:155:false36:00000000-0000-4000-8000-0000000000045:false2:12"
        assertEquals(listOf(gold+"7:pending0:0:",gold+"5:media0:0:",gold+"10:moderation0:0:",
            gold+"4:done6:queued10:Em análise"),writes)
        assertEquals(1,calls)
        assertEquals("queued",service.save(listing).state)
        assertEquals(1,calls); assertEquals(4,writes.size)
        assertFails { ListingVideoJournalV2.decode(writes.last(),binding,key) }
        val v2 = reserved().encode()
        values[key] = v2
        assertFails { service.pending() }
        assertEquals(v2,values[key]); assertEquals(4,writes.size)
        assertEquals(1,calls)
    }
}
