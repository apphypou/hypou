package app.hypou.explore

import kotlin.test.*
import kotlinx.coroutines.*
import app.hypou.shared.*
import kotlinx.serialization.json.*

class ExploreSavedTest {
    private val id="10000000-0000-4000-8000-000000000001"
    private val seller="10000000-0000-4000-8000-000000000002"
    private val viewer="10000000-0000-4000-8000-000000000003"
    private val item=ExploreAd(id,seller,"Cômoda","Casa",230000)
    private class Delayed(private val row:ExploreAd,override val supportsSaved:Boolean=true):ExplorePort,ExploreSavedPort,ExploreAccessSignal {
        var deny:(()->Unit)?=null
        var ids:Set<String> = emptySet();var reads=0;var writes=0;var queried=0;var onWrite:(()->Unit)?=null;var failure:(()->Unit)?=null
        var onCatalog:((List<ExploreAd>)->Unit)?=null
        override fun onAccessDenied(listener:(()->Unit)?){deny=listener}
        override fun page(criteria:ExploreCriteria,after:ExplorePageKey?,success:(ExploreBatch)->Unit,failure:()->Unit)=success(ExploreBatch(listOf(row),null))
        override fun listing(id:String,success:(ExploreAd?)->Unit,failure:()->Unit)=success(row.takeIf{it.id==id})
        override fun advertiser(id:String,success:(Advertiser?)->Unit,failure:()->Unit)=success(null)
        override fun savedIds(ok:(Set<String>)->Unit,fail:()->Unit){reads++;ok(ids)}
        override fun savedCatalog(ok:(List<ExploreAd>)->Unit,fail:()->Unit){queried++;onCatalog=ok}
        override fun setSaved(id:String,wanted:Boolean,ok:()->Unit,fail:()->Unit){writes++;onWrite={ids=if(wanted)ids+id else ids-id;ok()};failure=fail}
    }
    @Test fun guestMakesNoBookmarkRequestsAndCannotWriteArbitraryId(){
        val p=Delayed(item,false);val c=ExploreController(p);c.start();c.savedItems.refresh();c.savedItems.openCatalog();c.toggleSaved(id)
        assertEquals(0,p.reads+p.writes+p.queried);assertFalse(c.savedItems.state.enabled)
        val signed=Delayed(item);val member=ExploreController(signed);member.start();member.savedItems.refresh()
        member.toggleSaved("not-in-inventory");assertEquals(0,signed.writes)
    }
    @Test fun rapidDoubleTapOneWriteAndSavedListMatchesAuthoritativeMembership(){
        val p=Delayed(item);val c=ExploreController(p);c.start();c.savedItems.refresh()
        c.toggleSaved(id);c.toggleSaved(id);assertEquals(1,p.writes);assertEquals(id,c.savedItems.state.busyId);assertFalse(id in c.savedItems.state.ids)
        p.onWrite!!();assertTrue(id in c.savedItems.state.ids);assertNull(c.savedItems.state.busyId)
        c.savedItems.openCatalog();p.onCatalog!!(listOf(item,item));assertEquals(listOf(item),c.savedItems.state.catalog)
        c.openSavedListing(id);assertEquals(id,c.state.active?.id)
        c.toggleSaved(id);p.onWrite!!();assertFalse(id in c.savedItems.state.ids);assertTrue(c.savedItems.state.catalog.isEmpty())
    }
    @Test fun lateWriteAndCatalogNeverRestoreOldAccount(){
        val p=Delayed(item);p.ids=setOf(id);val c=ExploreController(p);c.start();c.savedItems.refresh();c.savedItems.openCatalog()
        val oldRead=p.onCatalog!!;c.toggleSaved(id);val oldWrite=p.onWrite!!;c.disposeSession()
        oldRead(listOf(item));oldWrite();assertEquals(ExploreSavedState(),c.savedItems.state)
        val other=ExploreController(Delayed(item));other.start();other.savedItems.refresh();assertTrue(other.savedItems.state.ids.isEmpty())
    }
    @Test fun failedMutationRemainsUnknownAndNextTapOnlyReconcilesRead(){
        val p=Delayed(item);val c=ExploreController(p);c.start();c.savedItems.refresh();c.toggleSaved(id);p.failure!!()
        assertEquals(ExplorePhase.FAILED,c.savedItems.state.phase);p.ids=setOf(id);c.toggleSaved(id)
        assertEquals(1,p.writes);assertEquals(setOf(id),c.savedItems.state.ids);assertEquals("",c.savedItems.state.message)
    }
    @Test fun deniedBookmarkOrFeedClearsPrivateSavedRowsAndPendingAccess(){
        val p=Delayed(item);p.ids=setOf(id);val c=ExploreController(p);c.start();c.savedItems.refresh();c.savedItems.openCatalog()
        p.onCatalog!!(listOf(item));p.deny!!();assertTrue(c.state.accessDenied);assertEquals(ExploreSavedState(),c.savedItems.state)
        c.toggleSaved(id);assertEquals(0,p.writes);c.refresh();assertTrue(c.savedItems.state.enabled);assertEquals(setOf(id),c.savedItems.state.ids)
    }
    private fun port(uid:String?=viewer,f:(ApiRequest)->ApiResponse)=ExploreReadPort(ApiTransport{f(it)},uid,CoroutineScope(Dispatchers.Unconfined))
    @Test fun mutationScopedToMemberAndItemAndConfirmedByReadAfterAmbiguousReceipt(){
        val qs=mutableListOf<ApiRequest>();val p=port { q->
            qs+=q;assertTrue(q.authenticated);assertEquals(listOf("rest","v1","favorites"),q.path)
            if(q.method=="POST"){assertEquals(mapOf("user_id" to JsonPrimitive(viewer),"item_id" to JsonPrimitive(id)),Json.parseToJsonElement(q.body!!).jsonObject.toMap());ApiResponse(503,"")}
            else {assertEquals("eq.$viewer",q.query["user_id"]);assertEquals("eq.$id",q.query["item_id"]);ApiResponse(200,"[{\"item_id\":\"$id\"}]")}
        }
        var confirmed=false;p.setSaved(id,true,{confirmed=true},{fail()})
        assertTrue(confirmed);assertEquals(listOf("POST","GET"),qs.map{it.method})
    }
    private suspend fun receiptScenario(scope:CoroutineScope,wanted:Boolean,mutation:suspend ()->ApiResponse,
                                        receipts:List<() -> ApiResponse>,expectedReads:Int,expectedDenied:Int=0):Boolean {
        var reads=0;var writes=0;var denied=0
        val port=ExploreReadPort(ApiTransport { q->
            assertEquals(listOf("rest","v1","favorites"),q.path);assertTrue(q.authenticated)
            if(q.method=="GET"){
                assertEquals(mapOf("user_id" to "eq.$viewer","item_id" to "eq.$id","select" to "item_id","limit" to "1"),q.query)
                receipts[reads++]()
            }else{
                assertEquals(if(wanted)"POST" else "DELETE",q.method);writes++
                mutation()
            }
        },viewer,scope)
        port.onAccessDenied{denied++}
        val result=CompletableDeferred<Boolean>();port.setSaved(id,wanted,{result.complete(true)},{result.complete(false)})
        return result.await().also{assertEquals(1,writes);assertEquals(expectedReads,reads);assertEquals(expectedDenied,denied)}
    }
    @Test fun ambiguousAddConfirmsLateVisibilityWithoutResending()=kotlinx.coroutines.test.runTest {
        val found=ApiResponse(200,"""[{"item_id":"$id"}]""")
        assertTrue(receiptScenario(this,true,{ApiResponse(503,"")},listOf({ApiResponse(200,"[]")},{ApiResponse(503,"")},{found}),3))
    }
    @Test fun ambiguousRemovalRetriesNetworkFailureThenConfirmsAbsence()=kotlinx.coroutines.test.runTest {
        assertTrue(receiptScenario(this,false,{error("lost mutation response")},listOf({error("network")},{ApiResponse(200,"[]")}),2))
    }
    @Test fun ambiguousAddNeverAcceptsOppositeState()=kotlinx.coroutines.test.runTest {
        assertFalse(receiptScenario(this,true,{ApiResponse(502,"")},List(4){{ApiResponse(200,"[]")}},4))
    }
    @Test fun ambiguousAddStopsWhenReceiptDeniesAccess()=kotlinx.coroutines.test.runTest {
        assertFalse(receiptScenario(this,true,{ApiResponse(502,"")},listOf({throw ApiHttpException(403)}),1,1))
    }
    @Test fun ambiguousAddRejectsForeignReceiptWithoutRetries()=kotlinx.coroutines.test.runTest {
        assertFalse(receiptScenario(this,true,{ApiResponse(502,"")},listOf({ApiResponse(200,"""[{"item_id":"$seller"}]""")}),1))
    }
    @Test fun timedOutWriteStillGetsSeparateProofWindow()=kotlinx.coroutines.test.runTest {
        assertTrue(receiptScenario(this,true,{delay(9000);ApiResponse(201,"")},listOf({ApiResponse(200,"""[{"item_id":"$id"}]""")}),1))
    }
    @Test fun ownerScopeCancelledDuringBackoffDoesNotReadOrNotifyAgain()=kotlinx.coroutines.test.runTest {
        val ownerScope=CoroutineScope(coroutineContext+Job());val oneRead=CompletableDeferred<Unit>()
        var writes=0;var reads=0;var callbacks=0
        val p=ExploreReadPort(ApiTransport { q->
            if(q.method=="POST"){writes++;ApiResponse(503,"")}
            else {reads++;oneRead.complete(Unit);ApiResponse(200,"[]")}
        },viewer,ownerScope)
        p.setSaved(id,true,{callbacks++},{callbacks++});oneRead.await()
        ownerScope.cancel();delay(2500)
        assertEquals(1,writes);assertEquals(1,reads);assertEquals(0,callbacks)
    }
    @Test fun removeUsesDoubleScopedDeleteAndRejectsSilentNoOp(){
        val qs=mutableListOf<ApiRequest>();val p=port { q->
            qs+=q;assertEquals("eq.$viewer",q.query["user_id"]);assertEquals("eq.$id",q.query["item_id"])
            if(q.method=="DELETE"){assertNull(q.body);ApiResponse(204,"")}else ApiResponse(200,"[{\"item_id\":\"$id\"}]")
        }
        var failed=false;p.setSaved(id,false,{fail()},{failed=true});assertTrue(failed);assertEquals(listOf("DELETE","GET"),qs.map{it.method})
    }
    @Test fun directGuestUseNeverTouchesTransportAndForbiddenDoesNotTriggerAnotherRequest(){
        var reads=0;val g=port(null){reads++;error("guest request")}
        var fails=0;g.savedIds({fail()},{fails++});g.savedCatalog({fail()},{fails++});g.setSaved(id,true,{fail()},{fails++})
        assertEquals(0,reads);assertEquals(3,fails)
        val p=port{reads++;ApiResponse(403,"")};var denied=0;p.onAccessDenied{denied++}
        p.setSaved(id,true,{fail()},{fails++});assertEquals(1,reads);assertEquals(1,denied)
    }
    @Test fun idsFollowKeysetAcross500WithoutDroppingPageEdge(){
        var reads=0;val ids=(0..500).map{"22222222-2222-4222-8222-"+it.toString().padStart(12,'0')}
        val p=port{q->assertEquals("item_id.asc",q.query["order"]);assertEquals("eq.$viewer",q.query["user_id"]);assertEquals("500",q.query["limit"])
            val page=if(reads++==0){assertNull(q.query["item_id"]);ids.take(500)}else{assertEquals("gt."+ids[499],q.query["item_id"]);ids.drop(500)}
            ApiResponse(200,page.joinToString(",","[","]"){"{\"item_id\":\"$it\"}"})}
        var got=emptySet<String>();p.savedIds({got=it},{fail()});assertEquals(ids.toSet(),got);assertEquals(2,reads)
    }
    @Test fun catalogFiltersActiveStockDeletionAndBothBlockedAndInvisibleProfiles(){
        val blocked="10000000-0000-4000-8000-000000000004";val hidden="10000000-0000-4000-8000-000000000005"
        fun row(n:Int,who:String)="""{"id":"$id","user_id":"$viewer","created_at":"2026-01-01T00:00:00Z","items":{"id":"20000000-0000-4000-8000-00000000000$n","user_id":"$who","name":"Item $n","category":"Casa","market_value":10,"item_images":[]}}"""
        val p=port{q->when(q.path.last()){
            "blocked_users"->ApiResponse(200,"[{\"blocked_id\":\"$blocked\"}]")
            "favorites"->{assertEquals("eq.$viewer",q.query["user_id"]);assertEquals("eq.active",q.query["items.status"]);assertEquals("gt.0",q.query["items.available_quantity"]);assertEquals("is.null",q.query["items.deleted_at"]);ApiResponse(200,listOf(row(1,seller),row(2,blocked),row(3,hidden)).joinToString(",","[","]"))}
            "public_profiles"->{assertFalse(q.query.getValue("user_id").contains(blocked));ApiResponse(200,"[{\"user_id\":\"$seller\"}]")}
            else->error("unexpected")
        }}
        var got=emptyList<ExploreAd>();p.savedCatalog({got=it},{fail()});assertEquals(listOf("Item 1"),got.map{it.name})
    }

