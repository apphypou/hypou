package app.hypou.market

/**
 * Dormant new-listing photo manifest. The future caller freezes the ordered,
 * measured local JPEG set at explicit confirmation before any photo intent.
 * MarketPhoto's lengths alone are not content evidence. Never mutate v1/v2.
 */
internal data class ListingVideoPhotoFingerprint(
    val photoId:String,val position:Int,val byteCount:Int,val sha256:String
) {
    init {
        require(photoId==MarketRules.uuid(photoId))
        require(position in 0..9 && byteCount in 4..10*1024*1024 &&
            Regex("[0-9a-f]{64}").matches(sha256))
    }
    fun path(scope:ListingVideoScope)="${scope.owner}/${scope.item}/$photoId.jpg"
    fun url(scope:ListingVideoScope)="${scope.origin}/functions/v1/item-media/item-images/"+path(scope)
}
internal class ListingVideoPhotoManifest private constructor(
    val scope:ListingVideoScope,private val submitted:MarketListing,
    private val frozen:List<ListingVideoPhotoFingerprint>
) {
    val photos:List<ListingVideoPhotoFingerprint> get()=frozen.toList()
    fun matches(expected:ListingVideoScope,listing:MarketListing)=
        scope==expected && submitted==listing

    companion object {
        fun freeze(scope:ListingVideoScope,listing:MarketListing,photos:List<ListingVideoPhotoFingerprint>):ListingVideoPhotoManifest {
            listing.validate()
            require(listing.id==scope.item && !listing.editing && listing.editContext==null && listing.consent)
            require(photos.size==listing.photos.size && photos.size in 1..10)
            val snapshot=photos.toList()
            for((index,photo) in listing.photos.withIndex()){
                val expected=snapshot[index]
                require(!photo.existing && photo.id==expected.photoId && photo.jpegBytes==expected.byteCount &&
                    expected.position==index)
            }
            return ListingVideoPhotoManifest(scope,listing.copy(photos=listing.photos.toList()),snapshot)
        }
    }
}

/** The future authenticated reader must compute count/digest from exact bytes
 * under the current same-origin owner lease. HEAD, status, content-length or
 * an arbitrary caller boolean is not a byte measurement.
 */
internal sealed interface ListingVideoPhotoObjectReceipt {
    fun matches(intent:ListingVideoPhotoPhaseV3,photo:ListingVideoPhotoFingerprint):Boolean
}
private data class VerifiedPhotoObject(private val intentRaw:String,private val photo:ListingVideoPhotoFingerprint):
    ListingVideoPhotoObjectReceipt {
    override fun matches(intent:ListingVideoPhotoPhaseV3,photo:ListingVideoPhotoFingerprint)=
        intent.phase==ListingVideoPhotoPhase.PHOTOS_INTENT &&
            intentRaw==intent.encode() && this.photo==photo
}
/** Internal scalar boundary exclusively for the bounded actual-byte helper
 * (Android ListingVideoPhotoByteProof) and synthetic common tests. No
 * authenticated reader is active; future adapter must not call this directly,
 * and must prove actual raw intent + current lease before/after each read.
 */
internal fun verifyListingVideoPhotoObjectMeasured(
    intent:ListingVideoPhotoPhaseV3,photo:ListingVideoPhotoFingerprint,
    status:Int,path:String,mime:String,byteCount:Long,sha256:String
):ListingVideoPhotoObjectReceipt? {
    if(intent.phase!=ListingVideoPhotoPhase.PHOTOS_INTENT || photo !in intent.manifest.photos ||
        status!=200||path!=photo.path(intent.scope)||mime!="image/jpeg"||
        byteCount!=photo.byteCount.toLong()||sha256!=photo.sha256)return null
    return VerifiedPhotoObject(intent.encode(),photo)
}

internal sealed interface EmptyPendingVideoPhotos {
    fun matches(record:ListingVideoJournalV2,manifest:ListingVideoPhotoManifest):Boolean
}
private class VerifiedEmptyPendingPhotos(private val recordRaw:String,
    private val scope:ListingVideoScope,private val listing:MarketListing):EmptyPendingVideoPhotos {
    override fun matches(record:ListingVideoJournalV2,manifest:ListingVideoPhotoManifest)=
        record.encode()==recordRaw && manifest.matches(scope,listing)
}

