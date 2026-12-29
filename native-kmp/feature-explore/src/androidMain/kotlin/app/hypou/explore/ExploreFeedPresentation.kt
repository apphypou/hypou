package app.hypou.explore

/** The next cursor means a partial read, never proof of a terminal empty catalog. */
internal enum class ExploreFeedPresentation {
    CONTENT, LOADING_EMPTY, REFRESHING, ACCESS_UNCONFIRMED, ERROR_EMPTY, STALE_CONTENT,
    CONTINUATION, FILTERED_EMPTY, EMPTY;
    companion object {
        fun from(state:ExploreState):ExploreFeedPresentation {
            if(state.accessDenied)return ACCESS_UNCONFIRMED
            val empty=state.rows.isEmpty()
            return when(state.feedPhase){
                ExplorePhase.IDLE, ExplorePhase.LOADING -> if(empty)LOADING_EMPTY else REFRESHING
                ExplorePhase.FAILED -> if(empty)ERROR_EMPTY else STALE_CONTENT
                ExplorePhase.READY -> {
                    val q=state.criteria
                    val filters=q.term.isNotBlank()||q.categories.isNotEmpty()||q.min>0||q.max>=0||q.condition.isNotEmpty()
                    when{
                        !empty -> CONTENT
                        state.cursor!=null -> CONTINUATION
                        filters -> FILTERED_EMPTY
                        else -> EMPTY
                    }
                }
                else -> if(empty)ERROR_EMPTY else STALE_CONTENT
            }
        }
    }
}
