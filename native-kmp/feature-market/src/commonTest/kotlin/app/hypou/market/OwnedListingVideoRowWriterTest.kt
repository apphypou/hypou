package app.hypou.market

import app.hypou.shared.ApiRequest
import app.hypou.shared.ApiResponse
import app.hypou.shared.ApiTransport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.*

class OwnedListingVideoRowWriterTest {
    private val owner="00000000-0000-4000-8000-000000000001"
    private val item="00000000-0000-4000-8000-000000000002"
    private val rowId="00000000-0000-4000-8000-000000000003"
    private val oldUpload="00000000-0000-4000-8000-000000000004"
    private val upload="00000000-0000-4000-8000-000000000005"
    private val other="00000000-0000-4000-8000-000000000006"
    private val origin="https://fixture.example.invalid"
    private val scope=ListingVideoScope(origin,owner,item)
    private val old="$origin/storage/v1/object/public/item-videos/$owner/$item/$oldUpload.mp4"
    private val cover="$origin/functions/v1/item-media/item-images/$owner/$item/cover.jpg"
    private val draft=ListingVideoDraft(upload,ListingVideoFormat.MP4,1024,"a".repeat(64),true)
    private val desired=scope.proposedUrl(draft)
    private fun row(url:String=old,thumbnail:String?=cover,id:String=rowId)=mapOf(
        "id" to id,"item_id" to item,"user_id" to owner,"video_url" to url,"thumbnail_url" to thumbnail)
    private fun observed(embed:Any?)=observeListingVideo(scope,200,listOf(mapOf("id" to item,
        "user_id" to owner,"status" to "active","deleted_at" to null,"item_videos" to embed)))
    private fun replace(original:Any?=row(),thumbnail:String?=cover)=assertIs<ListingVideoPlan.Replace>(
        planListingVideo(scope,ListingVideoIntent.Replace(observed(original),draft,thumbnail)))
    private fun remove()=assertIs<ListingVideoPlan.Remove>(planListingVideo(scope,ListingVideoIntent.Remove(observed(row()))))
    private fun objectReceipt(plan:ListingVideoPlan.Replace)=assertNotNull(verifyListingVideoObjectRead(plan,scope,200,
        scope.proposedPath(plan.draft),plan.draft.format.mime,plan.draft.byteCount,plan.draft.sha256))
    private fun rawRow(url:String=old,thumbnail:String?=cover,id:String=rowId)=
        """{"id":"$id","item_id":"$item","user_id":"$owner","video_url":"$url","thumbnail_url":${if(thumbnail==null)"null" else "\"$thumbnail\""}}"""
    private fun read(rel:String)=ApiResponse(200,
        """[{"id":"$item","user_id":"$owner","status":"active","deleted_at":null,"item_videos":$rel}]""")
    private fun idReceipt(id:String=rowId)=ApiResponse(200,"""[{"id":"$id"}]""")
    private class Api(private val response:suspend (Int,ApiRequest)->ApiResponse):ApiTransport {
        val calls=mutableListOf<ApiRequest>()
        override suspend fun execute(request:ApiRequest):ApiResponse {
            calls+=request
            return response(calls.size,request)
        }
    }
    private fun transport(api:Api)=A1MarketTransport(owner,api,MarketBinaryGateway{error("No media lane")})
    private fun writer(api:Api,current:()->Boolean={true})=OwnedListingVideoRowWriter(origin,owner,transport(api),current)
    private fun assertRead(request:ApiRequest) {
        assertEquals(ApiRequest("GET",listOf("rest","v1","items"),mapOf(
            "id" to "eq.$item","user_id" to "eq.$owner",
            "select" to "id,user_id,status,deleted_at,item_videos(id,user_id,item_id,video_url,thumbnail_url)",
            "deleted_at" to "is.null","status" to "neq.deleted"),authenticated=true),request)
    }
    private fun assertRpc(request:ApiRequest,expected:String?){
        assertEquals("POST",request.method)
        assertEquals(listOf("rest","v1","rpc","replace_item_video_if_current"),request.path)
        assertTrue(request.authenticated);assertTrue(request.query.isEmpty());assertTrue(request.headers.isEmpty())
        val expectedJson="""{"p_item_id":"$item","p_expected_video_url":${if(expected==null)"null" else "\"$expected\""},"p_video_url":"$desired","p_thumbnail_url":"$cover"}"""
        assertEquals(Json.parseToJsonElement(expectedJson),Json.parseToJsonElement(assertNotNull(request.body)))
    }