/** Use one actual owner-filtered pending item reply with the full strict
 * pending admission projection AND explicit item_images relation. No absent
 * relation key, null, partial or hidden item may authorize photo intent.
 */
internal fun emptyPendingVideoPhotos(record:ListingVideoJournalV2,reply:MarketReply):EmptyPendingVideoPhotos? {
    if(record.phase!=ListingVideoJournalPhase.PENDING_OBSERVED)return null
    if(pendingListingVideoAdmission(record.scope,record.listing,reply)==null)return null
    val relation=reply.rows.singleOrNull()?.get("item_images") as? List<*> ?:return null
    if(relation.isNotEmpty())return null
    return VerifiedEmptyPendingPhotos(record.encode(),record.scope,record.listing)
}

internal sealed interface VerifiedListingVideoPhotos {
    val rowIds:List<String>
    fun matches(intent:ListingVideoPhotoPhaseV3):Boolean
}
private class ExactVerifiedPhotos(private val intentRaw:String,private val ids:List<String>):
    VerifiedListingVideoPhotos {
    override val rowIds get()=ids.toList()
    override fun matches(intent:ListingVideoPhotoPhaseV3)=
        intent.phase==ListingVideoPhotoPhase.PHOTOS_INTENT && intentRaw==intent.encode()
}

private fun canonicalPhotoRowId(value:Any?):String? {
    val id=value as? String ?:return null
    return runCatching { MarketRules.uuid(id) }.getOrNull()?.takeIf{it==id}
}
private fun exactPosition(raw:Any?,position:Int)=when(raw){
    is Int -> raw==position
    is Long -> raw==position.toLong()
    else -> false
}
// Production focal columns are NUMERIC (default 50/50/1), not INTEGER.
// Exact 50.0 is legitimate; truncation, strings, fractions, NaN are not.
private fun exactPhotoNumeric(raw:Any?,expected:Int)=when(raw){
    is Int -> raw==expected
    is Long -> raw==expected.toLong()
    is Double -> raw==expected.toDouble()
    else -> false
}

/** Exact owner+pending content/stock/reserved=0 from the same actual item row;
 * item_images has no user_id column (ownership derives from parent item).
 * DB row UUID is assigned independently of the local photo filename UUID.
 * Every manifest entry requires one exact row, one exact object read receipt,
 * no extras, no duplicate row ID/position/receipt. This is NOT photo write.
 */
internal fun verifiedListingVideoPhotos(intent:ListingVideoPhotoPhaseV3,reply:MarketReply,
    objects:List<ListingVideoPhotoObjectReceipt>):VerifiedListingVideoPhotos? {
    if(intent.phase!=ListingVideoPhotoPhase.PHOTOS_INTENT)return null
    val record=intent.original
    val manifest=intent.manifest
    if(record.phase!=ListingVideoJournalPhase.PENDING_OBSERVED ||
        !manifest.matches(record.scope,record.listing) ||
        pendingListingVideoAdmission(record.scope,record.listing,reply)==null)return null
    return exactListingVideoPhotoRows(intent,reply,objects)
}

