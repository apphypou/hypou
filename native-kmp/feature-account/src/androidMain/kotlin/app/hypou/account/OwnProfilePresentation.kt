package app.hypou.account

/** Distinguish verified absence of ratings from a failed/unavailable summary. */
internal fun ProfileStats.ratingLabel():String =
    if(ratingCount==0L) "Sem avaliações" else "${ratingTenths/10},${ratingTenths%10} ★"

/** Immutable screen-only page accumulator. ProfileStatsReader separately verifies the owner,
 * reading canonical ratings. Do not display a partially invalid or duplicate appended page.
 * An invalid append leaves the previous confirmed page and retry cursor unchanged. */
internal class OwnRatingsHistory private constructor(
    val rows:List<ProfileRating>,val next:ProfileRatingCursor?,val loaded:Boolean
) {
    constructor():this(emptyList(),null,false)
    fun append(requested:ProfileRatingCursor?,page:ProfileRatingsPage):OwnRatingsHistory? {
        if((loaded && next==null) || requested!=next || page.rows.size>50)return null
        val ids=rows.mapTo(mutableSetOf()){it.id}
        if(page.rows.any { !ids.add(it.id) })return null
        if(page.next!=null && (page.rows.size!=50 || page.rows.lastOrNull()?.id!=page.next.id || page.next==requested))return null
        return OwnRatingsHistory(rows+page.rows,page.next,true)
    }
}