    @Test fun ordinaryGenericA1SendStillDeniesBothVideoWriteRoutes()=runTest {
        val api=Api{_,_->error("No requests permitted")}
        val a1=transport(api)
        for(request in listOf(
            MarketRequest("POST","rest/v1/rpc/replace_item_video_if_current",body=replace().rpcBody()),
            MarketRequest("DELETE","rest/v1/item_videos",query=remove().filters()+("select" to "id"),
                headers=mapOf("Prefer" to "return=representation")),
            MarketRequest("POST","rest/v1/item_videos"),
            MarketRequest("PATCH","rest/v1/item_videos")
        ))assertFailsWith<IllegalArgumentException>{a1.send(request)}
        assertTrue(api.calls.isEmpty())
    }
    @Test fun ownerCreateAndReplaceDispatchOnlyExactRpcThenReadback()=runTest {
        for(original in listOf(null,row())) {
            val plan=replace(original)
            val api=Api{n,_->when(n){1->read(if(original==null)"null" else rawRow());2->idReceipt();3->read(rawRow(desired));else->error("Unexpected retry")}}
            assertEquals(ListingVideoRowResult.ConfirmedAfterAttempt(rowId),writer(api).replace(plan,objectReceipt(plan)))
            assertEquals(3,api.calls.size)
            assertRead(api.calls[0]);assertRpc(api.calls[1],if(original==null)null else old);assertRead(api.calls[2])
        }
    }
    @Test fun missingStagedProofUnknownStaleAndForeignOwnerNeverWrite()=runTest {
        val plan=replace()
        val api=Api{_,_->read(rawRow())}
        assertSame(ListingVideoRowResult.Unknown,writer(api).replace(plan,null))
        assertEquals(1,api.calls.size);assertRead(api.calls.single())
        for(before in listOf(read("null"),read(rawRow(desired,thumbnail=null)))) {
            val stale=Api{_,_->before}
            assertSame(ListingVideoRowResult.Changed,writer(stale).replace(plan,objectReceipt(plan)))
            assertEquals(1,stale.calls.size)
        }
        val unavailable=Api{_,_->ApiResponse(503,"")}
        assertSame(ListingVideoRowResult.Unknown,writer(unavailable).replace(plan,objectReceipt(plan)))
        assertEquals(1,unavailable.calls.size)
        val foreign=Api{_,_->error("No request")}
        val wrong=OwnedListingVideoRowWriter(origin,other,transport(foreign),{true})
        assertSame(ListingVideoRowResult.Unknown,wrong.replace(plan,objectReceipt(plan)))
        assertTrue(foreign.calls.isEmpty())
        val readback=read(rawRow()).body.replace("\"user_id\":\"$owner\"","\"user_id\":\"$other\"")
        val fakeForeign=Api{_,_->ApiResponse(200,readback)}
        assertSame(ListingVideoRowResult.Unknown,writer(fakeForeign).replace(plan,objectReceipt(plan)))
        assertEquals(1,fakeForeign.calls.size)
    }
    @Test fun stagedReceiptRequiresExactObjectPathMimeLengthDigestAndScope()=runTest {
        val plan=replace()
        val path=scope.proposedPath(draft)
        for(status in listOf(0,204,403,404,500))assertNull(verifyListingVideoObjectRead(plan,scope,status,path,draft.format.mime,draft.byteCount,draft.sha256))
        assertNull(verifyListingVideoObjectRead(plan,scope.copy(owner=other),200,path,draft.format.mime,draft.byteCount,draft.sha256))
        assertNull(verifyListingVideoObjectRead(plan,scope,200,path+"?token=fixture",draft.format.mime,draft.byteCount,draft.sha256))
        assertNull(verifyListingVideoObjectRead(plan,scope,200,path,"video/webm",draft.byteCount,draft.sha256))
        assertNull(verifyListingVideoObjectRead(plan,scope,200,path,draft.format.mime,draft.byteCount+1,draft.sha256))
        assertNull(verifyListingVideoObjectRead(plan,scope,200,path,draft.format.mime,draft.byteCount,"b".repeat(64)))
        val api=Api{_,_->error("No request")}
        assertFailsWith<IllegalArgumentException>{transport(api).sendOwnedListingVideoRow(plan,null)}
        val changed=assertIs<ListingVideoPlan.Replace>(planListingVideo(scope,
            ListingVideoIntent.Replace(observed(row()),draft.copy(sha256="b".repeat(64)),cover)))
        assertFailsWith<IllegalArgumentException>{transport(api).sendOwnedListingVideoRow(changed,objectReceipt(plan))}
        assertTrue(api.calls.isEmpty())
    }
    @Test fun explicitRetryReconcilesAlreadyObservedWithoutSendingAgain()=runTest {
        val plan=replace()
        val api=Api{_,_->read(rawRow(desired))}
        assertEquals(ListingVideoRowResult.AlreadyObserved(rowId),writer(api).replace(plan,null))
        assertEquals(1,api.calls.size);assertRead(api.calls.single())
        val deleted=Api{_,_->read("null")}
        assertEquals(ListingVideoRowResult.AlreadyObserved(rowId),writer(deleted).remove(remove()))
        assertEquals(1,deleted.calls.size);assertRead(deleted.calls.single())
    }
    @Test fun uncertainAckRequiresExactDesiredReadbackAndNeverRetriesAutomatically()=runTest {
        val plan=replace()
        for(status in listOf(0,500,503)) {
            val api=Api{n,_->when(n){1->read(rawRow());2->ApiResponse(status,"");3->read(rawRow(desired));else->error("Unexpected retry")}}
            assertEquals(ListingVideoRowResult.ConfirmedAfterAttempt(rowId),writer(api).replace(plan,objectReceipt(plan)))
            assertEquals(3,api.calls.size)
        }
        for(response in listOf(read(rawRow()),read(rawRow(desired,thumbnail=null)),read(rawRow(desired,id=other)),ApiResponse(403,""))) {
            val api=Api{n,_->when(n){1->read(rawRow());2->ApiResponse(503,"");3->response;else->error("Unexpected retry")}}
            assertSame(ListingVideoRowResult.Unknown,writer(api).replace(plan,objectReceipt(plan)))
            assertEquals(3,api.calls.size)
        }
    }
    @Test fun definitiveDenialOrMalformedRpcNeverReportsSuccessEvenIfReadbackMatches()=runTest {
        val plan=replace()
        for(status in listOf(401,403,409,422)) {
            val api=Api{n,_->when(n){1->read(rawRow());2->ApiResponse(status,"");3->read(rawRow(desired));else->error("Unexpected retry")}}
            assertSame(ListingVideoRowResult.Denied,writer(api).replace(plan,objectReceipt(plan)))
            assertEquals(3,api.calls.size)
        }
        for(body in listOf("","{}", "[not-json]", """[{"id":"$other"}]""", """[{"id":"$rowId"},{"id":"$rowId"}]""")) {
            val api=Api{n,_->when(n){1->read(rawRow());2->ApiResponse(200,body);3->read(rawRow(desired));else->error("Unexpected retry")}}
            assertSame(ListingVideoRowResult.Unknown,writer(api).replace(plan,objectReceipt(plan)))
            assertEquals(3,api.calls.size)
        }
    }
    @Test fun removeUsesExactIdOwnerItemExpectedUrlAndRepresentationThenVerifiedAbsence()=runTest {
        val plan=remove()
        val api=Api{n,_->when(n){1->read(rawRow());2->idReceipt();3->read("null");else->error("Unexpected retry")}}
        assertEquals(ListingVideoRowResult.ConfirmedAfterAttempt(rowId),writer(api).remove(plan))
        assertEquals(3,api.calls.size);assertRead(api.calls[0]);assertRead(api.calls[2])
        assertEquals(ApiRequest("DELETE",listOf("rest","v1","item_videos"),mapOf(
            "id" to "eq.$rowId","item_id" to "eq.$item","user_id" to "eq.$owner","video_url" to "eq.$old","select" to "id"),
            authenticated=true,headers=mapOf("Prefer" to "return=representation")),api.calls[1])
        val stale=Api{_,_->read(rawRow(desired))}
        assertSame(ListingVideoRowResult.Changed,writer(stale).remove(plan));assertEquals(1,stale.calls.size)
        val lost=Api{n,_->when(n){1->read(rawRow());2->ApiResponse(503,"");3->read("null");else->error("Unexpected retry")}}
        assertEquals(ListingVideoRowResult.ConfirmedAfterAttempt(rowId),writer(lost).remove(plan))
        val conflict=Api{n,_->when(n){1->read(rawRow());2->ApiResponse(503,"");3->read(rawRow(desired));else->error("Unexpected retry")}}
        assertSame(ListingVideoRowResult.Unknown,writer(conflict).remove(plan))
    }
    @Test fun retirementDuringWriteAndCancellationDoNotExposeLateReceipt()=runTest {
        var current=true
        val started=CompletableDeferred<Unit>();val release=CompletableDeferred<Unit>()
        val api=Api{n,_->when(n){1->read(rawRow());2->{started.complete(Unit);release.await();idReceipt()};else->error("Retired cannot read")}}
        val plan=replace()
        val pending=async{writer(api){current}.replace(plan,objectReceipt(plan))}
        started.await();current=false;release.complete(Unit)
        assertSame(ListingVideoRowResult.Unknown,pending.await());assertEquals(2,api.calls.size)
        val cancelled=Api{n,_->if(n==1)read(rawRow()) else throw CancellationException("fixture")}
        assertFailsWith<CancellationException>{writer(cancelled).replace(plan,objectReceipt(plan))}
        assertEquals(2,cancelled.calls.size)
    }
    @Test fun concurrentIdenticalPlanDispatchesOneRpcAndSecondObservesCurrent()=runTest {
        val started=CompletableDeferred<Unit>();val release=CompletableDeferred<Unit>()
        val api=Api{n,_->when(n){1->read(rawRow());2->{started.complete(Unit);release.await();idReceipt()};3,4->read(rawRow(desired));else->error("Duplicate mutation")}}
        val plan=replace();val proof=objectReceipt(plan);val subject=writer(api)
        val first=async{subject.replace(plan,proof)}
        try {
            started.await()
            val second=async(start=CoroutineStart.UNDISPATCHED){subject.replace(plan,proof)}
            assertEquals(2,api.calls.size)
            release.complete(Unit)
            assertEquals(ListingVideoRowResult.ConfirmedAfterAttempt(rowId),first.await())
            assertEquals(ListingVideoRowResult.AlreadyObserved(rowId),second.await())
            assertEquals(listOf("GET","POST","GET","GET"),api.calls.map{it.method})
        } finally {release.complete(Unit)}
    }
}
