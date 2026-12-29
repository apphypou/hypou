package app.hypou.explore

internal object ExploreFilterValidationFixture {
    fun verify(){
        fun checkRange(lo:String,hi:String,valid:Boolean)=check(ExploreFilterValidation.from(lo,hi).valid==valid)
        checkRange("","",true);checkRange(" ","0",true)
        checkRange("R$ 1.250,50","1250.50",true)
        checkRange("25.5","25,50",true)
        checkRange("20","19,99",false)
        check(ExploreFilterValidation.from("20","19,99").maximumError=="O máximo não pode ser menor que o mínimo.")
        for(value in listOf("-2","abc","1,234","0..2","100000000000000000000000","NaN")){
            check(ExploreFilterValidation.from(value,"").minimumError!=null)
            check(ExploreFilterValidation.from("",value).maximumError!=null)
        }
        checkRange("1","0",false);checkRange("0","0",true);checkRange("5","",true)
        check(ExploreRules.parseCents("1.250,50")==125050L)
        check(ExploreRules.parseCents("25.5")==2550L)
    }
}
internal class ExploreFilterUiPort:ExplorePort {
    val criteria=mutableListOf<ExploreCriteria>()
    override fun page(criteria:ExploreCriteria,after:ExplorePageKey?,success:(ExploreBatch)->Unit,failure:()->Unit){
        this.criteria+=criteria;success(ExploreBatch(emptyList(),null))
    }
    override fun listing(id:String,success:(ExploreAd?)->Unit,failure:()->Unit)=success(null)
    override fun advertiser(id:String,success:(Advertiser?)->Unit,failure:()->Unit)=success(null)
}
