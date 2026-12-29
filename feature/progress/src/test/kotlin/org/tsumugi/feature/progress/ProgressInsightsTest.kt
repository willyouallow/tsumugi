package org.tsumugi.feature.progress

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class ProgressInsightsTest {

    @Test
    fun `default ProgressUiState matches course totals and starts clean with empty secrets`() {
        val state = ProgressUiState()
        assertEquals(0, state.knownWordsCount)
        assertEquals(0, state.learningWordsCount)
        assertEquals(25, state.totalLessonsCount)
        assertEquals(22, state.totalN4LessonsCount)
        assertEquals(30, state.totalN3LessonsCount)
        assertEquals(0, state.todayReviews)
        assertFalse(state.prefs.aiEnabled)
        assertEquals("", state.prefs.aiApiKey)
        assertEquals("", state.prefs.webDavPass)
    }

    @Test
    fun `KnowledgeBrowserUiState defaults to ALL status and empty search query`() {
        val browser = KnowledgeBrowserUiState()
        assertEquals("", browser.query)
        assertEquals(KnowledgeBrowserStatusFilter.ALL, browser.statusFilter)
        assertEquals(KnowledgeBrowserTypeFilter.ALL, browser.typeFilter)
        assertEquals(0, browser.items.size)
    }
}
