package app.hypou.market

import app.hypou.shared.ApiRequest
import app.hypou.shared.ApiResponse
import app.hypou.shared.ApiTransport
import app.hypou.shared.SignInRequired
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import kotlin.test.*

/** Deterministic local responses exercise the actual A1 JSON adapter; no sockets or media. */
class OwnedListingVideoReaderTest {
    private val owner="00000000-0000-4000-8000-000000000001"
    private val item="00000000-0000-4000-8000-000000000002"
    private val rowId="00000000-0000-4000-8000-000000000003"
    private val upload="00000000-0000-4000-8000-000000000004"
    private val other="00000000-0000-4000-8000-000000000005"
    private val base="https://fixture.example.invalid"
    private val oldUrl="$base/storage/v1/object/public/item-videos/$owner/$item/$upload.mp4"
    private val cover="$base/functions/v1/item-media/item-images/$owner/$item/cover.jpg"
    private val expected=ApiRequest("GET",listOf("rest","v1","items"),
        mapOf("id" to "eq.$item","user_id" to "eq.$owner",
            "select" to "id,user_id,status,deleted_at,item_videos(id,user_id,item_id,video_url,thumbnail_url)",
            "deleted_at" to "is.null","status" to "neq.deleted"),
        authenticated=true)
    private fun video(url:String=oldUrl,who:String=owner,listing:String=item,
                      thumbnail:String="\"$cover\"")=
        """{"id":"$rowId","item_id":"$listing","user_id":"$who","video_url":"$url","thumbnail_url":$thumbnail}"""
    private fun listing(relation:String,who:String=owner,id:String=item,state:String="pending_moderation",deleted:String="null")=
        """{"id":"$id","user_id":"$who","status":"$state","deleted_at":$deleted,"item_videos":$relation}"""
    private fun response(relation:String)=ApiResponse(200,"[${listing(relation)}]")
    private class LocalApi(private val reply:suspend (ApiRequest)->ApiResponse):ApiTransport {
        val requests=mutableListOf<ApiRequest>()
        override suspend fun execute(request:ApiRequest):ApiResponse {
            requests+=request
            return reply(request)
        }
    }
    private fun reader(api:LocalApi,current:()->Boolean={true})=OwnedListingVideoReader(base,owner,
        A1MarketTransport(owner,api,MarketBinaryGateway{error("No binary lane")}),current)

    @Test fun exactOrdinaryAuthenticatedReadPreservesExpectedRawUrlAndThumbnail()=runTest {
        val api=LocalApi{response(video())}
        val value=assertIs<ListingVideoObservation.Known>(reader(api).read(item))
        assertEquals(ListingVideoScope(base,owner,item),value.scope)
        assertEquals(rowId,value.row.id)
        assertEquals(oldUrl,value.row.rawUrl)
        assertEquals(cover,value.row.thumbnailUrl)
        assertEquals(listOf(expected),api.requests)
        val array=LocalApi{response("[${video(thumbnail="null")}]")}
        val nullable=assertIs<ListingVideoObservation.Known>(reader(array).read(item))
        assertNull(nullable.row.thumbnailUrl)
        assertEquals(listOf(expected),array.requests)
    }
    @Test fun explicitNullOrEmptyRelationOnlyAfterOwnedParentReadProvesAbsence()=runTest {
        for(relation in listOf("null","[]")) {
            val api=LocalApi{response(relation)}
            val value=assertIs<ListingVideoObservation.VerifiedAbsent>(reader(api).read(item))
            assertEquals(ListingVideoScope(base,owner,item),value.scope)
            assertEquals(listOf(expected),api.requests)
        }
        for(raw in listOf("[]","{}","null","", "[${listing("null").replace(",\"item_videos\":null","")}]",
            "[${listing("null")},${listing("null")}]","[${listing("null").replace(",\"deleted_at\":null","")}]")) {
            val api=LocalApi{ApiResponse(200,raw)}
            assertSame(ListingVideoObservation.Unknown,reader(api).read(item),raw)
            assertEquals(listOf(expected),api.requests)
        }
    }
    @Test fun foreignDeletedMalformedAndSignedOrRedirectedUrlsNeverBecomeObservation()=runTest {
        for(raw in listOf(
            "[${listing("null",who=other)}]","[${listing("null",id=other)}]",
            "[${listing("null",state="deleted")}]","[${listing("null",deleted="\"2026-01-01\"")}]",
            "[${listing(video(who=other))}]","[${listing(video(listing=other))}]",
            "[${listing("[${video()},${video()}]")}]",
            "[${listing(video().replace(",\"thumbnail_url\":\"$cover\"",""))}]",
            "[${listing(video(url="$oldUrl?token=fixture"))}]",
            "[${listing(video(url="$base/storage/v1/object/sign/item-videos/$owner/$item/$upload.mp4?token=fixture"))}]",
            "[${listing(video(url=oldUrl.replace(base,"https://foreign.invalid")))}]",
            "[${listing(video(thumbnail="42"))}]","[not-json]"
        )) {
            val api=LocalApi{ApiResponse(200,raw)}
            assertSame(ListingVideoObservation.Unknown,reader(api).read(item),raw)
            assertEquals(listOf(expected),api.requests)
        }
    }
    @Test fun unavailableHttpOrSessionAndMalformedEnvelopeStayUnknownWithoutRetry()=runTest {
        for(status in listOf(0,204,301,401,403,404,429,500,503)) {
            val api=LocalApi{ApiResponse(status,"[${listing("null")}]")}
            assertSame(ListingVideoObservation.Unknown,reader(api).read(item))
            assertEquals(listOf(expected),api.requests)
        }
        val denied=LocalApi{throw SignInRequired()}
        assertSame(ListingVideoObservation.Unknown,reader(denied).read(item))
        assertEquals(listOf(expected),denied.requests)
        var count=0
        val badAdapter=OwnedListingVideoReader(base,owner,MarketTransport {
            count++
            // Rows alone without the actual transport's array envelope cannot prove absence.
            MarketReply(200,listOf(mapOf("id" to item,"user_id" to owner,
                "status" to "active","deleted_at" to null,"item_videos" to null)))
        },{true})
        assertSame(ListingVideoObservation.Unknown,badAdapter.read(item));assertEquals(1,count)
    }
    @Test fun lifetimeRetirementOrInvalidItemNeverLeaksObservationAndCancellationPropagates()=runTest {
        var current=false
        val waiting=CompletableDeferred<Unit>()
        val release=CompletableDeferred<Unit>()
        val api=LocalApi{waiting.complete(Unit);release.await();response(video())}
        val subject=reader(api){current}
        assertSame(ListingVideoObservation.Unknown,subject.read(item))
        current=true
        assertSame(ListingVideoObservation.Unknown,subject.read("not-a-uuid"))
        assertTrue(api.requests.isEmpty())
        val pending=async{subject.read(item)}
        waiting.await()
        current=false;release.complete(Unit)
        assertSame(ListingVideoObservation.Unknown,pending.await())
        assertEquals(listOf(expected),api.requests)
        val cancelled=LocalApi{throw CancellationException("fixture cancelled")}
        assertFailsWith<CancellationException>{reader(cancelled).read(item)}
        assertEquals(listOf(expected),cancelled.requests)
    }
}
