package app.hypou.market

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import kotlin.test.*

class ListingVideoOwnerStatusTest {
    private val origin="https://fixture.example.invalid"
    private val owner="00000000-0000-4000-8000-000000000001"
    private val item="00000000-0000-4000-8000-000000000002"
    private val other="00000000-0000-4000-8000-000000000003"
    private val scope=ListingVideoScope(origin,owner,item)
    private var current=true
    private val requests=mutableListOf<MarketRequest>()

    private fun row(relation:Any?,who:String=owner,id:String=item)=mapOf(
        "id" to id,"user_id" to who,"status" to "active","deleted_at" to null,"item_videos" to relation)
    private val video=mapOf("id" to other,"item_id" to item,"user_id" to owner,
        "video_url" to "$origin/functions/v1/item-media/item-videos/$owner/$item/$other.mp4","thumbnail_url" to null)
    private fun reply(relation:Any?):MarketReply {
        val rows=listOf(row(relation))
        return MarketReply(200,rows,value=rows)
    }
    private fun reader(send:suspend ()->MarketReply)=MarketTransport{request->requests+=request; send()}
    private fun status(src:MarketTransport?,enabled:Boolean=true,s:ListingVideoScope?=scope)=
        ListingVideoOwnerStatus(s,{current},src,enabled)

    @Test fun defaultOffAndNewListingNeverRead(){
        runTest {
            val src=reader{error("unexpected read")}
            val off=status(src,false);off.check();assertEquals(ListingVideoOwnerStatus.State.DISABLED,off.state)
            val create=status(src,true,null);create.check();assertEquals(ListingVideoOwnerStatus.State.NEW_LISTING_NOT_ENABLED,create.state)
            assertTrue(requests.isEmpty());assertFalse(off.mayEditVideo);assertFalse(create.mayEditVideo)
        }
    }
    @Test fun openingEditorIsInertAndExplicitReadOnly(){
        runTest {
            val p=status(reader{reply(video)})
            assertEquals(ListingVideoOwnerStatus.State.UNCHECKED,p.state);assertTrue(requests.isEmpty())
            p.check();assertEquals(ListingVideoOwnerStatus.State.VERIFIED_PRESENT,p.state)
            assertFalse(p.mayEditVideo)
            assertEquals(1,requests.size)
            assertEquals("GET",requests.single().method)
            assertEquals("rest/v1/items",requests.single().path)
        }
    }
    @Test fun onlyExplicitOwnedEmptyRelationIsAbsent(){
        runTest {
            for (value in listOf(null,emptyList<Any>())) {
                val p=status(reader{reply(value)});p.check()
                assertEquals(ListingVideoOwnerStatus.State.VERIFIED_ABSENT,p.state);assertFalse(p.mayEditVideo)
            }
            val unknown=status(reader{MarketReply(200,emptyList(),value=emptyList<Any>())});unknown.check()
            assertEquals(ListingVideoOwnerStatus.State.UNKNOWN,unknown.state)
        }
    }
    @Test fun denialOrUnknownNeverImpliesAbsenceOrPermission(){
        runTest {
            for(code in listOf(401,403,404,500)) {
                val p=status(reader{MarketReply(code,emptyList())});p.check()
                assertEquals(ListingVideoOwnerStatus.State.UNKNOWN,p.state);assertFalse(p.mayEditVideo)
            }
            assertEquals(4,requests.size)
        }
    }
    @Test fun lateResultCannotRestoreRetiredEditor(){
        runTest {
            val started=CompletableDeferred<Unit>();val release=CompletableDeferred<Unit>()
            val p=status(reader{started.complete(Unit);release.await();reply(video)})
            val job=async{p.check()};started.await();p.retire();release.complete(Unit);job.await()
            assertEquals(ListingVideoOwnerStatus.State.RETIRED,p.state);p.check();assertEquals(1,requests.size)
        }
    }
    @Test fun simultaneousCheckNeverDuplicatesRead(){
        runTest {
            val started=CompletableDeferred<Unit>();val release=CompletableDeferred<Unit>()
            val p=status(reader{started.complete(Unit);release.await();reply(video)})
            val job=async{p.check()};started.await();p.check();assertEquals(1,requests.size);release.complete(Unit);job.await()
            assertEquals(ListingVideoOwnerStatus.State.VERIFIED_PRESENT,p.state)
        }
    }
    @Test fun ownerLossRetiresAndNoReplayAfterReturn(){
        runTest {
            val p=status(reader{reply(video)})
            p.check();current=false;assertEquals(ListingVideoOwnerStatus.State.RETIRED,p.state)
            current=true;p.check();assertEquals(1,requests.size);assertFalse(p.mayEditVideo)
        }
    }
    @Test fun foreignOwnerRowCannotBecomeAuthoritativeOrChangeQueryScope(){
        runTest {
            val p=status(reader{
                val rows=listOf(row(null,who=other))
                MarketReply(200,rows,value=rows)
            });p.check()
            assertEquals(ListingVideoOwnerStatus.State.UNKNOWN,p.state);assertFalse(p.mayEditVideo)
            assertEquals("eq."+owner,requests.single().query["user_id"])
        }
    }
    @Test fun cancellationPropagatesAndCannotClaimSuccess(){
        runTest {
            val p=status(reader{throw CancellationException("fixture")})
            assertFailsWith<CancellationException>{p.check()};assertEquals(ListingVideoOwnerStatus.State.UNKNOWN,p.state)
        }
    }
}
