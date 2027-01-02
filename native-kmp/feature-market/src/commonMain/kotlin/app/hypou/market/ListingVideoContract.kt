package app.hypou.market

// Source-only Android listing-video policy. No I/O, journal writes, provider calls or
// changes to the existing photo API; all evidence must come from a later authenticated adapter.
private val videoUuid = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
private val videoDigest = Regex("[0-9a-f]{64}")
private val videoFileName = Regex("[A-Za-z0-9_-]+\\.[A-Za-z0-9]+")
internal enum class ListingVideoFormat(val mime:String,val extension:String) {
    MP4("video/mp4","mp4"), WEBM("video/webm","webm"),
    MOV("video/quicktime","mov"), M4V("video/x-m4v","m4v");
    companion object {
        fun fromMime(mime:String):ListingVideoFormat? = entries.singleOrNull{it.mime==mime}
    }
}
internal data class ListingVideoScope(val origin:String,val owner:String,val item:String) {
    init {
        require(Regex("https://[A-Za-z0-9.-]+(:[0-9]+)?").matches(origin))
        require(videoUuid.matches(owner) && videoUuid.matches(item))
    }
    // Existing legacy stable URLs remain exact for the compare-and-set parameter.
    // Never accept a signed, redirected, foreign, encoded, or query-bearing URL.
    private fun ownedPath(raw:String,bucket:String,canonicalOnly:Boolean=false):String? {
        val canonical="$origin/functions/v1/item-media/$bucket/"
        val legacy="$origin/storage/v1/object/public/$bucket/"
        val prefix=if(raw.startsWith(canonical))canonical else
            if(!canonicalOnly && raw.startsWith(legacy))legacy else return null
        val parts=raw.removePrefix(prefix).split('/')
        if(parts.size!=3 || parts[0]!=owner || parts[1]!=item || !videoFileName.matches(parts[2]))return null
        if(bucket=="item-videos") {
            val name=parts[2].split('.')
            if(name.size!=2 || !videoUuid.matches(name[0]) || ListingVideoFormat.entries.none{it.extension==name[1]})return null
        }
        return parts.joinToString("/")
    }
    fun videoPath(raw:String):String?=ownedPath(raw,"item-videos")
    fun validExistingThumbnail(raw:String):Boolean =
        ownedPath(raw,"item-images")!=null || ownedPath(raw,"item-videos")!=null
    fun validNewThumbnail(raw:String):Boolean = ownedPath(raw,"item-images",canonicalOnly=true)!=null
    fun proposedPath(draft:ListingVideoDraft)="$owner/$item/${draft.uploadId}.${draft.format.extension}"
    fun proposedUrl(draft:ListingVideoDraft)="$origin/functions/v1/item-media/item-videos/${proposedPath(draft)}"
}
internal data class ListingVideoDraft(val uploadId:String,val format:ListingVideoFormat,
                                      val byteCount:Long,val sha256:String,val decodedFrame:Boolean) {
    init {
        require(videoUuid.matches(uploadId) && videoDigest.matches(sha256))
        require(byteCount in 1L..52_428_800L)
        // This flag is input evidence, not proof of a decoder run by this pure model.
        require(decodedFrame)
    }
}
internal data class ListingVideoRow(val id:String,val rawUrl:String,val thumbnailUrl:String?)
internal sealed interface ListingVideoObservation {
    data object Unknown:ListingVideoObservation
    sealed interface VerifiedAbsent:ListingVideoObservation { val scope:ListingVideoScope }
    sealed interface Known:ListingVideoObservation { val scope:ListingVideoScope; val row:ListingVideoRow }
}
private data class AbsentVideo(override val scope:ListingVideoScope):ListingVideoObservation.VerifiedAbsent
private data class KnownVideo(override val scope:ListingVideoScope,override val row:ListingVideoRow):ListingVideoObservation.Known
internal sealed interface ListingVideoIntent {
    data object Keep:ListingVideoIntent
    data class Replace(val observed:ListingVideoObservation,val draft:ListingVideoDraft,
                       val thumbnailUrl:String?):ListingVideoIntent
    data class Remove(val observed:ListingVideoObservation):ListingVideoIntent
}
internal sealed interface ListingVideoPlan {
    data object Keep:ListingVideoPlan
    sealed interface Replace:ListingVideoPlan {
        val scope:ListingVideoScope
        val expected:ListingVideoRow?
        val draft:ListingVideoDraft
        val thumbnailUrl:String?
        val newUrl:String get()=scope.proposedUrl(draft)
        fun rpcBody():Map<String,Any?> = mapOf(
            "p_item_id" to scope.item,
            "p_expected_video_url" to expected?.rawUrl,
            "p_video_url" to newUrl,
            "p_thumbnail_url" to thumbnailUrl
        )
    }
    sealed interface Remove:ListingVideoPlan {
        val scope:ListingVideoScope
        val expected:ListingVideoRow
        fun filters():Map<String,String> = mapOf(
            "id" to "eq."+expected.id,
            "item_id" to "eq."+scope.item,
            "user_id" to "eq."+scope.owner,
            "video_url" to "eq."+expected.rawUrl
        )
    }
}
private data class ReplaceVideoPlan(override val scope:ListingVideoScope,
    override val expected:ListingVideoRow?,override val draft:ListingVideoDraft,
    override val thumbnailUrl:String?):ListingVideoPlan.Replace {
    init {
        require(expected==null || validRow(scope,expected))
        require(thumbnailUrl==null || scope.validNewThumbnail(thumbnailUrl))
        // Persist and replay the original observation; never silently rebase a pending write.
        require(expected==null || scope.videoPath(expected.rawUrl)!=scope.proposedPath(draft))
    }
}
/** Immutable candidate only. A verified PHOTOS_READY record preserves the
 * first canonical photo as a fallback; no separate thumbnail write or backend
 * observation is synthesized. A current absent/present read is still mandatory. */