    @Test fun openRechecksBothExternalSaveAndRemovalWithoutWriting(){
        val p=Delayed(item);val c=ExploreController(p);c.start();c.savedItems.refresh()
        p.ids=setOf(id) // saved from second device while the first app stays open
        c.savedItems.openCatalog();p.onCatalog!!(listOf(item))
        assertEquals(2,p.reads);assertEquals(setOf(id),c.savedItems.state.ids);assertEquals(listOf(item),c.savedItems.state.catalog)
        c.savedItems.closeCatalog();p.ids=emptySet()
        c.savedItems.openCatalog();p.onCatalog!!(emptyList())
        assertEquals(3,p.reads);assertTrue(c.savedItems.state.ids.isEmpty());assertTrue(c.savedItems.state.catalog.isEmpty());assertEquals(0,p.writes)
    }
    @Test fun newerOwnerScopedCatalogMembershipSurvivesRaceAfterIdRead(){
        val p=Delayed(item);val c=ExploreController(p);c.start();c.savedItems.refresh();c.savedItems.openCatalog()
        assertTrue(c.savedItems.state.ids.isEmpty());p.ids=setOf(id)
        p.onCatalog!!(listOf(item,item))
        assertEquals(setOf(id),c.savedItems.state.ids);assertEquals(listOf(item),c.savedItems.state.catalog);assertEquals(0,p.writes)
    }
    @Test fun mountedCatalogLateBeforeAccountChangeCannotRepopulateNewOwner(){
        val p=Delayed(item);val c=ExploreController(p);c.start();c.savedItems.openCatalog()
        val old=p.onCatalog!!;c.disposeSession();val other=ExploreController(Delayed(item));other.start();other.savedItems.refresh()
        old(listOf(item));assertTrue(c.savedItems.state.catalog.isEmpty());assertTrue(other.savedItems.state.ids.isEmpty());assertEquals(0,p.writes)
    }

