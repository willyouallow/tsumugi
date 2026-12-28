package org.tsumugi.core.nlp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlacementTestEngineTest {

    @Test
    fun `zero correct routes to ZERO_KANA without skipping kana gate`() {
        val res = PlacementTestEngine.evaluate(emptyMap())
        assertEquals(PlacementTestEngine.RecommendedStart.ZERO_KANA, res.recommendedStart)
        assertFalse(res.recommendedStart.skipKanaGate)
        assertNull(res.recommendedStart.baselineKnownJlptLevel)
    }

    @Test
    fun `passing only kana routes to N5_BEGINNER and unlocks kana gate`() {
        val ans = PlacementTestEngine.questions
            .filter { it.tier == PlacementTestEngine.PlacementTier.KANA }
            .associate { it.id to it.correctIndex }
        val res = PlacementTestEngine.evaluate(ans)
        assertEquals(PlacementTestEngine.RecommendedStart.N5_BEGINNER, res.recommendedStart)
        assertTrue(res.recommendedStart.skipKanaGate)
        assertEquals("n5_01", res.recommendedStart.recommendedLessonId)
    }

    @Test
    fun `passing kana and N5 routes to N4_ELEMENTARY with N5 baseline`() {
        val ans = PlacementTestEngine.questions
            .filter { it.tier in setOf(PlacementTestEngine.PlacementTier.KANA, PlacementTestEngine.PlacementTier.N5) }
            .associate { it.id to it.correctIndex }
        val res = PlacementTestEngine.evaluate(ans)
        assertEquals(PlacementTestEngine.RecommendedStart.N4_ELEMENTARY, res.recommendedStart)
        assertEquals(5, res.recommendedStart.baselineKnownJlptLevel)
        assertEquals("n4_01", res.recommendedStart.recommendedLessonId)
    }

    @Test
    fun `passing through N4 routes to N3_IMMERSION preferring Library i+1`() {
        val ans = PlacementTestEngine.questions.associate { it.id to it.correctIndex }
        val res = PlacementTestEngine.evaluate(ans)
        assertEquals(PlacementTestEngine.RecommendedStart.N3_IMMERSION, res.recommendedStart)
        assertTrue(res.recommendedStart.preferLibraryStart)
        assertEquals(4, res.recommendedStart.baselineKnownJlptLevel)
        assertEquals(12, res.totalCorrect)
    }
}
