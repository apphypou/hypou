package app.hypou.market

/**
 * Held create-only completion contract. This record wraps the complete v3
 * PHOTOS_READY bytes and never downgrades to v2 or loses photo row identities.
 * The derived plan uses first verified photo as canonical fallback thumbnail;
 * no second thumbnail object, blanket delete, overwrite or old-row adoption.
 *
 * A transition is only a proposal for exact same-key CAS under the actual
 * repository/owner lease. No wire calls or active journal writer exist here.
 * Restored INTENT phases are strictly read-only; fresh effect authority must
 * eventually be minted by the same serialized CAS, not decoded from this record.
 */
internal enum class ListingVideoCompletionPhase {
    PHOTOS_READY, OBJECT_INTENT, OBJECT_OBSERVED, ROW_INTENT, ROW_OBSERVED, MODERATION_INTENT, DONE
}
internal enum class ListingVideoCompletionResume {
    EXPLICIT_CONTINUE, READ_OBJECT_ONLY, READ_ROW_ONLY, READ_MODERATION_ONLY, TERMINAL
}
internal class ListingVideoCompletionV4 private constructor(
    val photos:ListingVideoPhotoPhaseV3,val phase:ListingVideoCompletionPhase,
    val rowId:String?,val moderation:MarketModeration?
) {
    val scope get()=photos.scope
    val key get()=photos.key
    val plan get()=listingVideoCompletionPlan(photos)
    init {
        require(photos.phase==ListingVideoPhotoPhase.PHOTOS_READY)
        require((phase>=ListingVideoCompletionPhase.ROW_OBSERVED)==(rowId!=null))
        require(rowId==null || rowId==MarketRules.uuid(rowId))
        require((phase==ListingVideoCompletionPhase.DONE)==(moderation!=null))
        require(moderation==null || moderation.state in setOf("queued","approved","rejected"))
    }
    fun resumePolicy()=when(phase){
        ListingVideoCompletionPhase.OBJECT_INTENT -> ListingVideoCompletionResume.READ_OBJECT_ONLY
        ListingVideoCompletionPhase.ROW_INTENT -> ListingVideoCompletionResume.READ_ROW_ONLY
        ListingVideoCompletionPhase.MODERATION_INTENT -> ListingVideoCompletionResume.READ_MODERATION_ONLY
        ListingVideoCompletionPhase.DONE -> ListingVideoCompletionResume.TERMINAL
        else -> ListingVideoCompletionResume.EXPLICIT_CONTINUE
    }
    private fun next(to:ListingVideoCompletionPhase,row:String?=rowId,outcome:MarketModeration?=moderation):ListingVideoCompletionV4 {
        require(to.ordinal==phase.ordinal+1)
        return ListingVideoCompletionV4(photos,to,row,outcome).also{it.encode()}
    }
    private fun absent(snapshot:ListingVideoCompletionSnapshot)=
        snapshot.matches(photos,this,plan,null,false)
    private fun present(snapshot:ListingVideoCompletionSnapshot)=
        snapshot.rowId!=null && snapshot.matches(photos,this,plan,rowId,true)
    fun claimObjectWrite(snapshot:ListingVideoCompletionSnapshot):ListingVideoCompletionV4 {
        require(phase==ListingVideoCompletionPhase.PHOTOS_READY && absent(snapshot))
        return next(ListingVideoCompletionPhase.OBJECT_INTENT)
    }
    fun observeObject(snapshot:ListingVideoCompletionSnapshot,objectReceipt:ListingVideoCompletionObjectReceipt):ListingVideoCompletionV4 {
        require(phase==ListingVideoCompletionPhase.OBJECT_INTENT && absent(snapshot) && objectReceipt.matches(snapshot.witness,plan))
        return next(ListingVideoCompletionPhase.OBJECT_OBSERVED)
    }
    fun claimRowWrite(snapshot:ListingVideoCompletionSnapshot,objectReceipt:ListingVideoCompletionObjectReceipt):ListingVideoCompletionV4 {
        require(phase==ListingVideoCompletionPhase.OBJECT_OBSERVED && absent(snapshot) && objectReceipt.matches(snapshot.witness,plan))
        return next(ListingVideoCompletionPhase.ROW_INTENT)
    }
    fun observeRow(snapshot:ListingVideoCompletionSnapshot,objectReceipt:ListingVideoCompletionObjectReceipt):ListingVideoCompletionV4 {
        require(phase==ListingVideoCompletionPhase.ROW_INTENT && present(snapshot) && objectReceipt.matches(snapshot.witness,plan))
        return next(ListingVideoCompletionPhase.ROW_OBSERVED,row=snapshot.rowId)
    }
    fun claimModeration(snapshot:ListingVideoCompletionSnapshot,objectReceipt:ListingVideoCompletionObjectReceipt):ListingVideoCompletionV4 {
        require(phase==ListingVideoCompletionPhase.ROW_OBSERVED && present(snapshot) && objectReceipt.matches(snapshot.witness,plan))
        return next(ListingVideoCompletionPhase.MODERATION_INTENT)
    }
    /** A real adapter must use independent owner RPC receipt AND a fresh exact
     * item/media snapshot with matching terminal state, not assume POST success.
     * Queued is accepted as awaiting analysis, never as a published listing. */
    fun observeModeration(receipt:ListingVideoCompletionModerationReceipt,snapshot:ListingVideoCompletionSnapshot,
        objectReceipt:ListingVideoCompletionObjectReceipt):ListingVideoCompletionV4 {
        require(phase==ListingVideoCompletionPhase.MODERATION_INTENT && receipt.receipt.scope==scope &&
            snapshot.matches(photos,this,plan,rowId,true,receipt) && objectReceipt.matches(snapshot.witness,plan))
        return next(ListingVideoCompletionPhase.DONE,outcome=receipt.receipt.outcome)
    }
    fun encode()=packed(listOf("4","listing-video-create-completion",photos.encode(),phase.name,
        rowId.orEmpty(),moderation?.state.orEmpty(),moderation?.reason.orEmpty())).also{require(it.length<=48_000)}
    companion object {
        /** Explicit continuation only after rehashing all frozen photo bytes
         * and observing the identical owner/PENDING item with no video row. */
        fun begin(photos:ListingVideoPhotoPhaseV3,snapshot:ListingVideoCompletionSnapshot):ListingVideoCompletionV4 {
            require(photos.phase==ListingVideoPhotoPhase.PHOTOS_READY &&
                snapshot.matches(photos,null,listingVideoCompletionPlan(photos),null,false))
            return ListingVideoCompletionV4(photos,ListingVideoCompletionPhase.PHOTOS_READY,null,null).also{it.encode()}
        }
        /** Decoded state is historical data. Never yields a fresh dispatch ticket. */
        fun decode(raw:String,scope:ListingVideoScope,key:String):ListingVideoCompletionV4 {
            val f=unpacked(raw)
            require(f.size==7 && f[0]=="4" && f[1]=="listing-video-create-completion")
            val photos=ListingVideoPhotoPhaseV3.decode(f[2],scope,key)
            val moderation=if(f[5].isEmpty() && f[6].isEmpty())null else MarketModeration(f[5],f[6])
            return ListingVideoCompletionV4(photos,ListingVideoCompletionPhase.valueOf(f[3]),
                f[4].takeIf{it.isNotEmpty()},moderation).also{require(it.encode()==raw)}
        }
    }
}
