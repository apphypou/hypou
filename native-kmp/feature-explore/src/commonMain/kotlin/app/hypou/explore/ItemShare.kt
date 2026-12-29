package app.hypou.explore

/** Public metadata only. The native platform presents its own share sheet; no fetch or external send here. */
data class ExploreItemShare(val itemId:String,val title:String,val text:String,val url:String)
internal data class ExplorePublicProfileShare(val profileId:String,val title:String,val text:String,val url:String)
private val persistedShareId=Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")
// A free-form public name must not smuggle an additional URL or credential-like
// payload into the share message. The only URL is the constructed canonical one.
private val shareNameUrl=Regex("[a-z][a-z0-9+.-]*://|(?:access_token|refresh_token|token)=|www\\.",RegexOption.IGNORE_CASE)
private val obviousShareDomain=Regex("(^|[^A-Za-z0-9-])(?:[A-Za-z0-9-]+\\.)+[A-Za-z]{2,63}($|[^A-Za-z0-9-])",RegexOption.IGNORE_CASE)
private fun publicShareName(raw:String):String?=raw.trim().takeIf {
    it.isNotEmpty() && it.length<=200 && it.none(Char::isISOControl) && !shareNameUrl.containsMatchIn(it) && !obviousShareDomain.containsMatchIn(it)
}

object ExploreItemSharing {
    fun current(controller:ExploreController,id:String):ExploreItemShare? {
        val state=controller.state
        return visible(state,id,state.surface)
    }

    /** Re-read the exact expected surface at the explicit tap, not just the stale
     * composable's rendered ad. No ID-only cached URL or detail while revalidating. */
    internal fun at(controller:ExploreController,id:String,surface:ExploreSurface):ExploreItemShare? =
        visible(controller.state,id,surface)

    /** Deck is a different action from list: only its current first row may share. */
    internal fun deck(controller:ExploreController,id:String):ExploreItemShare? = deckVisible(controller.state,id)
    internal fun deckVisible(s:ExploreState,id:String):ExploreItemShare? =
        if(s.rows.firstOrNull()?.id==id)visible(s,id,ExploreSurface.FEED) else null

    internal fun visible(s:ExploreState,id:String,surface:ExploreSurface):ExploreItemShare? {
        if(s.accessDenied || s.stockCheckFailed || s.surface!=surface || !persistedShareId.matches(id)) return null
        val ad=when(surface){
            ExploreSurface.FEED -> s.rows.singleOrNull{it.id==id}?.takeIf{s.feedPhase==ExplorePhase.READY}
            ExploreSurface.DETAIL -> s.active?.takeIf{it.id==id && s.surfacePhase==ExplorePhase.READY}
            ExploreSurface.SELLER -> null
        } ?: return null
        val name=publicShareName(ad.name) ?:return null
        if(ad.cents !in 1L..9_007_199_254_740_991L)return null
        return ExploreItemShare(ad.id, name+" — Hypou",
            "Olha esse item no Hypou: "+name+" por "+ExploreRules.formatCents(ad.cents)+"! Quer trocar?",
            "https://app.hypou.app/item/"+ad.id)
    }
}

/** The producer in /usuario is public only. Neither own-private Account state
 * nor profile data from a pending/saved/catalog row can construct this share. */
internal object ExploreProfileSharing {
    fun current(controller:ExploreController,id:String):ExplorePublicProfileShare?=visible(controller.state,id)
    fun visible(s:ExploreState,id:String):ExplorePublicProfileShare? {
        if(s.accessDenied || s.surface!=ExploreSurface.SELLER || s.surfacePhase!=ExplorePhase.READY ||
            !persistedShareId.matches(id) || s.active?.sellerId!=id)return null
        val seller=s.seller?.takeIf{it.id==id} ?:return null
        val name=publicShareName(seller.name) ?:return null
        return ExplorePublicProfileShare(id,name+" — HYPOU","Veja o perfil de "+name+" no HYPOU.",
            "https://app.hypou.app/usuario/"+id)
    }
}
