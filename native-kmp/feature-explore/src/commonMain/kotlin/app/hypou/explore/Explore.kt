package app.hypou.explore

import kotlinx.coroutines.CancellationException

/** All values are integer centavos, including filter boundaries. IDs are opaque backend identities. */
data class ExploreVideo(val source:String,val poster:String?)
/** Non-forgeable exact direct-profile read instance, not a listing or write authority. */
class AndroidPublicProfileRead internal constructor(internal val id:String,internal val stillCurrent:()->Boolean)
/** Authenticated recommendation, never input to a proposal or write. */
data class ExploreCompatibility(val name:String,val count:Int,val thumbnail:String?) {
    val label:String get()="Compatível com $name"+if(count>1) " e +${count-1} "+if(count==2) "item seu" else "itens seus" else ""
}
/** Public crop chosen by the seller, in the same units as the web media frame. */
data class ExplorePhotoFrame(val x:Double=50.0,val y:Double=50.0,val scale:Double=1.0)
data class ExploreAd(val id: String, val sellerId: String, val name: String, val category: String,
                     val cents: Long, val description: String = "", val location: String = "",
                     val condition: String = "", val imageUrls: List<String> = emptyList(), val video:ExploreVideo?=null,
                     val compatibility:ExploreCompatibility?=null,
                     val photoFrames:List<ExplorePhotoFrame> = emptyList()) {
    val bodyText: String get() = description
    fun photoFrame(index:Int):ExplorePhotoFrame = photoFrames.getOrNull(index) ?: ExplorePhotoFrame()
}
data class Advertiser(val id: String, val name: String, val location: String = "", val bio: String = "")
data class ExploreCriteria(val term: String = "", val categories: Set<String> = emptySet(),
                           val min: Long = 0, val max: Long = -1, val condition: String = "", val order: String = "recent")
data class SellerReputation(val count:Int,val averageTenths:Int?,val completed:Int?) {
    fun label():String = if(count==0) "Sem avaliações" else "${averageTenths!!/10},${averageTenths%10} · $count " + if(count==1) "avaliação" else "avaliações"
}
/** Read-only extensions implemented by the bound transport. Realtime notifications are hints, never data. */
/** One UI owner per identity-bound port. Authorization denial is distinct from transient connectivity. */
interface ExploreAccessSignal { fun onAccessDenied(listener:(()->Unit)?) }
fun interface ExploreEventSubscription { fun close() }
/** Subscribe only to item UPDATE/DELETE within the current account's read-policy context.
 * Only item IDs are accepted. Never trust raw event contents for ownership/availability. */
fun interface ExploreEventSource { fun subscribe(onChanged:(String)->Unit):ExploreEventSubscription }
interface ExploreLivePort {
    val signedIn:Boolean
    fun offerCandidate(id:String,success:(ExploreAd?)->Unit,failure:()->Unit)
    fun availability(id:String,success:(Boolean)->Unit,failure:()->Unit)
    fun reputation(sellerId:String,success:(SellerReputation)->Unit,failure:()->Unit)
}
data class ExplorePageKey(val offset: Int = 0, val seen: List<String> = emptyList(), val revisit: Boolean = false,
                          val verifyVisible: List<String> = emptyList())
data class ExploreBatch(val items: List<ExploreAd>, val next: ExplorePageKey?,
                        val unavailable: Set<String> = emptySet(), val adaptive: Boolean = false)
data class ExploreViewport(val id:String,val index:Int,val offset:Int)
enum class ExploreGuestIntent { DETAIL, OFFER, SELLER, SAVED }
internal data class ExploreGuestTicket(val itemId:String,val sellerId:String,val surface:ExploreSurface,
    val surfaceEpoch:Long,val feedEpoch:Long,val mount:Long)
enum class ExploreSurface { FEED, DETAIL, SELLER }
enum class ExplorePhase { IDLE, LOADING, READY, MISSING, FAILED }
data class ExploreState(val criteria: ExploreCriteria = ExploreCriteria(), val rows: List<ExploreAd> = emptyList(),
                        val cursor: ExplorePageKey? = null, val feedPhase: ExplorePhase = ExplorePhase.IDLE,
                        val surface: ExploreSurface = ExploreSurface.FEED, val active: ExploreAd? = null,
                        val seller: Advertiser? = null, val surfacePhase: ExplorePhase = ExplorePhase.IDLE,
                        val feedAnchorId: String? = null, val feedAnchorOffset: Int = 0,
                        val detailScrollOffset: Int = 0, val dismissed: Set<String> = emptySet(),
                        val offerPhase:ExplorePhase=ExplorePhase.IDLE, val stockCheckFailed:Boolean=false, val accessDenied:Boolean=false,
                        val reputation:SellerReputation?=null,val reputationPhase:ExplorePhase=ExplorePhase.IDLE)

/** Complete on the UI actor/main thread. Success(null) means confirmed absent, failure means not verified.
 * User identity changes must replace the controller and transport. No auth secrets/production data persisted.
 */
interface ExplorePort {
    fun page(criteria: ExploreCriteria, after: ExplorePageKey?, success: (ExploreBatch) -> Unit, failure: () -> Unit)
    fun listing(id: String, success: (ExploreAd?) -> Unit, failure: () -> Unit)
    fun advertiser(id: String, success: (Advertiser?) -> Unit, failure: () -> Unit)
}

