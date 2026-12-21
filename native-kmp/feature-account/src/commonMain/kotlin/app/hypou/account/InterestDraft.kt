package app.hypou.account

/** In-memory, immutable, one sheet + one account. No names/categories are persisted by this editor. */
class InterestDraft internal constructor(
    internal val owner:String, internal val baseline:List<String>, val selected:List<String>,
    val phase:String, val notice:String=""
){
    fun toggle(category:String):InterestDraft {
        if(phase !in setOf("CLEAN","DIRTY") || category !in AccountRules.interests)return this
        val next=if(category in selected)selected-category else selected+category
        val normalized=next.distinct().sorted()
        return InterestDraft(owner,baseline,normalized,if(normalized==baseline)"CLEAN" else "DIRTY")
    }
}
