package app.hypou.market

import app.hypou.shared.ApiRequest
import app.hypou.shared.ApiResponse
import app.hypou.shared.ApiTransport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class ListingVideoOwnerReadFenceTest {
    private val owner="00000000-0000-4000-8000-000000000001"
    private val item="00000000-0000-4000-8000-000000000002"
    private val other="00000000-0000-4000-8000-000000000003"
    private val origin="https://fixture.example.invalid"
    private val scope=ListingVideoScope(origin,owner,item)
    private val query=mapOf("id" to "eq."+item,"user_id" to "eq."+owner,
        "select" to "id,user_id,status,deleted_at,item_videos(id,user_id,item_id,video_url,thumbnail_url)",
        "deleted_at" to "is.null","status" to "neq.deleted")
    private val exact=MarketRequest("GET","rest/v1/items",query)
    private fun present()=ApiResponse(200,"""[{"id":"$item","user_id":"$owner","status":"active","deleted_at":null,"item_videos":{"id":"$other","item_id":"$item","user_id":"$owner","video_url":"$origin/functions/v1/item-media/item-videos/$owner/$item/$other.mp4","thumbnail_url":null}}]""")
    private class Fixture {
        var active=true;var valid=true;var retired=0;var captures=0;var checks=0
        var captureFailure=false
        val calls=mutableListOf<ApiRequest>()
    }
    private fun wire(f:Fixture,send:suspend ()->ApiResponse):MarketTransport =
        listingVideoOwnerReadFence(scope,ApiTransport{q->f.calls+=q;send()},{f.active},{f.active=false;f.retired++},{
            f.captures++
            if(f.captureFailure)error("fixture")
            ListingVideoLocalCredentialWitness{f.checks++;f.valid}
        })
    @Test fun constructionIsInertAndActualOwnedReaderUsesOnlyExactGet()=runBlocking{
        val f=Fixture();val w=wire(f){present()}
        assertEquals(0,f.captures);assertTrue(f.calls.isEmpty())
        val r=OwnedListingVideoReader(origin,owner,w){f.active}.read(item)
        assertTrue(r is ListingVideoObservation.Known)
        assertEquals(listOf(ApiRequest("GET",listOf("rest","v1","items"),query,authenticated=true)),f.calls)
        assertEquals(1,f.captures);assertEquals(2,f.checks);assertEquals(0,f.retired)
    }
    @Test fun alteredOwnerItemProjectionOrMethodsNeverAcquireCredentialOrCallApi()=runBlocking{
        val f=Fixture();val w=wire(f){present()}
        for(r in listOf(exact.copy(query=query+("user_id" to "eq.$other")),
            exact.copy(query=query+("id" to "eq.$other")),
            exact.copy(query=query+("select" to "id")),
            exact.copy(method="PATCH",body=mapOf("status" to "active")),
            exact.copy(headers=mapOf("Prefer" to "return=representation")),
            exact.copy(path="rest/v1/item_images"),
            exact.copy(path="storage/v1/object/sign/item-videos",method="POST",
                query=emptyMap(),body=mapOf("paths" to listOf("$owner/$item/$other.mp4"),"expiresIn" to 600)))){
            assertTrue(runCatching{w.send(r)}.isFailure)
        }
        assertEquals(0,f.captures);assertTrue(f.calls.isEmpty())
    }
    @Test fun invalidOrUnavailableLocalCredentialRetiresBeforeDispatch()=runBlocking{
        for(captureFails in listOf(false,true)){
            val f=Fixture();f.valid=false;f.captureFailure=captureFails
            val w=wire(f){error("must not dispatch")}
            assertTrue(runCatching{w.send(exact)}.exceptionOrNull() is CancellationException)
            assertTrue(f.calls.isEmpty());assertEquals(1,f.retired)
        }
    }
    @Test fun readWithRotatedCredentialNeverPublishesEvenWhenHttpSucceeded()=runBlocking{
        val f=Fixture();val w=wire(f){f.valid=false;present()}
        assertTrue(runCatching{w.send(exact)}.exceptionOrNull() is CancellationException)
        assertEquals(1,f.calls.size);assertEquals(1,f.retired)
        f.valid=true
        assertTrue(runCatching{w.send(exact)}.exceptionOrNull() is CancellationException);assertEquals(1,f.calls.size)
    }
    @Test fun lateRouteRetirementAndCredentialDenialCannotAuthorizeReceipt()=runBlocking{
        for(change in listOf<(Fixture)->Unit>({it.active=false},{it.valid=false})){
            val f=Fixture();val w=wire(f){change(f);throw app.hypou.shared.ApiHttpException(403)}
            assertTrue(runCatching{w.send(exact)}.exceptionOrNull() is CancellationException)
            assertEquals(1,f.calls.size);assertEquals(1,f.retired)
        }
    }
    @Test fun stillCurrentOrdinaryDenialRemainsUnknownNotAbsence()=runBlocking{
        val f=Fixture();val w=wire(f){throw app.hypou.shared.ApiHttpException(403)}
        assertSame(ListingVideoObservation.Unknown,OwnedListingVideoReader(origin,owner,w){f.active}.read(item))
        assertEquals(1,f.calls.size);assertEquals(2,f.checks);assertEquals(0,f.retired)
    }
    @Test fun excessiveMetadataNeverMaterializesOwnerObservation()=runBlocking{
        val f=Fixture();val w=wire(f){ApiResponse(200," ".repeat(65537))}
        assertSame(ListingVideoObservation.Unknown,OwnedListingVideoReader(origin,owner,w){f.active}.read(item))
        assertEquals(1,f.calls.size)
    }
}
