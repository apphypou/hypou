package app.hypou.explore

/** Do not manufacture a count after a missing listing or a truncated page invalidates the previous total. */
internal data class ExploreMatchesAction(val title:String,val refreshOnOpen:Boolean=false) {
    companion object {
        fun from(s:ExploreWishMatchesState):ExploreMatchesAction? {
            if(!s.enabled)return null
            val known=s.entryTitle
            if(known.isNotBlank())return ExploreMatchesAction(known)
            if(s.phase!=ExplorePhase.READY || s.total!=null)return null
            return if(s.items.isEmpty()) ExploreMatchesAction("Atualizar matches",true)
                   else ExploreMatchesAction("Matches realizados")
        }
    }
}
