package app.hypou.market

/**
 * Dormant v2 model for one video on a newly created listing. No storage, network
 * or public API wiring. A decoded phase is history, never fresh backend evidence.
 * Each future caller must commit the exact transition with the existing owner/key
 * CAS while holding the existing listing write lease, BEFORE any wire mutation.
 */
internal enum class ListingVideoJournalPhase {
    RESERVED, STAGED, ITEM_INTENT, PENDING_OBSERVED, PHOTOS_READY,
    OBJECT_INTENT, OBJECT_OBSERVED, ROW_INTENT, ROW_OBSERVED, MODERATION_INTENT, DONE
}
internal enum class ListingVideoResumePolicy {
    EXPLICIT_CONTINUE, READ_ITEM_ONLY, READ_OBJECT_ONLY, READ_ROW_ONLY, READ_MODERATION_ONLY, TERMINAL
}

internal class ListingVideoJournalV2 private constructor(
    val scope: ListingVideoScope, val uploadId: String,
    private val submitted: MarketListing, val phase: ListingVideoJournalPhase,
    val staged: ListingVideoDraft?, val rowId: String?, val moderation: MarketModeration?
) {
    val listing: MarketListing get() = submitted.copy(photos = submitted.photos.toList())
    val key get() = "l-" + scope.item

    init {
        require(uploadId == MarketRules.uuid(uploadId))
        require(submitted.id == scope.item && !submitted.editing && submitted.editContext == null &&
            submitted.consent && submitted.photos.none { it.existing || it.id != MarketRules.uuid(it.id) })
        submitted.validate()
        require((phase >= ListingVideoJournalPhase.STAGED) == (staged != null))
        require(staged == null || staged.uploadId == uploadId)
        require((phase >= ListingVideoJournalPhase.ROW_OBSERVED) == (rowId != null))
        require(rowId == null || rowId == MarketRules.uuid(rowId))
        require((phase == ListingVideoJournalPhase.DONE) == (moderation != null))
        require(moderation == null || moderation.state in setOf("queued", "approved", "rejected"))
    }

    fun resumePolicy(): ListingVideoResumePolicy = when (phase) {
        ListingVideoJournalPhase.ITEM_INTENT -> ListingVideoResumePolicy.READ_ITEM_ONLY
        ListingVideoJournalPhase.OBJECT_INTENT -> ListingVideoResumePolicy.READ_OBJECT_ONLY
        ListingVideoJournalPhase.ROW_INTENT -> ListingVideoResumePolicy.READ_ROW_ONLY
        ListingVideoJournalPhase.MODERATION_INTENT -> ListingVideoResumePolicy.READ_MODERATION_ONLY
        ListingVideoJournalPhase.DONE -> ListingVideoResumePolicy.TERMINAL
        else -> ListingVideoResumePolicy.EXPLICIT_CONTINUE
    }

    // No mutable "set phase" API. A transition's output is a candidate for CAS,
    // not permission to bypass the future current-session and explicit-user gates.
    private fun next(to: ListingVideoJournalPhase, draft: ListingVideoDraft? = staged,
        observedRow: String? = rowId, outcome: MarketModeration? = moderation): ListingVideoJournalV2 {
        require(to.ordinal == phase.ordinal + 1)
        return ListingVideoJournalV2(scope, uploadId, submitted, to, draft, observedRow, outcome)
    }
    private fun absent(admission: PendingListingVideoAdmission) =
        admission.matches(scope, submitted) && admission.rowId == null
    private fun matchesPlan(plan: ListingVideoPlan.Replace): Boolean =
        plan.scope == scope && plan.expected == null && plan.thumbnailUrl == null && plan.draft == staged
    private fun exact(admission: PendingListingVideoAdmission, plan: ListingVideoPlan.Replace): Boolean =
        admission.matches(scope, submitted) && admission.rowId != null &&
            admission.matchesVideo(plan) && (rowId == null || admission.rowId == rowId)
    private fun objectProof(plan: ListingVideoPlan.Replace, proof: ListingVideoObjectReceipt) =
        matchesPlan(plan) && proof.matches(plan)

    /** Metadata comes from actual private stage; the codec alone cannot prove decoded pixels. */
    fun recordStage(draft: ListingVideoDraft): ListingVideoJournalV2 {
        require(phase == ListingVideoJournalPhase.RESERVED && draft.uploadId == uploadId)
        return next(ListingVideoJournalPhase.STAGED, draft)
    }
    fun claimItemWrite(): ListingVideoJournalV2 {
        require(phase == ListingVideoJournalPhase.STAGED)
        return next(ListingVideoJournalPhase.ITEM_INTENT)
    }
    fun observePending(admission: PendingListingVideoAdmission): ListingVideoJournalV2 {
        require(phase == ListingVideoJournalPhase.ITEM_INTENT && absent(admission))
        return next(ListingVideoJournalPhase.PENDING_OBSERVED)
    }
    /** Only the existing photo upload loop may supply its completed stage. No I/O here. */
    fun recordPhotosReady(admission: PendingListingVideoAdmission): ListingVideoJournalV2 {
        require(phase == ListingVideoJournalPhase.PENDING_OBSERVED && absent(admission))
        return next(ListingVideoJournalPhase.PHOTOS_READY)
    }
    fun claimObjectWrite(admission: PendingListingVideoAdmission, plan: ListingVideoPlan.Replace): ListingVideoJournalV2 {
        require(phase == ListingVideoJournalPhase.PHOTOS_READY && absent(admission) && matchesPlan(plan))
        return next(ListingVideoJournalPhase.OBJECT_INTENT)
    }
    fun observeObject(plan: ListingVideoPlan.Replace, proof: ListingVideoObjectReceipt): ListingVideoJournalV2 {
        require(phase == ListingVideoJournalPhase.OBJECT_INTENT && objectProof(plan, proof))
        return next(ListingVideoJournalPhase.OBJECT_OBSERVED)
    }
    fun claimRowWrite(admission: PendingListingVideoAdmission, plan: ListingVideoPlan.Replace,
        proof: ListingVideoObjectReceipt): ListingVideoJournalV2 {
        require(phase == ListingVideoJournalPhase.OBJECT_OBSERVED && absent(admission) && objectProof(plan, proof))
        return next(ListingVideoJournalPhase.ROW_INTENT)
    }
    fun observeRow(admission: PendingListingVideoAdmission, plan: ListingVideoPlan.Replace,
        proof: ListingVideoObjectReceipt): ListingVideoJournalV2 {
        require(phase == ListingVideoJournalPhase.ROW_INTENT && objectProof(plan, proof) && exact(admission, plan))
        return next(ListingVideoJournalPhase.ROW_OBSERVED, observedRow = admission.rowId)
    }
    fun claimModeration(admission: PendingListingVideoAdmission, plan: ListingVideoPlan.Replace,
        proof: ListingVideoObjectReceipt): ListingVideoJournalV2 {
        require(phase == ListingVideoJournalPhase.ROW_OBSERVED && objectProof(plan, proof) && exact(admission, plan))
        return next(ListingVideoJournalPhase.MODERATION_INTENT)
    }
    /**
     * Trusted future adapter must pass the real authenticated moderation receipt
     * for the exact requested scope, not a status inferred from a listing or from
     * this journal. The existing RemoteMarketplace verifier is the intended source.
     * This type checks binding and shape only; it does not assert receipt provenance.
     */
    fun observeModeration(receipt: ListingVideoModerationReceipt): ListingVideoJournalV2 {
        require(phase == ListingVideoJournalPhase.MODERATION_INTENT && receipt.scope == scope)
        return next(ListingVideoJournalPhase.DONE, outcome = receipt.outcome)
    }

    fun encode(): String = packed(listOf("2", "listing-video-create", scope.origin, scope.owner, scope.item,
        uploadId, body(submitted), phase.name, staged?.format?.name ?: "", staged?.byteCount?.toString() ?: "",
        staged?.sha256 ?: "", rowId ?: "", moderation?.state ?: "", moderation?.reason ?: ""))
        .also { require(it.length <= 48_000) }

    companion object {
        /** Captured only after an explicit consented submission; reserve before staging. */
        fun reserve(scope: ListingVideoScope, uploadId: String, listing: MarketListing): ListingVideoJournalV2 =
            ListingVideoJournalV2(scope, uploadId, listing.copy(photos = listing.photos.toList()),
                ListingVideoJournalPhase.RESERVED, null, null, null).also { it.encode() }

        /** Explicit immutable environment/owner/item/key expected from the caller. */
        fun decode(raw: String, scope: ListingVideoScope, key: String): ListingVideoJournalV2 {
            val f = unpacked(raw)
            require(f.size == 14 && f[0] == "2" && f[1] == "listing-video-create" &&
                f[2] == scope.origin && f[3] == scope.owner && f[4] == scope.item && key == "l-" + scope.item)
            val phase = ListingVideoJournalPhase.valueOf(f[7])
            val draft = if (f[8].isEmpty() && f[9].isEmpty() && f[10].isEmpty()) null else
                ListingVideoDraft(f[5], ListingVideoFormat.valueOf(f[8]), f[9].toLong(), f[10], true)
            // This reconstructed descriptor identifies expected bytes only; the
            // actual stage/decoder and private-object read still need verification.
            val outcome = if (f[12].isEmpty() && f[13].isEmpty()) null else MarketModeration(f[12], f[13])
            return ListingVideoJournalV2(scope, f[5], parseBody(f[6]), phase, draft,
                f[11].takeIf { it.isNotEmpty() }, outcome).also { require(it.encode() == raw) }
        }

        // Dedicated v2 body, same ordered projection as old new-listing v1.
        // Existing private v1 codec and serialized records remain untouched.
        private fun body(d: MarketListing): String = packed(listOf(d.id, d.name, d.detailsText, d.category,
            d.condition, d.location, d.priceCents.toString(), d.stock.toString(),
            d.marginDown.toString(), d.marginUp.toString(), d.editing.toString()) +
            d.photos.flatMap { listOf(it.id, it.existing.toString(), it.jpegBytes.toString()) })
        private fun parseBody(raw: String): MarketListing {
            val f = unpacked(raw)
            require(f.size in 14..41 && (f.size - 11) % 3 == 0 && f[10] == "false")
            return MarketListing(f[0], f[1], f[2], f[3], f[4], f[5], f[6].toInt(), f[7].toInt(),
                f.drop(11).chunked(3).map { MarketPhoto(it[0], it[1].toBooleanStrict(), it[2].toInt()) },
                true, f[8].toInt(), f[9].toInt(), false, null)
        }
    }
}