object ExploreRules {
    val categories = listOf("Celulares","Carros & Motos","Moda","Itens de Casa","Imóveis","Videogames",
        "Eletrônicos","Esportes","Livros","Instrumentos","Ferramentas","Outros")
    val conditions = listOf("new","like_new","used","worn")
    private val grammar = Regex("""(?:[0-9]+|[0-9]{1,3}(?:\.[0-9]{3})+)(?:,[0-9]{1,2})?""")
    fun parseCents(raw: String): Long? {
        val clean = raw.trim().removePrefix("R$").trim()
        val s = if (Regex("""[0-9]+\.[0-9]{1,2}""").matches(clean)) clean.replace('.', ',') else clean
        if (!grammar.matches(s)) return null
        val parts = s.replace(".", "").split(',')
        return (parts[0] + parts.getOrElse(1){""}.padEnd(2,'0')).toLongOrNull()?.takeIf { it <= 9_007_199_254_740_991L }
    }
    fun formatCents(cents: Long): String = "R$ " + (cents / 100).toString().reversed().chunked(3).joinToString(".").reversed() +
        "," + (cents % 100).toString().padStart(2, '0')
    private fun normalize(value: String) = value.lowercase().map { c -> when(c) {
        in "áàãâä" -> 'a'; in "éèêë" -> 'e'; in "íìîï" -> 'i'; in "óòôõö" -> 'o'; in "úùûü" -> 'u'; 'ç' -> 'c'; else -> c
    }}.joinToString("")
    fun accepts(item: ExploreAd, criteria: ExploreCriteria): Boolean =
        (criteria.categories.isEmpty() || item.category in criteria.categories) &&
        item.cents >= criteria.min && (criteria.max < 0 || item.cents <= criteria.max) &&
        (criteria.condition.isEmpty() || item.condition == criteria.condition) &&
        listOf(item.name,item.description,item.category,item.location).any { normalize(it).contains(normalize(criteria.term.trim())) }
}

/** Platform-neutral state, including id + pixel scroll anchor. UI can reattach without losing state.
 * Feed and detail requests have independent epochs; stale or repeated completions cannot change the current view.
 */
class ExploreController(private val port: ExplorePort) {
    var state = ExploreState(); private set
    val savedItems=ExploreSavedStore(port as? ExploreSavedPort)
    val wishMatches=ExploreWishMatchesStore(port as? ExploreWishMatchesPort)
    /** An authenticated preview becomes a detail only after the existing scoped listing read. */
    fun openWishMatch(id:String):Boolean =
        !ended && !state.accessDenied && wishMatches.contains(id) && openSharedListing(id)
    private var sellerSafetyBusy=false
    private var sellerSafetyMount=0L
    fun canManageSeller(subject:String):Boolean = !ended && !state.accessDenied &&
        state.surface==ExploreSurface.SELLER && state.surfacePhase==ExplorePhase.READY &&
        state.seller?.id==subject && state.active?.sellerId==subject &&
        (port as? ExploreSellerSafetyPort)?.supportsSellerSafety(subject)==true