private fun exactListingVideoPhotoRows(intent:ListingVideoPhotoPhaseV3,reply:MarketReply,
    objects:List<ListingVideoPhotoObjectReceipt>):VerifiedListingVideoPhotos? {
    if(intent.phase!=ListingVideoPhotoPhase.PHOTOS_INTENT)return null
    val record=intent.original;val manifest=intent.manifest
    val scope=record.scope
    val expected=manifest.photos
    val rows=reply.rows.singleOrNull()?.get("item_images") as? List<*> ?:return null
    if(rows.size!=expected.size || objects.size!=expected.size)return null
    val ids=mutableListOf<String>()
    // Do not assume relation order from PostgREST: require exact unique positions.
    for(photo in expected){
        val row=rows.filterIsInstance<Map<*,*>>().singleOrNull{exactPosition(it["position"],photo.position)}
            ?:return null
        if(row.keys!=setOf("id","item_id","image_url","position","focal_x","focal_y","focal_scale") ||
            row["item_id"]!=scope.item || row["image_url"]!=photo.url(scope) ||
            !exactPhotoNumeric(row["focal_x"],50) || !exactPhotoNumeric(row["focal_y"],50) ||
            !exactPhotoNumeric(row["focal_scale"],1))return null
        val id=canonicalPhotoRowId(row["id"]) ?:return null
        if(id in ids)return null
        if(objects.count{it.matches(intent,photo)}!=1)return null
        ids+=id
    }
    return ExactVerifiedPhotos(intent.encode(),ids.toList())
}


/**
 * V4 fresh measurement results are specific to a CAS-minted read witness.
 * The old V3 receipt proves only the historical intent and is deliberately not
 * accepted as a V4 input. These scalar boundaries are for a future actual
 * bounded byte adapter (and synthetic tests); a caller must not relabel
 * cached measurements. No actual network adapter is enabled here.
 */
internal sealed interface ListingVideoCompletionPhotoReceipt {
    fun forWitness(witness:ListingVideoCompletionReadWitness):ListingVideoPhotoObjectReceipt?
}
private class ExactCompletionPhotoReceipt(private val witness:ListingVideoCompletionReadWitness,
    private val measured:ListingVideoPhotoObjectReceipt):ListingVideoCompletionPhotoReceipt {
    override fun forWitness(witness:ListingVideoCompletionReadWitness)=
        measured.takeIf{this.witness===witness && witness.isCurrent()}
}
internal fun verifyListingVideoCompletionPhotoMeasured(witness:ListingVideoCompletionReadWitness,
    ready:ListingVideoPhotoPhaseV3,photo:ListingVideoPhotoFingerprint,status:Int,path:String,mime:String,
    byteCount:Long,sha256:String):ListingVideoCompletionPhotoReceipt? {
    if(witness.scope!=ready.scope || witness.photosRaw!=ready.encode() || !witness.isCurrent())return null
    val proof=verifyListingVideoPhotoObjectMeasured(ready.verificationIntent(),photo,status,path,mime,byteCount,sha256)
        ?:return null
    return if(witness.isCurrent())ExactCompletionPhotoReceipt(witness,proof) else null
}
internal sealed interface ListingVideoCompletionObjectReceipt {
    fun matches(witness:ListingVideoCompletionReadWitness,plan:ListingVideoPlan.Replace):Boolean
}
private class ExactCompletionObjectReceipt(private val witness:ListingVideoCompletionReadWitness,
    private val measured:ListingVideoObjectReceipt):ListingVideoCompletionObjectReceipt {
    override fun matches(witness:ListingVideoCompletionReadWitness,plan:ListingVideoPlan.Replace)=
        this.witness===witness && witness.isCurrent() && measured.matches(plan)
}
internal fun verifyListingVideoCompletionObjectMeasured(witness:ListingVideoCompletionReadWitness,
    before:ListingVideoCompletionV4,status:Int,path:String,mime:String,byteCount:Long,sha256:String):ListingVideoCompletionObjectReceipt? {
    if(witness.scope!=before.scope || witness.photosRaw!=before.photos.encode() ||
        witness.beforeRaw!=before.encode() || !witness.isCurrent())return null
    val measured=verifyListingVideoObjectRead(before.plan,before.scope,status,path,mime,byteCount,sha256) ?:return null
    return if(witness.isCurrent())ExactCompletionObjectReceipt(witness,measured) else null
}
internal sealed interface ListingVideoCompletionModerationReceipt {
    val receipt:ListingVideoModerationReceipt
    fun matches(witness:ListingVideoCompletionReadWitness):Boolean
}
private class ExactCompletionModerationReceipt(private val witness:ListingVideoCompletionReadWitness,
    override val receipt:ListingVideoModerationReceipt):ListingVideoCompletionModerationReceipt {
    override fun matches(witness:ListingVideoCompletionReadWitness)=this.witness===witness && witness.isCurrent()
}
internal fun verifyListingVideoCompletionModeration(witness:ListingVideoCompletionReadWitness,before:ListingVideoCompletionV4,
    request:MarketRequest,reply:MarketReply):ListingVideoCompletionModerationReceipt? {
    if(before.phase!=ListingVideoCompletionPhase.MODERATION_INTENT || witness.scope!=before.scope ||
        witness.photosRaw!=before.photos.encode() || witness.beforeRaw!=before.encode() || !witness.isCurrent())return null
    val receipt=listingVideoModerationReceipt(before.scope,request,reply) ?:return null
    return if(witness.isCurrent())ExactCompletionModerationReceipt(witness,receipt) else null
}

