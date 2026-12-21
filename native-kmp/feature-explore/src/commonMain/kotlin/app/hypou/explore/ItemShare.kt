package app.hypou.explore

/** Public metadata only. The native platform presents its own share sheet; no fetch or external send here. */
data class ExploreItemShare(val itemId:String,val title:String,val text:String,val url:String)
object ExploreItemSharing {
    // Hypou's persisted items.id is a UUID. Never turn demo keys, arbitrary paths or media URLs into public links.
    private val persistedId=Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")
    fun current(controller:ExploreController,id:String):ExploreItemShare? {
        val s=controller.state
        if(s.accessDenied || !persistedId.matches(id)) return null
        val ad=when(s.surface){
            ExploreSurface.FEED -> s.rows.firstOrNull{it.id==id}
            ExploreSurface.DETAIL -> s.active?.takeIf{it.id==id && s.surfacePhase==ExplorePhase.READY}
            ExploreSurface.SELLER -> null
        } ?: return null
        return ExploreItemShare(ad.id, ad.name+" — Hypou",
            "Olha esse item no Hypou: "+ad.name+" por "+ExploreRules.formatCents(ad.cents)+"! Quer trocar?",
            "https://app.hypou.app/item/"+ad.id)
    }
}
