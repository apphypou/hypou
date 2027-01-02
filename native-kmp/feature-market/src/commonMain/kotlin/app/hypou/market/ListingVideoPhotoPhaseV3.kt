package app.hypou.market

/**
 * Dormant version-3 photo phase contract. Wraps the immutable original v2
 * PENDING_OBSERVED bytes rather than changing their format or phase ordinals.
 * No storage mutation or activation. The same l-<item> CAS may be introduced
 * later only in a fresh explicitly authorized video flow: exact current v2
 * bytes, exact empty owner photo relation, actual frozen local JPEG manifest.
 * Existing v2 pending/held/ready attempts must NOT auto-migrate or be adopted.
 * Old v1/v2 readers cannot be shipped with active v3 writes.
 */
internal enum class ListingVideoPhotoPhase { PHOTOS_INTENT, PHOTOS_READY }
internal enum class ListingVideoPhotoResumePolicy { READ_PHOTOS_ONLY, HELD_READY_FOR_NEXT_STAGE }

internal class ListingVideoPhotoPhaseV3 private constructor(
    val original:ListingVideoJournalV2,val manifest:ListingVideoPhotoManifest,
    val phase:ListingVideoPhotoPhase,private val observedIds:List<String>
) {
    val scope get()=original.scope
    val key get()=original.key
    val rowIds:List<String> get()=observedIds.toList()
    init {
        require(original.phase==ListingVideoJournalPhase.PENDING_OBSERVED &&
            manifest.matches(original.scope,original.listing))
        when(phase){
            ListingVideoPhotoPhase.PHOTOS_INTENT -> require(observedIds.isEmpty())
            ListingVideoPhotoPhase.PHOTOS_READY -> {
                require(observedIds.size==manifest.photos.size &&
                    observedIds.toSet().size==observedIds.size &&
                    observedIds.all{it==MarketRules.uuid(it)})
            }
        }
    }
    /** Reconstruct only the exact historical intent identity for fresh object
     * rehash receipt binding. This does not issue a volatile dispatch ticket. */
    internal fun verificationIntent():ListingVideoPhotoPhaseV3 {
        require(phase==ListingVideoPhotoPhase.PHOTOS_READY)
        return ListingVideoPhotoPhaseV3(original,manifest,ListingVideoPhotoPhase.PHOTOS_INTENT,emptyList())
    }
    fun resumePolicy()=when(phase){
        ListingVideoPhotoPhase.PHOTOS_INTENT -> ListingVideoPhotoResumePolicy.READ_PHOTOS_ONLY
        ListingVideoPhotoPhase.PHOTOS_READY -> ListingVideoPhotoResumePolicy.HELD_READY_FOR_NEXT_STAGE
    }

    /** Only exact all-photo proof may propose READY. The caller must CAS its
     * exact raw PHOTOS_INTENT under the owner lease. Never drop the manifest
     * by downgrading to v2 PHOTOS_READY; future object phase must retain v3.
     */
    fun observePhotos(receipt:VerifiedListingVideoPhotos):ListingVideoPhotoPhaseV3 {
        require(phase==ListingVideoPhotoPhase.PHOTOS_INTENT && receipt.matches(this))
        return ListingVideoPhotoPhaseV3(original,manifest,ListingVideoPhotoPhase.PHOTOS_READY,receipt.rowIds)
            .also{it.encode()}
    }
    fun encode():String=packed(listOf("3","listing-video-create-photos",original.encode(),
        packed(manifest.photos.flatMap{listOf(it.photoId,it.position.toString(),it.byteCount.toString(),it.sha256)}),
        phase.name,packed(observedIds))).also{require(it.length<=48_000)}

    companion object {
        /** Proposal for new durable intent, NOT a write ticket. Future CAS from
         * the exact original v2 raw is mandatory before any photo mutation.
         * Explicit local manifest/empty proof supplied by the fresh owner flow.
         */
        fun begin(record:ListingVideoJournalV2,manifest:ListingVideoPhotoManifest,
            admission:EmptyPendingVideoPhotos):ListingVideoPhotoPhaseV3 {
            require(record.phase==ListingVideoJournalPhase.PENDING_OBSERVED &&
                manifest.matches(record.scope,record.listing) && admission.matches(record,manifest))
            return ListingVideoPhotoPhaseV3(record,manifest,ListingVideoPhotoPhase.PHOTOS_INTENT,emptyList())
                .also{it.encode()}
        }

        /** Loaded intent is always READ_PHOTOS_ONLY, never a fresh ticket.
         * No reinterpretation of malformed/old v1/v2 bytes.
         */
        fun decode(raw:String,scope:ListingVideoScope,key:String):ListingVideoPhotoPhaseV3 {
            val f=unpacked(raw)
            require(f.size==6 && f[0]=="3" && f[1]=="listing-video-create-photos")
            val old=ListingVideoJournalV2.decode(f[2],scope,key)
            val photos=unpacked(f[3])
            require(photos.size in 4..40 && photos.size%4==0)
            val manifest=ListingVideoPhotoManifest.freeze(scope,old.listing,photos.chunked(4).map{
                ListingVideoPhotoFingerprint(it[0],it[1].toInt(),it[2].toInt(),it[3])
            })
            return ListingVideoPhotoPhaseV3(old,manifest,ListingVideoPhotoPhase.valueOf(f[4]),
                unpacked(f[5])).also{require(it.encode()==raw)}
        }
    }
}
