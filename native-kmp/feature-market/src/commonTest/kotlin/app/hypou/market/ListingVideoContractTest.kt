package app.hypou.market

import kotlin.test.*

class ListingVideoContractTest {
    private val owner="00000000-0000-4000-8000-000000000001"
    private val item="00000000-0000-4000-8000-000000000002"
    private val rowId="00000000-0000-4000-8000-000000000003"
    private val oldUpload="00000000-0000-4000-8000-000000000004"
    private val newUpload="00000000-0000-4000-8000-000000000005"
    private val otherOwner="00000000-0000-4000-8000-000000000006"
    private val otherItem="00000000-0000-4000-8000-000000000007"
    private val otherRow="00000000-0000-4000-8000-000000000008"
    private val origin="https://fixture.example.invalid"
    private val scope=ListingVideoScope(origin,owner,item)
    private val foreign=ListingVideoScope(origin,otherOwner,item)
    private val legacy="$origin/storage/v1/object/public/item-videos/$owner/$item/$oldUpload.mp4"
    private val cover="$origin/functions/v1/item-media/item-images/$owner/$item/cover.jpg"
    private val draft=ListingVideoDraft(newUpload,ListingVideoFormat.MP4,1024L,"a".repeat(64),true)
    private val newUrl=scope.proposedUrl(draft)
    private fun listing(embed:Any?):Map<String,Any?> = mapOf("id" to item,"user_id" to owner,
        "status" to "pending_moderation","deleted_at" to null,"item_videos" to embed)
    private fun row(url:String=legacy,thumb:String?=cover,id:String=rowId):Map<String,Any?> =
        mapOf("id" to id,"item_id" to item,"user_id" to owner,"video_url" to url,"thumbnail_url" to thumb)
    private fun observe(embed:Any?)=observeListingVideo(scope,200,listOf(listing(embed)))
    private fun foreignRead(embed:Any?)=observeListingVideo(foreign,200,listOf(listing(embed)+("user_id" to otherOwner)))
    private fun foreignKnown(url:String=legacy)=foreignRead(row(url.replace(owner,otherOwner),thumb=null)+("user_id" to otherOwner))
    private fun foreignAbsent()=foreignRead(null)
    private fun known()=assertIs<ListingVideoObservation.Known>(observe(row()))
    private fun absent()=assertIs<ListingVideoObservation.VerifiedAbsent>(observe(null))
    private fun replacement(observed:ListingVideoObservation=known(),thumb:String?=cover,d:ListingVideoDraft=draft)
        = assertIs<ListingVideoPlan.Replace>(planListingVideo(scope,ListingVideoIntent.Replace(observed,d,thumb)))
    private fun removal()=assertIs<ListingVideoPlan.Remove>(planListingVideo(scope,ListingVideoIntent.Remove(known())))
    private fun idReceipt(id:String=rowId)=listOf(mapOf("id" to id))

