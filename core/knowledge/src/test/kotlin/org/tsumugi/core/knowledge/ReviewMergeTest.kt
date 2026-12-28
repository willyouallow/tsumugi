package org.tsumugi.core.knowledge

import org.junit.Assert.assertEquals
import org.junit.Test
import org.tsumugi.core.model.ReviewRating

class ReviewMergeTest {
    @Test
    fun remoteLogCannotRestoreAnUndoneRatingOrItsReward() {
        val old = ReviewLogBackup("LEXEME", "雨", ReviewRating.GOOD.value, 1.0, 1.0, 2.0, 10L, "day")
        val next = old.copy(reviewEpochMs = 20L)
        val cancelled = setOf(old.reviewKey())
        val remote = listOf(old, next, next)
        assertEquals(listOf(next), remote.newReviews(emptySet(), cancelled))
        assertEquals(emptyList<ReviewLogBackup>(), remote.newReviews(setOf(next.reviewKey()), cancelled))
    }
}
