package app.hypou.explore

import app.hypou.shared.*
import kotlinx.coroutines.*
import kotlin.test.*

class ExploreSellerCatalogTest {
    private val first="10000000-0000-4000-8000-000000000001"
    private val second="10000000-0000-4000-8000-000000000002"
    private val seller="10000000-0000-4000-8000-000000000003"
    private val viewer="10000000-0000-4000-8000-000000000004"
    private fun row(n:Int)= """{"id":"20000000-0000-4000-8000-${n.toString().padStart(12,'0')}","user_id":"$seller","name":"Livro","category":"Livros","location":"BH","market_value":2000,"status":"active","available_quantity":1,"deleted_at":null,"created_at":"2026-11-05T12:20:30Z"}"""
    private fun port(id:String?,reply:(ApiRequest)->ApiResponse)=ExploreReadPort(ApiTransport{reply(it)},id,CoroutineScope(Dispatchers.Unconfined))
    @Test fun authenticatedCatalogUsesExactPublicScopedBoundedProjectionAndTrueLookahead(){
        val calls=mutableListOf<ApiRequest>();val p=port(viewer){q->
            calls+=q;assertEquals("GET",q.method);assertTrue(q.authenticated)
            when(q.path.last()){
                "blocked_users"->{assertEquals("eq.$viewer",q.query["blocker_id"]);ApiResponse(200,"[]")}
                "public_profiles"->{assertEquals("eq.$seller",q.query["user_id"]);ApiResponse(200,"""[{"user_id":"$seller"}]""")}
                "items"->{
                    val expected=mapOf("select" to "id,user_id,name,category,location,market_value,status,available_quantity,deleted_at,created_at",
                        "user_id" to "eq.$seller","status" to "eq.active","available_quantity" to "gt.0","deleted_at" to "is.null",
                        "limit" to "21","order" to "created_at.desc,id.desc")
                    if(calls.count{it.path.last()=="items"}==1){
                        assertEquals(expected,q.query);ApiResponse(200,(21 downTo 1).joinToString(",","[","]",transform=::row))
                    }else{
                        assertEquals(expected+("or" to "(created_at.lt.\"2026-11-05T12:20:30Z\",and(created_at.eq.\"2026-11-05T12:20:30Z\",id.lt.20000000-0000-4000-8000-000000000002))"),q.query)
                        ApiResponse(200,"["+row(1).replace("12:20:30Z","09:20:30-03:00")+"]")
                    }
                }
                else->fail()
            }
        }
        var result:ExploreSellerCatalogPage?=null;p.sellerCatalog(seller,null,{result=it},{fail()})
        assertEquals(20,result!!.rows.size);assertEquals(20,result!!.next?.count);assertEquals("20000000-0000-4000-8000-000000000002",result!!.next?.id);assertFalse(result!!.truncated)
        val sequence=listOf("blocked_users","public_profiles","items","blocked_users","public_profiles")
        assertEquals(sequence,calls.map{it.path.last()})
        p.sellerCatalog(seller,checkNotNull(result!!.next),{result=it},{fail()})
        assertEquals("20000000-0000-4000-8000-000000000001",result!!.rows.single().id);assertNull(result!!.next)
        assertEquals(sequence+sequence,calls.map{it.path.last()})
    }
    @Test fun guestOwnProfileBlockedAndMalformedOrHiddenRowsNeverDiscloseCatalog(){
        for(id in listOf(null,seller)){
            val p=port(id){fail("No requests permitted")};assertFalse(p.supportsSellerCatalog(seller))
            var failed=false;p.sellerCatalog(seller,null,{fail()},{failed=true});assertTrue(failed)
        }
        val blocked=port(viewer){q->assertEquals("blocked_users",q.path.last());ApiResponse(200,"""[{"blocked_id":"$seller"}]""")}
        var failed=false;blocked.sellerCatalog(seller,null,{fail()},{failed=true});assertTrue(failed)
        val valid=row(1)
        for(body in listOf(valid.replace(seller,viewer),valid.replace("active","inactive"),valid.replace("\"available_quantity\":1","\"available_quantity\":0"),
            valid.replace("\"available_quantity\":1","\"available_quantity\":1.9"),valid.replace("\"deleted_at\":null","\"deleted_at\":\"gone\""),
            valid.replace(",\"deleted_at\":null",""),"$valid,$valid")){
            val p=port(viewer){q->when(q.path.last()){
                "blocked_users"->ApiResponse(200,"[]")
                "public_profiles"->ApiResponse(200,"""[{"user_id":"$seller"}]""")
                "items"->ApiResponse(200,"[$body]")
                else->fail()
            }}
            failed=false;p.sellerCatalog(seller,null,{fail()},{failed=true});assertTrue(failed)
        }
        var reads=0;val hidden=port(viewer){q->when(q.path.last()){
            "blocked_users"->ApiResponse(200,"[]")
            "public_profiles"->ApiResponse(200,if(++reads==1)"""[{"user_id":"$seller"}]""" else "[]")
            "items"->ApiResponse(200,"[$valid]")
            else->fail()
        }}
        failed=false;hidden.sellerCatalog(seller,null,{fail()},{failed=true});assertTrue(failed)
    }
    private inner class Lane:ExplorePort,ExploreLivePort,ExploreSellerCatalogPort,ExploreAccessSignal {
        override val signedIn=true
        val lookup=mutableListOf<String>();val details=mutableListOf<(ExploreAd?)->Unit>()
        val callbacks=mutableListOf<(ExploreSellerCatalogPage)->Unit>();var deny:(()->Unit)?=null
        override fun onAccessDenied(listener:(()->Unit)?){deny=listener}
        override fun page(criteria:ExploreCriteria,after:ExplorePageKey?,success:(ExploreBatch)->Unit,failure:()->Unit)=success(ExploreBatch(listOf(ExploreAd(first,seller,"Primeiro","Livros",3000)),null))
        override fun listing(id:String,success:(ExploreAd?)->Unit,failure:()->Unit){lookup+=id;details+=success}
        override fun advertiser(id:String,success:(Advertiser?)->Unit,failure:()->Unit)=success(Advertiser(seller,"Perfil"))
        override fun reputation(sellerId:String,success:(SellerReputation)->Unit,failure:()->Unit)=success(SellerReputation(0,null,null))
        override fun offerCandidate(id:String,success:(ExploreAd?)->Unit,failure:()->Unit)=error("No proposal")
        override fun availability(id:String,success:(Boolean)->Unit,failure:()->Unit)=success(true)
        override fun supportsSellerCatalog(sellerId:String)=sellerId==seller
        override fun sellerCatalog(sellerId:String,cursor:ExploreSellerCatalogCursor?,success:(ExploreSellerCatalogPage)->Unit,failure:()->Unit){callbacks+=success}
    }
    private fun page()=ExploreSellerCatalogPage(listOf(ExploreSellerCatalogItem(second,seller,"Segundo","Livros","BH",2000)),null)
    private fun mount(p:Lane):ExploreController {
        val c=ExploreController(p);c.start();c.openListing(first)
        p.details.single()(ExploreAd(first,seller,"Primeiro","Livros",3000));c.showSeller(0);return c
    }
    @Test fun actualCatalogMembershipRequiresFreshDetailAndSameSellerOnEveryRetry(){
        val p=Lane();val c=mount(p);var delivered=0
        assertTrue(c.loadSellerCatalog(seller,null,{delivered++},{fail()}))
        assertFalse(c.openSellerListing(seller,second));p.callbacks.single()(page());p.callbacks.single()(page())
        assertEquals(1,delivered);assertFalse(c.openSellerListing(seller,first));assertTrue(c.openSellerListing(seller,second))
        assertNull(c.state.active);assertEquals(ExplorePhase.LOADING,c.state.surfacePhase)
        p.details.last()(ExploreAd(second,viewer,"Outro dono","Livros",4000));assertNull(c.state.active);assertEquals(ExplorePhase.FAILED,c.state.surfacePhase)
        c.retry();p.details.last()(ExploreAd(second,viewer,"Outro dono","Livros",5000));assertNull(c.state.active)
        c.retry();p.details.last()(ExploreAd(second,seller,"Atualizado","Livros",7000));assertEquals("Atualizado",c.state.active?.name)
        assertEquals(listOf(first,second,second,second),p.lookup)
    }
    @Test fun catalogCallbacksRetireOnBackDetachOrAuthorizationDenial(){
        for(retire in 0..2){
            val p=Lane();val c=mount(p);assertTrue(c.loadSellerCatalog(seller,null,{fail("Stale delivery")},{fail()}))
            when(retire){0->c.back();1->c.detach();else->p.deny!!()}
            p.callbacks.single()(page());assertFalse(c.openSellerListing(seller,second))
        }
    }
}