    @Test fun formatsAndSizeExactlyMatchProductionBucket(){
        assertEquals(mapOf("video/mp4" to "mp4","video/webm" to "webm","video/quicktime" to "mov","video/x-m4v" to "m4v"),
            ListingVideoFormat.entries.associate{it.mime to it.extension})
        for(format in ListingVideoFormat.entries) {
            assertEquals(format,ListingVideoFormat.fromMime(format.mime))
            val max=draft.copy(format=format,byteCount=52_428_800L)
            assertTrue(scope.proposedPath(max).endsWith("."+format.extension))
            assertEquals(1L,draft.copy(format=format,byteCount=1L).byteCount)
        }
        for(mime in listOf("video/avi","application/octet-stream","image/jpeg","VIDEO/MP4","video/mp4; charset=utf-8"))assertNull(ListingVideoFormat.fromMime(mime))
        for(size in listOf(0L,-1L,52_428_801L,Long.MAX_VALUE))assertFailsWith<IllegalArgumentException>{draft.copy(byteCount=size)}
    }
    @Test fun draftRequiresCanonicalStableIdentityDigestAndFrameEvidence(){
        for(id in listOf("x","../"+newUpload,newUpload.uppercase().replace('0','A')))assertFailsWith<IllegalArgumentException>{draft.copy(uploadId=id)}
        for(digest in listOf("a".repeat(63),"A".repeat(64),"z".repeat(64),""))assertFailsWith<IllegalArgumentException>{draft.copy(sha256=digest)}
        assertFailsWith<IllegalArgumentException>{draft.copy(decodedFrame=false)}
        assertEquals(scope.proposedPath(draft),scope.proposedPath(draft.copy()))
    }
    @Test fun verifiedAbsenceRequiresExplicitOwnerScopedSuccessfulRead(){
        assertEquals(absent(),observe(emptyList<Any>()))
        val invalid=listOf(
            emptyList(),listOf(listing(null),listing(null)),listOf(listing(null)-"item_videos"),
            listOf(listing(null)-"deleted_at"),listOf(listing(null)+("deleted_at" to "2026-01-01")),
            listOf(listing(null)+("status" to "deleted")),listOf(listing(null)+("status" to "")),
            listOf(listing(null)+("user_id" to otherOwner)),listOf(listing(null)+("id" to otherItem))
        )
        for(rows in invalid)assertEquals(ListingVideoObservation.Unknown,observeListingVideo(scope,200,rows))
        for(status in listOf(0,204,301,401,403,404,500))assertEquals(ListingVideoObservation.Unknown,observeListingVideo(scope,status,listOf(listing(null))))
    }
    @Test fun knownObservationRejectsInvalidOwnerItemAndMalformedVideoRelation(){
        assertEquals(known(),observe(listOf(row())))
        for(embed in listOf(
            "garbage",listOf(row(),row()),row()-"thumbnail_url",
            row()+("thumbnail_url" to 123),row()+("user_id" to otherOwner),
            row()+("item_id" to otherItem),row()+("id" to "invalid"),
            row()+("video_url" to null)
        ))assertEquals(ListingVideoObservation.Unknown,observe(embed))
    }
    @Test fun exactExpectedRawUrlNeverAcceptsSignedForeignOrEncodedPaths(){
        assertEquals(legacy,known().row.rawUrl)
        val canonical="$origin/functions/v1/item-media/item-videos/$owner/$item/$oldUpload.mp4"
        assertIs<ListingVideoObservation.Known>(observe(row(canonical)))
        for(raw in listOf(
            "$origin/storage/v1/object/sign/item-videos/$owner/$item/$oldUpload.mp4?token=fixture",
            "$legacy?token=fixture","$legacy#fragment",legacy.replace(owner,otherOwner),
            legacy.replace(item,otherItem),legacy.replace(origin,"https://foreign.invalid"),
            legacy.replace(origin,"https://fixture.example.invalid.evil"),legacy.replace(oldUpload,"../"+oldUpload),
            legacy.replace(".mp4",".avi"),legacy.replace(".mp4",".MP4"),legacy.replace(".mp4","%2Emp4")
        ))assertEquals(ListingVideoObservation.Unknown,observe(row(raw)),raw)
    }
    @Test fun keepNeverNeedsObservationAndUnknownOrForeignScopeCannotMutate(){
        assertSame(ListingVideoPlan.Keep,planListingVideo(scope,ListingVideoIntent.Keep))
        for(observed in listOf(ListingVideoObservation.Unknown,foreignAbsent(),
            foreignKnown())) {
            assertNull(planListingVideo(scope,ListingVideoIntent.Replace(observed,draft,cover)))
            assertNull(planListingVideo(scope,ListingVideoIntent.Remove(observed)))
        }
        assertNull(planListingVideo(scope,ListingVideoIntent.Remove(absent())))
    }
    @Test fun newAndReplacePlansUseExactRpcFieldsAndPreserveOldRawValue(){
        val new=replacement(absent())
        assertEquals(mapOf("p_item_id" to item,"p_expected_video_url" to null,"p_video_url" to newUrl,"p_thumbnail_url" to cover),new.rpcBody())
        val edit=replacement()
        assertEquals(legacy,edit.rpcBody()["p_expected_video_url"])
        assertEquals(newUrl,edit.rpcBody()["p_video_url"])
        assertEquals("$origin/functions/v1/item-media/item-videos/$owner/$item/$newUpload.mp4",edit.newUrl)
        assertNull(planListingVideo(scope,ListingVideoIntent.Replace(known(),draft.copy(uploadId=oldUpload),cover)))
    }
    @Test fun retryMustBindStableUploadScopeDigestSizeFormatAndOriginalObservation(){
        val original=replacement()
        assertTrue(sameListingVideoReplacement(original,replacement()))
        assertTrue(matchesListingVideoStage(original,scope,draft.copy()))
        assertFalse(matchesListingVideoStage(original,foreign,draft))
        for(changed in listOf(draft.copy(uploadId=otherRow),draft.copy(byteCount=1025L),
            draft.copy(format=ListingVideoFormat.WEBM),draft.copy(sha256="b".repeat(64)))) {
            assertFalse(matchesListingVideoStage(original,scope,changed))
            assertFalse(sameListingVideoReplacement(original,replacement(d=changed)))
        }
        assertFalse(sameListingVideoReplacement(original,replacement(absent())))
        assertFalse(sameListingVideoReplacement(original,replacement(thumb=null)))
    }
    @Test fun proposedThumbnailIsCanonicalOwnedImageOrNull(){
        assertEquals(null,replacement(thumb=null).rpcBody()["p_thumbnail_url"])
        for(thumb in listOf("$cover?token=fixture",cover.replace(owner,otherOwner),cover.replace(item,otherItem),
            cover.replace("functions/v1/item-media","storage/v1/object/sign"),
            cover.replace("functions/v1/item-media","storage/v1/object/public"),newUrl)) {
            assertNull(planListingVideo(scope,ListingVideoIntent.Replace(known(),draft,thumb)))
        }
        assertEquals(ListingVideoObservation.Unknown,observe(row(thumb="$cover?token=fixture")))
    }
    @Test fun replaceReceiptRequiresExactRowsAndIndependentOwnerReadback(){
        val plan=replacement()
        val exact=observe(row(newUrl))
        assertEquals(ListingVideoReceipt.Confirmed(rowId),verifyListingVideoReplacement(plan,200,idReceipt(),exact))
        assertEquals(ListingVideoReceipt.Confirmed(rowId),verifyListingVideoReplacement(plan,201,idReceipt(),exact))
        for(read in listOf(ListingVideoObservation.Unknown,absent(),observe(row()),observe(row(newUrl,thumb=null)),
            observe(row(newUrl,id=otherRow)),foreignKnown(newUrl))) {
            assertEquals(ListingVideoReceipt.Unconfirmed,verifyListingVideoReplacement(plan,200,idReceipt(),read))
        }
        for(rows in listOf(emptyList(),idReceipt(otherRow),idReceipt()+idReceipt(),listOf(mapOf("id" to rowId,"unexpected" to true)))) {
            assertEquals(ListingVideoReceipt.Unconfirmed,verifyListingVideoReplacement(plan,200,rows,exact))
        }
    }
    @Test fun lostRpcOnlyReconcilesExactDesiredStateAndDenialsDoNotSucceed(){
        val plan=replacement(absent())
        val exact=observe(row(newUrl,id=otherRow))
        for(status in listOf(0,500,503,599)) {
            assertEquals(ListingVideoReceipt.Confirmed(otherRow),verifyListingVideoReplacement(plan,status,emptyList(),exact))
            assertEquals(ListingVideoReceipt.Unconfirmed,verifyListingVideoReplacement(plan,status,emptyList(),absent()))
            assertEquals(ListingVideoReceipt.Unconfirmed,verifyListingVideoReplacement(plan,status,idReceipt(),exact))
        }
        for(status in listOf(400,401,403,409,422))assertEquals(ListingVideoReceipt.Denied,verifyListingVideoReplacement(plan,status,emptyList(),exact))
        assertEquals(ListingVideoReceipt.Unconfirmed,verifyListingVideoReplacement(plan,302,emptyList(),exact))
    }
    @Test fun conditionalRemovalBindsIdOwnerItemAndExactExpectedRawUrl(){
        val plan=removal()
        assertEquals(mapOf("id" to "eq.$rowId","item_id" to "eq.$item","user_id" to "eq.$owner","video_url" to "eq.$legacy"),plan.filters())
        assertEquals(ListingVideoReceipt.Confirmed(rowId),verifyListingVideoRemoval(plan,200,idReceipt(),absent()))
        assertEquals(ListingVideoReceipt.Confirmed(rowId),verifyListingVideoRemoval(plan,200,emptyList(),absent()))
        for(status in listOf(0,204,500,503))assertEquals(ListingVideoReceipt.Confirmed(rowId),verifyListingVideoRemoval(plan,status,emptyList(),absent()))
        for(read in listOf(ListingVideoObservation.Unknown,known(),observe(row(newUrl)),foreignAbsent())) {
            assertEquals(ListingVideoReceipt.Unconfirmed,verifyListingVideoRemoval(plan,200,idReceipt(),read))
        }
        assertEquals(ListingVideoReceipt.Unconfirmed,verifyListingVideoRemoval(plan,200,idReceipt(otherRow),absent()))
        assertEquals(ListingVideoReceipt.Unconfirmed,verifyListingVideoRemoval(plan,0,idReceipt(),absent()))
        assertEquals(ListingVideoReceipt.Denied,verifyListingVideoRemoval(plan,403,emptyList(),absent()))
    }
}