internal fun listingVideoCompletionPlan(ready:ListingVideoPhotoPhaseV3):ListingVideoPlan.Replace {
    require(ready.phase==ListingVideoPhotoPhase.PHOTOS_READY)
    return ReplaceVideoPlan(ready.scope,null,checkNotNull(ready.original.staged),
        ready.manifest.photos.first().url(ready.scope))
}

private data class RemoveVideoPlan(override val scope:ListingVideoScope,
    override val expected:ListingVideoRow):ListingVideoPlan.Remove {
    init { require(validRow(scope,expected)) }
}
private fun validRow(scope:ListingVideoScope,row:ListingVideoRow):Boolean =
    videoUuid.matches(row.id) && scope.videoPath(row.rawUrl)!=null &&
        (row.thumbnailUrl==null || scope.validExistingThumbnail(row.thumbnailUrl))

// Exact owner-filtered items read with explicit video relation. An empty HTTP response,
// malformed shape, hidden listing, or failed read is Unknown, never verified absence.
internal fun observeListingVideo(scope:ListingVideoScope,status:Int,rows:List<Map<String,Any?>>):ListingVideoObservation {
    if(status!=200)return ListingVideoObservation.Unknown
    val listing=rows.singleOrNull() ?: return ListingVideoObservation.Unknown
    val state=listing["status"] as? String
    if(listing["id"]!=scope.item || listing["user_id"]!=scope.owner ||
        state.isNullOrBlank() || state=="deleted" || !listing.containsKey("deleted_at") ||
        listing["deleted_at"]!=null || !listing.containsKey("item_videos"))return ListingVideoObservation.Unknown
    val embedded=listing["item_videos"]
    val video=when(embedded){
        null -> return AbsentVideo(scope)
        is Map<*,*> -> embedded
        is List<*> -> if(embedded.isEmpty())return AbsentVideo(scope)
            else embedded.singleOrNull() as? Map<*,*> ?: return ListingVideoObservation.Unknown
        else -> return ListingVideoObservation.Unknown
    }
    if(video["user_id"]!=scope.owner || video["item_id"]!=scope.item ||
        !video.containsKey("thumbnail_url"))return ListingVideoObservation.Unknown
    val thumb=video["thumbnail_url"]
    if(thumb!=null && thumb !is String)return ListingVideoObservation.Unknown
    val row=ListingVideoRow(video["id"] as? String ?:return ListingVideoObservation.Unknown,
        video["video_url"] as? String ?:return ListingVideoObservation.Unknown,thumb as String?)
    return if(validRow(scope,row))KnownVideo(scope,row) else ListingVideoObservation.Unknown
}
internal fun planListingVideo(scope:ListingVideoScope,intent:ListingVideoIntent):ListingVideoPlan? {
    return when(intent) {
        ListingVideoIntent.Keep -> ListingVideoPlan.Keep
        is ListingVideoIntent.Replace -> {
            val expected=when(val observed=intent.observed) {
                ListingVideoObservation.Unknown -> return null
                is ListingVideoObservation.VerifiedAbsent -> if(observed.scope==scope)null else return null
                is ListingVideoObservation.Known -> if(observed.scope==scope)observed.row else return null
            }
            runCatching{ReplaceVideoPlan(scope,expected,intent.draft,intent.thumbnailUrl)}.getOrNull()
        }
        is ListingVideoIntent.Remove -> {
            val observed=intent.observed as? ListingVideoObservation.Known ?:return null
            if(observed.scope!=scope)return null
            runCatching{RemoveVideoPlan(scope,observed.row)}.getOrNull()
        }
    }
}
// These are local metadata checks for future journal/vault integration, not a storage
// receipt. The adapter must recompute byte length and digest from the actual private file.
internal fun matchesListingVideoStage(plan:ListingVideoPlan.Replace,scope:ListingVideoScope,
                                      actual:ListingVideoDraft):Boolean =
    plan.scope==scope && plan.draft==actual
