package app.hypou.explore

/** Synthetic owner-scoped transport. No sockets; a preview name deliberately differs from its live listing. */
internal class WishMatchesJourney(override val supportsWishMatches:Boolean=true):ExploreWishMatchesPort,ExplorePort {
    val a="30000000-0000-0000-0000-000000000001"
    val b="30000000-0000-0000-0000-000000000002"
    val c="30000000-0000-0000-0000-000000000003"
    val reads=mutableListOf<Int>();val detail=mutableListOf<String>()
    var reject=false;var defer=false;var removeA=false;var empty=false;var pending:(()->Unit)?=null
    private val preview=ExploreWishMatch(a,"Prévia A","Diamantina",5000,null)
    val real=ExploreAd(a,"seller","Item A atualizado","Livros",6000)
    override fun wishMatches(offset:Int,ok:(ExploreWishMatchPage)->Unit,fail:()->Unit){
        reads+=offset
        val finish={
            if(reject)fail()
            else if(empty)ok(ExploreWishMatchPage(emptyList(),0))
            else if(offset==0)ok(ExploreWishMatchPage(listOf(preview),3))
            else ok(ExploreWishMatchPage(listOf(preview,preview.copy(itemId=b,name="Prévia B")),3))
        }
        if(defer)pending=finish else finish()
    }
    override fun page(criteria:ExploreCriteria,after:ExplorePageKey?,success:(ExploreBatch)->Unit,failure:()->Unit)=success(ExploreBatch(listOf(real.copy(id=c,name="Outro item")),null))
    override fun listing(id:String,success:(ExploreAd?)->Unit,failure:()->Unit){detail+=id;success(when(id){a->real.takeUnless{removeA};c->real.copy(id=c,name="Outro item");else->null})}
    override fun advertiser(id:String,success:(Advertiser?)->Unit,failure:()->Unit)=success(null)
}
