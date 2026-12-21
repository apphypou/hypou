package app.hypou.explore

import kotlin.test.*

class ExploreItemShareTest {
    private val id="a5371f90-17bc-438f-8be7-b1a96eec4732"
    private val other="7dc06db5-3d21-455c-aad5-536c6f9a16e2"
    private fun ad(key:String=id,name:String="Cômoda")=ExploreAd(key,"private-owner",name,"Casa",230000,description="NOT-PUBLIC-IN-SHARE",location="PRIVATE-LOCATION",imageUrls=listOf("https://media.invalid/private"))
    private class Port(var rows:List<ExploreAd>):ExplorePort,ExploreAccessSignal {
        var revoked:(()->Unit)?=null
        var missing=false
        override fun onAccessDenied(listener:(()->Unit)?){revoked=listener}
        override fun page(criteria:ExploreCriteria,after:ExplorePageKey?,success:(ExploreBatch)->Unit,failure:()->Unit)=success(ExploreBatch(rows,null))
        override fun listing(id:String,success:(ExploreAd?)->Unit,failure:()->Unit)=success(if(missing)null else rows.firstOrNull{it.id==id})
        override fun advertiser(id:String,success:(Advertiser?)->Unit,failure:()->Unit)=success(Advertiser(id,"Pessoa"))
    }
    @Test fun guestCanShareExactlyThePublicAdWithMatchingPriceAndNoPrivateMetadata(){
        val c=ExploreController(Port(listOf(ad(),ad(other,"Violino")))); c.start()
        val share=assertNotNull(ExploreItemSharing.current(c,id))
        assertEquals("https://app.hypou.app/item/"+id,share.url)
        assertEquals("Cômoda — Hypou",share.title)
        assertEquals("Olha esse item no Hypou: Cômoda por R$ 2.300,00! Quer trocar?",share.text)
        assertFalse(listOf("private-owner","NOT-PUBLIC-IN-SHARE","PRIVATE-LOCATION","https://media").any{share.toString().contains(it)})
    }
    @Test fun detailTargetsSelectedAdNotAnotherCardAndSellerIsNeverAShareSource(){
        val c=ExploreController(Port(listOf(ad(),ad(other,"Violino"))));c.start();c.openListing(other)
        assertNull(ExploreItemSharing.current(c,id));assertEquals(other,ExploreItemSharing.current(c,other)?.itemId)
        c.showSeller(0);assertEquals(ExploreSurface.SELLER,c.state.surface);assertNull(ExploreItemSharing.current(c,other))
    }
    @Test fun missingListingRevocationAndSessionDisposalInvalidatePayload(){
        val p=Port(listOf(ad()));val c=ExploreController(p);c.start();p.missing=true;c.openListing(id)
        assertNull(ExploreItemSharing.current(c,id))
        val fresh=ExploreController(p);fresh.start();assertNotNull(ExploreItemSharing.current(fresh,id));p.revoked?.invoke();assertNull(ExploreItemSharing.current(fresh,id))
        val again=ExploreController(Port(listOf(ad())));again.start();again.disposeSession();assertNull(ExploreItemSharing.current(again,id))
    }
    @Test fun fixtureIDsAndNonInventoryTargetsNeverBecomePublicLinks(){
        val rows=listOf("fixture-12","https://not-an-item.invalid","bad/x","",id).map{ad(it)}
        val c=ExploreController(Port(rows));c.start()
        rows.dropLast(1).forEach{assertNull(ExploreItemSharing.current(c,it.id))}
        assertNull(ExploreItemSharing.current(c,other))
    }
}
