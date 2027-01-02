package app.hypou.market

/**
 * Dormant create-only policy. The caller must obtain an authenticated reply on
 * the same owner/origin lease and recheck that lease before using this evidence.
 * No stored phase, successful item POST or public URL can stand in for this read.
 */
internal sealed interface PendingListingVideoAdmission {
    val scope: ListingVideoScope
    val rowId: String?
    fun matches(scope: ListingVideoScope, listing: MarketListing): Boolean
    fun matchesVideo(plan: ListingVideoPlan.Replace): Boolean
}
private data class VerifiedPendingListingVideo(
    override val scope: ListingVideoScope, private val listing: MarketListing,
    override val rowId: String?, private val plan: ListingVideoPlan.Replace?
): PendingListingVideoAdmission {
    override fun matches(scope: ListingVideoScope, listing: MarketListing) =
        this.scope == scope && this.listing == listing
    override fun matchesVideo(plan: ListingVideoPlan.Replace): Boolean =
        this.plan != null && this.plan.scope == plan.scope && this.plan.draft == plan.draft &&
            this.plan.expected == plan.expected && this.plan.thumbnailUrl == plan.thumbnailUrl
}

internal fun pendingListingVideoAdmission(
    scope: ListingVideoScope, listing: MarketListing, reply: MarketReply,
    expected: ListingVideoPlan.Replace? = null, expectedRowId: String? = null
): PendingListingVideoAdmission? =
    exactListingVideoSnapshot(scope,listing,reply,expected,expectedRowId,null,"pending_moderation")

/** V4-specific read-only projection; the only allowed non-null thumbnail is
 * the immutable first exact photo URL. Former v2 callers still use null and
 * pending_moderation exclusively. A terminal read must follow an independent
 * exact moderation receipt, never a state inferred from a mutation status. */
internal fun listingVideoCompletionAdmission(
    ready:ListingVideoPhotoPhaseV3,reply:MarketReply,expectVideo:Boolean,
    expectedRowId:String?=null,moderation:ListingVideoModerationReceipt?=null
):PendingListingVideoAdmission? {
    if(ready.phase!=ListingVideoPhotoPhase.PHOTOS_READY ||
        (moderation!=null && (moderation.scope!=ready.scope || !expectVideo || expectedRowId==null)))return null
    val plan=listingVideoCompletionPlan(ready)
    val status=when(moderation?.outcome?.state){
        null,"queued" -> "pending_moderation"
        "approved" -> "active"
        "rejected" -> "rejected"
        else -> return null
    }
    return exactListingVideoSnapshot(ready.scope,ready.original.listing,reply,
        if(expectVideo)plan else null,expectedRowId,plan.thumbnailUrl,status)
}

private fun exactListingVideoSnapshot(scope:ListingVideoScope,listing:MarketListing,
    reply:MarketReply,expected:ListingVideoPlan.Replace?,expectedRowId:String?,
    expectedThumbnail:String?,status:String):PendingListingVideoAdmission? {
    if (listing.id != scope.item || listing.editing || listing.editContext != null || !listing.consent ||
        runCatching { listing.validate() }.isFailure) return null
    if (expected == null && expectedRowId != null) return null
    // Exact plan and expected thumbnail are set only by the two narrow entry points.
    if (expected != null && (expected.scope != scope || expected.expected != null ||
        expected.thumbnailUrl != expectedThumbnail)) return null
    if (reply.status != 200 || (reply.value as? List<*>) != reply.rows) return null
    val row = reply.rows.singleOrNull() ?: return null
    if (row["id"] != scope.item || row["user_id"] != scope.owner ||
        row["status"] != status || !row.containsKey("deleted_at") ||
        row["deleted_at"] != null) return null
    val texts = mapOf("name" to listing.name.trim(), "description" to listing.detailsText.trim(),
        "location" to listing.location.trim(), "category" to listing.category,
        "condition" to listing.condition)
    if (texts.any { (key, value) -> row[key] != value }) return null
    // Actual A1 parser represents JSON integers as Long. No Double coercion,
    // fractional or textual values accepted as a matching listing.
    val numbers = mapOf("stock_quantity" to listing.stock, "reserved_quantity" to 0,
        "market_value" to listing.priceCents,
        "margin_up" to listing.marginUp, "margin_down" to listing.marginDown)
    if (numbers.any { (key, value) ->
        when (val actual = row[key]) {
            is Int -> actual != value
            is Long -> actual != value.toLong()
            else -> true
        }
    }) return null
    val observed = observeListingVideo(scope, reply.status, reply.rows)
    return when (observed) {
        ListingVideoObservation.Unknown -> null
        is ListingVideoObservation.VerifiedAbsent ->
            if (expected == null && observed.scope == scope)
                VerifiedPendingListingVideo(scope, listing.copy(photos = listing.photos.toList()), null, null)
            else null
        is ListingVideoObservation.Known ->
            if (expected != null && observed.scope == scope &&
                observed.row.rawUrl == expected.newUrl && observed.row.thumbnailUrl == expectedThumbnail &&
                (expectedRowId == null || observed.row.id == expectedRowId))
                VerifiedPendingListingVideo(scope, listing.copy(photos = listing.photos.toList()), observed.row.id, expected)
            else null
    }
}
