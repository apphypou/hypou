package app.hypou.market

import app.hypou.shared.ApiResponse
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class ListingVideoBoundOwnerReadFenceTest {
    private val owner="00000000-0000-4000-8000-000000000001"
    private val item="00000000-0000-4000-8000-000000000002"
    private val other="00000000-0000-4000-8000-000000000003"
    private val origin="https://fixture.example.invalid"
    private val scope=ListingVideoScope(origin,owner,item)
    private val query=mapOf("id" to "eq."+item,"user_id" to "eq."+owner,
        "select" to "id,user_id,status,deleted_at,item_videos(id,user_id,item_id,video_url,thumbnail_url)",
        "deleted_at" to "is.null","status" to "neq.deleted")
    private val exact=MarketRequest("GET","rest/v1/items",query)
    private fun row(user:String=owner,listing:String=item,relation:String="[]")=
        ApiResponse(200,"""[{"id":"$listing","user_id":"$user","status":"active","deleted_at":null,"item_videos":$relation}]""")
    private class Fixture {
        var active=true;var retired=0
        val calls=mutableListOf<String>()
    }
    private fun wire(f:Fixture,read:suspend (()->Boolean)->ApiResponse?):MarketTransport=
        listingVideoBoundOwnerReadFence(scope,ListingVideoBoundReadPort{id,live->f.calls+=id;read(live)},
            {f.active},{f.retired++})
    private suspend fun read(f:Fixture,w:MarketTransport)=OwnedListingVideoReader(origin,owner,w){f.active}.read(item)

    @Test fun constructionIsInertAndExplicitOwnerReadUsesOnlyFixedTypedItem()=runBlocking {
        val f=Fixture();val w=wire(f){live->assertTrue(live());row()}
        assertTrue(f.calls.isEmpty());assertTrue(read(f,w) is ListingVideoObservation.VerifiedAbsent)
        assertEquals(listOf(item),f.calls);assertEquals(0,f.retired)
    }
    @Test fun alteredMethodOwnerItemQueryOrSignerNeverReachesTypedPort()=runBlocking {
        val f=Fixture();val w=wire(f){error("must not dispatch")}
        for(r in listOf(exact.copy(query=query+("user_id" to "eq.$other")),
            exact.copy(query=query+("id" to "eq.$other")),
            exact.copy(query=query+("select" to "id")),
            exact.copy(method="PATCH",body=mapOf("status" to "active")),
            exact.copy(headers=mapOf("Prefer" to "return=representation")),
            exact.copy(path="rest/v1/item_images"),
            exact.copy(path="storage/v1/object/sign/item-videos",method="POST",query=emptyMap(),body=mapOf("paths" to listOf("fixture"),"expiresIn" to 600)))){
            assertTrue(runCatching{w.send(r)}.isFailure)
        }
        assertTrue(f.calls.isEmpty())
    }
    @Test fun deniedUnknownMalformedForeignAndExcessRepliesNeverAssertAbsence()=runBlocking {
        for(v in listOf(null,ApiResponse(403,"[]"),ApiResponse(200,"[]"),ApiResponse(200,"{}"),
            ApiResponse(200," ".repeat(65537)),row(user=other),row(listing=other))) {
            val f=Fixture();val w=wire(f){v}
            assertSame(ListingVideoObservation.Unknown,read(f,w));assertEquals(listOf(item),f.calls)
            assertEquals(0,f.retired)
        }
    }
    @Test fun preexistingRouteRetirementPreventsCallAndIsSticky()=runBlocking {
        val f=Fixture();val w=wire(f){error("must not dispatch")}
        f.active=false;assertTrue(runCatching{w.send(exact)}.exceptionOrNull() is CancellationException)
        f.active=true;assertTrue(runCatching{w.send(exact)}.exceptionOrNull() is CancellationException)
        assertTrue(f.calls.isEmpty());assertEquals(1,f.retired)
    }
    @Test fun observedRetiredRouteCannotRearmDuringReadEvenIfFixtureRestoresBoolean()=runBlocking {
        val f=Fixture();val w=wire(f){live->
            assertTrue(live());f.active=false;assertFalse(live());f.active=true;assertFalse(live());row()
        }
        assertTrue(runCatching{w.send(exact)}.exceptionOrNull() is CancellationException)
        assertTrue(runCatching{w.send(exact)}.exceptionOrNull() is CancellationException)
        assertEquals(listOf(item),f.calls);assertEquals(1,f.retired)
    }
    @Test fun lateRouteRetirementDropsReplyOrFailureAndBlocksSecondCall()=runBlocking {
        for(fail in listOf(false,true)){
            val f=Fixture();val w=wire(f){f.active=false;if(fail)error("fixture failure") else row()}
            assertTrue(runCatching{w.send(exact)}.exceptionOrNull() is CancellationException)
            f.active=true;assertTrue(runCatching{w.send(exact)}.exceptionOrNull() is CancellationException)
            assertEquals(listOf(item),f.calls);assertEquals(1,f.retired)
        }
    }
    @Test fun callerCancellationIsTransparentAndNoRetry()=runBlocking {
        val f=Fixture();val w=wire(f){throw CancellationException("fixture cancellation")}
        assertTrue(runCatching{w.send(exact)}.exceptionOrNull() is CancellationException)
        assertEquals(listOf(item),f.calls)
    }
}