internal fun sameListingVideoReplacement(original:ListingVideoPlan.Replace,
                                         retry:ListingVideoPlan.Replace):Boolean =
    original.scope==retry.scope && original.expected==retry.expected &&
        original.draft==retry.draft && original.thumbnailUrl==retry.thumbnailUrl

internal sealed interface ListingVideoReceipt {
    data class Confirmed(val rowId:String):ListingVideoReceipt
    data object Unconfirmed:ListingVideoReceipt
    data object Denied:ListingVideoReceipt
}
private fun exactId(rows:List<Map<String,Any?>>):String? {
    val row=rows.singleOrNull() ?: return null
    if(row.keys!=setOf("id"))return null
    return (row["id"] as? String)?.takeIf(videoUuid::matches)
}
private fun uncertain(status:Int)=status==0 || status in 500..599

// Only authenticated owner-read evidence can seal a successful or uncertain RPC.
// The server's replay RPC compares only video_url; our receipt additionally binds
// thumbnail, row identity, owner and item. Denials and malformed payloads never pass.
internal fun verifyListingVideoReplacement(plan:ListingVideoPlan.Replace,status:Int,
                                           rows:List<Map<String,Any?>>,
                                           readback:ListingVideoObservation):ListingVideoReceipt {
    if(status in 400..499)return ListingVideoReceipt.Denied
    val known=readback as? ListingVideoObservation.Known ?:return ListingVideoReceipt.Unconfirmed
    val row=known.row
    if(known.scope!=plan.scope || !validRow(plan.scope,row) || row.rawUrl!=plan.newUrl ||
        row.thumbnailUrl!=plan.thumbnailUrl || plan.expected?.id?.let{it!=row.id}==true)
        return ListingVideoReceipt.Unconfirmed
    when {
        status==200 || status==201 -> if(exactId(rows)!=row.id)return ListingVideoReceipt.Unconfirmed
        uncertain(status) -> if(rows.isNotEmpty())return ListingVideoReceipt.Unconfirmed
        else -> return ListingVideoReceipt.Unconfirmed
    }
    return ListingVideoReceipt.Confirmed(row.id)
}
internal fun verifyListingVideoRemoval(plan:ListingVideoPlan.Remove,status:Int,
                                       rows:List<Map<String,Any?>>,
                                       readback:ListingVideoObservation):ListingVideoReceipt {
    if(status in 400..499)return ListingVideoReceipt.Denied
    val absent=readback as? ListingVideoObservation.VerifiedAbsent ?:return ListingVideoReceipt.Unconfirmed
    if(absent.scope!=plan.scope)return ListingVideoReceipt.Unconfirmed
    when {
        status==200 -> if(rows.isNotEmpty() && exactId(rows)!=plan.expected.id)return ListingVideoReceipt.Unconfirmed
        status==204 || uncertain(status) -> if(rows.isNotEmpty())return ListingVideoReceipt.Unconfirmed
        else -> return ListingVideoReceipt.Unconfirmed
    }
    return ListingVideoReceipt.Confirmed(plan.expected.id)
}