/** Source-shaped conservative read-only moderation receipt. Invocation provenance
 * and current authenticated lease must be established by the future adapter.
 * No successful mutation status, arbitrary phase, or active listing is evidence.
 */
internal sealed interface ListingVideoModerationReceipt {
    val scope: ListingVideoScope
    val outcome: MarketModeration
}
private data class ObservedVideoModeration(
    override val scope: ListingVideoScope, override val outcome: MarketModeration
): ListingVideoModerationReceipt

internal fun listingVideoModerationReceipt(scope: ListingVideoScope,
    request: MarketRequest, reply: MarketReply): ListingVideoModerationReceipt? {
    if (request != MarketRequest("POST", "rest/v1/rpc/my_item_moderation_receipt",
            body = mapOf("p_item_id" to scope.item)) || reply.status != 200) return null
    // SQL returns TABLE(status, moderation_reason, moderation_reason_code,
    // queued); A1 exposes that exact one-row JSON array in both value and rows.
    val envelope = reply.value as? List<*> ?: return null
    if (envelope != reply.rows) return null
    val row = reply.rows.singleOrNull() ?: return null
    if (row.keys != setOf("status", "moderation_reason", "moderation_reason_code", "queued"))
        return null
    val status = row["status"] as? String ?: return null
    val queued = row["queued"] as? Boolean ?: return null
    val reason = row["moderation_reason"]
    val code = row["moderation_reason_code"]
    if (reason != null && reason !is String || code != null && code !is String) return null
    val outcome = when {
        queued && status == "pending_moderation" ->
            MarketModeration("queued", "Anúncio recebido e aguardando análise")
        !queued && status == "active" -> MarketModeration("approved", reason as? String ?: "")
        !queued && status == "rejected" -> MarketModeration("rejected", reason as? String ?: "")
        else -> return null
    }
    return ObservedVideoModeration(scope, outcome)
}