    /** Admission captures the canonical profile generation. A confirmed block revokes this entire reader
     * even if navigation changed while its write was in flight; the host then retires the member lease. */
    fun confirmSellerAction(subject:String,action:SellerSafetyAction,reason:String="",description:String="",
                           onDone:(SellerSafetyReceipt)->Unit,onBlocked:(String)->Unit):Boolean {
        if(sellerSafetyBusy || !canManageSeller(subject) ||
            (action==SellerSafetyAction.REPORT && !ExploreSellerRules.validReport(reason,description)))return false
        val channel=port as? ExploreSellerSafetyPort ?: return false
        val generation=surfaceEpoch;val mount=sellerSafetyMount
        fun current()=mount==sellerSafetyMount && generation==surfaceEpoch && canManageSeller(subject)
        sellerSafetyBusy=true
        var delivered=false
        channel.sellerAction(subject,action,reason,description,::current){receipt->
            if(delivered)return@sellerAction
            delivered=true;sellerSafetyBusy=false
            if(!ended && action==SellerSafetyAction.BLOCK && receipt==SellerSafetyReceipt.CONFIRMED){
                revokeReadAccess();onBlocked(subject)
            }else if(current())onDone(receipt)
        }
        return true
    }
    internal fun guestTicket(id:String):ExploreGuestTicket? {
        if(ended || state.accessDenied || (port as? ExploreLivePort)?.signedIn!=false || !listingUUID.matches(id))return null
        val item=when(state.surface){
            ExploreSurface.FEED -> state.rows.firstOrNull{it.id.equals(id,true)}?.takeIf{state.feedPhase==ExplorePhase.READY}
            ExploreSurface.DETAIL -> state.active?.takeIf{state.surfacePhase==ExplorePhase.READY && it.id.equals(id,true)}
            ExploreSurface.SELLER -> null
        } ?: return null
        return ExploreGuestTicket(item.id.lowercase(),item.sellerId,state.surface,surfaceEpoch,feedEpoch,sellerSafetyMount)
    }
    internal fun acceptsGuest(ticket:ExploreGuestTicket):Boolean=guestTicket(ticket.itemId)==ticket
    fun toggleSaved(id:String) {
        if (ended || state.accessDenied) return
        val visible=when(state.surface){
            ExploreSurface.FEED->state.rows.any{it.id==id} || savedItems.state.catalog.any{it.id==id}
            ExploreSurface.DETAIL->state.surfacePhase==ExplorePhase.READY && state.active?.id==id
            ExploreSurface.SELLER->false
        }
        if(visible)savedItems.toggle(id)
    }
    fun openSavedListing(id:String) {
        if(!ended && !state.accessDenied && state.surface==ExploreSurface.FEED)
            savedItems.state.catalog.firstOrNull{it.id==id}?.let{showDetail(it)}
    }
    private var observe: ((ExploreState) -> Unit)? = null
    private var feedEpoch = 0L
    private var surfaceEpoch = 0L
    private var availabilityEpoch=0L; private var offerEpoch=0L; private var reputationEpoch=0L
    private var checkingId:String?=null
    private var ended=false
    private var requestedDetailID:String?=null
    private var requestedSellerID:String?=null
    // Direct public-profile links are a distinct read-only Android surface,
    // never a fabricated listing-derived seller action/catalog/share witness.
    private var androidDirectProfile:AndroidPublicProfileRead?=null
    private var sellerCatalogEpoch=0L
    private var sellerCatalogIDs=emptySet<String>()
    private var sellerCatalogNext:ExploreSellerCatalogCursor?=null
    private val listingUUID=Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")
    init { (port as? ExploreAccessSignal)?.onAccessDenied { revokeReadAccess() } }
    private fun revokeReadAccess() {
        if(ended)return
        requestedDetailID=null; savedItems.reset(); wishMatches.reset()
        ++feedEpoch; ++surfaceEpoch; resetSurfaceRequests(); anchorOrder=emptyList()
        retryReplace=true; revisitPass=false; hasAdaptiveFeed=false
        apply(ExploreState(criteria=state.criteria,feedPhase=ExplorePhase.FAILED,accessDenied=true))
    }
    private var subscription:ExploreEventSubscription?=null;private var eventEpoch=0L
    fun bindEvents(source:ExploreEventSource?) {
        val generation=++eventEpoch
        subscription?.close();subscription=null
        if(ended || source==null)return
        subscription=source.subscribe { id -> if(!ended && eventEpoch==generation)revalidateVisible(id) }
    }
    fun disposeSession() {
        ended=true;requestedDetailID=null;requestedSellerID=null;androidDirectProfile=null;retireSellerCatalog(); savedItems.reset(terminal=true);wishMatches.reset(terminal=true); (port as? ExploreAccessSignal)?.onAccessDenied(null); ++feedEpoch; ++surfaceEpoch; ++availabilityEpoch; ++offerEpoch; ++reputationEpoch
        checkingId=null; anchorOrder=emptyList();++eventEpoch;subscription?.close();subscription=null
        val previous=observe;observe=null;state=ExploreState();previous?.invoke(state)
    }
    private fun resetSurfaceRequests() { androidDirectProfile=null;++offerEpoch;++reputationEpoch;++availabilityEpoch;checkingId=null;retireSellerCatalog() }
    private fun retireSellerCatalog(){ ++sellerCatalogEpoch;sellerCatalogIDs=emptySet();sellerCatalogNext=null }
    private fun catalogCurrent(subject:String)=!ended && !state.accessDenied && state.surface==ExploreSurface.SELLER &&
        state.surfacePhase==ExplorePhase.READY && state.seller?.id==subject && state.active?.sellerId==subject &&
        (port as? ExploreLivePort)?.signedIn==true
    internal fun supportsSellerCatalog(subject:String)=catalogCurrent(subject) && (port as? ExploreSellerCatalogPort)?.supportsSellerCatalog(subject)==true
    internal fun loadSellerCatalog(subject:String,cursor:ExploreSellerCatalogCursor?,success:(ExploreSellerCatalogPage)->Unit,failure:()->Unit):Boolean {
        if(!supportsSellerCatalog(subject) || cursor!=null && cursor!=sellerCatalogNext)return false
        if(cursor==null)retireSellerCatalog()
        val catalog=port as ExploreSellerCatalogPort;val token=++sellerCatalogEpoch;val surface=surfaceEpoch;val mount=sellerSafetyMount
        fun current()=token==sellerCatalogEpoch && surface==surfaceEpoch && mount==sellerSafetyMount && catalogCurrent(subject)
        catalog.sellerCatalog(subject,cursor,{page->
            if(current()) {
                ++sellerCatalogEpoch
                val ids=page.rows.map{it.id}
                val valid=page.rows.size<=SELLER_CATALOG_PAGE_SIZE && ids.size==ids.toSet().size &&
                    ids.all(listingUUID::matches) && page.rows.all{it.sellerId==subject} && ids.none{it in sellerCatalogIDs} &&
                    (page.next==null || !page.truncated && page.rows.size==SELLER_CATALOG_PAGE_SIZE &&
                        page.next.count==(cursor?.count?:0)+page.rows.size && page.next.id==page.rows.last().id && page.next.count<2000) &&
                    (!page.truncated || page.next==null && page.rows.size==SELLER_CATALOG_PAGE_SIZE && (cursor?.count?:0)+page.rows.size==2000)
                if(valid){sellerCatalogIDs=sellerCatalogIDs+ids;sellerCatalogNext=page.next;success(page)} else failure()
            }
        },{if(current()){++sellerCatalogEpoch;failure()}})
        return true
    }
    internal fun openSellerListing(subject:String,id:String):Boolean {
        if(!supportsSellerCatalog(subject) || id !in sellerCatalogIDs)return false
        readDetail(id,null,subject);return true
    }
    /** Host may call on a verified session's item UPDATE/DELETE signal, foreground, or a foreground tick.
     * The authoritative read checks visibility; the event payload itself cannot remove or disclose a listing.
     */
    fun revalidateVisible(id:String) {
        val live=port as? ExploreLivePort ?: return
        if(ended || (state.rows.none{it.id==id} && state.active?.id!=id) || checkingId==id) return
        val token=++availabilityEpoch; checkingId=id
        live.availability(id,{ available ->
            if(!ended && token==availabilityEpoch) {
                ++availabilityEpoch;checkingId=null
                if(!available) invalidateItem(id) else if(state.stockCheckFailed) apply(state.copy(stockCheckFailed=false))
            }
        },{ if(!ended && token==availabilityEpoch){++availabilityEpoch;checkingId=null;apply(state.copy(stockCheckFailed=true))} })
    }
    private fun invalidateItem(id:String) {
        if(state.surface==ExploreSurface.FEED && state.rows.firstOrNull()?.id==id) cancelFeedOffer()
        ++feedEpoch
        val missing=state.active?.id==id
        if(missing){++surfaceEpoch;resetSurfaceRequests()}
        apply(state.copy(rows=state.rows.filterNot{it.id==id},feedPhase=if(state.feedPhase==ExplorePhase.LOADING) ExplorePhase.READY else state.feedPhase,
            stockCheckFailed=false,surface=if(missing) ExploreSurface.DETAIL else state.surface,
            surfacePhase=if(missing) ExplorePhase.MISSING else state.surfacePhase,seller=if(missing)null else state.seller,
            reputation=if(missing)null else state.reputation,reputationPhase=if(missing) ExplorePhase.IDLE else state.reputationPhase,
            offerPhase=if(missing) ExplorePhase.IDLE else state.offerPhase))
        wishMatches.confirmedUnavailable(id)
    }
    /** Navigates to a draft for this exact item, never creates/sends a proposal. */
    fun requestOffer(ready:(ExploreAd)->Unit,guest:(ExploreAd)->Unit) {
        val item=state.active ?: return
        if(ended || state.surface!=ExploreSurface.DETAIL || state.surfacePhase!=ExplorePhase.READY || state.offerPhase==ExplorePhase.LOADING) return
        val live=port as? ExploreLivePort
        if (live?.signedIn!=true) { guest(item);return }
        val token=++offerEpoch
        apply(state.copy(offerPhase=ExplorePhase.LOADING))
        live.offerCandidate(item.id,{ fresh->
            if(!ended && token==offerEpoch){
                ++offerEpoch
                if(fresh==null || fresh.id!=item.id || fresh.sellerId!=item.sellerId) invalidateItem(item.id)
                else {apply(state.copy(active=fresh,offerPhase=ExplorePhase.READY));if(!ended && token+1==offerEpoch) ready(fresh)}
            }
        },{if(!ended && token==offerEpoch){++offerEpoch;apply(state.copy(offerPhase=ExplorePhase.FAILED))}})
    }
    /** The compact card's heart/swipe selects a draft directly, without expanding detail.
     * The callback is read-only and cannot submit a proposal. Only the currently visible
     * card may start/finish this intent; the authenticated port rechecks availability/owner. */
    fun requestFeedOffer(id:String,ready:(ExploreAd)->Unit,guest:(ExploreAd)->Unit) {
        val item=state.rows.firstOrNull() ?: return
        if(ended || state.accessDenied || state.surface!=ExploreSurface.FEED ||
            state.feedPhase!=ExplorePhase.READY || item.id!=id || state.offerPhase==ExplorePhase.LOADING) return
        val live=port as? ExploreLivePort
        if(live?.signedIn!=true) { guest(item);return }
        val token=++offerEpoch
        fun current() = !ended && !state.accessDenied && state.surface==ExploreSurface.FEED &&
            state.feedPhase==ExplorePhase.READY && state.rows.firstOrNull()?.let { it.id==item.id && it.sellerId==item.sellerId }==true
        apply(state.copy(offerPhase=ExplorePhase.LOADING))
        if(token!=offerEpoch || !current())return
        live.offerCandidate(item.id,{ fresh ->
            if(token==offerEpoch && current()){
                ++offerEpoch
                if(fresh==null || fresh.id!=item.id || fresh.sellerId!=item.sellerId) invalidateItem(item.id)
                else {
                    apply(state.copy(rows=state.rows.map{ if(it.id==item.id) fresh else it },offerPhase=ExplorePhase.READY))
                    if(token+1==offerEpoch && current()) ready(fresh)
                }
            }
        },{if(token==offerEpoch && current()){++offerEpoch;apply(state.copy(offerPhase=ExplorePhase.FAILED))}})
    }
    /** Leaving the compact-card intent must not allow a delayed validation to open a sheet. */
    fun cancelFeedOffer() {
        if(state.surface==ExploreSurface.FEED && state.offerPhase!=ExplorePhase.IDLE){
            ++offerEpoch;apply(state.copy(offerPhase=ExplorePhase.IDLE))
        }
    }
    fun retryReputation() {
        if(androidDirectProfile!=null)return
        val live=port as? ExploreLivePort ?: return
        val id=state.seller?.id ?: return
        if(ended || state.surface!=ExploreSurface.SELLER || state.reputationPhase==ExplorePhase.LOADING) return
        val token=++reputationEpoch;apply(state.copy(reputation=null,reputationPhase=ExplorePhase.LOADING))
        live.reputation(id,{ r -> if(!ended && token==reputationEpoch){++reputationEpoch;apply(state.copy(reputation=r,reputationPhase=ExplorePhase.READY))}},
            {if(!ended && token==reputationEpoch){++reputationEpoch;apply(state.copy(reputation=null,reputationPhase=ExplorePhase.FAILED))}})
    }
    private var retryReplace = true
    private var revisitPass = false
    private var hasAdaptiveFeed = false
    private var anchorOrder = emptyList<String>()
    /** Resolve by identity; if it vanished, choose nearest old neighbour, not whoever inherited its index. */
    fun restoreViewport():ExploreViewport? {
        val id=state.feedAnchorId ?: return null
        val current=state.rows.mapIndexed { index,item -> item.id to index }.toMap()
        current[id]?.let { return ExploreViewport(id,it,state.feedAnchorOffset) }
        val start=anchorOrder.indexOf(id)
        if(start<0) return null
        for(distance in 1..anchorOrder.size) for(i in listOf(start+distance,start-distance)) {
            val neighbour=anchorOrder.getOrNull(i) ?: continue
            current[neighbour]?.let { return ExploreViewport(neighbour,it,0) }
        }
        return null
    }
    /** Used by the platform storage before the first page only. Search text is never restored. */
    fun restorePreferences(categories:List<String>,minimum:String,maximum:String,condition:String,order:String) {
        if(!ended && !state.accessDenied && state.feedPhase==ExplorePhase.IDLE) setFilters("",categories.filter { it in ExploreRules.categories },
            minimum,maximum,condition,order,preservingInitialSurface=true)
    }
    fun attach(observer: (ExploreState) -> Unit) { if(!ended) observe = observer; observer(state) }
    fun detach() { ++sellerSafetyMount;retireSellerCatalog();observe = null;cancelFeedOffer() }
    private fun apply(s: ExploreState) { state = s; observe?.invoke(s); if(!s.accessDenied && s.feedPhase==ExplorePhase.READY){savedItems.allowAfterRead();wishMatches.allowAfterRead()} }
    fun start() { if (state.feedPhase == ExplorePhase.IDLE) refresh() }
    fun filters(term: String, categories: List<String>, minimum: String, maximum: String, condition: String, order: String): Boolean = setFilters(term,categories,minimum,maximum,condition,order,false)
    private fun setFilters(term:String,categories:List<String>,minimum:String,maximum:String,condition:String,order:String,preservingInitialSurface:Boolean):Boolean {
        if(ended)return false
        val lo = if (minimum.isBlank()) 0 else ExploreRules.parseCents(minimum) ?: return false
        val hi = if (maximum.isBlank()) -1 else ExploreRules.parseCents(maximum) ?: return false
        if (hi >= 0 && lo > hi || condition.isNotEmpty() && condition !in ExploreRules.conditions ||
            order !in listOf("recent","price_asc","price_desc") || !ExploreRules.categories.containsAll(categories)) return false
        val next = ExploreCriteria(term.trim(), categories.toSet(),lo,hi,condition,order)
        if (state.criteria != next) {
            // A host may admit a shared listing before its tab mounts. Initial preferences are
            // for the feed only: never cancel the in-flight detail or change its navigation.
            if(preservingInitialSurface && state.surface!=ExploreSurface.FEED){
                apply(state.copy(criteria=next));refresh();return true
            }
            ++feedEpoch; ++surfaceEpoch;resetSurfaceRequests()
            requestedDetailID=null;anchorOrder=emptyList(); revisitPass=false; hasAdaptiveFeed=false
            apply(ExploreState(criteria=next)); refresh()
        }
        return true
    }
    fun search(value: String) {
        val q=state.criteria
        filters(value, q.categories.toList(), ExploreRules.formatCents(q.min),
            if(q.max<0) "" else ExploreRules.formatCents(q.max),q.condition,q.order)
    }
    fun refresh() = fetch(true)
    fun more() { if (state.cursor != null && state.feedPhase != ExplorePhase.LOADING) fetch(false) }
    fun retry() {
        when(state.surface) {
            ExploreSurface.FEED -> if (state.feedPhase == ExplorePhase.FAILED) fetch(retryReplace)
            ExploreSurface.DETAIL -> requestedDetailID?.let { readDetail(it,state.active,requestedSellerID) }
            ExploreSurface.SELLER -> androidDirectProfile?.let{route->
                val epoch=surfaceEpoch
                if(directProfileCurrent(route,epoch))readAndroidPublicProfile(route)
                else retireIfExactAndroidPublicProfile(route,epoch)
            } ?:showSeller(state.detailScrollOffset)
        }
    }
    private fun fetch(replace: Boolean) {
        if(ended) return
        cancelFeedOffer()
        val token = ++feedEpoch; retryReplace=replace
        val cursor = if(replace) (if(revisitPass) ExplorePageKey(revisit=true) else null) else state.cursor
        val requestCursor = if(!replace) cursor?.copy(verifyVisible=state.rows.map { it.id }) else cursor
        apply(state.copy(feedPhase=ExplorePhase.LOADING))
        port.page(state.criteria,requestCursor,{ page ->
            if (token == feedEpoch) {
                ++feedEpoch
                hasAdaptiveFeed=page.adaptive
                // New hydration replaces outdated metadata at the original stable position.
                val merged=linkedMapOf<String,ExploreAd>()
                if(!replace) state.rows.filterNot { it.id in page.unavailable }.forEach { merged[it.id]=it }
                page.items.forEach { merged[it.id]=it }
                // RPC ranking and hydration are separate reads. The hydrated value/category
                // is authoritative; filter the final snapshot, never the selected detail.
                val rows=merged.values.filter { it.id !in state.dismissed &&
                    (!page.adaptive || ExploreRules.accepts(it,state.criteria)) }
                apply(state.copy(rows=rows, cursor=page.next?.takeIf { it != cursor },feedPhase=ExplorePhase.READY,accessDenied=false))
                if(token+1==feedEpoch && rows.isEmpty() && state.cursor==null && !revisitPass && page.adaptive) restartPass()
            }
        }, { if (token == feedEpoch) { ++feedEpoch; apply(state.copy(feedPhase=ExplorePhase.FAILED)) } })
    }
    fun anchor(id:String, offset:Int) {
        if(state.rows.none{it.id==id}) return
        anchorOrder=state.rows.map { it.id }
        state = state.copy(feedAnchorId=id,feedAnchorOffset=offset.coerceAtLeast(0))
    }
    private fun restartPass() {
        revisitPass=hasAdaptiveFeed
        apply(state.copy(dismissed=emptySet(),cursor=null))
        fetch(true)
    }
    fun openListing(id: String) { state.rows.firstOrNull { it.id == id }?.let { showDetail(it) } }
    /** Host parses the canonical public item URL; only the UUID enters the feature. A true return
     * means a scoped read started, not that the ad is visible, available or owned by the caller. */
    /** Internal Android route, admitted only by the exact current member host.
     * No guest/profile discovery, no seller action or listing is implied by a public UUID.
     * The caller owns an irreversible host route/identity witness; existing port enforces
     * signed-in block-scoped public_profiles. No new backend capability. */
    /** Visible, exact listing context for an explicit internal profile action; never a dispatch. */
    internal fun androidInternalProfileSubject(item:ExploreAd):String?=
        item.sellerId.takeIf{ !ended && !state.accessDenied && state.surface==ExploreSurface.DETAIL &&
            state.surfacePhase==ExplorePhase.READY && state.active===item && listingUUID.matches(it) &&
            it==it.lowercase() && port is ExploreLivePort }
    internal fun androidDirectProfileActive():Boolean=androidDirectProfile!=null
    fun openAndroidPublicProfile(id:String,stillCurrent:()->Boolean):AndroidPublicProfileRead? {
        val epoch=surfaceEpoch;val previous=androidDirectProfile
        if(ended || state.accessDenied || (port as? ExploreLivePort)?.signedIn!=true ||
            !listingUUID.matches(id) || id!=id.lowercase() || !androidProfileWitness(null,epoch,stillCurrent) ||
            epoch!=surfaceEpoch || androidDirectProfile!==previous || ended || state.accessDenied)return null
        val route=AndroidPublicProfileRead(id,stillCurrent)
        try{readAndroidPublicProfile(route)}
        catch(e:CancellationException){try{retireIfExactAndroidPublicProfile(route,surfaceEpoch)}finally{throw e}}
        catch(_:Exception){retireIfExactAndroidPublicProfile(route,surfaceEpoch);return null}
        val after=surfaceEpoch
        if(directProfileCurrent(route,after))return route
        retireIfExactAndroidPublicProfile(route,after)
        return null
    }
    private fun directProfileLocalCurrent(route:AndroidPublicProfileRead,epoch:Long)=
        androidDirectProfile===route && epoch==surfaceEpoch && !ended && !state.accessDenied &&
            state.surface==ExploreSurface.SELLER && (port as? ExploreLivePort)?.signedIn==true
    private fun androidProfileWitness(route:AndroidPublicProfileRead?,epoch:Long,check:()->Boolean):Boolean =
        try{check()}catch(e:CancellationException){
            if(route!=null)retireIfExactAndroidPublicProfile(route,epoch)
            throw e
        }catch(_:Exception){false}
    private fun directProfileCurrent(route:AndroidPublicProfileRead,epoch:Long)=
        directProfileLocalCurrent(route,epoch) && androidProfileWitness(route,epoch,route.stillCurrent) &&
            directProfileLocalCurrent(route,epoch)
    private fun retireIfExactAndroidPublicProfile(route:AndroidPublicProfileRead,epoch:Long){
        if(androidDirectProfile===route && surfaceEpoch==epoch)retireCurrentAndroidPublicProfile()
    }
    private fun readAndroidPublicProfile(route:AndroidPublicProfileRead){
        val epoch=surfaceEpoch;val previous=androidDirectProfile
        if(ended || state.accessDenied || (port as? ExploreLivePort)?.signedIn!=true ||
            !androidProfileWitness(route.takeIf{previous===it},epoch,route.stillCurrent) ||
            epoch!=surfaceEpoch || androidDirectProfile!==previous || ended || state.accessDenied){
            if(previous===route)retireIfExactAndroidPublicProfile(route,epoch)
            return
        }
        val token=++surfaceEpoch;resetSurfaceRequests();requestedDetailID=null;requestedSellerID=null
        androidDirectProfile=route
        apply(state.copy(surface=ExploreSurface.SELLER,active=null,seller=null,reputation=null,
            reputationPhase=ExplorePhase.IDLE,offerPhase=ExplorePhase.IDLE,surfacePhase=ExplorePhase.LOADING,
            detailScrollOffset=0))
        if(!directProfileCurrent(route,token)){retireIfExactAndroidPublicProfile(route,token);return}
        fun complete(seller:Advertiser?,failed:Boolean){
            if(token!=surfaceEpoch || androidDirectProfile!==route)return
            if(!directProfileCurrent(route,token)){retireIfExactAndroidPublicProfile(route,token);return}
            ++surfaceEpoch
            val verified=seller?.takeIf{it.id==route.id}
            apply(state.copy(seller=verified,surfacePhase=when{
                failed || seller!=null && verified==null -> ExplorePhase.FAILED
                verified==null -> ExplorePhase.MISSING
                else -> ExplorePhase.READY
            }))
            // Read-only basic profile. Reputation/catalog/share/report/block remain
            // withheld for this distinct direct route until exact admission is reviewed.
        }
        port.advertiser(route.id,{row->complete(row,false)},{complete(null,true)})
    }
    /** Exact host retirement. A delayed old ticket can never clear a replacement read. */
    fun retireAndroidPublicProfile(ticket:AndroidPublicProfileRead):Boolean {
        if(androidDirectProfile!==ticket)return false
        retireCurrentAndroidPublicProfile();return true
    }
    private fun retireCurrentAndroidPublicProfile() {
        if(androidDirectProfile==null)return
        ++surfaceEpoch;resetSurfaceRequests();requestedDetailID=null;requestedSellerID=null
        apply(state.copy(surface=ExploreSurface.FEED,active=null,seller=null,reputation=null,
            reputationPhase=ExplorePhase.IDLE,offerPhase=ExplorePhase.IDLE,surfacePhase=ExplorePhase.IDLE))
    }
    fun openSharedListing(id:String):Boolean {
        if(ended || state.accessDenied || !listingUUID.matches(id)) return false
        readDetail(id.lowercase(),null);return true
    }
    private fun showDetail(item:ExploreAd) = readDetail(item.id,item)
    private fun readDetail(id:String,known:ExploreAd?,expectedSeller:String?=null) {
        if(ended || state.accessDenied)return
        val token=++surfaceEpoch;resetSurfaceRequests();requestedDetailID=id;requestedSellerID=expectedSeller
        apply(state.copy(surface=ExploreSurface.DETAIL,active=known,seller=null,surfacePhase=ExplorePhase.LOADING,offerPhase=ExplorePhase.IDLE,reputation=null,reputationPhase=ExplorePhase.IDLE,detailScrollOffset=0))
        port.listing(id,{ row ->
            if(!ended && token==surfaceEpoch && requestedDetailID==id){
                ++surfaceEpoch
                when {
                    row==null->{ apply(state.copy(active=known,surfacePhase=ExplorePhase.MISSING)); wishMatches.confirmedUnavailable(id) }
                    !row.id.equals(id,true) || expectedSeller!=null && !row.sellerId.equals(expectedSeller,true)->apply(state.copy(active=null,surfacePhase=ExplorePhase.FAILED))
                    else->{
                        // Fresh listing reads are public fields only. Keep a recommendation solely from
                        // this session's same, already-visible feed row, never from a deep link or new owner.
                        val detail=if(known!=null && known.id==row.id && known.sellerId==row.sellerId)
                            row.copy(compatibility=known.compatibility) else row
                        apply(state.copy(active=detail,surfacePhase=ExplorePhase.READY))
                    }
                }
            }
        }, { if(!ended && token==surfaceEpoch && requestedDetailID==id){++surfaceEpoch; apply(state.copy(surfacePhase=ExplorePhase.FAILED))} })
    }
    fun requestSeller(detailOffset:Int,guest:(ExploreAd)->Unit) {
        val item=state.active ?: return
        if(ended || state.surface!=ExploreSurface.DETAIL || state.surfacePhase!=ExplorePhase.READY) return
        if((port as? ExploreLivePort)?.signedIn==false) {guest(item);return}
        showSeller(detailOffset)
    }
    fun showSeller(detailOffset:Int) {
        if(ended || (port as? ExploreLivePort)?.signedIn==false)return
        val item=state.active ?: return
        if (state.surface == ExploreSurface.DETAIL && state.surfacePhase != ExplorePhase.READY) return
        val token=++surfaceEpoch;resetSurfaceRequests()
        apply(state.copy(surface=ExploreSurface.SELLER,seller=null,reputation=null,reputationPhase=ExplorePhase.IDLE,offerPhase=ExplorePhase.IDLE,surfacePhase=ExplorePhase.LOADING,detailScrollOffset=detailOffset.coerceAtLeast(0)))
        port.advertiser(item.sellerId,{ seller ->
            if (token==surfaceEpoch) {
                ++surfaceEpoch
                val matches=seller==null || seller.id.equals(item.sellerId,true)
                apply(state.copy(seller=seller?.takeIf{matches},surfacePhase=if(!matches) ExplorePhase.FAILED else if(seller==null) ExplorePhase.MISSING else ExplorePhase.READY))
                if(seller!=null && matches) retryReputation()
            }
        }, { if(token==surfaceEpoch) { ++surfaceEpoch; apply(state.copy(surfacePhase=ExplorePhase.FAILED)) } })
    }
    fun back() {
        if(androidDirectProfile!=null){retireCurrentAndroidPublicProfile();return}
        ++surfaceEpoch;resetSurfaceRequests()
        when(state.surface) {
            ExploreSurface.FEED -> cancelFeedOffer()
            ExploreSurface.SELLER -> apply(state.copy(surface=ExploreSurface.DETAIL,seller=null,reputation=null,reputationPhase=ExplorePhase.IDLE,surfacePhase=ExplorePhase.READY))
            ExploreSurface.DETAIL -> {
                val absent = if (state.surfacePhase == ExplorePhase.MISSING) requestedDetailID else null
                requestedDetailID=null;requestedSellerID=null
                if(absent!=null) apply(state.copy(rows=state.rows.filterNot { it.id==absent }))
                apply(state.copy(surface=ExploreSurface.FEED,active=null,seller=null,reputation=null,reputationPhase=ExplorePhase.IDLE,offerPhase=ExplorePhase.IDLE,surfacePhase=ExplorePhase.IDLE))
            }
        }
    }
    fun dismiss(id:String) {
        if (state.rows.none{it.id==id}) return
        if(state.surface==ExploreSurface.FEED && state.rows.firstOrNull()?.id==id) cancelFeedOffer()
        apply(state.copy(dismissed=state.dismissed + id,rows=state.rows.filterNot { it.id==id }))
        if(state.feedPhase==ExplorePhase.READY && state.rows.isEmpty()) {
            if(state.cursor!=null) more() else restartPass()
        }
    }
}

