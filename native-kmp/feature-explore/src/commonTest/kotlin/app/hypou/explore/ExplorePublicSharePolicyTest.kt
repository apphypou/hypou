package app.hypou.explore

import kotlin.test.*

class ExplorePublicSharePolicyTest {
    private fun id(n:Int)="00000000-0000-4000-8000-"+n.toString().padStart(12,'0')
    private val a=ExploreAd(id(1),id(3),"Câmera","Eletrônicos",12500,description="private note",
        location="private location",imageUrls=listOf("https://fixture.invalid/photo?token=signed"),
        compatibility=ExploreCompatibility("private recommendation",1,null))
    private val b=a.copy(id=id(2),name="Monitor")
    private fun feed(rows:List<ExploreAd> = listOf(a,b))=ExploreState(rows=rows,feedPhase=ExplorePhase.READY)

    @Test fun readyListAndDetailUseCurrentExactIdAndOnlyCanonicalPublicFields() {
        val first=assertNotNull(ExploreItemSharing.visible(feed(),a.id,ExploreSurface.FEED))
        assertEquals(first,ExploreItemSharing.deckVisible(feed(),a.id))
        assertNull(ExploreItemSharing.deckVisible(feed(),b.id))
        assertNull(ExploreItemSharing.deckVisible(feed(listOf(b,a)),a.id))
        assertNull(ExploreItemSharing.deckVisible(feed().copy(feedPhase=ExplorePhase.LOADING),a.id))
        assertEquals("Câmera — Hypou",first.title)
        assertEquals("Olha esse item no Hypou: Câmera por R$ 125,00! Quer trocar?",first.text)
        assertEquals("https://app.hypou.app/item/"+a.id,first.url)
        assertEquals("https://app.hypou.app/item/"+b.id,ExploreItemSharing.visible(feed(),b.id,ExploreSurface.FEED)?.url)
        val detail=feed().copy(surface=ExploreSurface.DETAIL,surfacePhase=ExplorePhase.READY,active=a)
        assertEquals(first,ExploreItemSharing.visible(detail,a.id,ExploreSurface.DETAIL))
        assertNull(ExploreItemSharing.visible(detail,b.id,ExploreSurface.DETAIL))
        assertNull(ExploreItemSharing.visible(detail,a.id,ExploreSurface.FEED))
        for(value in listOf(first.title,first.text,first.url)) {
            assertFalse(value.contains("private"));assertFalse(value.contains("token="));assertFalse(value.contains(a.sellerId))
        }
    }
    @Test fun loadingFailedDeniedDuplicateOrUnsafeFieldsNeverConstructShare() {
        for(phase in ExplorePhase.entries.filter{it!=ExplorePhase.READY})
            assertNull(ExploreItemSharing.visible(feed().copy(feedPhase=phase),a.id,ExploreSurface.FEED))
        assertNull(ExploreItemSharing.visible(feed().copy(accessDenied=true),a.id,ExploreSurface.FEED))
        assertNull(ExploreItemSharing.visible(feed().copy(stockCheckFailed=true),a.id,ExploreSurface.FEED))
        assertNull(ExploreItemSharing.visible(feed(listOf(a,a)),a.id,ExploreSurface.FEED))
        for(bad in listOf("fixture","https://app.hypou.app/item/"+a.id,a.id+"?token=secret")){
            assertNull(ExploreItemSharing.visible(feed(listOf(a.copy(id=bad))),bad,ExploreSurface.FEED))
        }
        for(name in listOf("","Nome\nlinha","Foto https://fixture.invalid?token=secret","content://private/path","refresh_token=bad","www.fixture.invalid","fixture.com/path")){
            assertNull(ExploreItemSharing.visible(feed(listOf(a.copy(name=name))),a.id,ExploreSurface.FEED))
        }
        val loading=feed().copy(surface=ExploreSurface.DETAIL,surfacePhase=ExplorePhase.LOADING,active=a)
        assertNull(ExploreItemSharing.visible(loading,a.id,ExploreSurface.DETAIL))
    }
    @Test fun sellerShareRequiresExactReadySellerBoundToCurrentItem() {
        val seller=Advertiser(a.sellerId,"Perfil público","private location","private bio")
        val state=ExploreState(surface=ExploreSurface.SELLER,surfacePhase=ExplorePhase.READY,active=a,seller=seller)
        val share=assertNotNull(ExploreProfileSharing.visible(state,seller.id))
        assertEquals("Perfil público — HYPOU",share.title)
        assertEquals("Veja o perfil de Perfil público no HYPOU.",share.text)
        assertEquals("https://app.hypou.app/usuario/"+seller.id,share.url)
        assertNull(ExploreProfileSharing.visible(state,a.id))
        assertNull(ExploreProfileSharing.visible(state.copy(active=b.copy(sellerId=id(9))),seller.id))
        assertNull(ExploreProfileSharing.visible(state.copy(surfacePhase=ExplorePhase.LOADING),seller.id))
        assertNull(ExploreProfileSharing.visible(state.copy(accessDenied=true),seller.id))
        assertNull(ExploreProfileSharing.visible(state.copy(seller=seller.copy(name="https://fixture.invalid?token=secret")),seller.id))
        assertNull(ExploreProfileSharing.visible(state.copy(surface=ExploreSurface.DETAIL),seller.id))
    }
}