/** Fresh exact item/photo/row observation under the same witness as any object
 * or moderation receipt used in this phase. Stale cross-record/cross-read
 * capabilities cannot advance a V4 transition. */
internal sealed interface ListingVideoCompletionSnapshot {
    val rowId:String?
    val witness:ListingVideoCompletionReadWitness
    fun matches(ready:ListingVideoPhotoPhaseV3,before:ListingVideoCompletionV4?,plan:ListingVideoPlan.Replace,
        expectedRow:String?,expectVideo:Boolean,moderation:ListingVideoCompletionModerationReceipt?=null):Boolean
}
private class ExactListingVideoCompletionSnapshot(override val witness:ListingVideoCompletionReadWitness,
    private val admitted:PendingListingVideoAdmission,private val originalPlan:ListingVideoPlan.Replace,
    private val observedModeration:ListingVideoCompletionModerationReceipt?):ListingVideoCompletionSnapshot {
    override val rowId get()=admitted.rowId
    override fun matches(ready:ListingVideoPhotoPhaseV3,before:ListingVideoCompletionV4?,plan:ListingVideoPlan.Replace,
        expectedRow:String?,expectVideo:Boolean,moderation:ListingVideoCompletionModerationReceipt?):Boolean =
        witness.scope==ready.scope && witness.photosRaw==ready.encode() &&
            witness.beforeRaw==(before?.encode() ?: ready.encode()) && witness.isCurrent() &&
            originalPlan==plan && admitted.matches(ready.scope,ready.original.listing) &&
            expectVideo==(rowId!=null) && (expectedRow==null || rowId==expectedRow) &&
            (!expectVideo || admitted.matchesVideo(plan)) && observedModeration===moderation &&
            (moderation==null || moderation.matches(witness))
}
internal fun verifyListingVideoCompletionSnapshot(witness:ListingVideoCompletionReadWitness,
    ready:ListingVideoPhotoPhaseV3,before:ListingVideoCompletionV4?,reply:MarketReply,
    objects:List<ListingVideoCompletionPhotoReceipt>,expectVideo:Boolean,expectedRow:String?=null,
    moderation:ListingVideoCompletionModerationReceipt?=null):ListingVideoCompletionSnapshot? {
    if(ready.phase!=ListingVideoPhotoPhase.PHOTOS_READY || witness.scope!=ready.scope ||
        witness.photosRaw!=ready.encode() || witness.beforeRaw!=(before?.encode() ?:ready.encode()) ||
        (before!=null && before.photos.encode()!=ready.encode()) ||
        (moderation!=null && (before?.phase!=ListingVideoCompletionPhase.MODERATION_INTENT || !moderation.matches(witness))) ||
        !witness.isCurrent())return null
    val admission=listingVideoCompletionAdmission(ready,reply,expectVideo,expectedRow,moderation?.receipt) ?:return null
    val historicalIntent=ready.verificationIntent()
    val measured=objects.map{it.forWitness(witness) ?:return null}
    val photos=exactListingVideoPhotoRows(historicalIntent,reply,measured) ?:return null
    if(!photos.matches(historicalIntent)||photos.rowIds!=ready.rowIds||!witness.isCurrent())return null
    return ExactListingVideoCompletionSnapshot(witness,admission,listingVideoCompletionPlan(ready),moderation)
}
