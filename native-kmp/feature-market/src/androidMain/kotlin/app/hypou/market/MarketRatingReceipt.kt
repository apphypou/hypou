package app.hypou.market

/** A nominal write result (including an accepted 202) does not establish durable success. */
internal suspend fun MarketRatingSource.confirmRatingReadback(
    reviewed:MarketRatingContext,expected:MarketRating
):MarketRating {
    val verified=ratingContext(reviewed.match)
    check(verified.match==reviewed.match && verified.rater==reviewed.rater &&
        verified.subject==reviewed.subject && verified.previous==expected)
    return expected
}