    @Test fun profileReadsSameCatalogWithoutMutatingFeedObserverOrAcceptingAnotherOwner()=kotlinx.coroutines.test.runTest{
        val requests=mutableListOf<ApiRequest>()
        val p=port{q->
            requests+=q;assertTrue(q.authenticated);assertEquals("GET",q.method)
            when(q.path.last()){
                "blocked_users"->ApiResponse(200,"[]")
                "favorites"->{assertEquals("eq.$viewer",q.query["user_id"]);ApiResponse(200,"[]")}
                else->error("unexpected read")
            }
        }
        assertFailsWith<IllegalArgumentException>{p.readSavedCatalog(seller)}
        assertTrue(requests.isEmpty())
        assertTrue(p.readSavedCatalog(viewer).isEmpty())
        assertEquals(listOf("blocked_users","favorites"),requests.map{it.path.last()})
    }

    @Test fun catalogRejectsForeignMembershipRow()=kotlinx.coroutines.test.runTest{
        val p=port{q->when(q.path.last()){
            "blocked_users"->ApiResponse(200,"[]")
            "favorites"->ApiResponse(200,"""[{"id":"$id","user_id":"$seller","created_at":"2026-01-01T00:00:00Z","items":{}}]""")
            else->error("unexpected read")
        }}
        assertFailsWith<IllegalArgumentException>{p.readSavedCatalog(viewer)}
    }
}
