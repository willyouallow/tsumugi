package org.tsumugi.feature.srs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.tsumugi.core.model.FsrsReviewMode

class SrsQueueFilterTest {

    @Test
    fun `SrsQueueFilter covers all 5 review filter buckets`() {
        val names = SrsQueueFilter.entries.map { it.name }.toSet()
        assertEquals(setOf("ALL", "LEXEME", "GRAMMAR", "KANJI", "GHOSTS"), names)
    }

    @Test
    fun `default SrsUiState starts in reading mode with sane caps and empty queue`() {
        val state = SrsUiState()
        assertEquals(SrsQueueFilter.ALL, state.queueFilter)
        assertEquals(FsrsReviewMode.READING, state.reviewMode)
        assertTrue(state.autoModeEnabled)
        assertTrue(state.dailyReviewCap > 0)
        assertFalse(state.isAnswerVisible)
        assertFalse(state.vacationModeEnabled)
    }
}