/** Deliberately explicit, deterministic smoke fixture; never substitute this for a live transport. */
class ExploreFixturePort(private val pageSize:Int=2) : ExplorePort {
    private val seller = Advertiser("fixture-author","Perfil de demonstração","Minas Gerais")
    private var rows = listOf(
        ExploreAd("bike",seller.id,"Bicicleta de passeio","Esportes",78000,location=seller.location,condition="used"),
        ExploreAd("guitar",seller.id,"Guitarra azul","Instrumentos",125000,location=seller.location,condition="used"),
        ExploreAd("books",seller.id,"Coleção de livros","Livros",9000,location=seller.location,condition="like_new")
    ) + listOf("Máquina de costura", "Cafeteira", "Escrivaninha", "Violino", "Notebook", "Poltrona",
        "Monitor", "Balcão", "Cômoda", "Prancha", "Amplificador", "Estante").mapIndexed { index, name ->
        ExploreAd("fixture-${index + 4}", seller.id, name, ExploreRules.categories[index], 150_000L + index * 10000L,
            description="Anúncio fictício para validar a navegação em listas longas.", location=seller.location, condition="used")
    }
    /** Synthetic no-catalog case only; never use this fixture for real account data. */
    fun emptyForPreview(){ rows=emptyList() }
    override fun page(criteria:ExploreCriteria, after:ExplorePageKey?, success:(ExploreBatch)->Unit, failure:()->Unit) {
        var all=rows.filter { ExploreRules.accepts(it,criteria) }
        all=when(criteria.order) { "price_asc" -> all.sortedBy{it.cents}; "price_desc" -> all.sortedByDescending{it.cents}; else -> all }
        val start=(after?.offset ?: 0).coerceIn(0,all.size); val end=(start+pageSize.coerceIn(1,100)).coerceAtMost(all.size)
        success(ExploreBatch(all.subList(start,end),if(end<all.size) ExplorePageKey(end) else null))
    }
    override fun listing(id:String,success:(ExploreAd?)->Unit,failure:()->Unit) = success(rows.find { it.id==id })
    override fun advertiser(id:String,success:(Advertiser?)->Unit,failure:()->Unit) = success(seller.takeIf { it.id==id })
}
