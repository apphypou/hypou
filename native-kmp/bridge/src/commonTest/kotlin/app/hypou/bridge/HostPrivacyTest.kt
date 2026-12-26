package app.hypou.bridge
import app.hypou.shared.ApiRequest
import kotlinx.coroutines.test.runTest
import kotlin.test.*

class HostPrivacyTest {
    val a="00000000-0000-4000-8000-000000000001";val b="00000000-0000-4000-8000-000000000002";val listing="00000000-0000-4000-8000-000000000004"
    private fun get(table:String,query:Map<String,String>)=ApiRequest("GET",listOf("rest","v1",table),query,authenticated=false)
    @Test fun guestCanVerifyIdentityButCannotReadProfileOrRatings(){
        val seed=mapOf("select" to "user_id","user_id" to "eq."+a,"limit" to "1")
        assertTrue(PublicExplorePolicy.permits(get("public_profiles",seed)))
        for(q in listOf(seed+("select" to "user_id,bio"),seed- "limit",seed+("user_id" to "in.("+a+","+b+")"),seed+("or" to "(x)"))) assertFalse(PublicExplorePolicy.permits(get("public_profiles",q)))
        assertFalse(PublicExplorePolicy.permits(get("ratings",seed)))
        assertFalse(PublicExplorePolicy.permits(get("public_profiles",seed).copy(authenticated=true)))
    }
    @Test fun itemVisibilityAndProjectionCannotBeRemoved(){
        val q=mapOf("select" to "id,item_images!inner(id)","status" to "eq.active","available_quantity" to "gt.0")
        assertTrue(PublicExplorePolicy.permits(get("items",q)))
        assertFalse(PublicExplorePolicy.permits(get("items",q- "status")))
        assertFalse(PublicExplorePolicy.permits(get("items",q+("select" to "*"))))
        assertFalse(PublicExplorePolicy.permits(get("items",q).copy(method="POST")))
    }
    @Test fun guestCardAllowsOnlyPublicFramingMetadata(){
        val projection="id,user_id,name,description,category,condition,location,market_value,item_images!inner(position,image_url,focal_x,focal_y,focal_scale),item_videos(video_url,thumbnail_url)"
        val q=mapOf("select" to projection,"status" to "eq.active","available_quantity" to "gt.0")
        assertTrue(PublicExplorePolicy.permits(get("items",q)))
        assertFalse(PublicExplorePolicy.permits(get("items",q+("select" to projection+",*"))))
        assertFalse(PublicExplorePolicy.permits(get("items",q-"available_quantity")))
        assertFalse(PublicExplorePolicy.permits(get("items",q).copy(method="POST")))
    }
    @Test fun offerCarriesBothValidatedIdentifiersAndRejectsSelf(){
        val t=assertNotNull(ProposalTarget.checked(listing,b,a));assertEquals(listing,t.listingID);assertEquals(b,t.sellerID)
        assertNull(ProposalTarget.checked(listing,a,a));assertNull(ProposalTarget.checked(listing,"",a))
    }
    @Test fun lateBlockAckFromPreviousOwnerCannotInvalidateNewLogin()=runTest{
        val gate=SessionGate();val old=assertNotNull(gate.bindVerified(a));val next=assertNotNull(gate.bindVerified(b))
        assertFalse(gate.retire(old));assertTrue(gate.isCurrent(next));assertTrue(gate.retire(next));assertFalse(gate.isCurrent(next))
    }
}
