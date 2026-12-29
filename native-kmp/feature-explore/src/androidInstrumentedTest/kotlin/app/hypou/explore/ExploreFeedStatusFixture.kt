package app.hypou.explore

internal object ExploreFeedStatusFixture {
    fun verify(){
        val ad=ExploreAd("synthetic","seller","Livro","Livros",1500)
        val base=ExploreState()
        fun view(s:ExploreState)=ExploreFeedPresentation.from(s)
        check(view(base)==ExploreFeedPresentation.LOADING_EMPTY)
        check(view(base.copy(feedPhase=ExplorePhase.LOADING,rows=listOf(ad)))==ExploreFeedPresentation.REFRESHING)
        check(view(base.copy(feedPhase=ExplorePhase.FAILED))==ExploreFeedPresentation.ERROR_EMPTY)
        check(view(base.copy(feedPhase=ExplorePhase.FAILED,rows=listOf(ad)))==ExploreFeedPresentation.STALE_CONTENT)
        check(view(base.copy(feedPhase=ExplorePhase.FAILED,accessDenied=true))==ExploreFeedPresentation.ACCESS_UNCONFIRMED)
        val ready=base.copy(feedPhase=ExplorePhase.READY)
        check(view(ready.copy(rows=listOf(ad)))==ExploreFeedPresentation.CONTENT)
        check(view(ready.copy(cursor=ExplorePageKey(offset=30)))==ExploreFeedPresentation.CONTINUATION)
        check(view(ready.copy(criteria=ExploreCriteria(term="x"),cursor=ExplorePageKey(offset=30)))==ExploreFeedPresentation.CONTINUATION)
        check(view(ready)==ExploreFeedPresentation.EMPTY)
        check(view(ready.copy(criteria=ExploreCriteria(order="price_asc")))==ExploreFeedPresentation.EMPTY)
        for(q in listOf(ExploreCriteria(term="x"),ExploreCriteria(categories=setOf("Livros")),ExploreCriteria(min=1),
            ExploreCriteria(max=0),ExploreCriteria(condition="used")))
            check(view(ready.copy(criteria=q))==ExploreFeedPresentation.FILTERED_EMPTY)
    }
}
internal class ExploreStatusUiPort:ExplorePort {
    val ad=ExploreAd("status-fixture","seller","Livro","Livros",1500)
    val offsets=mutableListOf<Int?>()
    private var success:((ExploreBatch)->Unit)?=null
    private var failure:(()->Unit)?=null
    override fun page(criteria:ExploreCriteria,after:ExplorePageKey?,success:(ExploreBatch)->Unit,failure:()->Unit){
        offsets+=after?.offset;this.success=success;this.failure=failure
    }
    fun complete(rows:List<ExploreAd> = emptyList(),next:ExplorePageKey?=null){
        val result=requireNotNull(success);success=null;failure=null;result(ExploreBatch(rows,next))
    }
    fun fail(){
        val result=requireNotNull(failure);success=null;failure=null;result()
    }
    override fun listing(id:String,success:(ExploreAd?)->Unit,failure:()->Unit)=success(ad.takeIf{it.id==id})
    override fun advertiser(id:String,success:(Advertiser?)->Unit,failure:()->Unit)=success(null)
}
