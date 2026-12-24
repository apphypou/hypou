package app.hypou.explore

/** Private recommendation preview; it is not authority to display the listing or offer a trade. */
data class ExploreWishMatch(val itemId:String,val name:String,val location:String?,val cents:Long,val thumbnail:String?)
data class ExploreWishMatchPage(val items:List<ExploreWishMatch>,val total:Long)
interface ExploreWishMatchesPort {
    val supportsWishMatches:Boolean
    /** Offset is the raw SQL row count, not the deduplicated card count. UI actor callbacks. */
    fun wishMatches(offset:Int,ok:(ExploreWishMatchPage)->Unit,fail:()->Unit)
}
data class ExploreWishMatchesState(val enabled:Boolean=false,val phase:ExplorePhase=ExplorePhase.IDLE,
    val items:List<ExploreWishMatch> = emptyList(),val total:Long?=null,val nextOffset:Int?=null) {
    // Plain String / Boolean projections for platform hosts. The nullable total and
    // offset remain domain values; a platform never invents a count or derives one
    // from the deduplicated preview list. No additional identity/data is exported.
    val entryTitle:String get() {
        if(!enabled)return ""
        if(phase==ExplorePhase.FAILED)return "Matches indisponíveis"
        val n=total ?: return ""
        if(n<=0)return ""
        return if(n==1L) "1 match realizado" else "$n matches realizados"
    }
    val hasMore:Boolean get()=enabled && phase==ExplorePhase.READY && nextOffset!=null
    val knownEmpty:Boolean get()=enabled && phase==ExplorePhase.READY && total==0L && items.isEmpty()
}

/** Memory-only store owned by one ExploreController and member transport lease. */
class ExploreWishMatchesStore internal constructor(private val port:ExploreWishMatchesPort?) {
    private val supported=port?.supportsWishMatches==true
    var state=ExploreWishMatchesState(supported);private set
    private var observer:((ExploreWishMatchesState)->Unit)?=null
    private var generation=0L
    private var failedOffset:Int?=null
    private var stopped=false
    private var revoked=false
    private var unavailable=mutableSetOf<String>()
    fun attach(observe:(ExploreWishMatchesState)->Unit){if(!stopped)observer=observe;observe(state)}
    fun detach(){observer=null}
    private fun update(next:ExploreWishMatchesState){state=next;observer?.invoke(state)}
    internal fun reset(terminal:Boolean=false){
        ++generation;failedOffset=null;unavailable.clear();revoked=true;stopped=stopped||terminal
        update(ExploreWishMatchesState());if(stopped)detach()
    }
    internal fun allowAfterRead(){
        if(revoked&&!stopped&&supported){revoked=false;update(ExploreWishMatchesState(true))}
    }
    fun open(){ fetch(0) }
    fun more(){ if(state.phase==ExplorePhase.READY)state.nextOffset?.let(::fetch) }
    fun retry(){ if(state.phase==ExplorePhase.FAILED)failedOffset?.let(::fetch) }
    internal fun contains(id:String):Boolean=state.enabled&&state.items.any{it.itemId==id}
    internal fun confirmedUnavailable(id:String){
        // Do not let a page requested before the successful availability read resurrect this card.
        if(state.enabled && (state.phase==ExplorePhase.LOADING || contains(id))) {
            unavailable += id; update(state.copy(items=state.items.filterNot{it.itemId==id},total=null))
        }
    }
    private fun fetch(offset:Int){
        if(stopped||revoked||!supported||port==null)return
        if(offset==0)unavailable.clear() // explicit refresh can prove a previously unavailable listing returned
        val ticket=++generation;failedOffset=null;update(state.copy(phase=ExplorePhase.LOADING))
        if(ticket!=generation||stopped||revoked)return
        fun fail(){
            if(ticket==generation&&!stopped&&!revoked){
                ++generation;failedOffset=offset;update(state.copy(phase=ExplorePhase.FAILED))
            }
        }
        port.wishMatches(offset,{page->
            if(ticket==generation&&!stopped&&!revoked) {
                val end=offset.toLong()+page.items.size
                if(page.items.size>30 || page.total<0 || (page.items.isNotEmpty()&&end>page.total)){fail();return@wishMatches}
                ++generation
                val merged=linkedMapOf<String,ExploreWishMatch>()
                if(offset>0) state.items.forEach{merged[it.itemId]=it}
                page.items.filterNot{it.itemId in unavailable}.forEach{merged[it.itemId]=it}
                val count=if(page.items.isEmpty() && offset>0) null else page.total.takeIf{unavailable.isEmpty()}
                update(ExploreWishMatchesState(true,ExplorePhase.READY,merged.values.toList(),count,
                    if(page.items.isNotEmpty()&&end<page.total&&end<=Int.MAX_VALUE)end.toInt() else null))
            }
        },::fail)
    }
}
